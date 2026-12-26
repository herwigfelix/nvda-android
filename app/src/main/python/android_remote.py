"""Remote Access for this port: the protocol of NVDA's Remote Access, without its Windows parts.

NVDA's own client (_remoteClient) hangs on wx, winUser and its keyboard hook, so this module
speaks the same protocol with its own small client: one JSON object per line over TLS, version 2.
The phone can be either side:

* controlled: what NVDA says here is sent out, and keys that come in operate the phone;
* controlling: the other computer's speech is spoken here, and keys of a connected keyboard, or
  the basic gestures, are sent to it.

A server is only trusted when its certificate is valid for its name, or when the user has accepted
that very certificate. There is no way to skip the check.
"""

import hashlib
import json
import select
import socket
import ssl
import threading
import traceback

import _diag
import _l10n

DEFAULT_PORT = 6837
PROTOCOL_VERSION = 2
FOLLOWER, LEADER = "slave", "master"
MAX_LINE = 4 * 1024 * 1024
CONNECT_TIMEOUT = 15
RETRY_SECONDS = (3, 10, 30, 60)

_client = None
_client_lock = threading.RLock()
_untrusted = None
"""(address, fingerprint) of the last server whose certificate was refused."""


# --- the connection --------------------------------------------------------


def split_address(text):
	"""host, port from "host", "host:port" or "[v6]:port"."""
	text = str(text or "").strip()
	if text.startswith("["):
		host, _, rest = text[1:].partition("]")
		return host, int(rest[1:]) if rest.startswith(":") else DEFAULT_PORT
	if text.count(":") == 1:
		host, _, port = text.partition(":")
		return host, int(port)
	return text, DEFAULT_PORT


class UntrustedServer(Exception):
	pass


class Client(threading.Thread):
	"""One connection that is kept up until it is closed."""

	def __init__(self, address, key, mode):
		super().__init__(name="nvda-remote", daemon=True)
		self.address = address
		self.key = key
		self.mode = mode
		self.controlling = False
		self.peers = {}
		self._sock = None
		self._lock = threading.Lock()
		self._closed = threading.Event()
		self._hooked = False
		self._pressed = {}

	# connection

	def _open(self, verify):
		host, port = split_address(self.address)
		context = ssl.create_default_context()
		if not verify:
			context.check_hostname = False
			context.verify_mode = ssl.CERT_NONE
		raw = socket.create_connection((host, port), timeout=CONNECT_TIMEOUT)
		try:
			raw.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
			raw.setsockopt(socket.SOL_SOCKET, socket.SO_KEEPALIVE, 1)
			return context.wrap_socket(raw, server_hostname=host)
		except BaseException:
			raw.close()
			raise

	def _connect(self):
		global _untrusted
		try:
			return self._open(verify=True)
		except ssl.SSLCertVerificationError:
			pass
		# Self-signed, as most private servers are: only the certificate the user accepted will do.
		sock = self._open(verify=False)
		fingerprint = hashlib.sha256(sock.getpeercert(binary_form=True)).hexdigest().lower()
		if _trusted(self.address) == fingerprint:
			return sock
		sock.close()
		_untrusted = (self.address, fingerprint)
		raise UntrustedServer(fingerprint)

	def run(self):
		failures = 0
		while not self._closed.is_set():
			try:
				sock = self._connect()
			except UntrustedServer as problem:
				_diag.log("remote: certificate not trusted")
				_say(
					_l10n.tr(
						"The certificate of this server is not known. Its fingerprint begins with %s. "
						"If you trust it, choose Trust the certificate in the Remote Access settings.",
						"شهادة هذا الخادم غير معروفة. تبدأ بصمتها بـ %s. "
						"إذا كنت تثق بها فاختر الوثوق بالشهادة في إعدادات الوصول عن بعد.",
					)
					% " ".join(str(problem)[:8]),
				)
				_forget(self)
				return
			except Exception as problem:
				_diag.log("remote: connect failed: " + type(problem).__name__)
				if failures == 0 and not self._closed.is_set():
					_say(_pgettext("Unable to connect to the Remote Access server. Retrying"))
				self._closed.wait(RETRY_SECONDS[min(failures, len(RETRY_SECONDS) - 1)])
				failures += 1
				continue
			failures = 0
			try:
				self._session(sock)
			except Exception:
				_diag.log("remote: session ended: " + traceback.format_exc().splitlines()[-1])
			finally:
				self._end_session(sock)
			if not self._closed.is_set():
				_say(_gettext("Disconnected"))
				self._closed.wait(RETRY_SECONDS[0])

	def _session(self, sock):
		with self._lock:
			self._sock = sock
		if self._closed.is_set():
			return
		self.send("protocol_version", version=PROTOCOL_VERSION)
		self.send("join", channel=self.key, connection_type=self.mode)
		pending = b""
		while not self._closed.is_set():
			if not sock.pending() and not select.select([sock], [], [], 1.0)[0]:
				continue
			with self._lock:
				# Sending and receiving share one TLS state, so never both at the same time; and a
				# readable socket may hold only half a TLS record, so never wait inside the lock.
				sock.setblocking(False)
				try:
					data = sock.recv(16384)
				except ssl.SSLWantReadError:
					continue
				finally:
					sock.settimeout(CONNECT_TIMEOUT)
			if not data:
				return
			pending += data
			if len(pending) > MAX_LINE:
				raise ValueError("line too long")
			*lines, pending = pending.split(b"\n")
			for line in lines:
				if line.strip():
					self._receive(line)

	def _end_session(self, sock):
		with self._lock:
			self._sock = None
		self.peers.clear()
		self._unhook()
		self.set_controlling(False, announce=False)
		try:
			sock.close()
		except OSError:
			pass

	def close(self):
		self._closed.set()

	def send(self, kind, **fields):
		fields["type"] = kind
		data = json.dumps(fields, default=_encode_command).encode("utf-8") + b"\n"
		with self._lock:
			if self._sock is None:
				return False
			try:
				self._sock.sendall(data)
				return True
			except OSError:
				_diag.log("remote: send failed")
				return False

	# what arrives

	def _receive(self, line):
		try:
			message = json.loads(line)
			kind = message.pop("type")
			handler = getattr(self, "_on_" + str(kind), None)
			if handler is not None:
				handler(message)
		except Exception:
			# One message this port does not understand must not end the connection.
			_diag.log("remote: message failed: " + traceback.format_exc().splitlines()[-1])

	def _on_channel_joined(self, message):
		for client in message.get("clients") or []:
			self.peers[client.get("id")] = client.get("connection_type")
		self._peers_changed()
		if self.mode == FOLLOWER:
			_say(_pgettext("Connected as controlled computer"))
		else:
			_say(_gettext("Connected") if self.peers else _pgettext("No one else is connected"))

	def _on_client_joined(self, message):
		client = message.get("client") or {}
		self.peers[client.get("id")] = client.get("connection_type")
		self._peers_changed()
		_say(_l10n.tr("The other side is connected", "الطرف الآخر متصل"))

	def _on_client_left(self, message):
		client = message.get("client") or {}
		self.peers.pop(client.get("id"), None)
		self._peers_changed()
		if self.controlling and FOLLOWER not in self.peers.values():
			self.set_controlling(False)
		_say(_l10n.tr("The other side has left", "غادر الطرف الآخر"))

	def _peers_changed(self):
		if self.mode == FOLLOWER and LEADER in self.peers.values():
			self._hook()
		else:
			self._unhook()

	def _on_version_mismatch(self, message):
		self.close()
		_say(_l10n.tr("The server uses another version of Remote Access", "يستخدم الخادم إصدارًا آخر من الوصول عن بعد"))

	def _on_error(self, message):
		_diag.log("remote: server error " + str(message.get("message") or message.get("error"))[:100])

	def _on_motd(self, message):
		_say(str(message.get("motd") or "")[:500])

	def _on_speak(self, message):
		if self.mode != LEADER:
			return
		import speech
		from speech.priorities import Spri

		sequence = [_decode_command(item) for item in message.get("sequence") or []]
		sequence = [item for item in sequence if item is not None]
		if sequence:
			try:
				priority = Spri(message.get("priority") or 0)
			except ValueError:
				priority = Spri.NORMAL
			speech.speak(sequence, priority=priority)

	def _on_cancel(self, message):
		if self.mode == LEADER:
			import speech

			speech.cancelSpeech()

	def _on_pause_speech(self, message):
		if self.mode == LEADER:
			import speech

			speech.pauseSpeech(bool(message.get("switch")))

	def _on_tone(self, message):
		if self.mode == LEADER:
			import nvwave

			nvwave.beep(
				min(max(float(message.get("hz", 440)), 20), 15000),
				min(max(int(message.get("length", 50)), 1), 2000),
				min(max(int(message.get("left", 50)), 0), 100),
				min(max(int(message.get("right", 50)), 0), 100),
			)

	def _on_wave(self, message):
		if self.mode == LEADER:
			import nvwave

			# Only the name counts: the path belongs to the other computer.
			name = str(message.get("fileName") or "").replace("\\", "/").rsplit("/", 1)[-1]
			if name:
				nvwave.playWaveFile("waves/" + name)

	def _on_set_clipboard_text(self, message):
		if _bridge().setClipboard(str(message.get("text") or "")):
			_say(_gettext("Clipboard received"))

	def _on_key(self, message):
		if self.mode != FOLLOWER:
			return
		code = VK_TO_ANDROID.get(int(message.get("vk_code") or 0))
		if code is None:
			return
		if code == 160 and not message.get("extended"):
			code = 66
		_bridge().remoteKey(code, bool(message.get("pressed")))

	# what goes out while this phone is controlled

	def _hook(self):
		if self._hooked:
			return
		from speech.extensions import pre_speechQueued, speechCanceled

		pre_speechQueued.register(self._send_speech)
		speechCanceled.register(self._send_cancel)
		self._hooked = True

	def _unhook(self):
		if not self._hooked:
			return
		from speech.extensions import pre_speechQueued, speechCanceled

		pre_speechQueued.unregister(self._send_speech)
		speechCanceled.unregister(self._send_cancel)
		self._hooked = False

	def _send_speech(self, speechSequence, priority=None):
		from speech.commands import EndUtteranceCommand, SynthCommand

		# Callbacks mean something only on this phone.
		sequence = [
			item for item in speechSequence if isinstance(item, (str, SynthCommand, EndUtteranceCommand))
		]
		self.send("speak", sequence=sequence, priority=int(priority or 0))

	def _send_cancel(self):
		self.send("cancel")

	# what goes out while this phone controls

	def set_controlling(self, on, announce=True):
		if on == self.controlling:
			return
		if not on:
			for code in list(self._pressed):
				self.send_key(code, False)
		self.controlling = on
		_bridge().setRemoteControl(on)
		if announce:
			_say(_pgettext("Controlling remote computer" if on else "Controlling local computer"))

	def send_key(self, android_code, pressed):
		entry = ANDROID_TO_VK.get(int(android_code))
		if entry is None:
			return False
		if pressed:
			self._pressed[int(android_code)] = True
		else:
			self._pressed.pop(int(android_code), None)
		vk, extended = entry
		return self.send("key", vk_code=vk, scan_code=0, extended=extended, pressed=bool(pressed))

	def press(self, *codes):
		for code in codes:
			self.send_key(code, True)
		for code in reversed(codes):
			self.send_key(code, False)


# --- helpers ---------------------------------------------------------------


def _bridge():
	from java import jclass

	return jclass("org.talkingeye.nvda.ReaderBridge")


def _gettext(text):
	import builtins

	return builtins._(text)


def _pgettext(text):
	import builtins

	return builtins.pgettext("remote", text)


def _say(text):
	"""Say something of our own without cutting off what is being said."""
	if not text:
		return
	import reader

	reader.on_focus(text, True, False)


def _encode_command(item):
	"""NVDA's wire form of a speech command: its class name and its fields."""
	return [type(item).__name__, item.__dict__]


def _decode_command(item):
	"""Text, or a speech command rebuilt from its wire form. Nothing else gets through."""
	import speech.commands as commands

	if isinstance(item, str):
		return item
	if not isinstance(item, list) or len(item) != 2 or not isinstance(item[1], dict):
		return None
	cls = getattr(commands, str(item[0]), None)
	allowed = (commands.SynthCommand, commands.EndUtteranceCommand)
	# Indexes and callbacks belong to the speech manager of the computer that sent them.
	if not isinstance(cls, type) or not issubclass(cls, allowed) or cls is commands.IndexCommand:
		return None
	command = cls.__new__(cls)
	command.__dict__.update(item[1])
	return command


def _conf():
	import config

	return config.conf["remote"]


def _trusted(address):
	try:
		return str(_conf()["trustedCertificates"][address]).lower()
	except KeyError:
		return ""


def _forget(client):
	global _client
	with _client_lock:
		if _client is client:
			_client = None


# --- what the settings, commands and the service call ----------------------


def connect():
	"""Start the connection with the saved settings. Returns what to tell the user."""
	global _client
	conf = _conf()
	if not conf["enabled"]:
		return _pgettext("Action unavailable when Remote Access is disabled")
	server = conf["controlServer"]
	address, key = str(server["host"]).strip(), str(server["key"]).strip()
	if not address or not key:
		return _l10n.tr("Enter the server and the key first", "أدخل الخادم والمفتاح أولًا")
	try:
		host, port = split_address(address)
	except ValueError:
		host, port = "", 0
	if not host or not 0 < port < 65536:
		return _l10n.tr("The server address is not valid", "عنوان الخادم غير صالح")
	with _client_lock:
		if _client is not None:
			return _pgettext("Already Connected")
		_client = Client(address, key, LEADER if int(server["connectionMode"]) == 1 else FOLLOWER)
		_client.start()
	return _l10n.tr("Connecting", "جارٍ الاتصال")


def disconnect():
	global _client
	with _client_lock:
		client, _client = _client, None
	if client is None:
		return _pgettext("Not connected")
	client.close()
	return _gettext("Disconnected")


def toggle():
	return connect() if _client is None else disconnect()


def generate_key():
	"""A new key: nine digits, as easy to pass on as the ones NVDA's server makes, but random."""
	import secrets

	import config

	key = "".join(secrets.choice("0123456789") for _digit in range(9))
	_conf()["controlServer"]["key"] = key
	config.conf.save()
	return _pgettext("&Key").replace("&", "") + ": " + " ".join(key)


def trust():
	"""Accept the certificate that was refused last."""
	global _untrusted
	if _untrusted is None:
		return _l10n.tr(
			"There is no certificate waiting to be trusted. Connect first.",
			"لا توجد شهادة بانتظار الموافقة. اتصل أولًا.",
		)
	import config

	address, fingerprint = _untrusted
	_conf()["trustedCertificates"][address] = fingerprint
	config.conf.save()
	_untrusted = None
	return connect()


def start_if_wanted():
	"""Called at the end of the boot."""
	try:
		conf = _conf()
		if conf["enabled"] and conf["controlServer"]["autoconnect"]:
			connect()
	except Exception:
		_diag.log("remote autoconnect failed: " + traceback.format_exc())


def settings_changed():
	"""Switching Remote Access off ends a running connection."""
	if not _conf()["enabled"] and _client is not None:
		disconnect()


def toggle_control():
	client = _client
	if client is None:
		_say(_pgettext("Not connected"))
	elif client.mode != LEADER:
		_say(_pgettext("Not the controlling computer"))
	elif not client.controlling and FOLLOWER not in client.peers.values():
		_say(_pgettext("No controlled computers are connected"))
	else:
		client.set_controlling(not client.controlling)
	return True


def send_clipboard():
	client = _client
	if client is None:
		_say(_pgettext("Not connected"))
	else:
		text = _bridge().clipboard()
		sent = bool(text) and client.send("set_clipboard_text", text=str(text))
		_say(_pgettext("Clipboard sent" if sent else "Unable to send clipboard"))
	return True


def toggle_connection():
	_say(toggle())
	return True


def send_key(android_code, pressed):
	"""A key of the connected keyboard, from the service while the other computer is controlled."""
	client = _client
	if client is not None and client.controlling:
		client.send_key(android_code, pressed)


def intercept(command):
	"""While the other computer is controlled, the basic gestures go to it.

	Returns True when the command was sent. Everything that leaves the current screen ends the
	control first, so there is always a way out by touch.
	"""
	client = _client
	if client is None or not client.controlling:
		return False
	keys = GESTURE_KEYS.get(command)
	if keys is not None:
		client.press(*keys)
		return True
	if command in ("HOME", "BACK", "OVERVIEW", "OPEN_NVDA_MENU", "NOTIFICATIONS", "QUICK_SETTINGS"):
		client.set_controlling(False)
	return False


# --- keys ------------------------------------------------------------------

# Android key code: Windows virtual key, extended.
ANDROID_TO_VK = {
	19: (0x26, True), 20: (0x28, True), 21: (0x25, True), 22: (0x27, True),
	57: (0xA4, False), 58: (0xA5, True), 59: (0xA0, False), 60: (0xA1, True),
	113: (0xA2, False), 114: (0xA3, True), 117: (0x5B, True), 118: (0x5C, True),
	61: (0x09, False), 62: (0x20, False), 66: (0x0D, False), 67: (0x08, False),
	111: (0x1B, False), 112: (0x2E, True), 122: (0x24, True), 123: (0x23, True),
	92: (0x21, True), 93: (0x22, True), 124: (0x2D, True), 115: (0x14, False),
	116: (0x91, False), 120: (0x2C, True), 121: (0x13, False), 143: (0x90, True),
	82: (0x5D, True), 160: (0x0D, True),
	154: (0x6F, True), 155: (0x6A, False), 156: (0x6D, False), 157: (0x6B, False), 158: (0x6E, False),
	55: (0xBC, False), 56: (0xBE, False), 69: (0xBD, False), 81: (0xBB, False), 70: (0xBB, False),
	68: (0xC0, False), 71: (0xDB, False), 72: (0xDD, False), 73: (0xDC, False), 74: (0xBA, False),
	75: (0xDE, False), 76: (0xBF, False),
}
ANDROID_TO_VK.update({7 + digit: (0x30 + digit, False) for digit in range(10)})
ANDROID_TO_VK.update({29 + letter: (0x41 + letter, False) for letter in range(26)})
ANDROID_TO_VK.update({131 + number: (0x70 + number, False) for number in range(12)})
ANDROID_TO_VK.update({144 + digit: (0x60 + digit, False) for digit in range(10)})

VK_TO_ANDROID = {vk: code for code, (vk, _extended) in ANDROID_TO_VK.items()}
VK_TO_ANDROID.update({0x10: 59, 0x11: 113, 0x12: 57, 0xBB: 81})

GESTURE_KEYS = {
	"NEXT": (61,),
	"PREVIOUS": (59, 61),
	"PERFORM_CLICK": (66,),
	"PERFORM_LONG_CLICK": (82,),
	"SELECTED_SETTING_NEXT_ACTION": (20,),
	"SELECTED_SETTING_PREVIOUS_ACTION": (19,),
	"SCROLL_FORWARD": (93,),
	"SCROLL_BACK": (92,),
}
