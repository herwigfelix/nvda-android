NVDA for Android (beta)
=======================
(Arabic version: README.ar.md)

NVDA for Android brings the NVDA screen reader to your phone. It runs NVDA 2026.3.2 itself, inside an
embedded Python, and replaces the Windows parts with Android ones. You can already use it every day,
and it is still growing.

This is a fork of https://github.com/amirudinebrelle/nvda-android. Many thanks for the original port,
which made all of this possible. The fork adds, among other things, the action bar at the bottom edge,
a German interface, most of NVDA's settings, and automatic updates.

NVDA for Android is not made or endorsed by NV Access, so please report problems here and not to them.

Installing and updating
-----------------------
Download the APK from https://github.com/herwigfelix/nvda-android/releases, install it and turn NVDA on
in the phone's accessibility settings. Keep another screen reader installed while NVDA is in beta.
After that NVDA looks for a new version once a day, as on the computer, and asks before it downloads
and before it installs one. The NVDA menu has "Check for update" under Help, and the two switches are
in the General settings. Only the list of releases is fetched from GitHub; nothing about you is sent.
Android asks once whether NVDA may install apps.

Good to know
------------
- This is a beta. Please keep a second screen reader installed, just in case.
- It has been used on two Galaxy A14 phones and a Pixel 9 Pro. If you try it on another phone, we would
  love to hear how it goes.
- Braille and math are still missing. The full list is below.
- Bug reports, ideas and pull requests are welcome at
  https://github.com/herwigfelix/nvda-android/issues. For a bug, the phone, the Android version and what
  you did help most. This is a spare-time project, so an answer may take a while.

What works
----------
- A complete touch screen reader: touch exploration, focus that follows the finger, and gestures it
  does not use are passed through to the system instead of being swallowed.
- Lists read as in TalkOver: a chat or a message is one stop with all its texts, and what stands above
  or below a list is read before or after it. So is a video on YouTube, whose buttons become actions. Swipe up or down goes through what else can be done
  with the focused element, such as archiving a chat or playing a voice message faster, and a double
  tap does it. A double tap on a voice message plays it.
- An action bar at the bottom edge, as in TalkOver: put a finger on the middle of the bottom edge,
  pull it up, and Cancel, Back, Home, Recent apps, Notifications and Quick settings are spoken one
  after the other; lifting the finger runs the last one spoken. On the lock screen it offers only
  Back. It can be turned off under Touch Interaction. On Android 8 to 10 rest the finger on the
  edge for a moment before pulling, because Android would take a quick pull for a swipe up.
- Tapping with several fingers, the same in both gesture layouts: two fingers once pauses and resumes
  speech, twice plays or pauses media and answers or ends a call; three fingers twice changes the
  speech mode, three times switches the screen curtain; four fingers once in the upper or lower half
  of the screen scrolls to the very top or bottom (before Android 12 always to the top).
- 93 commands, every one of them assignable to a gesture. Among them a speech history, links, all
  apps, lock screen, screenshot, the power menu, and play or pause and answer or end a call.
- Links are announced and have their own reading control, where the app marks them as links:
  Chrome and other WebView pages do, and texts that are one whole link.
- The interface and the announcements in English, Arabic and German.
- Continuous reading with a real stop, caret and selection announcements, and a review cursor with
  three modes.
- Five reading and reporting commands: current focus, clipboard, copy last spoken, current line,
  current selection.
- The add-on manager and the add-on store: install, update, disable, enable, remove, and an
  add-on's own item appearing in the NVDA menu's Tools submenu.
- NVDA's settings window with its categories in NVDA's order. All of them work except Braille,
  Math and Input Composition, which say why. A setting that Android gives no way to follow is left
  out, and a note at the end of the panel names it.
- Web pages: landmarks, lists, tables with headers and coordinates, quotes and clickable elements
  are announced as Document Formatting says. The settings ring jumps by the elements chosen under
  Browse Mode.
- A connected keyboard: NVDA's desktop and laptop commands, browse mode and focus mode with the
  single letter keys, skim reading in say all.
- The magnifier, on Android's own magnification, and the highlight of the navigator object.
- Fonts, colors, alignment and spelling errors, where an app passes them on.
- Progress bar beeps, mouse tracking with audio coordinates, audio ducking, the choice of the output
  device, and moving NVDA to one side.
- Remote Access with the protocol of NVDA's own, in both directions. A server with a certificate of
  its own is used only after its fingerprint was accepted.
- A log file inside the app's private storage, and an "Export log" item in the NVDA menu that copies it
  to the Download folder when you ask for it.

What is still missing
---------------------
- Braille. There is no display transport and no braille output path.
- Reading math. It needs MathCAT, which is not part of this port.
- What Android does not tell a screen reader: pages, line numbers, line spacing, styles, comments
  and tracked changes, shortcut keys, and keys that other apps send.
- Moving other apps to one side, and color filters for the magnifier. Android has filters of its own.
- A link in the middle of a longer text in an app is not announced, because the whole text is one
  element.
- Add-ons whose work depends on Windows interfaces: they install and appear, and the part that needs
  a Windows interface does nothing. A synthesizer add-on cannot work at all: Windows synthesizers
  need a DLL loaded through NVDA's Windows helper, most open Windows dialogs, some use COM, and none
  of that exists here.
- Only two voices exist: the bundled eSpeak NG, and the phone's own text-to-speech engine.
- Configuration profiles and input help.
- On Android 13 and older, TalkBack's back-and-forth two-direction gestures cannot be recognised,
  because Android only gives an app the raw touch stream from Android 14 onwards.

Building it yourself
--------------------
Open the project in Android Studio or in on-device Android tooling, then build the app module.
It is built with AGP 9.3.1, Gradle 9.6.1, Kotlin 2.3.21, Chaquopy 17.2.0 with
Python 3.13, compileSdk 36, minSdk 26, for arm64-v8a and x86_64. You need no NDK and no CMake: the
eSpeak NG library is already in app/src/main/jniLibs and its data in app/src/main/assets/espeak-ng-data.
A release build is signed with your own key, described in a release.properties file
(storeFile, storePassword, keyAlias, keyPassword) that stays out of git.
  ./build-release.sh            runs the unit tests and puts a signed APK in releases/
  ./build-release.sh --debug    the same with the debug APK
Set NVDA_BUILD_ROOT to a folder on another disk to keep Gradle's cache and the intermediate files,
several gigabytes, off this one.
To publish a version, raise versionCode and versionName in app/build.gradle.kts and push a tag "v" plus
the versionName. .github/workflows/release.yml builds, signs and publishes it.
After installing, enable the app as a screen reader in the phone's accessibility settings.

Licences
--------
- The code taken from NVDA is under the GNU GPL version 2, with NV Access and its authors credited.
- The eSpeak NG engine and its data are under the GNU GPL version 3, from nvaccess/espeak-ng at
  commit 3fa99a2dae33a7c61265d411c11eaf109ae69676, dated 2026-10-28, which is the exact version of
  both the library and the data shipped here. Upstream: https://github.com/nvaccess/espeak-ng
- The Kotlin application and the compatibility layer are under the same GPL v2 terms.
- Full texts and the notice are in LICENCES/: GPL-2.0.txt, GPL-3.0.txt, COPYING.APACHE.txt and
  NOTICE.txt. Redistribution and modification stay under the same licences.

Building on this work
---------------------
You are welcome to take it, change it and publish it. Please keep the licences and the notice with it,
and say what is finished and what is not, so that the next blind user knows before installing it.
