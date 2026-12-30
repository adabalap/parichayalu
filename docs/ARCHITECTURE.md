# How Parichayalu is put together

```
  screens (app/ui)          Material 3, no rules of their own
        |
  AppModel                  one place for state and background work
        |
  core  ------------------  plain Kotlin: every rule, fully testable
   |      |       |     \
 store  formats  sharing  brain
   |      |       |        |
 Vault   files  PhoneSync  (nothing plugged in yet)
```

The parts on the bottom row can be replaced without touching the ones above them.

| Socket | Contract in `core/` | Today | Could become |
| --- | --- | --- | --- |
| Storage | `ContactStore` | `Vault`, an encrypted database | the same, synced between devices |
| File formats | `VCard`, `ContactsCsv`, `Sheet`, `Backup` | vCard, Google, Outlook, Excel, backup | CardDAV |
| Other apps | `Publisher` | caller ID, WhatsApp | assistants, watch, car |
| Intelligence | `Mind` | none; built-in search answers | Medha |

## Medha

`Brain` holds what a model is used for, and `Mind` is the one function a model must offer. `data/Medha.kt` implements it over
Medha's local web address, with the key sealed by the Keystore.

- The model's words are never trusted. People are picked by number from the list it was given, a rule may only look for words
  that were in the request, and a detail from a note is kept only if the note says it. Days are worked out by `When`.
- Nothing is applied by a model. A rule opens in the rule screen, details are ticked in the note, a message is edited and sent
  by the person.
- "Everything in your book", in the Medha screen, decides what is sent. On (the default), it is the whole book. Off, numbers, emails, street addresses and private people are left out, and long numbers in notes are hidden.
- The brief on Home is made of facts the app already shows below it. A brief with a number that is not in those facts is dropped. Each note is read once.
- The app works fully without it, and falls back to the built-in rules.

The internet permission is there only for this. `res/xml/network.xml` allows 127.0.0.1 and nothing else, with no trusted
certificates, `Medha.kt` is the only file allowed to open a connection, and the build and the on-device test check both.
One limit: if Medha isn't running, another app on the phone could listen on its port. Nothing is sent until the person asks.

## Archived people

Archived means kept for reference and nothing more. It is stored as a group called Archived, so every backup, export and import
carries it, and a group of that name made by hand works the same way.

- `AppModel.people` is the people in use. `everyone` is the whole book, and `archive` is the rest. Lists, groups, counts, search,
  Home, reminders, tidying, rules and Medha read `people`, so a new screen is right by default. Use `everyone` only for caller ID,
  looking up one person by id, backup, export, and deciding whether someone from another app is already here.
- Their other groups stay on them, unseen, so restoring puts them back exactly where they were.
- If they call, the call screen and call list name them and say "archived". They stay archived until restored by hand.
- They are still shared with the phone's contacts, or WhatsApp and messages would show a bare number.

## Reminders

A `FollowUp` has a day and, if one was said, a time. `When` reads both from words and `Cue` finds who is meant. Those with a time ring
through `Alarm` (an exact alarm, set again after a restart). Those with only a day are in the morning note. "Done" on a notice is
applied by the open app, so there is one writer to the book.

## Callers

The network's own name for a number, and its spam warning, arrive with the call. `Caller` separates the two, and `Callers` keeps the
name sealed so the call list can show it. Nothing is looked up anywhere. Android leaves missed call notices to the phone app, and
`Missed` shows one with a count, which is what launchers put on the icon.

Not possible for an app like this: playing a greeting into a phone call, or recording one. Android gives call audio to the system only,
so voicemail has to come from the network, through call forwarding.

## Rules

A `Rule` is tests and steps, kept as plain lines ("if name starts Nagaram HC", "then move group Nagaram HC"). The same lines are
what a model writes. `place` compares letters and digits only, so H.C., HC- and hc are the same. A kept rule can meet people
added later, once each, so an undo is respected. Rules that delete never run by themselves.

## Smart without a model

- `Splits` divides a group by a detail people already have. Nothing is stored except the person's choice of what to divide by. Past companies and reminders are kept on the contact as extra vCard lines, so they travel in backups.
- `OneLine` reads one typed line. It learns companies, areas, family names and groups from the book itself. `When` finds a day in ordinary words.
- `Insights` reads the call list and counts. It says nothing it can't show the reason for, and "Not now" lasts.
- `Reminder` shows at most one notification a day, at about 9, and none on a day with nothing in it.

A model can later do the first three better. These stay as the fallback, and as the fast path.

## Changing many people at once

Every mass change is a list of `Edit`s: a person before, after, and the difference in words. `Tidy` finds them, `Lessons` learns them from one edit, and the selection tools make them. All go through one screen, `PreviewScreen`, and are stored as one change, so one undo is enough. A word taken out of a name is never lost: if its place is taken, it becomes a note.

`Wishes` turns plain requests into a list of people and, sometimes, an action. It steps aside when the words are simply in the book.

`ContactBook.goBack` works out how everyone was before a change and saves that as a new change. History is never rewritten, so going back can be undone. A photo in the history is stored once, in `old_photo`, however many changes its person was part of, and the History screen reads only names and counts.

## Ways to call

`Way` is kept on the contact as an extra vCard line. WhatsApp, Telegram, Signal and Meet leave a row beside each person they know in the phone's contacts, and opening that row starts the call (`Ways.direct`). Where there is no row, the chat opens. `Countries.home` decides where a number without a country code belongs. It follows the SIM until the person chooses.

## Editing in Excel

`Sheet` writes a visible page and a hidden copy of it. Coming back, a cell counts as changed only if it differs from the hidden copy, so edits made on the phone in the meantime survive. The person sees every change before any is applied, and one undo takes them all back.

## Automatic backups

It runs after changes, once a day or once a week (`Often`), never when nothing has changed, and `move` changes the folder without a new passphrase. `AutoBackup` keeps the salt and the key made from the passphrase, sealed by Android's keystore. The passphrase itself is never stored. Changes start a 15 minute wait, so a burst of edits makes one file. Every file is read back after writing. The newest three are kept, or as many as the person chose, but nothing is removed when the book has lost more than half its people, and an empty book is never backed up.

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

- The app can reach 127.0.0.1 and nothing else.
- The database on disk is unreadable without its key.
- People marked "Nothing" are never published, and turning sharing off removes everything the app added and nothing else.
- A shared contact card never includes notes, links, groups or dates.

## Trash and how long history lasts

The trash is not a separate store. `ContactStore.gone` reads it from the history: whoever's last change took them out of the book, unless they were joined into someone else. Restoring is an ordinary change, so it can be undone. `forget` removes a person from every change, for good.
`prune` runs once a day and lets go of changes older than a year, but never of anything after a marked point, because going back to a point needs every change since. The newest change is always kept, so its number is never used twice.

## Settings in a backup

`data/Setup.kt` names every setting that travels. A new setting that should survive a new phone must be added to its list. Things tied to one phone (the lock, sharing, accounts, keys) stay out. In the file they are one `SETUP:` line before the first contact, which older versions and the web page skip.
An empty book takes the settings at once. A book in use asks first.

## Calls through other apps

Android reports success even when the other app ignores a request to call. `AppModel.handOver` therefore waits up to three seconds for this app's window to lose focus. If it doesn't, WhatsApp's call link opens (it asks before ringing), then the chat, and the log says which. The version that ignored the request is remembered, so the wait happens once per update of that app.

## The About page and the demo

`ui/About.kt` holds the text, so a new feature should be added there too. The demo is `res/raw/demo.mp4`: made from the emulator's own screens, with music written for it, and with made-up people only. The journey test opens both.

## One line about someone, read twice

`OneLine` is instant and only trusts words it knows: trades, and the companies, areas and family names in the book. It says when it had to guess (`sure`). Only then does the Edit screen ask Medha, after a pause in typing, through `Brain.fill`. Numbers, emails and links are taken out first and never come from the model. Every value must be in the words given, a word the book knows can't be moved to the wrong box, and if words are left over the model is asked once more about those alone. Whatever is still unplaced goes into the note. A group is only suggested.

## A question becomes a filter

A small model is good at reading a question and poor at searching a book, so `Brain.seek` splits the work. The model gets the question and the lists of jobs and groups, never the people, and replies in fixed lines (`WORK:`, `AREA:`, `NOT CALLED:`). `Brain.query` checks each one: a job or group must be in the lists, and a place, company, name, month or length of time must be in the question. What fails is dropped. `Finder` then looks through the whole book, so an answer holds only real people who fit. A place or name the book has never heard of is said, not guessed around.

The screen shows the clues. Leaving one out searches again without the model. Notes are read by the model only for questions about something that happened, only for people who already fit, and the answer says so. `Wish` handles plain questions first, so most need no model at all.

## Photos

A photo is far heavier than everything else about a person. The book in memory holds only a mark for each, the SHA-256 of the picture, and `Vault` keeps the picture itself in its encrypted database, once, however many versions of a person refer to it. `ContactStore.hold` puts a picture away; `Photo.full()` brings it back. Anything that leaves the app (a vCard, a share, a backup) gets the picture, because `VCard.write` fetches it unless told `marks = true`. The screen reads a picture the first time it shows, and a small cache keeps it at about the size it is drawn at.

A backup is written, checked and opened one person at a time, through files, so its size is not limited by memory. Android's AES-GCM holds a whole message until the end, so `Gcm` pairs Android's AES in counter mode with our own GHASH. The bytes are the same as before, which the tests check against the JDK, and the whole file is authenticated before anyone in it is read.

## A copy in the cloud

The app has no way onto the internet, and that stays so. "Send a copy to the cloud" makes the usual encrypted backup and hands the file to the app the person picks. Whoever holds a copy can go on guessing at the passphrase, so a new one needs 16 characters, and the app can suggest six words from the 2,048 of the BIP-39 English list (MIT licence).

## Two SIMs

The choice is a slot, 1 or 2, kept with the person as `X-CALL-SIM`. If there is no such SIM in the phone, Android's own setting decides.

## Notes during a call

`CallNotes` is the choice: closed until tapped (the default), always, or never. `Remember` in `ui/InCall.kt` draws them, and only runs when the phone and the book are unlocked and the number belongs to one person.

## Filters come from the people

`core/Facets.kt` reads the choices under Sort and filter from whoever is in the open group: their work, area, company and family name, with counts. Nothing is stored for it. `Trades` in the same file finds small groups named after a trade, and Tidy up offers to join them into one.

## Saying no to details from other apps

`refused` holds "person|number" for whatever was deleted here or unticked under Sync. `Elsewhere.additions` leaves those out.

## When someone was added or changed

`Stamp` holds the two dates and whether the person is still news. They live beside the card in the database, not on `Contact`, because two versions of a person are compared everywhere and a date would make them differ.
`Stamp.after` decides what counts: a star isn't an edit, more than five at once aren't new, and someone back from the trash keeps their date. An undo takes the date back too. Exports carry `REV`, which is the vCard standard's word for it, and backups
carry both dates. Books from before 0.26 get what the history still knows; the rest stays unknown and is shown as such.

## Getting around

Four tabs at the bottom, and no side menu: a menu and tabs would be two ways to the same places. Groups are in Organise and in the drop-down in People. Settings is the gear on Home and Organise.

## From a change to a version

Work is pushed to `next`. The build compiles it, runs the engine's tests, then uses the app on an emulator. Only if all of it passes does `main` move, so `main` always works.

- `JourneyTest` is a day made of parts. When a part goes wrong it is written to `parts.txt` with a picture, the book is put back, and the day goes on, so one fault can't hide another.
- Tests outside the app find things by tag (`#tab-people`, `#search`), not by wording or place. Give a new main button a tag.
