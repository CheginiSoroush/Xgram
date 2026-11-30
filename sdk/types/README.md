# @xgram/plugin-types

TypeScript typings for the [Xgram](https://github.com/CheginiSoroush/Xgram) plugin API.
Guides are in the [plugin docs](https://github.com/CheginiSoroush/Xgram/tree/main/sdk/docs).

Package versions follow app releases, keeping the types, TL layer, and grant catalogue in sync.

APIs tagged `@experimental` may change signatures or documented behavior, or be removed,
between releases. Breaking changes will be called out in release notes; plugins using them
may need updates. See the [API stability policy](https://github.com/CheginiSoroush/Xgram/blob/main/sdk/docs/README.md#api-stability) for the scope.

```bash
pnpm add -D @xgram/plugin-types
```

`tsconfig.json`:

```json
{
  "extends": "@xgram/plugin-types/tsconfig.json",
  "include": ["src"]
}
```

This adds types for all engine globals, including `xg`, `console`, `atob`, and `performance`.
No imports are needed.

For JavaScript plugins, extend `@xgram/plugin-types/tsconfig.js.json`. It enables `checkJs`
with fewer annotation requirements while still checking for unknown API members.

## What's inside

| | |
| --- | --- |
| `common.d.ts` | the contract: `xg.*`, lifecycle, grants, limits |
| `dom.d.ts` | web API-shaped globals: `console`, timers, URLs, blobs, and `fetch` |
| `canvas.d.ts` | `xg.canvas`, the rasterizer |
| `sqlite.d.ts` | `xg.sqlite`, the plugin's own database |
| `android.d.ts`, `android.jvm.d.ts`, `android.xposed.d.ts`, `android.notification-center.d.ts` | the unsafe android-specific surfaces |
| `android.tl.d.ts` | every TL class and method, generated from the app's own sources |
| `grants.json` | the grant catalogue: what each permission accepts, and what it is called |
| `tl-names.txt` | the rpc method and update vocabularies `xg check` validates scopes against |

These declarations define the API contract. Any mismatch with the app is a bug in one of them.

## License

This repo is licensed under the MIT license
