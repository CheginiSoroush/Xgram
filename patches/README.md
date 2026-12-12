# Patch taxonomy

The stack lives in `series` (order is load-bearing — never reorder entries;
later patches may depend on context produced by earlier ones). Every
non-comment line is `group/name.patch` and maps 1:1 to a stgit patch named
`group__name` (`patchNameFromSeriesEntry` in `assets/scripts/lib.ts`), so
**one directory level only** — nesting would break the stgit name round-trip.

`bun run export` rewrites `series` from the stgit stack; the `#` section
comments it emits are preserved by `readSeries`, so setup/lint/CI tolerate
them. When re-annotating after an export, keep the same `# == <section>` style.

## Directories

| Directory       | Contents                                                        |
| --------------- | --------------------------------------------------------------- |
| `xgram/`        | Core identity only: build support, build configuration, branding, forward hub |
| `bugfix/`       | Crash, NPE, race, leak, restore, perf fixes (stock + fork regressions) |
| `feature/`      | Standalone user-facing additions (incl. `plugins.patch`)        |
| `dialogs/`      | Dialogs/list screens: sections, cells, menus, fab, search       |
| `chat/`         | Conversation behavior: input bar, sending, selection, quotes    |
| `appearance/`   | Visual styling: themes, icons, avatars, animations, effects     |
| `media/`        | Photos, video, GIFs, voice, downloads, player integrations      |
| `privacy/`      | Ghost mode, anti-restriction, protection bypass, hiding         |
| `profile/`      | Profile screen layout, actions, media tabs                      |
| `accounts/`     | Multi-account, session, account switching                       |
| `archive/`      | Archive behavior and folder/chat archiving                      |
| `settings/`     | Settings screens structure and entries                          |
| `translation/`  | Translators, input translate, transcription                     |
| `network/`      | Proxies, connections, push transport                            |
| `calls/`        | Call UX and call-related tweaks                                 |
| `notifications/`| Notification channels, badges, alerts                           |
| `premium/`      | Premium feature unlocking / local premium                       |
| `feed/`         | Stories feed and feed-like surfaces                             |
| `debloat/`      | Hide or disable stock noise (upsells, analytics, promos)        |
| `hooks/`        | Injection points into stock classes — structural, do not rename |
| `misc/`         | Build plumbing, debug tooling, defaults                         |
| `hush/`         | No patches. `hush-map.json` registry consumed by `sync-hush.yml` |

Special-cased paths (do not move without updating code):

- `feature/plugins.patch` — filtered by `--pluginless` in `assets/scripts/setup.ts`
- `patches/hush/hush-map.json` — written by `assets/scripts/sync-hush.ts` and
  committed by `.github/workflows/sync-hush.yml`

Known misnomers (kept in place on purpose — a directory move would churn the
stgit `group__name` round-trip for a cosmetic gain):

- `privacy/privacy-contacts.patch` — despite the name it wires the profile
  tracking helpers (`ContactChangesHelper`, `UserInfoSaverHelper`); by the
  rules below it belongs in `profile/`. Renaming it is an open follow-up in
  `todo/mission-board.md`.

## Classification rules

- Intent is what counts, not the file a patch touches: a toggle that hides
  reactions is `appearance`/`debloat`, a toggle that stops read receipts is
  `privacy`.
- Anything preventing a crash, NPE, ANR, leak, redraw storm — or restoring
  lost behavior — is `bugfix`, including perf patches (they fix slowness).
- Pure visual polish without a behavior change goes to `appearance`.
- Screen-scoped patches take the screen dir (`dialogs/`, `chat/`, `profile/`,
  `settings/`) over the generic dirs.
- Bypass/limit-removal/anti-delete/spoofing belongs to `privacy`, not `feature`.
- Removing a whole upstream subsystem is `debloat`; hiding one element is not.
- Build wiring, signing, debug providers and branding live in `misc`/`xgram`.

When adding a patch, pick the directory by these rules; section comments in
`series` are cosmetic and never affect application order.
