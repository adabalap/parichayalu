# Parichayalu (పరిచయాలు)

A private contacts app for Android. Your people live in an encrypted book on your phone, and leave it only when you say so.

- **Starts empty.** It cannot read the phone's contacts until you allow it. After that it tells you when another app saves someone new, and copies nobody unless you say so.
- **Locked to your phone.** Android wants the internet permission even for reaching another app on the same phone, which is how Medha is reached. So the app holds it, and is locked to 127.0.0.1: every other address is refused, no certificate is trusted, and one small file does all the talking. Every build checks this.
- **Intelligence, if you want it.** Connect Medha, a model that runs on your phone. It sums up your day on Home, finds things to do in your notes, answers loose questions, writes rules in your own words and drafts messages. It can read the whole book, or a limited part if you prefer, and never changes anything itself. Off until you connect it.
- **Say it once.** Type "call mom in 15 mins" or "call Ravi tomorrow at 5" on Home. It finds the person, sets the reminder and rings on time, with Call, Done and In 15 min. This needs no Medha.
- **Calls that explain themselves.** Green, blue and red arrows for incoming, outgoing and missed. A caller your network marks as spam is shown as "Spam:" with whatever name it carries. A genuine caller's name is kept, ready to save. Missed calls are counted on the app icon.
- **One question per shared number.** A reception on twenty people is one card, not a pair for every two of them. Make it one contact, give it to one person, or keep it shared with a name for calls.
- **Sync.** Bring in people and details other apps have, share yours, and see where every contact on the phone is kept. This book leads: names and added numbers can go on to the accounts you pick, such as Google, and nothing is ever deleted there.
- **Photos.** Take one or choose one. It centres on the face, and you can straighten, flip, fit it whole, and adjust light, colour and warmth. Group calls show everyone's face.
- **Archive.** Put people away without deleting them. They leave every list and suggestion, keep their name if they call, and return to their old groups when restored.
- **Rules.** Move words out of names into a group, find and replace, empty or fill in a field, delete by number. See every change first, and keep a rule for people you add later.
- **Remembers people, not only numbers.** Notes, family links, dates, and search in Telugu or English spelling.
- **Portable.** Opens and saves vCard, Google CSV and Outlook CSV. Edit everyone in Excel and bring the changes back. Backups are encrypted with your passphrase, and can make themselves in a folder you choose. A page that needs no internet opens one on a computer.
- **Your closest people on Home.** As tiles you arrange by holding and dragging.
- **Groups that divide themselves.** Colleagues by company, past ones too. Relatives by family name. Helpers by work, then area. It comes from each person's details, so there is nothing to file.
- **Tidies a large book.** Finds companies stuck in names, missing country codes, capitals and odd spellings. Fixes many people at once, showing every change first.
- **Learns from one edit.** Move "Infotech" out of one name and it offers to do the same for the rest.
- **Understands plain requests.** "not called in 6 months", "from other countries", "add everyone at Acme to Colleagues". Rules, not guesses, and nothing happens until you tap.
- **Joins doubles your way.** Choose the name, photo, company, numbers and notes to keep.
- **Goes back to any point.** Undo one change, or return the whole book to a moment you marked. Going back can be undone too.
- **Calls people their own way.** WhatsApp for those abroad, or a choice for each person, with the time where they are.
- **Finds by asking.** "Who can fix a leaking tap in Miyapur" becomes Work: Plumber, Area: Miyapur. Medha only reads the question; the book finds who fits, so nobody is made up. Each part can be left out with a tap.
- **Two SIMs, handled.** Choose a SIM for each person, or for one call. With several numbers, choose the main one.
- **A safe copy anywhere.** An encrypted backup can go to Dropbox, Drive or any other app, and the app itself never goes online.
- **Notes during a call, on your terms.** Who they are in a line, a reminder with a Done button, and your notes one tap away. Never on a locked phone.
- **Birthdays and wedding anniversaries.** One line for a couple, with the years, and a message ready to send.
- **One line is enough.** "Ravi plumber KPHB 98480 00077" becomes a person.
- **Points out what matters.** Missed calls you haven't returned, someone you usually speak to and haven't, a number you keep calling but never saved, and reminders like "call back Tuesday". Worked out on the phone, by counting.
- **Your phone app too, if you want.** Its own keypad, call screen and recent calls. Off until you turn it on.
- **A ringtone for a person or a group.** From the phone's sounds, or any part of a song you have as a file.
- **Can lock itself.** With your fingerprint, face or PIN.
- **QR cards and home screen shortcuts.** A code holds only ways to reach someone, never your notes.
- **Looks like yours.** Medha's indigo, your phone's own colours, or any colour you pick, in the phone's own font or one of five others.
- **You decide what others see.** Share nothing, a name and number, or all details, for each person.

- **Filters made from your people.** Work, area, company and family name, with counts, for the group you are in.
- **Explains itself.** About and tips, in Settings: features, tips, drawings of how it is built, and a one-minute demo.

## Layout

| Folder | What it is |
| --- | --- |
| `core/` | Plain Kotlin with no Android: file formats, backup, search, matching, merge, undo, sharing rules |
| `app/` | The Android app: encrypted storage, phone contacts, screens (Jetpack Compose) |
| `ci/` | The test that uses the app on an emulator |

How the parts fit, and where an on-device assistant plugs in: `docs/ARCHITECTURE.md`.

## Build

`./gradlew :core:test` runs the engine's tests. `./gradlew :app:assembleDebug` builds the app.
Pushing to `next` does both, runs the app on an emulator, and puts an unsigned build and its screenshots on the `test-builds` branch. `main` moves only when all of it has passed.

## Good to know

- Backups hold people and how the app is set up, not the undo history or the trash. The format is described in `core/.../Backup.kt`.
- The history keeps deleted people until you clear it.
- Phone matching assumes India for numbers without a country code.
- vCards nested inside vCards (`AGENT`, rare) are not supported.

## Licence

GPL-3.0, see `LICENSE`.
Versions before 0.2.0 were based on Fossify Contacts. None of that code remains.
