# Xgram plugin catalog

The official plugin market source. The in-app market
(`src/fork/helpers/plugins/market/MarketCatalog.kt`) downloads `catalog.json`
and the `.xg.js` plugin bundles from the `plugins` release of this repository:

    https://github.com/CheginiSoroush/Xgram/releases/download/plugins/catalog.json

## Layout

- `catalog.json` — the market manifest: one entry per plugin (id, name, author,
  version, grants, tags, description, changelog and the downloadable `file`
  object with `url`, `size` and `sha256`). The installer refuses bundles whose
  sha256 does not match.
- `*.xg.js` — the plugin bundles, mirrored here so the catalog assets can be
  rebuilt. The bundle is a plain JS file starting with an `==XgPlugin==`
  metadata block (see `sdk/docs/` for the full authoring guide).

## Publishing an update

1. Change or add a bundle here, then recompute its `sha256` and `size`.
2. Update the matching entry in `catalog.json` (or add a new one).
3. Update the `plugins` release on GitHub so its assets match `catalog.json`
   byte-for-byte: edit the release, re-upload `catalog.json` and every bundle.
   Asset names must stay exactly what `catalog.json` references.

Plugins target `@plugin-api 1` (all 49 bundles and catalog entries declare it).
The app currently implements `@plugin-api 2` (`PLUGIN_API` in
`src/core/src/main/kotlin/com/xgram/core/plugins/GrantCatalog.kt`); the loader
rejects a bundle only when its api level is higher than `PLUGIN_API`, so api-1
bundles keep loading. Anything requiring a new API level must bump `PLUGIN_API`
there and ship in a release before catalog entries reference it.

Eleven bundles are hand-maintained artifacts committed directly — they have no
source under `plugins-src/` and cannot be rebuilt from this repo: 2GIS, Yandex,
Calendar systems, Call avatar, Custom marks, Doc viewer, No vibration,
Reg date, Text animation, Voice changer, Web companion. They are pinned to
`@plugin-api 1` by hand; edit the bundle file itself (and its catalog entry)
byte-for-byte per "Publishing an update" above.
