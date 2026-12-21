import { kb, esc } from './api'

export const CHANNEL = process.env.CHANNEL_ID || '@Xgram_hub'
export const CHANNEL_LINK = `https://t.me/${CHANNEL.replace('@', '')}`
export const REPO_PAGE = 'https://github.com/CheginiSoroush/Xgram'
export const BOT_HANDLE = (process.env.BOT_HANDLE || 'xgramci_bot').replace('@', '')
export const BOT_LINK = `https://t.me/${BOT_HANDLE}`
/** Coffee tiers — paid with Telegram Stars, no external website needed. */
export const COFFEE_TIERS = [
  { stars: 100, title: '☕ 1 Coffee', label: '☕ 1 coffee' },
  { stars: 250, title: '☕☕ 2 Coffees', label: '☕☕ 2 coffees' },
  { stars: 500, title: '☕☕☕ 5 Coffees', label: '☕☕☕ 5 coffees' },
]

const CHAT_ROW = [{ text: '⬇️ Download', callback_data: 'menu:download' }, { text: '✨ Features', callback_data: 'menu:features' }]
const CHAT_ROW2 = [{ text: '🆕 Updates', callback_data: 'menu:updates' }, { text: '❓ FAQ', callback_data: 'menu:faq' }]
const CHAT_ROW3 = [{ text: '📣 Channel', url: CHANNEL_LINK }, { text: 'ℹ️ About', callback_data: 'menu:about' }]
const CHAT_ROW4 = [{ text: '☕ Support', callback_data: 'menu:support' }, { text: '🧭 Help', callback_data: 'menu:help' }]

export const menuKb = kb([CHAT_ROW, CHAT_ROW2, CHAT_ROW3, CHAT_ROW4])
export const gateKb = kb([[{ text: `📣 Join ${CHANNEL}`, url: CHANNEL_LINK }], [{ text: '✅ I joined', callback_data: 'gate:check' }]])

export const WELCOME = `👋 Welcome to the Xgram bot!

Xgram is an independent, professional Telegram client — no ads and noise, no premium nags, full control over your chats, privacy and speed.

<b>What this bot does</b>
 • Walks you through the app and its settings
 • Brings every new release with full release notes
 • Answers frequently asked questions
 • Passes your feedback straight to the team

Tap one of the buttons below or send /help anytime.`

export const JOINED_FIRST = `✅ Thanks for joining!

Everything is ready. Send /help to see everything the bot can do and /download to grab the latest build.`

export const GATE = `🔒 One step left

This bot is connected to the Xgram channel — new drops, changelogs and download links land there first.

Join ${CHANNEL} first, then hit the button below and I will let you through.`

export const STILL_NOT_JOINED = `I still cannot see you in the channel 🤔

Tap 📣 Join ${CHANNEL} first, then tap ✅ I joined and I will check again.`

export const REMINDER = `👋 Hi there!

You started the Xgram bot but have not joined ${CHANNEL} yet. New drops, changelogs and download links land there first — do not miss the next one.`

export const HELP = `🧭 Xgram bot — help

<b>Commands</b>
 • /start — main menu
 • /features — what Xgram adds to Telegram
 • /download — latest APK links
 • /updates — latest release notes
 • /faq — frequently asked questions
 • /channel — open the Xgram channel
 • /support — support the project (Telegram Stars)
 • /feedback &lt;text&gt; — message the team
 • /about — about the app

<b>Quick app tips</b>
 • All Xgram settings live in Settings → Xgram
 • Long-press any chat or message to see the extra actions
 • The message text menu has translation, text cleanup and direction tools
 • Bot-token login, test servers and free proxies are on the login screen and in Settings → Xgram → Proxy

<b>Feedback</b>
 • Anything you type here goes straight to the team.`

export const FEATURES = `✨ Xgram highlights

<b>Chats</b>
 • Sortable message menu, chat menu and swipe actions
 • Built-in translator, regex filters and text cleanup
 • Captions survive album photo edits
 • Sticker size from 50% to 200%, text direction tools, easy paste and mention-by-ID
 • Search only your own messages in a group, hideable translate bar

<b>Chat list</b>
 • Local folders with no server limit, add to folder from anywhere
 • Unread-first chats, chat list sections, profile opens on avatar tap
 • No accidental swipes, no contacts-on-Telegram block

<b>Privacy</b>
 • Screenshots allowed everywhere, anti-delete for removed messages
 • Ghost mode, silent notifications for non-contacts, no analytics, no call debug logs
 • Emulator integrity check bypass

<b>Proxy and network</b>
 • Free proxy list that keeps 10 fast proxies
 • WebSocket tunnel and V2Ray-style VMess/VLESS/Trojan/SS servers in-app
 • Proxy test page with ping-all and rotation

<b>Declutter</b>
 • Hide premium clutter, banners, channel bar buttons, popular apps and AI features
 • Welcome stickers and intros off, corners off

<b>Media</b>
 • HD photos, square camera tile, customizable attach menu, rear lens first
 • osmdroid maps instead of maplibre, smaller APK, faster start

<b>Accounts</b>
 • Bot-token login, login on Telegram test servers
 • Unlimited local folders and pinned chats

Full list: ${REPO_PAGE} → FEATURES.md`

export const FAQ = `❓ Frequently asked questions

<b>What is Xgram?</b>
An independent Telegram client for Android with extra privacy, chat and speed features on top of the official app.

<b>Is my account safe?</b>
The app talks straight to Telegram servers — no middle servers, no analytics, no call log uploads. Source is open: ${REPO_PAGE}

<b>How do I update?</b>
When a new drop ships, the bot posts the changelog and download links in ${CHANNEL}. /download works anytime. In-app: Settings → Xgram → Check updates.

<b>Is joining the channel required?</b>
The bot works best for channel members — changelogs and download links land there first. Not joining just means you miss the announcements.

<b>A feature is missing or broken?</b>
Send feedback right here (plain text is fine) or use /feedback &lt;text&gt;. It goes straight to the team.

<b>Where are all the settings?</b>
Settings → Xgram. The full list is documented in FEATURES.md on GitHub.`

export const ABOUT = `ℹ️ About Xgram

Xgram is an open-source, independent Telegram client for Android.

 • Source: ${REPO_PAGE}
 • Releases and news: ${CHANNEL}
 • In-app settings: Settings → Xgram
 • Feature list: FEATURES.md in the repo

No ads, no premium nags, no telemetry. Your chats stay between you and Telegram.`

export function supportText(card?: string) {
  return `☕ Support Xgram

Xgram is free, open-source and built by one developer — no ads, no trackers, no paid features.

You can support it right here in Telegram with <b>Stars</b> — no website, no account, no middleman:
 • Tap a ☕ button below
 • Confirm the payment in this chat
 • Done — the whole amount goes into development

Every coffee becomes faster fixes, new features and regular updates.

${card ? `💳 Prefer a direct transfer?
Card number: <code>${esc(card)}</code>

` : ''}Even a single coffee means a lot. ❤️`
}

export const PAYMENT_THANKS = (stars: number) => `❤️ Thank you for the coffee!

Your ${stars} ⭐ went straight into Xgram development. New features, fixes and updates are on the way.`

export const FEEDBACK_HINT = `💬 Just type your message right here — plain text is fine.

It goes straight to the team, and you will get a reply as soon as possible.`

export const FEEDBACK_OK = '✅ Your message reached the team. Thanks!'

export const ADMIN_HELP = `🛠 Admin commands
 • /stats — user counters
 • /broadcast &lt;text&gt; — send to all members
 • /remind — run the membership reminder sweep now
 • /post &lt;text&gt; — publish an update post to the channel
 • /release — publish the latest GitHub release to the channel
 • /apk — post the latest release APK download links to the channel
 • /preview — same post, but only to you
 • /setcard &lt;number|off&gt; — set or remove the card shown in /support
 • /payments — recent Stars payments
 • /refund &lt;charge id&gt; — refund a payment

Anything you type here counts as feedback — start with / to run a command.`

export const NOT_ADMIN = '🚫 This command is for bot admins only.'
export const ADMIN_CLAIMED = (id: number) => `🛠 You are now a bot admin (id ${id}).\n\n${ADMIN_HELP}`
