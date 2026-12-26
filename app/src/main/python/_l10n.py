"""Lightweight localization helpers shared by Android-port Python modules."""


def current_language():
	"""Return active NVDA language code (e.g. 'en', 'ar', 'fr'), defaulting to 'en'."""
	try:
		import languageHandler

		lang = languageHandler.getLanguage()
		if lang:
			return str(lang)
	except Exception:
		pass
	try:
		import reader

		return str(getattr(reader, "LOCALE", "en") or "en")
	except Exception:
		return "en"


def _base_language():
	return current_language().split("_")[0].split("-")[0].lower()


def is_arabic():
	"""True when the active UI language is Arabic."""
	return _base_language() == "ar"


def tr(en, ar):
	"""Translate via the active NVDA gettext catalog when it has the text.

	What it does not have comes from this port: Arabic from the caller, German from _l10n_de,
	and English for every other language.
	"""
	try:
		import builtins

		gettext_fn = getattr(builtins, "_", None)
		if callable(gettext_fn):
			translated = gettext_fn(en)
			if translated and translated != en:
				return translated
	except Exception:
		pass
	language = _base_language()
	if language == "ar":
		return ar
	if language == "de":
		import _l10n_de

		return _l10n_de.STRINGS.get(en, en)
	return en
