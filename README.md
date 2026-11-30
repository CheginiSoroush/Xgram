<p align="center">
  <img src="assets/banner.svg" width="100%" alt="Xgram" />
</p>

# Xgram

an independent telegram client for android, built as an stgit patchset on top of the official [telegram for android](https://github.com/DrKLO/Telegram) source.

[download](https://github.com/CheginiSoroush/Xgram/releases) · [website](https://xgram.app) · [channel](https://t.me/xgramapp)

## highlights

everything Xgram adds lives in **Settings → Xgram**, grouped into pages. the full list is in [FEATURES.md](FEATURES.md).

- [ghost mode](FEATURES.md#privacy--protection): hide read receipts, story views, online status and typing.
- [kept deleted messages](FEATURES.md#privacy--protection): keep deleted messages and browse the edit history.
- [protected content](FEATURES.md#unlocks--restrictions): copy, save and forward from protected chats.
- [translation & ai](FEATURES.md#translation--ai): translate chats, transcribe voice, use your own ai providers.
- [local chat folders](FEATURES.md#chat-list--folders): create more folders after reaching telegram's limit.
- [custom interface](FEATURES.md#appearance--customization): themes, tabs, chat layout and message menus.
- [plugin system](FEATURES.md#proxy-plugins--performance): plugins from the catalog or your own with the sdk.

## docs

| guide | contents |
| --- | --- |
| [all features](FEATURES.md) | every Xgram feature |
| [removed features](docs/removed.md) | what was removed and why |
| [build guide](https://xgram.app/build) | prerequisites, setup and signing |
| [plugin sdk](sdk/docs/README.md) | plugin api and authoring |
| [docs index](docs/README.md) | contributor guides and skills |

## quick start

signed apks are on the [releases](https://github.com/CheginiSoroush/Xgram/releases) page.

```sh
git clone https://github.com/CheginiSoroush/Xgram.git xgram
cd xgram
bun install
bun run setup
```

## credits

Xgram is built on the open-source [telegram for android](https://github.com/DrKLO/Telegram) client, released under GPL-2.0-or-later. thanks to the forks credited next to each feature in [FEATURES.md](FEATURES.md).

## license

the patchset and fork code are released under the [MIT license](LICENSE). the built app contains telegram for android (GPL-2.0-or-later) and other third-party components under their own licenses.
