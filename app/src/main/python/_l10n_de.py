"""German wording for the strings of this port that NVDA's own German catalog does not have.

Keyed by the English text given to _l10n.tr(). The terms follow NVDA's German translation.
"""

STRINGS = {
	# Commands
	"Moves to previous object": "Zum vorherigen Objekt",
	"Moves to next object": "Zum nächsten Objekt",
	"Move to first item on screen": "Zum ersten Element auf dem Bildschirm",
	"Move to last item on screen": "Zum letzten Element auf dem Bildschirm",
	"Move to previous container": "Zum vorherigen Container",
	"Move to next container": "Zum nächsten Container",
	"Move to previous link": "Zum vorherigen Link",
	"Move to next link": "Zum nächsten Link",
	"Move to previous window": "Zum vorherigen Fenster",
	"Move to next window": "Zum nächsten Fenster",
	"Performs default action on current item": "Standard-Aktion des aktuellen Elements ausführen",
	"Double tap current item": "Aktuelles Element doppelt antippen",
	"Double tap and hold current item": "Aktuelles Element doppelt antippen und halten",
	"Say all from top": "Alles von oben vorlesen",
	"Moves review cursor to previous character": "NVDA-Cursor zum vorherigen Zeichen",
	"Moves review cursor to next character": "NVDA-Cursor zum nächsten Zeichen",
	"Moves review cursor to previous word": "NVDA-Cursor zum vorherigen Wort",
	"Moves review cursor to next word": "NVDA-Cursor zum nächsten Wort",
	"Moves review cursor to previous line": "NVDA-Cursor zur vorherigen Zeile",
	"Moves review cursor to next line": "NVDA-Cursor zur nächsten Zeile",
	"Reports current line in review": "Aktuelle Zeile am NVDA-Cursor vorlesen",
	"Report current word in review": "Aktuelles Wort am NVDA-Cursor vorlesen",
	"Switches to next review mode": "Zum nächsten Betrachtungsmodus wechseln",
	"Switches to previous review mode": "Zum vorherigen Betrachtungsmodus wechseln",
	"Reports focus": "Fokus mitteilen",
	"Reads clipboard text": "Text in der Zwischenablage vorlesen",
	"Export diagnostic log to Downloads": "Diagnoseprotokoll nach Downloads exportieren",
	"Copy last spoken text to clipboard": "Zuletzt gesprochenen Text in die Zwischenablage kopieren",
	"Reads current line": "Aktuelle Zeile vorlesen",
	"Reads current selection": "Aktuelle Markierung vorlesen",
	"Read current item": "Aktuelles Element vorlesen",
	"Repeat last spoken phrase": "Letzte Ansage wiederholen",
	"Spell last spoken phrase": "Letzte Ansage buchstabieren",
	"Previous item in speech history": "Vorherige Ansage im Sprachverlauf",
	"Next item in speech history": "Nächste Ansage im Sprachverlauf",
	"Pause or resume speech feedback": "Sprachausgabe anhalten oder fortsetzen",
	"Cycles speech mode": "Zwischen den Sprachmodi wechseln",
	"Toggle voice feedback": "Sprachausgabe ein- oder ausschalten",
	"Cycle touch mode": "Touch-Modus wechseln",
	"Toggle touch gesture layout": "Schema der Touch-Gesten umschalten",
	"Select next reading control": "Nächste Lesesteuerung auswählen",
	"Select previous reading control": "Vorherige Lesesteuerung auswählen",
	"Adjust current reading control forward": "Aktuelle Lesesteuerung vorwärts",
	"Adjust current reading control backward": "Aktuelle Lesesteuerung rückwärts",
	"Pass next gesture through to system": "Nächste Geste an das System durchreichen",
	"Toggle screen curtain": "Bildschirmvorhang ein- oder ausschalten",
	"Recognize text in focused item (OCR)": "Text im fokussierten Element erkennen (OCR)",
	"Recognize text on entire screen (OCR)": "Text auf dem ganzen Bildschirm erkennen (OCR)",
	"Inspect full UI tree and save to log": "Gesamten Oberflächenbaum untersuchen und protokollieren",
	"Scroll forward": "Vorwärts scrollen",
	"Scroll back": "Rückwärts scrollen",
	"Scroll up": "Nach oben scrollen",
	"Scroll down": "Nach unten scrollen",
	"Scroll to the very top": "Ganz nach oben scrollen",
	"Scroll to the very bottom": "Ganz nach unten scrollen",
	"Scroll left": "Nach links scrollen",
	"Scroll right": "Nach rechts scrollen",
	"Continuous slow scroll forward": "Fortlaufend langsam vorwärts scrollen",
	"Continuous slow scroll backward": "Fortlaufend langsam rückwärts scrollen",
	"Home": "Startbildschirm",
	"Back": "Zurück",
	"Overview": "Letzte Apps",
	"Notifications": "Benachrichtigungen",
	"Quick Settings": "Schnelleinstellungen",
	"All apps": "Alle Apps",
	"Play or pause media, answer or end call": "Medien abspielen oder anhalten, Anruf annehmen oder beenden",
	"Lock screen": "Bildschirm sperren",
	"Take screenshot": "Screenshot aufnehmen",
	"Power menu": "Ein/Aus-Menü",
	"Announce current time and date": "Uhrzeit und Datum ansagen",
	"Announce battery status": "Akkustand ansagen",
	"Announce current window title": "Titel des aktuellen Fensters ansagen",
	"Increase volume": "Lauter",
	"Decrease volume": "Leiser",
	"Copy": "Kopieren",
	"Cut": "Ausschneiden",
	"Paste": "Einfügen",
	"Save configuration": "Konfiguration speichern",
	# NVDA menu
	"NVDA Menu": "NVDA-Menü",
	"Preferences": "Optionen",
	"Input gestures": "Tastenbefehle und Gesten",
	"Braille": "Braille",
	"Braille output and input are not supported in this Android port.":
		"Braille-Ausgabe und -Eingabe werden in dieser Android-Portierung nicht unterstützt.",
	"Android has no desktop mouse; touch exploration is handled by the reader service.":
		"Android hat keine Desktop-Maus; das Erkunden per Berührung übernimmt der Screenreader-Dienst.",
	"Review cursor settings follow Android accessibility tree navigation here.":
		"Der NVDA-Cursor folgt hier der Navigation im Barrierefreiheitsbaum von Android.",
	"Object role and state announcements are built natively in Kotlin.":
		"Die Ansagen von Rolle und Status eines Objekts sind hier direkt in Kotlin umgesetzt.",
	"Browse mode for desktop web browsers is not ported yet.":
		"Der Lesemodus für Desktop-Browser ist noch nicht portiert.",
	"Document formatting requires a desktop document model not present here.":
		"Dokument-Formatierungen brauchen ein Dokumentmodell, das es hier nicht gibt.",
	"Audio": "Audio",
	"Audio ducking and device selection are not ported; audio goes straight to AudioTrack.":
		"Das Absenken anderer Töne und die Geräteauswahl sind nicht portiert; der Ton geht direkt an AudioTrack.",
	"Advanced experimental NVDA settings are not ported.":
		"Die erweiterten, experimentellen NVDA-Einstellungen sind nicht portiert.",
	"Add-on store": "Store für NVDA-Erweiterungen",
	"Tools": "Werkzeuge",
	"View log": "Protokoll anzeigen",
	"Export log": "Protokoll exportieren",
	"Manage add-ons": "NVDA-Erweiterungen verwalten",
	"Braille Keyboard": "Braille-Tastatur",
	"Braille support is not available in this port.":
		"Braille-Unterstützung gibt es in dieser Portierung nicht.",
	"Create portable copy": "Portable Version erstellen",
	"Creating a portable copy is for Windows only.":
		"Eine portable Version gibt es nur unter Windows.",
	"Turn the screen reader off from Android Accessibility settings instead.":
		"Der Screenreader wird in den Bedienungshilfen von Android ausgeschaltet.",
	"Desktop User Guide HTML pages are not bundled in the Android APK.":
		"Das Benutzerhandbuch der Desktop-Version ist in der Android-App nicht enthalten.",
	"What's New": "Was ist neu",
	"Release notes are not bundled in this APK.":
		"Die Versionshinweise sind in dieser App nicht enthalten.",
	"About": "Über",
	"NVDA version: ": "NVDA-Version: ",
	"Python: ": "Python: ",
	# Settings categories that are not ported
	"Not ported yet: no braille output or braille input yet.":
		"Noch nicht portiert: keine Braille-Ausgabe und keine Braille-Eingabe.",
	"Not ported yet: audio ducking, audio split, and output device selection.":
		"Noch nicht portiert: Absenken anderer Töne, Tonaufteilung und Auswahl des Ausgabegeräts.",
	"Not ported yet: screen magnification is not ported.":
		"Noch nicht portiert: die Bildschirmvergrößerung.",
	"Not applicable: no mouse on Android.": "Nicht zutreffend: Android hat keine Maus.",
	"Not ported yet: review cursor settings.":
		"Noch nicht portiert: Einstellungen für den NVDA-Cursor.",
	"Not ported yet: object role and state announcements are built natively in Kotlin.":
		"Noch nicht portiert: Die Ansagen von Rolle und Status sind direkt in Kotlin umgesetzt.",
	"Not applicable: Asian input composition on Windows.":
		"Nicht zutreffend: Eingabe asiatischer Schriftzeichen unter Windows.",
	"Not ported yet: web browse mode and document navigation.":
		"Noch nicht portiert: Lesemodus im Web und Dokument-Navigation.",
	"Not ported yet: requires a desktop document model.":
		"Noch nicht portiert: braucht das Dokumentmodell der Desktop-Version.",
	"Not ported yet: math content reading is not ported.":
		"Noch nicht portiert: das Vorlesen mathematischer Inhalte.",
	"Not ported yet: update channel and notifications; open Add-on Store from Tools.":
		"Noch nicht portiert: Aktualisierungskanal und Benachrichtigungen; der Store selbst ist im Menü unter Werkzeuge.",
	"Not ported yet: Remote Access is not ported.": "Noch nicht portiert: der Fernzugriff.",
	"Not ported yet: advanced experimental NVDA settings.":
		"Noch nicht portiert: erweiterte, experimentelle NVDA-Einstellungen.",
	"Invalid settings snapshot": "Ungültige Sicherung der Einstellungen",
	"Some settings could not be restored: ":
		"Einige Einstellungen konnten nicht wiederhergestellt werden: ",
	# Add-ons
	"Incompatible": "Inkompatibel",
	"The add-on works immediately without restarting the screen reader.":
		"Die NVDA-Erweiterung funktioniert sofort, ohne Neustart des Screenreaders.",
	"Requires newer NVDA version (%s or later)": "Braucht eine neuere NVDA-Version (%s oder neuer)",
	"Last tested on NVDA %s; this build requires %s or later":
		"Zuletzt mit NVDA %s getestet; diese Version verlangt %s oder neuer",
	"File not found": "Datei nicht gefunden",
	"This file does not contain manifest.ini and is not an NVDA add-on package":
		"Diese Datei enthält keine manifest.ini und ist kein Paket einer NVDA-Erweiterung",
	"Installation failed, see diagnostic report":
		"Installation fehlgeschlagen, siehe Diagnosebericht",
	"Add-on not found": "NVDA-Erweiterung nicht gefunden",
	"Could not change add-on state, see diagnostic report":
		"Der Status der NVDA-Erweiterung ließ sich nicht ändern, siehe Diagnosebericht",
	"Could not remove add-on, see diagnostic report":
		"Die NVDA-Erweiterung ließ sich nicht entfernen, siehe Diagnosebericht",
	"This is not an NVDA add-on file": "Das ist keine Datei einer NVDA-Erweiterung",
	"Add-on installation failed, see diagnostic report":
		"Installation der NVDA-Erweiterung fehlgeschlagen, siehe Diagnosebericht",
	"Add-on installation did not complete; old version was not replaced. See diagnostic report":
		"Die Installation wurde nicht abgeschlossen; die alte Version wurde nicht ersetzt. Siehe Diagnosebericht",
	"Invalid add-on manifest: ": "Ungültiges Manifest der NVDA-Erweiterung: ",
	"Invalid add-on: ": "Ungültige NVDA-Erweiterung: ",
	"unknown error": "unbekannter Fehler",
	", failed to load plugin: ": ", Plugin konnte nicht geladen werden: ",
	"No file to install": "Keine Datei zum Installieren",
	"Downloaded file did not match the catalog checksum and was not installed":
		"Die heruntergeladene Datei passt nicht zur Prüfsumme im Katalog und wurde nicht installiert",
	"Could not read add-on manifest":
		"Das Manifest der NVDA-Erweiterung ließ sich nicht lesen",
	# Reader
	"Nothing to read": "Nichts vorzulesen",
	"Screen reader has not booted yet": "Der Screenreader ist noch nicht gestartet",
	"NVDA log active: nvda": "NVDA-Protokoll aktiv: nvda",
	"Invalid reading list": "Ungültige Leseliste",
	"Language: ": "Sprache: ",
	"Synth: ": "Sprachausgabe: ",
	"Speech: ": "Sprache: ",
	"Failed: ": "Fehlgeschlagen: ",
	"No text to review": "Kein Text zum Betrachten",
	"Invalid review content": "Ungültiger Inhalt zum Betrachten",
	"Unknown review mode: ": "Unbekannter Betrachtungsmodus: ",
	"Unknown review unit: ": "Unbekannte Betrachtungseinheit: ",
	# Settings drawn from android_settings, keyboard, magnifier and Remote Access
	"Android does not let NVDA move other apps to one side, so only NVDA itself can be moved.":
		"Android lässt NVDA andere Apps nicht auf eine Seite legen, deshalb lässt sich nur NVDA selbst verschieben.",
	"Color filters are in Android's own accessibility settings.":
		"Farbfilter gibt es in den Android-Einstellungen unter Bedienungshilfen.",
	"For a mouse connected by Bluetooth or cable. Android does not report the pointer shape.":
		"Für eine per Bluetooth oder Kabel verbundene Maus. Die Form des Mauszeigers teilt Android nicht mit.",
	"Browse mode works with a connected keyboard: H, K, F, B, L, T, D and G jump in web pages, NVDA+Space switches to focus mode. The web elements also work by touch.":
		"Der Lesemodus arbeitet mit einer verbundenen Tastatur: H, K, F, B, L, T, D und G springen auf Webseiten, NVDA+Leertaste wechselt in den Interaktionsmodus. Die Web-Elemente funktionieren auch per Touch.",
	"Reading of positions and of changing content is under Touch Interaction. Android does not tell NVDA about shortcut keys.":
		"Die Ansage von Positionen und von sich ändernden Inhalten steht unter Touch-Interaktion. Tastenkürzel teilt Android NVDA nicht mit.",
	"NVDA looks for updates once a day, only on Wi-Fi and only when add-ons are installed. Incompatible add-ons are not installed.":
		"NVDA sucht einmal am Tag nach Aktualisierungen, nur im WLAN und nur, wenn NVDA-Erweiterungen installiert sind. Inkompatible NVDA-Erweiterungen werden nicht installiert.",
	"Works where an app or web page passes its formatting on. Android does not report pages, line numbers, line spacing, styles, comments or tracked changes.":
		"Funktioniert dort, wo eine App oder Webseite ihre Formatierung weitergibt. Seiten, Zeilennummern, Zeilenabstand, Formatvorlagen, Kommentare und Änderungsverfolgung teilt Android nicht mit.",
	"The other side needs the same server and the same key. Anyone who knows both can connect.":
		"Die Gegenseite braucht denselben Server und denselben Schlüssel. Wer beides kennt, kann sich verbinden.",
	"The commands work with a connected keyboard and are those of NVDA. Android does not hand over keys that other apps send. If Caps Lock is an NVDA key, Android still switches Caps Lock.":
		"Die Befehle gelten für eine verbundene Tastatur und sind die von NVDA. Tasten, die andere Apps senden, gibt Android nicht weiter. Ist die Dauergroßschreibtaste eine NVDA-Taste, schaltet Android sie trotzdem um.",
	"The remaining advanced settings of NVDA concern Windows programs only.":
		"Die übrigen erweiterten Einstellungen von NVDA betreffen nur Windows-Programme.",
	"several can be selected": "Mehrfachauswahl möglich",
	"Volume of the noise that keeps the audio device awake":
		"Lautstärke des Rauschens, das das Audiogerät wach hält",
	"Position of the followed item": "Lage des verfolgten Elements",
	"Mouse tracking": "Mausverfolgung",
	"Report short messages from apps (toasts)": "Kurze Hinweise von Apps (Toasts) ansagen",
	"Maximum number of characters on one line": "Höchstzahl der Zeichen pro Zeile",
	"Web elements in the settings ring": "Web-Elemente im Einstellungsring",
	"Superscripts and subscripts": "Hoch- und Tiefstellungen",
	"Table headers": "Tabellen-Überschriften",
	"Table cell coordinates": "Zellkoordinaten in Tabellen",
	"Links": "Links",
	"Articles": "Artikel",
	"Update channel": "Aktualisierungskanal",
	"Address of a mirror server": "Adresse eines Spiegelservers",
	"Create a new key": "Neuen Schlüssel erstellen",
	"Connect or disconnect": "Verbinden oder trennen",
	"Trust the certificate of this server": "Dem Zertifikat dieses Servers vertrauen",
	"At the edge": "Am Rand",
	"Allow this phone to be controlled": "Steuerung dieses Telefons erlauben",
	"Select at least one: ": "Mindestens eine Auswahl nötig: ",
	"The address must start with https://": "Die Adresse muss mit https:// beginnen",
	"Enter the server and the key first": "Zuerst Server und Schlüssel eingeben",
	"The server address is not valid": "Die Serveradresse ist ungültig",
	"There is no certificate waiting to be trusted. Connect first.":
		"Es gibt kein Zertifikat zu bestätigen. Zuerst verbinden.",
	"The other side is connected": "Die Gegenseite ist verbunden",
	"The other side has left": "Die Gegenseite hat die Verbindung getrennt",
	"The server uses another version of Remote Access":
		"Der Server verwendet eine andere Version des Fernzugriffs",
	"The certificate of this server is not known. Its fingerprint begins with %s. If you trust it, choose Trust the certificate in the Remote Access settings.":
		"Das Zertifikat dieses Servers ist nicht bekannt. Sein Fingerabdruck beginnt mit %s. Wenn du ihm vertraust, wähle in den Einstellungen für den Fernzugriff, dem Zertifikat zu vertrauen.",
	"Switch between browse mode and focus mode": "Zwischen Lesemodus und Interaktionsmodus wechseln",
	"Change audio ducking mode": "Reduzierung der Lautstärke anderer Apps umschalten",
	"Turn magnifier on or off": "Vergrößerung ein- oder ausschalten",
	"Magnifier: zoom in": "Vergrößerung: vergrößern",
	"Magnifier: zoom out": "Vergrößerung: verkleinern",
	"Magnifier: move view left": "Vergrößerung: Ansicht nach links",
	"Magnifier: move view right": "Vergrößerung: Ansicht nach rechts",
	"Magnifier: move view up": "Vergrößerung: Ansicht nach oben",
	"Magnifier: move view down": "Vergrößerung: Ansicht nach unten",
	"Remote Access: connect or disconnect": "Fernzugriff: verbinden oder trennen",
	"Remote Access: control the other computer or this phone":
		"Fernzugriff: anderen Computer oder dieses Telefon steuern",
	"Remote Access: send clipboard": "Fernzugriff: Zwischenablage senden",
	"Report current character in review": "Aktuelles Zeichen des NVDA-Cursors ansagen",
	"Remote Access": "Fernzugriff",
	"NVDA for Android: ": "NVDA für Android: ",
	"Make sure you are connected to the internet.": "Vergewissern Sie sich, dass Sie mit dem Internet verbunden sind.",
	"The download is {size} and would use mobile data.": "Der Download ist {size} groß und würde mobile Daten verbrauchen.",
	"Android has to allow NVDA once to install its updates. Turn on the switch on the next screen, then go back.": "Android muss NVDA einmalig erlauben, seine Updates zu installieren. Schalten Sie auf dem nächsten Bildschirm den Schalter ein und gehen Sie dann zurück.",
	"Open settings": "Einstellungen öffnen",
	"The update could not be installed.": "Das Update konnte nicht installiert werden.",
}
