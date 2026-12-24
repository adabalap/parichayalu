# Parichayalu (పరిచయాలు)

A private, portable contacts app for Android. Licensed under GPL-3.0.

Parichayalu is a modified version of [Fossify Contacts](https://github.com/FossifyOrg/Contacts) and includes
[Fossify Commons](https://github.com/FossifyOrg/Commons) 7.1.4, both GPL-3.0. Changed since December 2026.
It is not made or endorsed by Fossify.

## Status

| Part | State |
| --- | --- |
| `core/`: import/export, backup, matching, merge, undo, publishing rules | Written and unit tested |
| `app/`, `commons/`: rebranded fork | Compiles; not yet tested on phones |
| Screens and storage using `core/` | Not started: the app still uses Fossify's importer and unencrypted database |
| Medha add-on | Not started |

**Do not move real contacts into this build yet.**

## Build

`./gradlew :core:test` runs the tests. `./gradlew :app:assembleFossDebug` builds the app.
Pushing to GitHub does both. The APK attached to a run is signed with a throwaway key, so it will not install over another build.

## Still to do in the app

1. Room database for the `core` model, encrypted with SQLCipher and an Android Keystore key, implementing `ContactStore`
2. Import, export, backup and restore screens using `VCard`, `ContactsCsv` and `Backup`
3. An account in Android's contacts, kept up to date from `Publisher.plan`
4. Merge preview, history and relationship screens
5. Remove Fossify's donation, "Thank You" and "More apps" links; set `my_email` in `commons/src/main/res/values/donottranslate.xml`

## Known limits of `core/`

- vCards nested inside vCards (`AGENT`, rare) are not supported
- Google CSV and Outlook CSV cannot carry everything; the complete vCard inside a backup does
- Backups hold contacts, not the undo history
- Phone matching assumes India unless told otherwise
