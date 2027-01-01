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

Known misnomers: none currently. (On 2025-12-13 `privacy-contacts.patch`
moved from `privacy/` to `profile/` — it wires the profile tracking helpers
`ContactChangesHelper` / `UserInfoSaverHelper`, so `profile/` was the right
home all along; content and series position are unchanged.)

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

## Parked .rej cleanup (2027-01-02)

During the 13.5.0 port (rounds 47-49), hunks that could not be applied were
temporarily parked as literal `.rej` files in the source tree (patches created
them, later fix-round patches deleted them once the content was restored).
The port is complete and green since v13.5.0-release.1, so all 195 parked
`.rej` sections (46 distinct paths, 88 patches) were removed in commit
`rej-sweep` — the applied tree is proven byte-identical (770/770 series, all
567 non-`.rej` paths match the pre-sweep baseline). The parked content stays
recoverable from git history (any commit between v13.5.0-release.1 and this
sweep).
