# features

xgram is an independent telegram client for android, built as an stgit patchset on top of the official [telegram for android](https://github.com/TelegramMessenger/Telegram-Android) app. this page lists what xgram adds over the stock client. most things are toggled in **Settings → Xgram**.

## highlights

| area | what you get |
| --- | --- |
| [privacy & protection](#privacy--protection) | ghost mode, deleted messages and edit history kept |
| [unlocks & restrictions](#unlocks--restrictions) | copy and save from protected chats, local names and premium ui |
| [translation & ai](#translation--ai) | whole-chat translation and transcription on your own keys |
| [appearance & customization](#appearance--customization) | ios-style layout, themes, tabs, feed, player |
| [profile & identity](#profile--identity) | estimated registration date, open by id, profile cleanup |
| [messages & sending](#messages--sending) | round videos, bookmarks, export |
| [media, camera & player](#media-camera--player) | downloads, hd photos, camera and player tweaks |
| [chat list & folders](#chat-list--folders) | local folders, unread chats first |
| [notifications & calls](#notifications--calls) | unifiedpush, background service, call fixes |
| [proxy, plugins & performance](#proxy-plugins--performance) | plugin market, osmdroid map, smaller apk |
| [debloat & premium noise](#debloat--premium-noise) | hide gifts, premium badges, upsells and banners |

## Xgram additions

### privacy & protection

- **ghost mode** — hide read receipts, story views, channel post views, online status, typing, recording and upload indicators. read-on-send, local mark-as-read, per-chat and per-chat-type overrides, quick toggle in the drawer, chats menu and launcher shortcut, send without sound (never, in ghost mode or always), send as scheduled about 12 seconds ahead and an ask-before-opening prompt for unread stories when ghost mode is not hiding views
- **anti-deletion & edit history** — deleted messages stay in the chat under a 🗑️ mark. deleted text, media and every edit revision go to an archive with word and caption diffs. a chat's archive opens as a read-only stock chat, deleted and edited switched from ⋮. archive has search, ttl, selective deletion and json export. attachments follow the same chats as deleted messages and stay in telegram's media folders, kept out of the stock cache cleanup; only files from the cache folder and edited-away media are copied into one hidden folder under their original names, capped per network. an optional archive size limit (1, 2 or 5 GB, off by default) removes the oldest attachments and keeps the messages. media of a deleted message that is not on the device is downloaded within the limit, in public groups and channels only when allowed. a message that arrived while the app was closed is kept from its notification text when deleted
- **keep removed chats** — when a group or channel removes or bans you, the chat and its saved messages stay on the device to read. off by default - *inspired by HushTelegram*
- **self-destructing media** — save view-once photos, videos, video notes and voice notes, keep secret-chat media and timed text playable
- **save user info** — phone country, registration date, change log of name, username, bio and photo
- **read time** — when the other side read your private messages
- **presence logger** — per-contact online and offline history with notifications
- **force relay calls** — route calls through telegram servers to hide your ip
- **sign-up privacy** — ask telegram not to tell contacts when you register a new number
- **hide account in system** — removes Xgram from android's system accounts list and stops creating it; contacts are not synced to the phone book while it is on. off by default - *inspired by Nagram*
- **chat preview buttons** — open chat and close buttons in the press-and-hold chat preview menu
- **adblock & content filtering** — hide sponsored messages, proxy sponsor chat and business bot banner
- **regex filters** — regex rules spoiler or hide messages, including inline buttons, or cut matched fragments out of message text and captions (text cleaner), under "hide the clutter"; named rules with pattern validation and a live test on sample text; in hide mode the chat list preview shows the last unfiltered message instead of a blank one, and hidden posts no longer keep the chat unread
- **hide last message preview** — chat list previews show under a spoiler

### unlocks & restrictions

- **device spoof** — custom device name (or a random pick from 16 phone presets per launch), system and app version, hidden time zone and install source
- **screenshots anywhere** — disable FLAG_SECURE in protected windows, secret chats, expiring media and protected stories
- **call reports stay local** — call problem reports and log files are never uploaded to Telegram
- **muted is muted** — mentions and replies in muted groups and channels stop notifying
- **no contacts block** — hide the "Your contacts on Telegram" row under a short chat list
- **no accidental swipes** — a sideways swipe on a chat can't archive, mute, pin, delete or read it anymore
- **no popular apps** — the Popular apps list in search stays hidden and never loads
- **clean channel bar** — hide the search, direct messages and info buttons on the channel bottom bar
- **gallery camera on tap** — opening the attach gallery neither starts the camera nor asks for its permission
- **translate bar off** — the translate panel above foreign-language chats hides; translate stays in the message menu
- **swipe back everywhere on profiles** — photos and media tabs swipe back like the rest of the profile
- **plain paste & mention by id** — paste text without added formatting, and turn @userid into a real mention for people the app has seen
- **text direction tools** — right-to-left, left-to-right and desktop-style unicode control characters in the message text menu
- **sticker size** — scale chat stickers from 50% to 200%; animated emoji and dice keep stock size
- **my messages** — a group menu item that searches the group for everything you sent
- **no third-party analytics** — read-metrics, premium-promo and camera model reporting never leave the phone; the only outbound reports are crash and diagnostic reports sent to the developer's **own** GitHub repo (CheginiSoroush/Xgram issues) and wiped twice daily — no third-party service ever sees them; the **Analysis** screen (settings → About) shows the same self-check live on the device, with copy/share and a manual send
- **captions stay put** — removing or reordering photos never moves captions to the new first photo
- **emulator checks bypass** — the emulator detectors report a real phone, so emulator-specific behavior never kicks in
- **protected chats** — one switch: forward, copy, select text and save media from private channels and chats where telegram forbids it, including albums, with background bulk download
- **protected content** — save any story or auto-save viewed ones, forward without the "Forwarded from" header, re-send saved view-once media
- **quote protected posts** into another chat as a bold title and blockquote
- **share button action** — the round button next to channel posts can forward, save, edit, delete, translate, copy or show details
- **local reactions** — up to 3 reactions on a message without premium: the server keeps only the newest one, the older ones stay on this device and nobody else sees them, toggle under local premium
- **local unlocks** — premium ui and limits on the client, premium custom emoji without premium, local names (name, username, photo, bio, badges, emoji status) visible only to you, with export and import
- **local message edit** — full-screen editor with a live bubble preview, resettable anytime
- **official-app emulation** — purchases and premium checkout without official-app blocks
- **wallet for everyone** — the gram wallet entry is always available
- **raised limits** — pins, favorite stickers and gifs kept locally past the server cap, and folders

### translation & ai

- **whole-chat translation without premium** via google, deepl, bing, azure, mymemory or any openai-compatible llm. auto-translate per chat with exceptions
- **translate before sending** — in the send preview, as you send, and drafts from the input menu
- **llm translation with conversation context**, auto-detected endpoints, models picked from the provider list
- **ai providers as cards** — any number of gemini, openai, groq, openrouter, cloudflare or custom openai-compatible endpoints. choose which one serves chat and voice
- **ai by task** — voice-to-text, ai editor and summaries each get their own provider and model; the editor and summaries each get a temperature knob
- **ai compose & tools** — the stock ai editor (styles, translate, fix, emojis) on your own endpoint
- **free voice transcription** via groq whisper, gemini flash, openai or cloudflare ai
- **offline voice transcription** — vosk runs fully on-device: pick a language (en, fa, ru, uk, tr, es, it, ja, zh or ar) in Settings → Xgram → AI → voice, the recognition engine (~3.5 MB per abi) ships inside the APK and the model for the chosen language (14–144 MB) downloads once with a progress bar, then transcribes voice messages without any provider, key or network
- **insecure endpoints opt-in** — plain-http providers (e.g. ollama on your lan) work behind an explicit toggle. secure by default

### appearance & customization

- **what's new** — a settings page under the header with the last 12 releases from the changelog in your language. settings added in the current release cycle get a `new` pill on the right, on their rows and on the group they sit in
- **hide fab** — hide chat-list buttons with a separate toggle, keep your chosen actions
- **ios-style design** — compact bottom bar, compact header pill with adjustable avatar placement, ios input bar, taller chat list rows, message menu as a card over a blurred chat, unread counter on the header back button; header, chat list, input bar and message menu are on by default for new installs - *inspired by iOs_pop_up (Gabiitha)*
- **liquid glass controls** — live preview, separate ios bottom-bar transparency, and a reset for glass settings - *inspired by LiquidGram and Easygram*
- **ios glass details** — a brief highlight on the selected tab, denser glass behind message actions, and a soft blur under the chat header
- **glass message menu & header blur styles** — the message menu and chat header sit on the glass background, with a three-way header blur style (default, progressive multi-level blur, fade; api 31+) and an optional gooey avatar effect
- **ios profile** — header colored from the avatar when no profile color is set (auto, vivid, dark, muted palettes), tinted page and cards, round action buttons with labels underneath, equalizer in the music pill and an avatar pulse to the beat, gifts in draggable floating bubbles - *inspired by iOS Profile V2 (@nufxa)*
- **ios message menu gestures** — open the ios-style message menu on long press, with selection moved to a Select item, and slide your finger to an action - *inspired by iOS Message Menu (@nufxa)*
- **themes & chrome** — standalone amoled, material 3 colors for monet themes, liquid-glass refraction, tint and blur strength, avatar corner radius, action button colors, chat input text size, optional font scaling for messages
- **signature default themes** — new installs start on the xgram day and night pair: fixed palettes (light day f2f4f8, navy night 0d1420 with 151f2b bubbles), accent 229af0 and blue outgoing bubbles that ignore the device wallpaper, both also in the theme picker
- **signature theme families** — five more fixed-palette day/night pairs in the theme picker, all amoled nights with pure black backgrounds and accent chat bubbles that ignore the wallpaper: violet (the classic #7C4DFF purple from release.6), emerald, rose, gold and cyan
- **chat blur on slower phones** — allow the blurred chat header and panels Telegram keeps off on slow devices
- adjustable backdrop blur behind message menus - *inspired by NagramXF*
- **glass glare** — disabled, default or solid outline
- **chat headers** — live preview, choice of centered titles, auto marquee for long names
- **bottom tabs** — dedicated editor with a live chat-list preview, Telegram, Material 3, iOS and floating pill styles, draggable tabs including Plugins, Saved Messages and Archive shortcuts, optional separate search, a start tab, and controls for width, lift, labels, badges, profile avatar, fade and scrolling
- **profile swipe** — disable swipe-up on profile to open the account menu, long press still works
- **floating pill bottom bar** — the active tab stretches into a pill with icon and label in one row, the rest show icons only; replaces the material 3, ios and compact bar looks, off by default
- **system folders** — administrator, bots, unread, groups and channels tabs in the folder bar, each switchable on this device
- **pill stack** — interactive status pills in the chats search bar
- **recent chats** — popup, side panel or full page with tabs, search and a history limit
- **feed** — all subscribed channels in one chat-style timeline with folder filter, custom per-account categories, optional wide posts and unread tab counter, newest on top, off by default - *categories and feed controls inspired by [exteraGram](https://github.com/exteraSquad/exteraGram)*
- **material 3 music player** — full-screen player with cover-based colors, wavy seek bar, queue, synced lyrics and mini player
- **online dots** — hide, color-code, or show on sender avatars in groups
- **clown avatars** — blocked users show 🤡 (or 💩 / 💀). users who blocked you are guessed from a missing photo and last seen, so it can be wrong
- **messages appearance** — hide reply background, custom reply colors, show spoilers directly, forum topics as material 3 cards, snowflakes over the chat
- **wide channel posts** — posts and albums stretch to chat width with adjustable side padding - *inspired by [exteraless](https://github.com/exteraless/exteraless)*
- **tablet mode** — force tablet layout on or off, or follow screen size
- **settings screen** — accent-colored row icons, ios-style root page where every category carries a tinted rounded icon plate, compact rows without descriptions, reorder and hide rows, hide the accounts list, custom my profile rows, downloads button mode, full-screen app icon picker with sections and a live preview, launch splash that follows the chosen icon, clock format independent of telegram language
- **sensible defaults** — fresh installs start with the ios look, tinted settings icons and many quality-of-life options already on: seconds in timestamps, colored presence dots, infinite folder swipe, remembered folder, shorter swipes, hidden premium upsells and one-time hints, zalgo filter, no call rating prompts, bell and add-to-folder in the chat menu, the full ios profile page (avatar backdrop, tinted page, round actions, lowercase labels, equalizer pill, avatar pulse, gift bubbles), the solar icon pack, the xgram notification icon, centered titles everywhere, unified round avatars, no settings dividers, chat blur, tab indicator stroke, hidden archive row, unread chats first, archive title override, bot-token sign-in and the feed on
- **menu shortcuts** — clear cache and restart in the chats menu, restart and plugin settings in the side menu
- **disable vibration** across the app, calls and notifications
- **sticker shape** — crop stickers in chat to default, rounded or message-bubble corners
- **message appearance preview** — one sample chat updates as you tune bubbles, stickers, input text, and time counters from three tabs
- **message time size** — slider for the size of the time, views and forwards in message bubbles, 10 to 18, default 12
- **convenient link copying** — copy links to settings as `t.me/xgramSettings` links that are easy to share, off by default

### profile & identity

- **developer badges** in chat headers and profiles
- **mutual contact icon** left of the avatar
- **estimated registration date & dc** in profiles
- **cleanup** — delete profile photos (all or selected), delete your own messages in any chat, remove all your reactions in a chat or channel, its comments included
- **identity tools** — open a chat by numeric id
- **bot accounts stay in sync** — bot tokens keep receiving new messages after long offline gaps

### messages & sending

- **no forward limit** — "forward all messages" in the chat menu sends the whole chat or topic in batches of 100, oldest first, to any chats you pick. chats and shared media get "select all" in the selection menu for everything already loaded (up to 100 messages in a chat). idea and credit: [@zwylair](https://t.me/zwylair) and his NoForwardLimit plugin
- **auto-forward rules** — forward new messages others send in one chat to another by rules you set, every message or only ones with media; forwards from any of your accounts never loop back and at most 20 go out a minute. managed under Settings → Xgram → chats and messages - *inspired by HushTelegram*
- **round videos** — send from the gallery, zoom slider with presets, pinch zoom, exposure with AE lock, up to 720p with 60 fps and video bitrate up to 2 Mbps or an auto mode that keeps a full minute under the round size limit. 512p stays round, 720p is sent as regular video
- **send as sticker** — long-press send on photos to send 512 px stickers
- **confirm before sending** voice, video messages, stickers and gifs, keep screen on while recording
- **voice enhance** — automatic gain on recorded voice messages, with platform noise suppression when rnnoise is off
- **typing status spoof** — fake typing, recording or uploading in any chat
- **input actions** — link preview toggle, find & replace and attachment picker in the input menu
- **link previews** — never generate or send them, or send the preview's media straight from its menu
- **message menu** — message details and json, hide a message until you leave the chat, copy photo
- **export chat** as json or html with media, including voice and video messages
- **bookmarks** — up to 500 per chat, star next to the time, tap to jump to the message
- **silent broadcast bell** — moved out of the input into the chat menu
- **reactions** — hide them, disable setting them, hide chat-list badges, mark read instantly
- **chat menu** — privacy and local-data actions grouped under xgram, with its own order section
- **quick admin shortcuts** — a permissions / administrators / members / recent actions row in the chat header menu for admins, owners and channel creators, off by default on existing installs
- **text & input fixes** — better url parsing, separator after mention, keyboard stays up when scrolling a chat with a draft
- **long-press to close the pinned panel** — until a new pin, or always in this chat
- **return after a pinned jump** — the down button takes you back to where you were reading after jumping to a pinned message
- **no confirmation for links** — external links open without the "Open link" dialog
- **zalgo filter** — strips stacked combining marks (glitch text) from message text and captions, under chats and messages, formatting; the original message is not changed

### media, camera & player

- **save what you see** — background downloads with progress and cancel, download button for selected files in chats, profile media and search: the selection goes into a queue that downloads and saves one file at a time under a progress notification with pause, resume and cancel; the queue survives closing the app, a locked screen and process death and picks up where it stopped, "save to downloads" for voice messages, file-size badge on photos, date in saved file names
- outgoing media shows conversion percentage while processing and byte progress during upload - *inspired by NagramXTurbo (@temporaryna)*
- **photos, gifs & stickers** — hd photos at q87 without double compression, small gifs in bubbles, whole sticker or emoji pack as zip
- **square camera tile** — the attach gallery camera takes one cell
- **attach menu hiding** — hide the camera preview tile, the record button or any attach tab (gallery, camera, files, poll, location and more) from the attach menu, chosen in camera and sound settings
- **camera, player & gestures** — mirrored front camera, original-quality video playback, tap-to-fullscreen gifs, music sleep timer, halved swipe distances, no pull-down-to-stories
- **rear lens first** — the attachment camera always opens on the rear lens
- **wide-angle camera start** — the round camera can open on the widest rear lens (lowest focal length wins when several lenses match), and the round recorder can keep your zoom after releasing the slider instead of resetting to 1x

### chat list & folders

- **chat list sections** — rounded material 3 cards with adjustable side margins, separate pinned chats - *inspired by Modular Sections (@RnPlugins)*
- **local folders** once the server limit is reached, folder icon picker, the list opens on the folder you used last
- **add to folder from any folder** — the chat selection menu offers "add to folder" inside folders too, so a chat moves between folders without the All chats tab; on by default
- **add to folder from the chat menu** — the three-dot menu inside a chat offers "add to folder", so a freshly opened chat goes straight into a folder; on by default
- **unread chats first** — unread chats, muted ones too, go above read ones in every folder; pinned chats stay on top; an optional toggle sorts the unread ones by name
- **tap avatar** to open the profile from the chat list
- **keep three-dot menu** — keep the chats menu button when the side menu is on

### notifications & calls

- **unifiedpush** notifications without google play
- **background service** — optional always-on connection for on-time notifications, at a battery cost
- **silence non-contacts** — notifications from people outside your contacts come without sound or vibration; bots, service chats and login codes keep their sound - *inspired by HushTelegram*
- **volume-key unmute** — pressing volume up inside a muted chat offers to unmute its notifications, and the same keys can give sound back to muted videos
- **test server sign-in** — the login screen's Test Backend box accepts 999 test numbers when enabled, so an account can sign in on Telegram's test servers, kept apart from other accounts - *inspired by HushTelegram*
- **bot token sign-in** — a Sign in with a bot token button on the login screen signs an account in as a bot made with @BotFather, without older history, contacts or stickers - *inspired by HushTelegram*
- **free proxies** — a public MTProto proxy list is downloaded and timed every 6 hours, keeping the 10 fastest in the proxy list; Telegram connects through them unless a proxy of your own is in use, and the login screen always shows the proxy button - *inspired by HushTelegram*
- **proxy in the chat list menu** — the Proxy row stays in the chat list menu even when no proxy is on and Telegram is not blocked - *inspired by HushTelegram*
- **notification fixes** — topic settings stay scoped to their topic, in-app vibration switch takes effect, next and previous for voice messages in the media session
- **calls** — rotate the call screen, keep the screen on by ignoring the proximity sensor
- **no call debug logs** — call debugging logs are never collected or uploaded; on by default
- **audio** — fix playback stuck on pause (miui and some dsps), no preloading or auto-play of the next track or voice message, remembered playback position for short videos and audio

### proxy, plugins & performance

- **experimental proxy page** — ping all and delete failed proxies, proxy list menu with copy and share all links, save a proxy without connecting, custom proxy link sheet with status check, aggressive rotation, all off by default
  - **websocket tunnel** — connect through Telegram Web endpoints, no third-party servers; excluded from settings backups - *inspired by [tg-ws-proxy](https://github.com/Flowseal/tg-ws-proxy) (@Flowseal) and [NimarkoGram](https://github.com/Ettacent/NimarkoGram)*
  - **V2Ray-style servers** — route Telegram through your own VMess, VLESS, Trojan or Shadowsocks server by a proxy that runs inside the app; servers are added from vmess://, vless://, trojan:// and ss:// links, tested, switched and shared under Settings → Xgram → proxy, and the whole thing runs without a second app. off by default - *inspired by HushTelegram*
  - **proxy subscriptions (opt-in)** — off by default; when you turn them on, free MTProto proxies and V2Ray configs are collected from public third-party GitHub subscription lists (fetched via GitHub/jsDelivr mirrors) every 4 hours, pinged automatically and sorted fastest-first in Settings → Xgram → proxy → subscription list; tapping a row connects through it in one tap; servers that skip TLS certificate checks (allowInsecure) are never taken from shared feeds — manual servers keep that flag
  - **block direct connections** — extra requests go only through your SOCKS5 proxy
- **plugin market** — themed catalog with filters, version badges, authors and tags and a dedicated page
- **release bot autostart** — after the first sign-in the app opens the @xgramci_bot chat and sends /start on its own, so release notes and APK drops reach you without hunting for the channel; turn it off in Settings → Xgram → updates
- **osmdroid map view** — pure-java openstreetmap renderer replacing maplibre, about 12 MB less native code
- **faster cold start**, locale caching and a smaller apk without android auto
- **adaptive faster uploads** — adjusts the number of parallel upload requests based on how quickly the server acknowledges file parts
- **memory** — image caches freed shortly after minimize, closed chats and photo viewers no longer leak through the emoji panel
- **highest refresh rate** — keep the screen at its highest refresh rate - *inspired by Graniton*
- **system emoji** — draw emoji with the system font
- **quiet voice messages when locked** — headset, car or lock screen controls cannot start voice or round messages on a locked phone - *inspired by HushTelegram*
- **cache management** — stock storage chart per category, every category opens: archives, saved media browser, or a clear sheet
- **stability & ui fixes** — interrupted theme switches recover, rtl truncation in the header
- **push notifications** in optimized builds

### debloat & premium noise

- **profile & gifts** — hide story, gift and live stream buttons, gift entries, the gift ring and gifts tab, and similar channels
- **premium noise** — hide premium and verified badges, stars rating, collectible styling, animated pattern icons and upsells
- **banners & prompts** — hide gift auctions, cache cleanup card, psa promo chats, similar-channels card; disable the post-call rating and permission prompts on start
- **hide channel share button**
- **hide recent and frequent chats** from the app icon long-press menu
- **hide story avatars** — tapping an avatar opens the profile instead of stories

## docs

- [release notes](changelogs/) — released changes
- [removed features](docs/removed.md) — what was dropped and why
