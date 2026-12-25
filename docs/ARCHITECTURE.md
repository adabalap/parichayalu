# How Parichayalu is put together

```
  screens (app/ui)          Material 3, no rules of their own
        |
  AppModel                  one place for state and background work
        |
  core  ------------------  plain Kotlin: every rule, fully testable
   |      |       |     \
 store  formats  sharing  helpers
   |      |       |        |
 Vault   files  PhoneSync  (nothing plugged in yet)
```

The parts on the bottom row can be replaced without touching the ones above them.

| Socket | Contract in `core/` | Today | Could become |
| --- | --- | --- | --- |
| Storage | `ContactStore` | `Vault`, an encrypted database | the same, synced between devices |
| File formats | `VCard`, `ContactsCsv`, `Sheet`, `Backup` | vCard, Google, Outlook, Excel, backup | CardDAV |
| Other apps | `Publisher` | caller ID, WhatsApp | assistants, watch, car |
| Intelligence | `Helper` | none; built-in search answers | Medha |

## Plugging in Medha, or any on-device model

Implement `Helper` and add it to `Helpers(listOf(...))` in `AppModel`. Nothing else changes. The rules around it are
already enforced and tested in `HelpersTest`:

- **It sees little.** A name, notes, groups, work and links. Never numbers, emails or addresses. Never private people, unless allowed.
- **It cannot write.** It returns `Suggestion`s. `ContactBook.accept` applies one after the person says yes, and it can be undone.
- **It can fail safely.** If it is missing, unavailable, wrong or crashes, built-in search answers.

A helper must be called off the main thread, so `AppModel.find` will need to become asynchronous when the first one arrives.

Medha is reached today over a local web address, which needs Android's internet permission. Parichayalu does not have
that permission and should not gain it. The connection should be a bound service in Medha that asks the person for consent.

## Smart without a model

- `Splits` divides a group by a detail people already have. Nothing is stored except the person's choice of what to divide by. Past companies and reminders are kept on the contact as extra vCard lines, so they travel in backups.
- `OneLine` reads one typed line. It learns companies, areas, family names and groups from the book itself. `When` finds a day in ordinary words.
- `Insights` reads the call list and counts. It says nothing it can't show the reason for, and "Not now" lasts.
- `Reminder` shows at most one notification a day, at about 9, and none on a day with nothing in it.

A model can later do the first three better. These stay as the fallback, and as the fast path.

## Changing many people at once

Every mass change is a list of `Edit`s: a person before, after, and the difference in words. `Tidy` finds them, `Lessons` learns them from one edit, and the selection tools make them. All go through one screen, `PreviewScreen`, and are stored as one change, so one undo is enough. A word taken out of a name is never lost: if its place is taken, it becomes a note.

`Wishes` turns plain requests into a list of people and, sometimes, an action. It steps aside when the words are simply in the book.

`ContactBook.goBack` works out how everyone was before a change and saves that as a new change. History is never rewritten, so going back can be undone.

## Ways to call

`Way` is kept on the contact as an extra vCard line. WhatsApp, Telegram, Signal and Meet leave a row beside each person they know in the phone's contacts, and opening that row starts the call (`Ways.direct`). Where there is no row, the chat opens. `Countries.home` decides where a number without a country code belongs. It follows the SIM until the person chooses.

## Editing in Excel

`Sheet` writes a visible page and a hidden copy of it. Coming back, a cell counts as changed only if it differs from the hidden copy, so edits made on the phone in the meantime survive. The person sees every change before any is applied, and one undo takes them all back.

## Automatic backups

`AutoBackup` keeps the salt and the key made from the passphrase, sealed by Android's keystore. The passphrase itself is never stored. Changes start a 15 minute wait, so a burst of edits makes one file. Every file is read back after writing. The newest 7 are kept, but nothing is removed when the book has lost more than half its people, and an empty book is never backed up.

## The lock

`LockGate` wraps both the app and the picker other apps open. Until the phone's own check passes, no screen of the book is built, except an unfinished edit, which stays underneath a cover so it isn't lost. The lock guards the screen. Encryption guards the file.

## Calls

Off unless the person makes this their phone app. Then Android binds `CallService` for each call, `Hub` holds what is happening on the line, and `CallActivity` draws it. Three rules:

- **A call matters more than a name.** Nothing waits for the book. The number shows first and the name follows. If the book can't be opened, the call still works.
- **Android is the safety net.** If the service fails, Android uses the dialer that came with the phone. Emergency calls always go there.
- **The lock screen shows a name and no more.** Notes appear only on an unlocked phone, and never while the app lock is on.

`ci/calls.sh` makes real calls between the emulator and its simulated network.

## Ringtones

`Tones` decides who rings with what. `PhoneSync` writes the answer beside the shared name, and Android's own ringer plays it. So silent mode and Do Not Disturb still work, and it works with any dialer. The cost: it rings only for shared people. It is also the one place where something outside our own account changes: a tone set earlier in Google or Samsung Contacts is remembered, and put back when ours is removed or sharing ends. Tones live outside the book, because a sound's address means nothing on another phone.

## Promises the build checks

- The app has no internet permission.
- The database on disk is unreadable without its key.
- People marked "Nothing" are never published, and turning sharing off removes everything the app added and nothing else.
- A shared contact card never includes notes, links, groups or dates.
