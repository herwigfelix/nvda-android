"""The settings categories whose rows are described here instead of being built one by one.

Every row is backed by NVDA's own configuration key and carries NVDA's own label, so the wording
comes from NVDA's translations in every language. Only rows that change something on Android are
listed; what Android cannot do is named in the note that closes a category.

The accessibility service must not ask Python for a value while a finger is moving, so push()
hands it a copy of all values, and of NVDA's words for them, whenever one changes.
"""

import json
import traceback

import _diag
import _l10n

CHECK = "check"
CHOICE = "choice"
NUMBER = "number"
MULTI = "multi"
TEXT = "text"
ACTION = "action"


class Row:
	"""One control. `path` is the place in config.conf; the key the screens use is the path joined."""

	def __init__(self, kind, path, label, options=None, low=0, high=0, minimum=0, sdk=0):
		self.kind = kind
		self.path = tuple(path.split("."))
		self.key = path
		self.label = label
		self.options = options
		self.low = low
		self.high = high
		self.minimum = minimum
		# The first Android version (API level) that can do it. Older ones do not get the row.
		self.sdk = sdk


def _own(en, ar):
	return lambda: _l10n.tr(en, ar)


def _flag(cls):
	"""The members of one of NVDA's display-string enums, as options."""

	def options():
		import config.configFlags as flags

		return [[str(member.value), str(member.displayString)] for member in getattr(flags, cls)]

	return options


def _paragraph_styles():
	# NVDA's third style leaves paragraphs to the application, which Android has no way to ask.
	single = _translate("Single line break")
	return [
		["default", "%s (%s)" % (_translate("Default"), single)],
		["single_line_break", single],
		["multi_line_break", _translate("Multi line break")],
	]


def _output_devices():
	import nvwave

	return [["default", _translate("Default")]] + nvwave.output_devices()


def _channels():
	return [
		["0", _translate("Default ({defaultChannel})").format(defaultChannel=_translate("Stable"))],
		["1", _l10n.tr("Any", "أي قناة")],
		["2", _translate("Do not update")],
		["3", _translate("Stable")],
		["4", _translate("Beta or dev")],
		["5", _translate("Beta")],
		["6", _translate("Dev")],
	]


def _plain(*pairs):
	return lambda: [[value, label() if callable(label) else _translate(label)] for value, label in pairs]


WEB_ELEMENTS = (
	("heading", "headings"),
	("link", "links"),
	("formField", "form fields"),
	("button", "buttons"),
	("list", "lists"),
	("table", "tables"),
	("landmark", "landmarks"),
	("graphic", "graphics"),
)

PANELS = {
	"general": [
		Row(CHECK, "update.autoCheck", "Automatically check for &updates to NVDA"),
		Row(CHECK, "update.startupNotification", "Notify for &pending update on startup"),
	],
	"audio": [
		Row(CHOICE, "audio.outputDevice", "Audio output &device:", _output_devices),
		Row(CHOICE, "audio.audioDuckingMode", "Audio d&ucking mode:", _plain(
			("0", "No ducking"),
			("1", "Duck when outputting speech and sounds"),
			("2", "Always duck"),
		)),
		Row(CHECK, "audio.soundVolumeFollowsVoice", "Volume of NVDA sounds follows voice volume"),
		Row(NUMBER, "audio.soundVolume", "Volume of NVDA sounds", low=0, high=100),
		Row(CHOICE, "audio.soundSplitState", "&Sound split mode:", _plain(
			("0", "Off"),
			("3", "NVDA on the left and applications in both channels"),
			("5", "NVDA on the right and applications in both channels"),
		)),
		Row(NUMBER, "audio.audioAwakeTime", "Time to &keep audio device awake after speech (seconds)", low=0, high=3600),
		Row(NUMBER, "audio.whiteNoiseVolume", _own(
			"Volume of the noise that keeps the audio device awake",
			"مستوى الضوضاء التي تبقي جهاز الصوت نشطًا",
		), low=0, high=100),
	],
	"vision": [
		Row(CHECK, "vision.NVDAHighlighter.enabled", "Highlight navigator &object", sdk=31),
	],
	"magnifier": [
		Row(CHECK, "magnifier.enabled", "&Enable magnifier (immediate effect)"),
		Row(NUMBER, "magnifier.zoom", "&Zoom (%):", low=100, high=800),
		Row(CHECK, "magnifier.followNavigatorObject", "Follow &navigator object"),
		Row(CHECK, "magnifier.followSystemFocus", "Follow &system focus"),
		Row(CHECK, "magnifier.followMouse", "Follow &mouse cursor"),
		Row(CHOICE, "magnifier.fullscreenMode", _own("Position of the followed item", "موضع العنصر المتتبَّع"), _plain(
			("center", "magnifier\x04Center"),
			("border", _own("At the edge", "عند الحافة")),
			("relative", "magnifier\x04Relative"),
		)),
		Row(NUMBER, "magnifier.panStep", "&Panning step size (%):", low=1, high=100),
	],
	"keyboard": [
		Row(MULTI, "keyboard.NVDAModifierKeys", "&Select NVDA Modifier Keys", _flag("NVDAKey"), minimum=1),
	],
	"mouse": [
		Row(CHECK, "mouse.enableMouseTracking", _own("Mouse tracking", "تتبع الفأرة")),
		Row(CHECK, "mouse.reportObjectRoleOnMouseEnter", "Report &object when mouse enters it"),
		Row(CHECK, "mouse.audioCoordinatesOnMouseMove", "&Play audio coordinates when mouse moves"),
	],
	"review_cursor": [
		Row(CHECK, "reviewCursor.followFocus", "Follow system &focus"),
		Row(CHECK, "reviewCursor.followCaret", "Follow System &Caret"),
		Row(CHECK, "reviewCursor.followMouse", "Follow &mouse cursor"),
		Row(CHECK, "reviewCursor.simpleReviewMode", "&Simple review mode"),
	],
	"object_presentation": [
		Row(CHECK, "presentation.reportTooltips", "Report &tooltips"),
		Row(CHECK, "presentation.reportHelpBalloons", _own(
			"Report short messages from apps (toasts)",
			"الإعلان عن الرسائل القصيرة من التطبيقات",
		)),
		Row(CHECK, "presentation.guessObjectPositionInformationWhenUnavailable", "&Guess object position information when unavailable"),
		Row(CHECK, "presentation.reportMultiSelect", "Report when objects support &multiple selection"),
		Row(CHECK, "presentation.reportObjectDescriptions", "Report object &descriptions"),
		Row(CHOICE, "presentation.progressBarUpdates.progressBarOutputMode", "Progress &bar output:", _plain(
			("off", "Off"),
			("speak", "Speak"),
			("beep", "Beep"),
			("both", "Speak and beep"),
		)),
		Row(CHECK, "presentation.progressBarUpdates.reportBackgroundProgressBars", "Report backg&round progress bars"),
	],
	"browse_mode": [
		Row(NUMBER, "virtualBuffers.maxLineLength", _own(
			"Maximum number of characters on one line",
			"الحد الأقصى لعدد الأحرف في السطر",
		), low=10, high=250),
		Row(CHECK, "virtualBuffers.enableOnPageLoad", "&Enable browse mode on page load"),
		Row(CHECK, "virtualBuffers.autoSayAllOnPageLoad", "Automatic &Say All on page load"),
		Row(CHECK, "virtualBuffers.autoPassThroughOnFocusChange", "Automatic focus mode for focus changes"),
		Row(CHECK, "virtualBuffers.passThroughAudioIndication", "Audio indication of focus and browse modes"),
		Row(CHECK, "virtualBuffers.trapNonCommandGestures", "&Trap all non-command gestures from reaching the document"),
		Row(MULTI, "virtualBuffers.browseModeTouchNavigationElements", _own(
			"Web elements in the settings ring",
			"عناصر الويب في حلقة الإعدادات",
		), _plain(*WEB_ELEMENTS)),
	],
	"document_formatting": [
		Row(CHECK, "documentFormatting.reportFontName", "&Font name"),
		Row(CHECK, "documentFormatting.reportFontSize", "Font &size"),
		Row(CHOICE, "documentFormatting.fontAttributeReporting", "Font attrib&utes", _plain(("0", "Off"), ("1", "Speech"))),
		Row(CHECK, "documentFormatting.reportSuperscriptsAndSubscripts", _own("Superscripts and subscripts", "النص المرتفع والمنخفض")),
		Row(CHECK, "documentFormatting.reportHighlight", "Highlighted (mar&ked) text"),
		Row(CHECK, "documentFormatting.reportColor", "&Colors"),
		Row(CHECK, "documentFormatting.reportAlignment", "&Alignment"),
		Row(CHOICE, "documentFormatting.reportSpellingErrors2", "Spelling or grammar e&rrors", _plain(
			("0", "Off"),
			("1", "Speech"),
			("2", "reportSpellingErrorsSetting\x04Sound"),
			("3", "reportSpellingErrorsSetting\x04Speech and sound"),
		)),
		Row(CHECK, "documentFormatting.reportTables", "&Tables"),
		Row(CHOICE, "documentFormatting.reportTableHeaders", _own("Table headers", "عناوين الجدول"), _flag("ReportTableHeaders")),
		Row(CHECK, "documentFormatting.reportTableCellCoords", _own("Table cell coordinates", "إحداثيات خلايا الجدول")),
		Row(CHECK, "documentFormatting.reportHeadings", "&Headings"),
		Row(CHECK, "documentFormatting.reportLinks", _own("Links", "الروابط")),
		Row(CHECK, "documentFormatting.reportGraphics", "&Graphics"),
		Row(CHECK, "documentFormatting.reportLists", "&Lists"),
		Row(CHECK, "documentFormatting.reportBlockQuotes", "Block &quotes"),
		Row(CHECK, "documentFormatting.reportGroupings", "&Groupings"),
		Row(CHECK, "documentFormatting.reportLandmarks", "Lan&dmarks and regions"),
		Row(CHECK, "documentFormatting.reportArticles", _own("Articles", "المقالات")),
		Row(CHECK, "documentFormatting.reportFrames", "Fra&mes"),
		Row(CHECK, "documentFormatting.reportFigures", "&Figures and captions"),
		Row(CHECK, "documentFormatting.reportClickable", "&Clickable"),
	],
	"document_navigation": [
		Row(CHOICE, "documentNavigation.paragraphStyle", "&Paragraph style:", _paragraph_styles),
	],
	"addon_store": [
		Row(CHOICE, "addonStore.automaticUpdates", "Automatic &updates:", _flag("AddonsAutomaticUpdate")),
		Row(CHOICE, "addonStore.defaultUpdateChannel", _own("Update channel", "قناة التحديث"), _channels),
		Row(TEXT, "addonStore.baseServerURL", _own("Address of a mirror server", "عنوان الخادم البديل")),
	],
	"remote_access": [
		Row(CHECK, "remote.enabled", "remote\x04Enable Remote Access"),
		Row(CHOICE, "remote.controlServer.connectionMode", "remote\x04&Mode:", _plain(
			("0", _own("Allow this phone to be controlled", "السماح بالتحكم في هذا الهاتف")),
			("1", "remote\x04Control another computer"),
		)),
		Row(TEXT, "remote.controlServer.host", "remote\x04&Server:"),
		Row(TEXT, "remote.controlServer.key", "remote\x04&Key"),
		Row(CHECK, "remote.controlServer.autoconnect", "remote\x04Automatically &connect after NVDA starts"),
		Row(ACTION, "remote.generateKey", _own("Create a new key", "إنشاء مفتاح جديد")),
		Row(ACTION, "remote.toggle", _own("Connect or disconnect", "الاتصال أو قطع الاتصال")),
		Row(ACTION, "remote.trust", _own(
			"Trust the certificate of this server",
			"الوثوق بشهادة هذا الخادم",
		)),
	],
	"advanced": [
		Row(CHOICE, "featureFlag.playErrorSound", "Play a sound for logged e&rrors:", _plain(
			("1", "advanced.playErrorSound\x04Yes"),
			("2", "advanced.playErrorSound\x04No"),
		)),
	],
}

NOTES = {
	"audio": _own(
		"Android does not let NVDA move other apps to one side, so only NVDA itself can be moved.",
		"لا يسمح أندرويد لـ NVDA بنقل صوت التطبيقات الأخرى إلى جهة واحدة، لذا يمكن نقل NVDA وحده.",
	),
	"magnifier": _own(
		"Color filters are in Android's own accessibility settings.",
		"مرشحات الألوان موجودة في إعدادات إمكانية الوصول في أندرويد.",
	),
	"mouse": _own(
		"For a mouse connected by Bluetooth or cable. Android does not report the pointer shape.",
		"لفأرة موصولة بالبلوتوث أو بسلك. لا يخبر أندرويد عن شكل المؤشر.",
	),
	"browse_mode": _own(
		"Browse mode works with a connected keyboard: H, K, F, B, L, T, D and G jump in web pages, "
		"NVDA+Space switches to focus mode. The web elements also work by touch.",
		"يعمل نمط التصفح مع لوحة مفاتيح موصولة: H وK وF وB وL وT وD وG للتنقل في صفحات الويب، "
		"وNVDA+مسافة للتبديل إلى نمط التركيز. وتعمل عناصر الويب باللمس أيضًا.",
	),
	"object_presentation": _own(
		"Reading of positions and of changing content is under Touch Interaction. "
		"Android does not tell NVDA about shortcut keys.",
		"الإعلان عن المواضع والمحتوى المتغير موجود في التفاعل باللمس. "
		"ولا يخبر أندرويد NVDA عن مفاتيح الاختصار.",
	),
	"addon_store": _own(
		"NVDA looks for updates once a day, only on Wi-Fi and only when add-ons are installed. "
		"Incompatible add-ons are not installed.",
		"يبحث NVDA عن التحديثات مرة في اليوم، عبر الواي فاي فقط وعندما توجد إضافات منصبة. "
		"ولا تُنصَّب الإضافات غير المتوافقة.",
	),
	"document_formatting": _own(
		"Works where an app or web page passes its formatting on. Android does not report pages, "
		"line numbers, line spacing, styles, comments or tracked changes.",
		"يعمل حيث يمرر التطبيق أو صفحة الويب التنسيق. لا يخبر أندرويد عن الصفحات وأرقام الأسطر "
		"وتباعد الأسطر والأنماط والتعليقات وتعقب التغييرات.",
	),
	"remote_access": _own(
		"The other side needs the same server and the same key. Anyone who knows both can connect.",
		"يحتاج الطرف الآخر إلى الخادم نفسه والمفتاح نفسه. ويمكن لكل من يعرفهما الاتصال.",
	),
	"keyboard": _own(
		"The commands work with a connected keyboard and are those of NVDA. Android does not hand over "
		"keys that other apps send. If Caps Lock is an NVDA key, Android still switches Caps Lock.",
		"تعمل الأوامر مع لوحة مفاتيح موصولة وهي أوامر NVDA نفسها. لا يسلّم أندرويد المفاتيح التي "
		"ترسلها التطبيقات الأخرى. وإذا كان مفتاح الأحرف الكبيرة من مفاتيح NVDA فإن أندرويد يبدّله أيضًا.",
	),
	"advanced": _own(
		"The remaining advanced settings of NVDA concern Windows programs only.",
		"بقية إعدادات NVDA المتقدمة تخص برامج ويندوز فقط.",
	),
}

_ROWS = {row.key: row for rows in PANELS.values() for row in rows}

# What the service says, by the name it uses. Each is NVDA's own text.
_PHRASES = {
	"bold": "bold", "noBold": "no bold", "italic": "italic", "noItalic": "no italic",
	"underlined": "underlined", "noUnderlined": "not underlined",
	"strikethrough": "strikethrough", "superscript": "superscript", "subscript": "subscript",
	"baseline": "baseline", "marked": "marked", "noMarked": "not marked",
	"spellingError": "spelling error", "outOfSpellingError": "out of spelling error",
	"alignLeft": "align left", "alignCenter": "align center", "alignRight": "align right",
	"list": "list", "table": "table", "landmark": "landmark", "blockquote": "block quote",
	"article": "article", "figure": "figure", "frame": "frame", "grouping": "grouping",
	"region": "region", "clickable": "clickable", "row": "row %s", "column": "column %s",
	"math": "math", "fontSize": "font size\x04%s pt",
	"banner": "aria\x04banner", "complementary": "aria\x04complementary",
	"contentinfo": "aria\x04content info", "form": "aria\x04form", "main": "aria\x04main",
	"navigation": "aria\x04navigation", "search": "aria\x04search",
	"browseMode": "Browse mode", "focusMode": "Focus mode",
	"noNext.heading": "no next heading", "noPrevious.heading": "no previous heading",
	"noNext.link": "no next link", "noPrevious.link": "no previous link",
	"noNext.formField": "no next form field", "noPrevious.formField": "no previous form field",
	"noNext.button": "no next button", "noPrevious.button": "no previous button",
	"noNext.list": "no next list", "noPrevious.list": "no previous list",
	"noNext.table": "no next table", "noPrevious.table": "no previous table",
	"noNext.visitedLink": "no next visited link", "noPrevious.visitedLink": "no previous visited link",
	"noNext.unvisitedLink": "no next unvisited link", "noPrevious.unvisitedLink": "no previous unvisited link",
	"noNext.edit": "no next edit field", "noPrevious.edit": "no previous edit field",
	"noNext.checkBox": "no next check box", "noPrevious.checkBox": "no previous check box",
	"noNext.radioButton": "no next radio button", "noPrevious.radioButton": "no previous radio button",
	"noNext.comboBox": "no next combo box", "noPrevious.comboBox": "no previous combo box",
	"noNext.listItem": "no next list item", "noPrevious.listItem": "no previous list item",
	"noNext.blockQuote": "no next block quote", "noPrevious.blockQuote": "no previous block quote",
	"noNext.frame": "no next frame", "noPrevious.frame": "no previous frame",
	"noNext.landmark": "no next landmark", "noPrevious.landmark": "no previous landmark",
	"noNext.graphic": "no next graphic", "noPrevious.graphic": "no previous graphic",
	"magnifierOn": "magnifier\x04Magnifier enabled", "magnifierOff": "magnifier\x04Magnifier disabled",
	"zoomLevel": "magnifier\x04{zoomLevel}x",
	"updatesAvailable": "addonStore\x04Updates are available for some of your installed add-ons. ",
	"updatesInstalled": "addonStore\x04Add-ons updated, restart NVDA to activate changes",
}


def _translate(msgid):
	"""NVDA's translation, without the marker for the Windows access key."""
	import builtins

	context, separator, text = msgid.partition("\x04")
	if separator:
		translated = builtins.pgettext(context, text)
	else:
		translated = builtins._(msgid)
	return str(translated).replace("&", "")


def _label(row):
	text = row.label() if callable(row.label) else _translate(row.label)
	return text.strip().rstrip(":`")


def _section(row):
	import config

	section = config.conf
	for name in row.path[:-1]:
		if name == "NVDAHighlighter" and name not in section:
			# NVDA creates a vision provider's section when it loads the provider, which it cannot here.
			section[name] = {"enabled": False}
		section = section[name]
		if name == "NVDAHighlighter" and "enabled" not in section:
			section["enabled"] = False
	return section


def _read(row):
	value = _section(row)[row.path[-1]]
	if row.kind == CHECK:
		return bool(value)
	if row.kind == NUMBER:
		return min(max(int(value), row.low), row.high)
	if row.kind == MULTI:
		if row.key == "keyboard.NVDAModifierKeys":
			return ",".join(str(bit) for bit in (1, 2, 4) if int(value) & bit)
		return ",".join(str(item) for item in value)
	if row.key == "featureFlag.playErrorSound":
		# "Only in test versions" is NVDA's default, and this is not one.
		return "1" if int(value) == 1 else "2"
	if row.key == "documentNavigation.paragraphStyle":
		name = str(value.value.name).lower()
		return "default" if name == "application" else name
	if row.key == "documentFormatting.fontAttributeReporting":
		return str(int(value) & 1)
	if row.key == "documentFormatting.reportSpellingErrors2":
		return str(int(value) & 3)
	return str(value)


def _write(row, value):
	"""Store one value. Returns "ok" or what is wrong with it."""
	if row.kind == CHECK:
		stored = bool(value)
	elif row.kind == NUMBER:
		stored = int(value)
		if not row.low <= stored <= row.high:
			return "%s must be %d..%d" % (row.key, row.low, row.high)
	elif row.kind == MULTI:
		known = [option[0] for option in row.options()]
		stored = [item for item in str(value).split(",") if item]
		if any(item not in known for item in stored):
			return "unknown value for " + row.key
		if len(stored) < row.minimum:
			return _l10n.tr("Select at least one: ", "اختر واحدًا على الأقل: ") + _label(row)
		if row.key == "keyboard.NVDAModifierKeys":
			stored = sum(int(item) for item in stored)
	elif row.kind == CHOICE:
		stored = str(value)
		# A Bluetooth headset that is switched off now is still a valid choice.
		if row.key != "audio.outputDevice" and stored not in [option[0] for option in row.options()]:
			return "unknown value for " + row.key
		if stored.isdigit():
			stored = int(stored)
	else:
		stored = str(value).strip()
		if row.key == "addonStore.baseServerURL" and stored and not stored.startswith("https://"):
			return _l10n.tr("The address must start with https://", "يجب أن يبدأ العنوان بـ https://")
	_section(row)[row.path[-1]] = stored
	return "ok"


def handles(name):
	return str(name) in _ROWS


def values():
	"""Every value by key, for the settings window and for the service."""
	out = {}
	for row in _ROWS.values():
		if row.kind == ACTION:
			continue
		try:
			out[row.key] = _read(row)
		except Exception:
			_diag.log("setting %s not readable: %s" % (row.key, traceback.format_exc()))
	return out


def set_value(name, value):
	result = _write(_ROWS[str(name)], value)
	if result == "ok":
		import config

		config.conf.save()
		push()
	return result


def panel(identifier):
	"""One category's rows, ready to draw, as JSON."""
	rows = []
	from java import jclass

	sdk = jclass("android.os.Build$VERSION").SDK_INT
	for row in PANELS.get(str(identifier), ()):
		if row.sdk > sdk:
			continue
		out = {"key": row.key, "kind": row.kind, "label": _label(row), "low": row.low, "high": row.high}
		if row.options is not None:
			out["options"] = row.options()
		rows.append(out)
	note = NOTES.get(str(identifier))
	return json.dumps({"rows": rows, "note": note() if note else ""}, ensure_ascii=False)


def action(name):
	"""Run what a button of a panel does. Returns the sentence to show."""
	import android_remote

	return {
		"remote.generateKey": android_remote.generate_key,
		"remote.toggle": android_remote.toggle,
		"remote.trust": android_remote.trust,
	}[str(name)]()


def _phrases():
	out = {name: _translate(msgid) for name, msgid in _PHRASES.items()}
	for level in range(1, 7):
		out["noNext.heading%d" % level] = _translate("No next heading at level {i}").format(i=level)
		out["noPrevious.heading%d" % level] = _translate("No previous heading at level {i}").format(i=level)
	for name, msgid in WEB_ELEMENTS:
		out["elements." + name] = _translate(msgid)
	out["multiSelect"] = _l10n.tr("several can be selected", "يمكن تحديد عدة عناصر")
	from keyLabels import localizedKeyLabels

	for name, label in localizedKeyLabels.items():
		out["key." + name] = str(label)
	return out


def color_name(red, green, blue):
	import colors

	return str(colors.RGB(int(red), int(green), int(blue)).name)


def _keyboard():
	import config

	conf = config.conf["keyboard"]
	return {
		"keyboard." + name: conf[name]
		for name in (
			"keyboardLayout",
			"speakCommandKeys",
			"speechInterruptForCharacters",
			"speechInterruptForEnter",
			"allowSkimReadingInSayAll",
			"beepForLowercaseWithCapslock",
			"alertForSpellingErrors",
			"multiPressTimeout",
		)
	}


def _sound_gain():
	"""How loud NVDA's sounds are, 0 to 100."""
	import config

	if config.conf["audio"]["soundVolumeFollowsVoice"]:
		import synthDriverHandler

		synth = synthDriverHandler.getSynth()
		if synth is not None and synth.isSupported("volume"):
			return int(synth.volume)
	return int(config.conf["audio"]["soundVolume"])


def push():
	"""Give the service the current values. Called at the end of the boot and after every change."""
	try:
		from java import jclass

		out = values()
		# The service has no use for the key that opens the remote connection.
		out.pop("remote.controlServer.key", None)
		out.update(_keyboard())
		out["soundGain"] = _sound_gain()
		out["phrases"] = _phrases()
		jclass("org.talkingeye.nvda.NvdaOptions").update(json.dumps(out, ensure_ascii=False))
	except Exception:
		_diag.log("settings push failed: " + traceback.format_exc())
