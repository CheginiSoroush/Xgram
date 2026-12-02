import { kb } from './api'

export const CHANNEL = process.env.CHANNEL_ID || '@Xgram_hub'
export const CHANNEL_LINK = `https://t.me/${CHANNEL.replace('@', '')}`
export const REPO_PAGE = 'https://github.com/CheginiSoroush/Xgram'

const CHAT_ROW = [{ text: '⬇️ Download', callback_data: 'menu:download' }, { text: '✨ Features', callback_data: 'menu:features' }]
const CHAT_ROW2 = [{ text: '🆕 Updates', callback_data: 'menu:updates' }, { text: '❓ FAQ', callback_data: 'menu:faq' }]
const CHAT_ROW3 = [{ text: '📣 Channel', url: CHANNEL_LINK }, { text: 'ℹ️ About', callback_data: 'menu:about' }]
const CHAT_ROW4 = [{ text: '🧭 Help', callback_data: 'menu:help' }]

export const menuKb = kb([CHAT_ROW, CHAT_ROW2, CHAT_ROW3, CHAT_ROW4])
export const gateKb = kb([[{ text: `📣 Join ${CHANNEL}`, url: CHANNEL_LINK }], [{ text: "✅ I've joined", callback_data: 'gate:check' }]])

export const WELCOME = `👋 Welcome to the Xgram bot!

Xgram is an independent power-user Telegram client — no ads noise, no premium nagging, full control over chats, privacy and performance.

<b>What this bot does</b>
 • guides you through the app and its settings
 • brings you every new release with full notes
 • answers common questions
 • relays your feedback to the team

Pick a button below or type /help at any time.`

export const JOINED_FIRST = `✅ Thanks for joining!

You are all set. Type /help to see everything the bot can do, or /download to grab the latest build.`

export const GATE = `🔒 One step left

This bot is tied to the Xgram channel — releases, detailed update notes and the APK files land there first.

Join ${CHANNEL}, then tap the button below and I'll let you in.`

export const STILL_NOT_JOINED = `Still not seeing you in the channel 🤔

Tap 📣 Join ${CHANNEL} first, then hit ✅ I've joined and I'll check again.`

export const REMINDER = `👋 Friendly ping

You started the Xgram bot but haven't joined ${CHANNEL} yet. New builds, detailed update notes and the APK files land there first — don't miss the next release.`

export const HELP = `🧭 Xgram bot — guide

<b>Commands</b>
 • /start — main menu
 • /features — what Xgram adds over stock Telegram
 • /download — latest APK links
 • /updates — latest release notes
 • /faq — common questions
 • /channel — open the Xgram channel
 • /feedback &lt;text&gt; — send a message to the team
 • /about — about the app

<b>Quick app tips</b>
 • every Xgram setting lives in Settings → Xgram
 • long-press a chat or a message to find the extra actions
 • the message text menu carries translation, text cleaner and text direction tools
 • your bot token sign-in, test servers and free proxies are on the login screen and in Settings → Xgram → proxy

<b>Feedback</b>
 • send any text here and it reaches the team directly.`

export const FEATURES = `✨ Xgram feature highlights

<b>Chats</b>
 • message menu, chat menu and swipe actions you can reorder
 • in-app translator, regex filters and text cleaner
 • keep captions on their photos when editing an album
 • sticker size from 50% to 200%, text direction tools, plain paste and mention-by-id
 • search only your own messages in a group, hide the translate bar

<b>Chat list</b>
 • local folders without server limits, add-to-folder from anywhere
 • unread chats first, chat list sections, avatar tap opens the profile
 • no accidental swipes, no contacts-on-Telegram block

<b>Privacy</b>
 • allow screenshots everywhere, anti-recall of deleted messages
 • ghost mode, silent non-contact notifications, no analytics and no call debug logs
 • emulator checks bypassed

<b>Proxy &amp; network</b>
 • free proxy list that keeps the 10 fastest proxies
 • websocket tunnel and V2Ray-style VMess/VLESS/Trojan/SS servers built in
 • experimental proxy page with ping-all and rotation

<b>Debloat</b>
 • hide premium noise, banners, channel bar buttons, popular apps, AI features
 • intro and greeting stickers off, rounding off

<b>Media</b>
 • hd photos, square camera tile, attach menu customization, rear lens first
 • osmdroid maps instead of maplibre, smaller apk, faster cold start

<b>Accounts</b>
 • sign in with a bot token, sign in on Telegram test servers
 • unlimited local folders and pinned chats

Full list: ${REPO_PAGE} → FEATURES.md`

export const FAQ = `❓ FAQ

<b>What is Xgram?</b>
An independent Telegram client for Android with extra privacy, chat and performance features layered on top of the official base.

<b>Is it safe to use my account?</b>
The app talks straight to Telegram's servers — no middle server, no analytics, no call debug uploads. Source is public: ${REPO_PAGE}

<b>How do I update?</b>
When a new build ships, the bot posts it in ${CHANNEL} with the APK attached. /download works any time. In-app: Settings → Xgram → check for updates.

<b>Do I have to join the channel?</b>
The bot works best for channel members — releases, notes and APK drops land there first. Not joining only means you miss the announcements.

<b>A feature is missing or broken?</b>
Send your feedback here (plain text is enough) or use /feedback &lt;text&gt;. It reaches the team directly.

<b>Where are all the settings?</b>
Settings → Xgram. The full list is documented in FEATURES.md on GitHub.`

export const ABOUT = `ℹ️ About Xgram

Xgram is an independent, open-source Telegram client for Android.

 • source: ${REPO_PAGE}
 • releases &amp; news: ${CHANNEL}
 • in-app settings: Settings → Xgram
 • feature list: FEATURES.md in the repo

No ads, no premium nagging, no telemetry. Your chats stay between you and Telegram.`

export const FEEDBACK_OK = '✅ Your message reached the team. Thanks!'

export const ADMIN_HELP = `🛠 Admin commands
 • /stats — user counters
 • /broadcast &lt;text&gt; — send to every member
 • /remind — run the join-reminder sweep now
 • /post &lt;text&gt; — post an update to the channel
 • /release — post the latest GitHub release to the channel
 • /apk — upload the latest release APK files to the channel
 • /preview — same post, but only to you

Plain text you send here is treated as feedback relay — prefix with / to run a command.`

export const NOT_ADMIN = '🚫 This command is for bot admins only.'
export const ADMIN_CLAIMED = (id: number) => `🛠 You are now the bot admin (id ${id}).\n\n${ADMIN_HELP}`
