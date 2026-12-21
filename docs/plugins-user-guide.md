# Xgram Plugins — User Guide

A user-oriented guide: where to find plugins, how to install them, how to use them once installed, and what to do when something goes wrong.

---

## 1. What are plugins?

Plugins are small JavaScript scripts that run on the Xgram plugin engine (QuickJS) and add new capabilities to the app: auto-replies and chat statistics, playlist downloads, voice effects and much more.

Plugins only work on the device they are installed on — they do not sync to your Telegram account. Only install plugins from sources you trust.

---

## 2. Where is the Plugins screen?

Three ways:

1. **Settings → Xgram → Plugins** — the main management screen.
2. The **Plugins tab on the bottom bar** (if the custom bottom bar is enabled).
3. From the **side drawer**.

---

## 3. Installing from the Market (easiest)

The Market is the official plugin catalog for Xgram.

1. Open the Plugins screen.
2. Tap **Market**.
3. Find a plugin via **search** or the **tag filters** (chats, media, calls, fun, integrations…). Each card shows the name, author, short description and version.
4. Tap a card for details: full description, **required permissions**, changelog and the install button.
5. Tap **Install**. If the plugin needs sensitive grants, a consent sheet opens — read the grants and confirm.
6. The plugin installs, runs immediately, and appears on the Plugins screen.

If the catalog fails to load, tap **Retry**; the market needs internet access to GitHub.

---

## 4. Installing a plugin file manually

If you got a `.xg.js` file, two options:

- On the Plugins screen tap **Load from file** and pick the `.xg.js` file.
- Or share the file to Xgram from any chat/file picker; the app recognizes it and opens the install sheet.

Before the install sheet appears, the app checks the plugin structure, API compatibility, whether the code's actual calls match the declared grants, and obfuscation detection. Failures show a clear error and block the install.

> Manual file installs are for plugins you trust; the Market verifies catalog bundles by sha256.

---

## 5. Permissions — what a plugin can do

Every plugin lists its grants on the install sheet and its details page:

| Grant | Meaning |
|---|---|
| Account data read | Sees your name, avatar, chats and account info |
| Account actions | Acts on your behalf (e.g. joining groups) |
| Internet access | Sends requests to external servers |
| Intercept outgoing messages | Sees and can modify your messages before they are sent |
| Intercept updates | Sees incoming messages/updates |
| Filter chat messages | Hides or rewrites messages in chats |
| Invoke RPC / Intercept RPC | Works with the Telegram API directly |
| Clipboard read / write | Reads or modifies the clipboard |
| Post notifications / Suppress notifications | Creates notifications or mutes app notifications while running |
| File storage / Device files access | Reads and writes files |
| SQLite | Stores data on the device |
| Open URLs | Opens the browser |
| On-update / App visibility | Reacts to app events |
| Takeout sessions | Exports your account data |
| **"Unsafe" grants** | Run Java code, app code hooks, raw API access… — full control over the app; only for plugins you 100% trust |

You can review and revoke grants at any time (section 6).

---

## 6. Managing installed plugins

On the Plugins screen:

- **Engine toggle** — the master switch at the top; off means nothing runs.
- **Per-plugin toggle** — the switch on each row.
- **Reload** — row's ⋮ menu; useful after changing a plugin's settings.
- **Plugin settings** — tap the plugin name to open its own page.
- **Reorder** — drag rows.
- **Compact list** — from the top menu.
- **Share** — row's ⋮ menu; sends the plugin file.
- **Remove** — row's ⋮ menu.
- **Review plugin permissions** — top menu; see and revoke every grant in one place.
- **Remove all plugins** — top menu, double confirmation.

---

## 7. Official plugin catalog — what each plugin does

### Chats and messages

| Plugin | What it does | How to use |
|---|---|---|
| **Anti Revoke** | Keeps deleted messages readable; history on the plugin page | Install and forget |
| **Auto Responder** | Auto-replies with keywords, per-chat cooldown, custom rules | Plugin page → rules |
| **Chat Analytics** | Per-chat stats: totals, top senders, activity by hour/day | Chat menu → Chat Analytics |
| **Custom marks** | Custom text for "edited"/"deleted" marks | Plugin page → text |
| **Keyword Ping** | Bulletin the moment a keyword arrives, with a jump button | Plugin page → keywords |
| **Group Auto Tag** | Your rank/tag in groups, auto or bulk | Plugin page → tags |
| **Registration Date** *(deprecated)* | Estimated account registration date | Profile menu |

### Media

| Plugin | What it does | How to use |
|---|---|---|
| **Media Saver** | Batch-saves a chat's photos/videos/voices/docs to Saved Messages | Chat menu → Media Saver |
| **Playlist Downloader** | Downloads every track in a chat in one tap | Chat menu |
| **Music Uploader** | Sends device music: full-screen picker with album covers, search, select-all, plain/clear-then-send/only-new/full-sync modes | Attach menu → music icon |
| **Sticker Maker** | Turns any photo into a 512px sticker | Message ⋮ menu on a photo |
| **Voice Changer** | Voice effects in voice notes, video notes and calls | Pick effect while recording |
| **Round Enhancer** | Round-video camera power: stabilization, physical lens selection, live lens bar | While recording round video |
| **Hold 2x Anywhere** | Long-press anywhere on a video to play at 2x | Long-press any video |
| **Don't kill the download!** | Keeps downloads running after leaving the chat | Install and forget |
| **Download Speed & ETA** | Percentage, smoothed speed and ETA under file names | Install and forget |
| **Emoji Downloader** | Download / Copy ID in the emoji long-press menu | Long-press an emoji/sticker |
| **Delete From Gallery** | "Delete from device" / "Send and delete" in the attach picker | Attach picker |
| **Mango SoundPad** | 32-slot soundboard mixed into the mic | Plugin page → sounds, floating panel |

### Dot-commands

Send these in the message field:

| Plugin | Command | What it does |
|---|---|---|
| **Advanced Calculator** | `.calc` | Math with functions/constants, BMI, currency conversion |
| **Randomizer** | `.rand` | Random numbers, decimals, picks from a list |
| **Text Styler** | `.st` | 30 Unicode styles: bold, monospace, gothic, upside down… |
| **GoogleThat+** | `.search` | Google/Bing/DDG/Yandex search links |
| **Timers & Stopwatches** | `.tm` / chat menu | Timers and stopwatches with chat notifications |
| **exteraFetch** | `.efch` | System info card: RAM, CPU, battery, network |
| **MK Weather** | `.weather` | OpenWeatherMap current weather (free API key needed) |
| **Modrinth Search** | `.srcmod`… | Modrinth search cards |
| **Direct Links** | `.direct` | Google Drive/MediaFire/SourceForge → direct links |
| **Simple Photo Link** | `.x0` (as reply) | Uploads a media to x0.at, sends the link |
| **Auto Replace** | plugin page | Rewrites outgoing text rule by rule |
| **Message Cleaner** | chat menu | Bulk-delete your messages by amount or age |
| **Templates** | plugin page | Reusable message templates |
| **Notes Vault** | message ⋮ menu | Markdown notes in your own GitHub repo |
| **Gift ID** | gift sheet | Copyable gift ID row |

### Search, dev, integrations, UI

| Plugin | What it does |
|---|---|
| **exteraGit** | GitHub/GitLab search from the chat (`.git`) |
| **AniList** | Anime search: a result picker with the top 6 matches (poster art, tap to send) or a direct card (`.anime`) |
| **2GIS** | 2GIS map and location previews |
| **Yandex** | Yandex Cloud Translate + static maps (API key on the plugin page) |
| **Calendar systems** | Hijri, Persian, Indian calendar dates |
| **Call avatar** | Full-screen caller photo in voice calls |
| **Account Unread Badge** | Per-account unread pills in the account switcher |
| **Doc Viewer** | In-app PDF/DOCX/XLSX/text/code/archive viewer |
| **Persian Typography** | Fixes outgoing Persian text: half-spaces, Arabic → Persian letters, punctuation spacing |
| **Web Companion** | Stage-C web-API demo: browser page with a bridge button, a persistent web tab, and a message log |
| **Video Feed** | Stage-B motion demo: a snap pager of post cards (likes on tap, feed grows at the end) plus an infinite scroll log |
| **Kanban** | Stage-B drag demo: a 3-column board with native drag-and-drop that survives restarts |
| **Hooks Demo** | Stage-D view-hooks demo: selection, search, share, a neon media loader and a caret glow, with a browsable event log |
| **No Vibration** *(deprecated)* | Separate switches for haptics/vibration/notification vibration |
| **Text animation** *(deprecated)* | Animated typing in the input |

---

## 8. Where does a plugin show up?

- Command plugins: type the command in the **message field** and send.
- Menu plugins: **chat ⋮ menu**, **message ⋮ menu** or the **attach menu**.
- Automatic plugins: silently in the background.
- Every plugin has its **own settings page**: Plugins screen → tap the plugin name.

---

## 9. Updating plugins

- The Market has an **Updates** section; a banner shows available updates.
- Updates come from the source the plugin was installed from, verified by sha256, and re-show the grant sheet.

---

## 10. Repos and installing from channels

- Market top menu → **Repos**: manage plugin sources and add new ones.
- Channels can publish plugins: tap the plugin post or open the `xg://` link and the install sheet opens — read the grants first.

---

## 11. Safe mode and troubleshooting

**If the app crashes while running a plugin**, the next launch starts in **safe mode**: a yellow banner on the Plugins screen says no plugins run in this session. Remove or disable the culprit and restart the app to bring plugins back.

**Crash loop:** two crashes in a row keep the next session plugin-free too. Use "Remove all plugins" from the top menu to start clean.

**Host error (HOST_ERROR):** if the failure is in the engine itself, the banner says an internal error stopped all plugins. Update the app — for example the engine "sqlite" symbol error was fixed in **13.4.6-release.13**; if you are on an older build and all plugins are dead, grab the latest APK from the [releases page](https://github.com/CheginiSoroush/Xgram/releases).

**Installed but nothing happens:**
1. Is the engine toggle on?
2. Is the plugin itself enabled?
3. Are you looking in the right place — commands in the message field, menus in chat/message ⋮?
4. Reload the plugin from its row menu.

**Market is empty / failed to load:** the market needs internet and GitHub access; tap Retry.

---

## 12. For developers

- A plugin is a `.xg.js` file starting with an `==XgPlugin==` metadata block; see [sdk/docs/getting-started.md](https://github.com/CheginiSoroush/Xgram/blob/main/sdk/docs/getting-started.md).
- **Dev mode** on the Plugins screen lets you live-reload from a local dev server (PluginDevServer).
- API docs: [`sdk/docs/`](https://github.com/CheginiSoroush/Xgram/tree/main/sdk/docs).
- Publishing to the official catalog: [`plugins/README.md`](https://github.com/CheginiSoroush/Xgram/blob/main/plugins/README.md).

---

## 13. FAQ

**Do plugins sync to another device?** No, they are per-device.

**Can a plugin see my messages?** Only what its granted permissions allow, and you can review/revoke everything in "Review plugin permissions".

**Does removing a plugin delete chat data?** No.

**Do plugins survive app updates?** Yes.

**Where to report problems?** [GitHub issues](https://github.com/CheginiSoroush/Xgram/issues) — include the plugin name and app version.
