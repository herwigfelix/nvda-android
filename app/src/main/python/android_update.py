"""The words of NVDA's update check for the Android windows that take its place (UpdateActivity)."""

import json

import _l10n

# NVDA's own texts, by the name the windows use.
_NVDA = {
	"title": "NVDA Update",
	"checkingTitle": "Checking for Update",
	"checking": "Checking for update",
	"none": "No update available.",
	"available": "NVDA version {version} is available.",
	"downloaded": "Update to NVDA version {version} has been downloaded and is ready to be applied.",
	"ready": "Update to NVDA version {version} is ready to be applied.\n",
	"download": "&Download update",
	"downloadAgain": "Re-&download update",
	"later": "Remind me &later",
	"updateNow": "&Update now",
	"postpone": "&Postpone update",
	"close": "&Close",
	"cancel": "Cancel",
	"ok": "OK",
	"error": "Error",
	"downloadingTitle": "Downloading Update",
	"connecting": "Connecting",
	"downloading": "Downloading",
	"downloadError": "Error downloading update.",
	"installingTitle": "Updating NVDA",
	"installing": "Please wait while your previous installation of NVDA is being updated.",
}


def texts():
	import android_settings

	out = {name: android_settings._translate(msgid) for name, msgid in _NVDA.items()}
	out["checkError"] = android_settings._translate("updateCheck\x04Error checking for update.\n{tip}").replace(
		"{tip}",
		_l10n.tr("Make sure you are connected to the internet.", "تأكد من اتصالك بالإنترنت."),
	)
	out["metered"] = _l10n.tr(
		"The download is {size} and would use mobile data.",
		"حجم التنزيل {size} وسيستخدم بيانات الهاتف.",
	)
	out["permission"] = _l10n.tr(
		"Android has to allow NVDA once to install its updates. Turn on the switch on the next "
		"screen, then go back.",
		"يجب أن يسمح أندرويد لـ NVDA مرة واحدة بتنصيب تحديثاته. شغّل المفتاح في الشاشة التالية ثم ارجع.",
	)
	out["openSettings"] = _l10n.tr("Open settings", "فتح الإعدادات")
	out["installError"] = _l10n.tr("The update could not be installed.", "تعذر تنصيب التحديث.")
	return json.dumps(out, ensure_ascii=False)
