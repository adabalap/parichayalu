# Parichayalu (పరిచయాలు)

A private contacts app for Android. Your people live in an encrypted book on your phone, and leave it only when you say so.

- **Starts empty.** It cannot read the phone's contacts until you allow it. After that it tells you when another app saves someone new, and copies nobody unless you say so.
- **No internet permission.** It cannot send anything anywhere, and every build checks this.
- **Remembers people, not only numbers.** Notes, family links, dates, and search in Telugu or English spelling.
- **Portable.** Opens and saves vCard, Google CSV and Outlook CSV. Backups are encrypted with your passphrase, and can make themselves in a folder you choose.
- **A flower of your closest people.** Turn it with a finger, and choose who sits on each petal.
- **Groups you name.** Relatives, colleagues, high school. They live in the side menu.
- **Your phone app too, if you want.** Its own keypad, call screen and recent calls. Off until you turn it on.
- **A ringtone for a person or a group.** From the phone's sounds, or any part of a song you have as a file.
- **Can lock itself.** With your fingerprint, face or PIN.
- **QR cards and home screen shortcuts.** A code holds only ways to reach someone, never your notes.
- **Looks like yours.** Medha's indigo, your phone's own colours, or any colour you pick, in the phone's own font.
- **You decide what others see.** Share nothing, a name and number, or all details, for each person.

## Layout

| Folder | What it is |
| --- | --- |
| `core/` | Plain Kotlin with no Android: file formats, backup, search, matching, merge, undo, sharing rules |
| `app/` | The Android app: encrypted storage, phone contacts, screens (Jetpack Compose) |
| `ci/` | The test that uses the app on an emulator |

How the parts fit, and where an on-device assistant plugs in: `docs/ARCHITECTURE.md`.

## Build

`./gradlew :core:test` runs the engine's tests. `./gradlew :app:assembleDebug` builds the app.
Pushing to `main` does both, runs the app on an emulator, and puts an unsigned build and its screenshots on the `test-builds` branch.

## Good to know

- Backups hold people, not the undo history. The format is described in `core/.../Backup.kt`.
- The history keeps deleted people until you clear it.
- Phone matching assumes India for numbers without a country code.
- vCards nested inside vCards (`AGENT`, rare) are not supported.

## Licence

GPL-3.0, see `LICENSE`.
Versions before 0.2.0 were based on Fossify Contacts. None of that code remains.
