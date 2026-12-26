# A part of NonVisual Desktop Access (NVDA)
# Copyright (C) 2007-2025 NV Access Limited, Aleksey Sadovoy, Leonard de Ruijter, Babbage B.V.
# This file is covered by the GNU General Public License.
# See the file COPYING for more details.

"""Utilities to generate and play tones"""

import extensionPoints
import nvwave
from logHandler import log

decide_beep = extensionPoints.Decider()
"""
Notifies when a beep is about to be generated and played,
and allows components or add-ons to decide whether the beep should actually be played.
For example, when controlling a remote system,
the remote system must be notified of beeps played on the local system.
Also, registrars should be able to suppress playing beeps if desired.
Handlers are called with the same arguments as L{beep} as keyword arguments.
"""


def beep(
	hz: float,
	length: int,
	left: int = 50,
	right: int = 50,
	isSpeechBeepCommand: bool = False,
):
	"""Plays a tone at the given hz, length, and stereo balance.
	@param hz: pitch in hz of the tone
	@param length: length of the tone in ms
	@param left: volume of the left channel (0 to 100)
	@param right: volume of the right channel (0 to 100)
	@param isSpeechBeepCommand: whether this beep is created as part of a speech sequence
	"""
	log.io("Beep at pitch %s, for %s ms, left volume %s, right volume %s" % (hz, length, left, right))  # noqa: UP031
	if not decide_beep.decide(
		hz=hz,
		length=length,
		left=left,
		right=right,
		isSpeechBeepCommand=isSpeechBeepCommand,
	):
		log.debug(
			"Beep canceled by handler registered to decide_beep extension point",
		)
		return
	# The Windows helper that makes the tone does not exist here; Android makes its own.
	nvwave.beep(hz, length, left, right)
