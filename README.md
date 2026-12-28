<p align="center">
  <img src="assets/banner.svg" width="100%" alt="Xgram" />
</p>

<p align="center">
  <a href="https://github.com/CheginiSoroush/Xgram/releases/latest"><img src="https://img.shields.io/github/v/release/CheginiSoroush/Xgram?style=flat-square&color=8B5CF6&label=release" alt="release"/></a>
  <img src="https://img.shields.io/badge/platform-Android%20arm64-170B2E?style=flat-square" alt="platform"/>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-8B5CF6?style=flat-square" alt="license"/></a>
  <a href="https://t.me/Xgram_hub"><img src="https://img.shields.io/badge/telegram-%40Xgram__hub-8B5CF6?style=flat-square" alt="channel"/></a>
  <a href="https://github.com/CheginiSoroush/Xgram/stargazers"><img src="https://img.shields.io/github/stars/CheginiSoroush/Xgram?style=flat-square&color=8B5CF6" alt="stars"/></a>
</p>

<p align="center"><b>English</b> · <a href="#فارسی">فارسی</a></p>

**Xgram** is an independent Telegram client for Android, privacy-first and deeply customizable — built as a patchset on top of the official [Telegram for Android](https://github.com/TelegramMessenger/Telegram-Android) source. Everything it adds lives under **Settings → Xgram**.

- **[website](https://cheginisoroush.github.io/Xgram/)** · **[download](https://github.com/CheginiSoroush/Xgram/releases/latest)** · **[channel](https://t.me/Xgram_hub)** · **[release bot](https://t.me/xgramci_bot)**

---

## highlights

| area | what you get |
| --- | --- |
| [privacy & protection](FEATURES.md#privacy--protection) | ghost mode, deleted messages and edit history kept locally, presence logger, read time, no third-party analytics (crash & diagnostic reports go only to the dev's own GitHub repo) |
| [unlocks & restrictions](FEATURES.md#unlocks--restrictions) | copy, save and forward from protected chats, screenshots anywhere, device spoof, local premium ui |
| [translation & ai](FEATURES.md#translation--ai) | whole-chat translation via google, deepl or your own llm, cloud and offline (vosk) voice transcription, ai per task |
| [appearance & customization](FEATURES.md#appearance--customization) | ios-style design, liquid glass, glass menus and header blur styles, signature themes, bottom tab editor, channel feed, material 3 player |
| [messages & sending](FEATURES.md#messages--sending) | forward all messages, auto-forward rules, bookmarks, export chat, quick admin shortcuts, 720p round videos |
| [media & downloads](FEATURES.md#media-camera--player) | batch download queue that survives app close, lock screen and process death, hd photos, wide-angle camera start |
| [chat list & folders](FEATURES.md#chat-list--folders) | local folders beyond the server limit, unread chats first |
| [notifications & calls](FEATURES.md#notifications--calls) | unifiedpush without google play, background service, silence non-contacts, volume-key unmute |
| [proxy, plugins & performance](FEATURES.md#proxy-plugins--performance) | built-in v2ray (vmess, vless, trojan, ss), websocket tunnel, proxy subscriptions (opt-in, off by default), plugin market |
| [debloat & premium noise](FEATURES.md#debloat--premium-noise) | hide gifts, premium badges, upsells, banners and prompts |

recently added (full details in [FEATURES.md](FEATURES.md)):

- **offline voice-to-text (vosk)** — voice notes transcribed on-device, no internet, fully private
- **quick admin shortcuts** — delete, ban, mute or pin with a single tap
- **glass ui with progressive blur** — layered frosted-glass effect
- **camera upgrades** — rear lens first, square viewfinder tile, hd photos
- **unmute muted chats in one tap**

the complete list — 100+ features — is in [FEATURES.md](FEATURES.md).

## download

signed apks are on the [releases](https://github.com/CheginiSoroush/Xgram/releases/latest) page:

| file | what it is |
| --- | --- |
| `xgram-arm64-*.apk` | the app |
| `xgram-plugins-arm64-*.apk` | the app with the plugin market bundled |

the app checks for new releases in-app and the [@xgramci_bot](https://t.me/xgramci_bot) posts every build to the [channel](https://t.me/Xgram_hub) with changelog and apks.

## plugins

plugins are javascript files running in a sandboxed quickjs runtime with explicit permission grants. install from the in-app **plugin market** or write your own:

- [plugin sdk & docs](sdk/docs/README.md) — api, grants and authoring
- [bundled catalog](plugins/catalog.json) — what ships with the market
- typings: `@xgram/plugin-types` · cli: `@xgram/cli`

## build

```sh
git clone https://github.com/CheginiSoroush/Xgram.git xgram
cd xgram
bun install
bun run setup
```

the build guide lives on the [website](https://cheginisoroush.github.io/Xgram/).

## credits & license

built on the open-source [telegram for android](https://github.com/TelegramMessenger/Telegram-Android) client (GPL-2.0-or-later); thanks to the forks credited next to each feature in [FEATURES.md](FEATURES.md). the patchset and fork code are released under the [MIT license](LICENSE); the telegram name and branding belong to their owners. **xgram is not affiliated with telegram.**

---

<a id="فارسی"></a>

<div dir="rtl">

<p align="center"><a href="#readme">English</a> · <b>فارسی</b></p>

# اکس‌گرام

کلاینت مستقل تلگرام برای اندروید — با تمرکز روی حریم خصوصی و شخصی‌سازی عمیق. ساخته‌شده روی سورس رسمی [تلگرام اندروید](https://github.com/TelegramMessenger/Telegram-Android) و همه‌ی امکاناتش زیر **تنظیمات ← Xgram** قرار داره.

**[دانلود آخرین نسخه](https://github.com/CheginiSoroush/Xgram/releases/latest)** · **[کانال تلگرام](https://t.me/Xgram_hub)** · **[بات اطلاع‌رسانی](https://t.me/xgramci_bot)** · **[وب‌سایت](https://cheginisoroush.github.io/Xgram/)**

## امکانات برجسته

| بخش | چیزی که می‌گیری |
| --- | --- |
| [حریم خصوصی](FEATURES.md#privacy--protection) | حالت شبح، پیام‌های حذف‌شده و تاریخچه‌ی ویرایش‌ها حفظ می‌شن، لاگر آنلاین، بدون آنالیتیکس شخص ثالث (گزارش کرش و تشخیص فقط به ریپوی خودِ توسعه‌دهنده می‌ره) |
| [شکستن محدودیت‌ها](FEATURES.md#unlocks--restrictions) | کپی و ذخیره از چت‌های محافظت‌شده، اسکرین‌شات همه‌جا، جعل دستگاه، قابلیت‌های پرمیوم محلی |
| [ترجمه و هوش مصنوعی](FEATURES.md#translation--ai) | ترجمه کل چت با گوگل، دیپل یا LLM خودت، تبدیل صدا به متن ابری و آفلاین (Vosk)، هوش مصنوعی برای هر کار |
| [ظاهر و شخصی‌سازی](FEATURES.md#appearance--customization) | طراحی iOS، افکت شیشه‌ای، منوهای شیشه‌ای و استایل‌های بلور هدر، تم‌های اختصاصی، ادیتور تب پایین، فید کانال‌ها |
| [پیام‌ها](FEATURES.md#messages--sending) | فوروارد همه‌ی پیام‌ها، قوانین فوروارد خودکار، بوکمارک، خروجی چت، میان‌برهای ادمین، ویدیوی دایره‌ای 720p |
| [رسانه و دانلود](FEATURES.md#media-camera--player) | صف دانلود گروهی که با بستن اپ و قفل صفحه زنده می‌مونه، عکس‌های HD، شروع دوربین با لنز واید |
| [لیست چت و پوشه‌ها](FEATURES.md#chat-list--folders) | پوشه‌های محلی بدون محدودیت سرور، چت‌های خوانده‌نشده اول |
| [نوتیفیکیشن و تماس](FEATURES.md#notifications--calls) | UnifiedPush بدون گوگل پلی، سرویس پس‌زمینه، بی‌صدا کردن غریبه‌ها، آنموت با دکمه‌ی صدا |
| [پروکسی و پلاگین](FEATURES.md#proxy-plugins--performance) | V2Ray داخلی (VMess، VLESS، Trojan، SS)، تانل وب‌سوکت، اشتراک پروکسی (اختیاری، پیش‌فرض خاموش)، بازار پلاگین |
| [حذف مزاحمت‌ها](FEATURES.md#debloat--premium-noise) | مخفی‌کردن هدیه‌ها، نشان‌های پرمیوم، تبلیغات و بنرها |

لیست کامل — بیش از ۱۰۰ قابلیت — در [FEATURES.md](FEATURES.md).

## دانلود

فایل‌های امضاشده در صفحه‌ی [ریلیزها](https://github.com/CheginiSoroush/Xgram/releases/latest):

| فایل | توضیح |
| --- | --- |
| `xgram-arm64-*.apk` | خود برنامه |
| `xgram-plugins-arm64-*.apk` | برنامه همراه با بازار پلاگین |

برنامه خودش داخل اپ نسخه‌ی جدید را چک می‌کند و [@xgramci_bot](https://t.me/xgramci_bot) هر بیلد را با توگل تغییرات به [کانال](https://t.me/Xgram_hub) می‌فرستد.

## پلاگین‌ها

پلاگین‌ها فایل‌های جاوااسکریپت هستند که در محیط ایزوله‌ی QuickJS با مجوزهای صریح اجرا می‌شوند. از **بازار پلاگین** داخل برنامه نصب کن یا خودت بنویس: [مستندات SDK](sdk/docs/README.md).

## مجوز

ساخته‌شده روی [تلگرام اندروید](https://github.com/TelegramMessenger/Telegram-Android) متن‌باز (GPL-2.0+)؛ کد فورک تحت [مجوز MIT](LICENSE) منتشر می‌شود. **اکس‌گرام وابستگی‌ای به تلگرام ندارد** و نام و برند تلگرام متعلق به صاحبان آن است.

</div>
