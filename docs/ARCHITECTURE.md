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
| File formats | `VCard`, `ContactsCsv`, `Backup` | vCard, Google, Outlook, backup | CardDAV |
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

## Promises the build checks

- The app has no internet permission.
- The database on disk is unreadable without its key.
- People marked "Nothing" are never published, and turning sharing off removes everything the app added and nothing else.
- A shared contact card never includes notes, links, groups or dates.
