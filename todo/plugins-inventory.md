# انوینتوری اکوسیستم پلاگین‌های exteraGram (فاز ۰ — ۲۰۲۶-۱۲-۱۶)

> هدف: ارزیابی کامل پلاگین‌های exteraGram برای Xgram. حکم‌ها بر اساس توضیحات رسمی، منبع و
> مقایسه با `FEATURES.md` و ۱۷ پلاگین باندل‌شدهٔ مارکت خودمان است. آدیت کدِ واقعی هر پلاگین
> موقع پورت (طبق §1.2 راهنمای `sdk/docs/python-plugin-porting.md`) انجام می‌شود.
>
> **حکم‌ها:**
> - **A** = ارزش پورت بلافاصله (معادل بومی نداریم، امن، درخواست‌محور)
> - **B** = نیازمند API جدید یا آدیت اول / جزئی بودن ارزش
> - **C** = رد (خطر امنیتی / آزمایشی / بی‌ارزش برای ما)
> - **N** = زائد — Xgram از قبل بومی یا باندل دارد

## خلاصه شمارش

| منبع | تعداد | وضعیت فهرست‌برداری |
| --- | --- | --- |
| packit official index (`shareui/packit` → `configs/plugins.json`) | ۴۳ (۴۱ واقعی + QuantaHut/CactusLib کتابخانه + testzalupa تستی) | کامل |
| مخزن‌های ایندکس‌دار (`extera-plugins.json`) — koresent، Bunker، auto-otvet، GiftVision، tdl، SoundPad، M²Gram، تستی‌ها | ۱۶ واقعی + ۳ تستی | کامل |
| مخزن‌های تک‌پلاگین/مجموعه (ریلیز یا فایل در ریپو) | ~۴۰ | کامل |
| کانال‌های تلگرام رسمی + آرشیو @xplugins (دوران JS) | تخمین ۱۰۰–۲۰۰ | **نیازمند سشن کاربر** — بات‌ها اجازه خواندن هیستوری ندارند (تست MTProto: `BotMethodInvalidError`) و `t.me/s` نام فایل‌ها را نشان نمی‌دهد |
| exterastore.app (کاتالوگ کامونیته) | ناشناخته | سایت الان down است (HTTP 522) |

**جمع قابل شمارش از گیت‌هاب: ~۱۰۰ پلاگین یکتا.** ادعای ۲۰۰–۳۰۰ کانال‌محور است؛ برای تکمیل، سشن MTProto کاربر یا بازشدن exterastore.app لازم است.

---

## ۱) ایندکس رسمی packit (۴۳)

| پلاگین | دسته | حکم | توضیح / معادل بومی |
| --- | --- | --- | --- |
| UiTweaks (+ QuantaHut) | UI | **B** | توییک عمیق UI با هوک Xposed؛ به API جدید نیاز دارد |
| CactusLib Mini | کتابخانه | **N** | وابستهٔ پلاگین‌های دیگر؛ معنا فقط در اکوسیستم exteraGram |
| exteraFetch (shareui_efch) | ابزار | **A** | نمایش اطلاعات سیستم با `[.efch]` |
| exteraGit | ابزار | **A** | جستجوی GitHub/GitLab با دستور نقطه‌ای — معادل نداریم |
| Exit process (shareui_frel) | سیستم | **C** | نامش «MEMORY LEAKS» است؛ ری‌استارت در منوی کناری خودمان هست |
| Modrinth Search | ابزار | **B→✅ پورت شد (بچ ۵)** | جستجوی ماد Minecraft — کم‌اهمیت برای کاربر فارسی‌زبان؛ آدیت §1.2 پاک بود و با API فعلی کامل شد → پورت شد |
| No More MusicPlayer | پلیر | **N** | پلیر MD3 فول‌اسکرین با متن هم‌زمان داریم |
| Spamify | متفرقه | **C** | ابزار اسپم — ضد ارزش |
| Simple Photo Link (x0) | ابزار | **B→✅ پورت شد (بچ ۵)** | آپلود رسانه به x0.at و گرفتن لینک؛ آدیت §1.2 پاک (فقط POST به x0.at) → پورت شد |
| GoogleThat+ (shareui_gtht) | ابزار | **A** | `[.search query]` — سبک و پرکاربرد |
| Advanced Calculator (shareui_advcalc) | ابزار | **A** | ریاضی پیشرفته، BMI، تبدیل ارز |
| Shell Executor (shareui_sh) | سیستم | **C** | اجرای شل — خطر امنیتی صریح |
| Vanilla Music Player | پلیر | **N** | برگرداندن پلیر تلگرام خام — پلیر خودمان هدف است |
| Account Unread Badge (shareui_accountunread) | UI | **A** | تعداد خوانده‌نشدهٔ هر اکانت در سوییچر |
| Foreground service (shareui_fservice) | سیستم | **N** | سرویس پس‌زمینه بومی داریم (Notifications) |
| ShareUI (shareui_shareui) | UI | **B** | جایگزینی share سیستم فقط برای پلاگین‌ها — ارزش کم |
| Don't kill the download! (shareui_dkta) | دانلود | **A** | ادامهٔ دانلود پس از خروج از چت؛ صف «save what you see» ما فقط برای فایل‌های انتخابی است |
| Better Search (shareui_bettersearch) | UI | **B** | بهبود سرچ سراسری با interceptRpc — API جدید می‌خواهد |
| Plugin creator | توسعه | **C** | ساخت فایل از متن؛ برای ما workflow پورت خودمان را داریم |
| Chimera NFT | ظاهری | **C** | نمایش NFT گیف — تزئینی |
| Custom Name & Icon | هویت | **N** | local names + آیکون‌پیکر فول‌اسکرین بومی |
| MoonInfo | اطلاعاتی | **N** | اطلاعات کلاینت در تنظیمات — صفحه about داریم |
| Randomizer (rand_choice) | ابزار | **A** | `.rand` انتخاب/عدد تصادفی |
| Timers & Stopwatches | ابزار | **A** | تایمر/کرنومتر از منوی چت — معادل نداریم |
| Music Uploader | رسانه | **B→✅ پورت شد (بچ ۷)** | آدیت بچ ۵: پاک — صفر شبکه. حکم «معطل API» در بچ ۷ نقض شد: پیکر با صفحهٔ اعلانی ساخته شد (ردیف check هر ترک + جستجو + انتخاب همه + دکمهٔ چسبان پایین + انتخابگر حالت) — کاورها حذف شدند؛ چهار حالت اصل (ارسال/پاک‌سازی+ارسال/فقط جدید/همگام‌سازی) حفظ شد |
| Templates (templates) | پیام‌رسانی | **A** | قالب پیام با ویرایش/ارسال سریع — معادل نداریم (فقط نسخهٔ mr-Vestr v5.0 بگیریم) |
| Аккаунт для бота (bot_account_router) | اکانت | **B** | بازکردن چت بات از اکانت دیگر بدون سوییچ |
| Playlist Downloader | رسانه | **A** | دانلود یک‌جای ترک‌های پلی‌لیست چت |
| Resident Evil 7 cards | بازی | **C** | بازی کارتی — خارج از دامنه |
| Liquid Glass [Fork] | ظاهری | **N** | liquid glass بومی داریم (پیش‌نمایش زنده + تنظیمات) |
| DotFi (fullscreen_music_player) | پلیر | **N** | پلیر فول‌اسکرین بومی داریم |
| Python Interpreter | سیستم | **C** | exec پایتون — خطر امنیتی |
| IOS-like selection | UI | **B** | افکت انتخاب iOS؛ منوی iOS و ژست‌ها بومی‌اند — فقط افکت انتخاب می‌ماند |
| Folders Below | لیست چت | **N** | bottom tabs بومی خود پوشه‌ها را پایین می‌آورد |
| Forwards (forwards) | متادیتا | **B→N (زائد)** | کد داخل .plugin یک DEX embedded است اما سورس جاوا منتشرشده + استرینگ‌های DEX هر دو پاک‌اند؛ **ولی Xgram از قبل بومی دارد**: `XgConfig.SHOW_FORWARDS_COUNT` (show_forwards_count) همان آیکون mini_forwarded + formatShortNumber را کنار زمان پیام می‌کشد (ChatHelper) → پورت بی‌معنا |
| Reach Text (lyrics) | پلیر | **N** | synced lyrics در پلیر MD3 بومی |
| Rounder (rounder) | رسانه | **N** | ارسال ویدیو راند بومی (گالری، زوم، ۶۰fps) |
| Gift ID (gift_id) | متادیتا | **A** | نمایش شناسهٔ گیف در اطلاعات آن |
| Feel Rich | ظاهری | **B→N (بومی/کازمتیک)** | بررسی شد: LOCAL_PREMIUM بومی نزدیک‌ترین معادل است؛ ویرایش «موجودی» فقط نمایش فیک محلی می‌سازد بدون هیچ اثر عملکردی — HIDE_PROFILE_BALANCE هم زاویهٔ حریم خصوصی را بومی پوشش می‌دهد؛ پورت ارزش ندارد |
| Emoji Downloader | رسانه | **A** | ذخیرهٔ تکی ایموجی/استیکر با لانگ‌پرس (بومی ما فقط zip کل پک) |
| testzalupa | تستی | **C** | پلاگین تست |
| DevSettingIcons (devsettingicons) | توسعه | **B→N (کم‌ارزش)** | آیکون‌های R.drawable برای توسعه‌دهندهٔ پلاگین — ابزار توسعه‌دهنده است نه قابلیت کاربر؛ بسته شد |

## ۲) مخزن‌های ایندکس‌دار `extera-plugins.json`

| پلاگین | منبع | دسته | حکم | توضیح |
| --- | --- | --- | --- | --- |
| Avatar Online Ring | koresent/tg-plugins | UI | **N** | online dots بومی (رنگ‌بندی، روی آواتار) |
| Bot Web Tabs | koresent | بات‌ها | **A** | وب‌اپ دکمه‌های بات با سشن دائمی |
| Chat Web Tabs | koresent | UI | **A** | وب‌تپ ثابت برای چت‌ها |
| Cursor Glide | koresent | UI | **B** | انیمیشن کرسر — جزئی |
| Telegram Kanban | koresent | ابزار | **A** | برد کانبان از چت‌ها/تاپیک‌ها — ایدهٔ قوی |
| Local Renamer | koresent | هویت | **N** | local names بومی |
| Notes Vault | koresent | ابزار | **A** | نوت مارک‌داون سینک با ریپوی GitHub |
| Plugin Updater | koresent | توسعه | **N** | کاتالوگ خودمان آپدیت خودکار دارد |
| Bunker Chat Translator | ANT1VEN0M/Bunker-Auto-Engine | ترجمه | **N** | ترجمهٔ کل چت بومی (۶ پرووایدر + LLM) |
| Bunker Neon Loader | Bunker | UI | **B** | لودر سفارشی مدیا — هوک عمیق |
| Bunker Proxy Publisher | Bunker | پروکسی | **C** | انتشار خودکار پروکسی؛ اشتراک پروکسی بومی داریم |
| auto-otvet | 90Sawat | خودکار | **N** | Auto-Responder باندل‌شده داریم |
| GiftVision | WizKids-cell | گیف | **B→N (بدون عملکرد)** | آدیت کامل سورس: فقط صفحات تنظیمات ثابت با متن ایموجی است — «Real NFTs are not displayed yet»؛ چیزی برای پورت نیست |
| Helios 拾光 (vps_tdl_downloader) | Aoki222 | دانلود | **B→N (کم‌ارزش)** | دانلود VPS از طریق tdl — نیازمند باینری خارجی tdl روی دستگاه؛ بسیار خاص (پاور یوزر)، دامنهٔ ریسک اجرای برون‌برنامه — بسته شد |
| Mango SoundPad (soundpad_reloaded) | mango-plugins | رسانه | **A** | ساندبورد ۳۲ اسلات برای ویس/ویدیو‌نوت/تماس |
| M²Gram | marwintg12-wq | ترکیبی | **B** | «تم‌ها، حریم خصوصی، ابزار پیام» — آدیت و جداسازی |
| NEXUS TEST / Repo Counter / Repo Hello | تستی | — | **C** | پلاگین‌های تست |

## ۳) مخزن‌های تک‌پلاگین و مجموعه‌ها

| پلاگین | منبع | دسته | حکم | توضیح |
| --- | --- | --- | --- | --- |
| Templates v5 | mr-Vestr/plugins (release) | پیام‌رسانی | **A** | نسخهٔ جدیدتر packit — همین را پورت کنیم |
| ADB Lite | mr-Vestr/plugins | سیستم | **B→N (کم‌ارزش)** | کنترل ADB از چت — پاور یوزر؛ کنترل سیستم دستگاه از پیام تلگرام سطح ریسک بالایی دارد و ارزش عمومی ندارد — بسته شد |
| Plugin creator | mr-Vestr | توسعه | **C** | مانند packit |
| MusicPlus (.elyx) | hesCalledAJ | پلیر | **N** | پلیر MD3 خودمان غنی‌تر است |
| tg_ws | d1str1butive | پروکسی | **N** | تونل websocket بومی داریم |
| Privacy Cleaner | py-sato | حریم خصوصی | **N** | ghost mode + regex filters + debloat بومی |
| MK Weather | MKultra6969/MK_ExteraWeather | ابزار | **A** | هواشناسی `[.weather]` |
| Olbanskiy Lang | MKultra6969 | شوخی | **C** | تبدیل متن به پادونکا — تزئینی |
| Auto Forwarder | 0x11DFE (auto_forwarder.py) | خودکار | **N** | auto-forward rules بومی؛ ویژگی‌های خاصش را جدا گزارش کنیم |
| LegacyGram | repinek | debloat | **N** | «حذف امکانات پولی» — debloat بومی؛ نگهداری متوقف شده |
| direct.plugin / premium.plugin | The-MoonTg-project | نامشخص | **B→✅/N (بچ ۶)** | آدیت کامل هر دو: direct پاک (شبکه فقط به ۵ میزبان فایل — ذات قابلیت) و پورت شد (xgram.direct-links)؛ باگ سورس: تابع AFH تعریف شده ولی در دیسپچر سیم‌کشی نشده بود → در پورت اصلاح شد. premium → **N (بومی)**: LOCAL_PREMIUM/LocalPremiumHelper خودمان همان قلاب isPremium را بومی دارد + بسیار کامل‌تر (پوشه/پین/ایموجی)؛ سوییچ anti_delete سورس کد مرده است (هوک ثبت می‌کند ولی متد هندلر ندارد) |
| charm_messages / whois_checker | Fussymarmot | متفرقه | **N** | whois = save user info بومی؛ charm تزئینی |
| Hold 2x Anywhere | shiyu0806 | رسانه | **A** | نگه‌داشتن برای سرعت ۲x همه‌جا |
| Empty Chats Fix | cafb985-dev | فیکس | **C** | فیکس موردی — بررسی می‌کنیم اگر رخداد داشتیم |
| Nothing Ear fix | kozminA200 | سخت‌افزار | **C** | فیکس هدفون خاص |
| Download ETA | Nedomyzekant | دانلود | **A** | نمایش ETA دانلود — سبک |
| auto_replace / keyword_ping / no_typing / video_feed | zzzzzllllllaaaa | خودکار | **A/B** | جایگزینی متن (A)، اعلان کلمه کلیدی (A)، no_typing = N (typing spoof بومی)، video_feed = معطل API (فید عمودی فول‌اسکرین با overlay سفارشی، مثل Kanban) |
| ocean_tools | ilitovdanya/exteraocean | ترکیبی | **B** | سوئیت — آدیت و جداسازی لازم |
| ExteraMax (v1.5.28، ۲۸-کارکرده) | MaxExteraPlugins | ترکیبی | **B** | ghost/spy/filter — تقریباً همه بومی؛ آدیت برای یافتن بخش‌های یکتا |
| delete_from_gallery | MaxExteraPlugins | رسانه | **A** | حذف رسانهٔ چت از گالری دستگاه |
| GroupAutoTag | MaxExteraPlugins | مدیریت | **A** | تگ خودکار رتبه در گروه‌ها |
| plugin_exporter | MaxExteraPlugins | توسعه | **C** | برای اکوسیستم exteraGram؛ کاتالوگ خودمان را داریم |
| succubus-player | BroZYTnikkkk | پلیر | **N** | پلیر داریم |
| Chat-Export | ownermorax | خروجی | **N** | export chat بومی (json/html با مدیا) |
| Forward-Plus / Kuplu-Forwarder | jlourcey / Duduks | فوروارد | **N** | no forward limit بومی |
| Prefixfy | sadatirnen | متن | **A** | استایل‌دهی متن با پیشوند (‌مثل bold همه‌جا) |
| TalkMetrics | ThreepleS | آمار | **N** | Chat Analytics باندل‌شده داریم |
| AniList.co | Islite | سرگرمی | **B→✅ پورت شد (بچ ۵، هسته)** | سورس ۱۶ فایله (~۴۹۰KB) آدیت شد: پاک؛ هستهٔ جستجو+کارت پورت شد؛ موتور Shikimori، ادیتور قالب، پاپ‌آپ و پلیر وب‌ویو به API جدید UI موکول شد |
| xf-topic-notifications | firestarter1996 | — | **C** | برای Nagram XF — کلاینت دیگر |
| paranoia-security | WhoIS7-code | حریم خصوصی | **B** | ضد اجبار؛ با ghost/privacy بومی مقایسه و تنها بخش یکتا گزارش شود |
| material-you | houp3r | تم | **B** | رنگ‌های M3 داینامیک — متریال ۳ ما بخشی را دارد |
| VideoMassageenchanted | kifil228 | رسانه | **B→✅ پورت شد (بچ ۶)** | آدیت کامل ۱۴۲۰ خط: پاک — صفر شبکه/exec/تلمتری. پورت شد (xgram.round-enhancer): EIS/OIS، انتخاب لنز فیزیکی مستقیم، سوییچر زندهٔ لنز حین ضبط (میلهٔ شناور با defineClass)، تبدیل برش به zoom ratio، HEVC؛ پیش‌تنظیم کیفیت تکراری با بومی بود (رزولوشن/بیت‌ریت ویدیو گرد بومی) و پورت نشد |
| LiteGram | nonFeature | debloat | **N** | مانند LegacyGram |
| MoonInfo-style ابزارهای اطلاعاتی | متفرقه | اطلاعاتی | **N** | about/«what's new» بومی |

## ۴) موارد فقط-کانال (فهرست‌برداری نشده)

- کانال‌های رسمی پایتون exteraGram (کاتالوگ داخل خود app تا ۲۰۰۰ سند آخر هر کانال را می‌خواند).
- آرشیو کانال قدیمی **@xplugins** (دوران JS) — فقط ایده؛ پورت مستقیم ندارند.
- **موانع فنی:** بات تلگرام اجازهٔ `messages.getHistory` ندارد (تست شد: `BotMethodInvalidError`)،
  پیش‌نمایش وب `t.me/s` نام اسناد را نمایش نمی‌دهد، و exterastore.app الان 522 می‌دهد.
- **برای تکمیل:** یا سشن MTProto کاربر (فقط خواندن کانال‌های عمومی) یا بازشدن exterastore.app.

---

## پیشنهاد نهایی tier (فاز ۳ — منتظر تایید کاربر)

### Tier A — پورت بلافاصله (۱۶ مورد، ارزش بالا و معادل بومی ندارد)

۱. **Templates** (mr-Vestr v5.0) — قالب پیام — ✅ پورت شد (بچ ۱)
۲. **Playlist Downloader** — دانلود یک‌جای پلی‌لیست — ✅ پورت شد (بچ ۱)
۳. **Timers & Stopwatches** — تایمر/کرنومتر — ✅ پورت شد (بچ ۱)
۴. **Advanced Calculator** — ریاضی/ارز/BMI — ✅ پورت شد (بچ ۱)
۵. **MK Weather** — هواشناسی `.weather` — ✅ پورت شد (بچ ۳)
۶. **exteraGit** — جستجوی GitHub/GitLab — ✅ پورت شد (بچ ۳)
۷. **GoogleThat+** — جستجوی وب `.search` — ✅ پورت شد (بچ ۳)
۸. **exteraFetch** — اطلاعات سیستم `.efch` — ✅ پورت شد (بچ ۳)
۹. **Account Unread Badge** — بج اکانت‌ها — ✅ پورت شد (بچ ۴)
۱۰. **Don't kill the download!** — ادامهٔ دانلود خارج از چت — ✅ پورت شد (بچ ۴)
۱۱. **Gift ID** — شناسهٔ گیف — ✅ پورت شد (بچ ۴)
۱۲. **Emoji Downloader** — ذخیرهٔ تکی ایموجی/استیکر — ✅ پورت شد (بچ ۴)
۱۳. **Mango SoundPad** — ساندبورد — ✅ پورت شد (بچ ۴)
۱۴. **Hold 2x Anywhere** — سرعت ۲x همه‌جا — ✅ پورت شد (بچ ۴)
۱۵. **Download ETA** — زمان باقی‌ماندهٔ دانلود — ✅ پورت شد (بچ ۴)
۱۶. **Randomizer** — `.rand` — ✅ پورت شد (بچ ۱)

**حکم فاز ۳ → Tier A کامل شد (۱۶/۱۶) با بچ ۴ (۲۰۲۶-۱۲-۱۶):** هر ۷ مورد باقی‌مانده از
`unsafe.xposed` + `unsafe.jvm` استفاده می‌کنند که از قبل در SDK پشتیبانی می‌شود
(xg.xposed.hookAllOverloads + handle-level field access). آدیت §1.2 هر ۷ مورد پاک:
صفر شبکه، صفر exec، صفر self-update. برچسب «closed_source» پکیت برای Gift ID و
Emoji Downloader مثبت کاذب بود — سورس کامل و خوانا داخل فایل .plugin هست.

**ذخیره (بچ بعدی اگر کاربر خواست):** Notes Vault، Telegram Kanban، Bot/Chat Web Tabs،
keyword_ping، auto_replace، delete_from_gallery، GroupAutoTag، Prefixfy.

### Tier B — نیازمند API جدید یا آدیت اول (قبل از پورت گزارش جداگانه می‌گیرند)

**بچ ۵ (۲۰۲۶-۱۲-۱۶) از همین Tier بیرون کشید:** ✅ AniList.co (هسته)، ✅ Simple Photo Link، ✅ Modrinth Search؛
حکم‌های جدید آدیت: **N** = Forwards (بومی `show_forwards_count`) و GiftVision (بدون عملکرد واقعی)؛
**معطل API** = video_feed (فید عمودی فول‌اسکرین). Music Uploader بعداً در بچ ۷ با الگوی ترکیب‌ساز پورت شد — حکم قبلی «معطل» نقض شد.

**بچ ۶ — بچ آخر (۲۰۲۶-۱۲-۱۷، با دستور «ادامه بده»):** ✅ VideoMassageenchanted →
`xgram.round-enhancer` (آدیت: پاک؛ EIS/OIS + لنز فیزیکی + سوییچر زندهٔ لنز + HEVC؛
پیش‌تنظیم کیفیت = بومی) و ✅ direct.plugin → `xgram.direct-links`
(آدیت: پاک، شبکه فقط به ۵ میزبان فایل؛ باگ سیم‌کشی نشدن AFH در سورس اصلاح شد)؛
حکم‌های N: premium.plugin (**بومی** — LOCAL_PREMIUM خودمان کامل‌تر است؛
anti_delete سورس کد مرده)، Feel Rich (نمایش فیک محلی بدون اثر عملکردی؛
نزدیک‌ترین بومی LOCAL_PREMIUM و HIDE_PROFILE_BALANCE)، DevSettingIcons (ابزار
توسعه‌دهنده)، Helios tdl (وابستگی باینری خارجی)، ADB Lite (کنترل سیستم از چت،
ریسک بالا). کاتالوگ: **۴۴ ورودی**؛ تأیید بایت‌به‌بایت ۴۴/۴۴ دارایی.

باقی‌مانده Tier B بعد از بچ ۶:

- **مسدود بر API جدید UI (۶):** UiTweaks، IOS-like selection، Better Search،
  ShareUI، Cursor Glide، Neon Loader — **همه گشوده شدند** با Stage D (xg.ui.hooks، ۲۰۲۶-۱۲-۱۹)
- **معتل بررسی (۴) — آدیت کامل شد (۲۰۲۶-۱۲-۱۹، کلون و بررسی سورس):**
  - **material-you** (`houp3r/material-you-exteragram-ayugram`) → **N** — کل ریپو یک فایل
    پایتون ۱۲۴ خطی است (`material_you_presets.py`، PySdk نه .xg.js): فقط دیکشنری پالت‌های
    رنگی استاتیک + فلگ monet بدون هیچ پیاده‌سازی داینامیک؛ متریال ۳ بومی (MD3_*) کامل‌تر است
  - **paranoia-security** (`WhoIS7-code/paranoia-security`، ‏181KB) → **N** — پایتونی (PySdk)
    با توان‌های هاستی که عمداً اکسپوز نمی‌کنیم (کانتینرهای قفل‌دار، عکس دوربین جلو در
    تله‌متری SOS با IP/دستگاه، شناسهٔ USB، خودتخریبی اکانت) + هم‌پوشانی سنگین با
    ghost/paranoia بومی؛ دو میکرو-آیدهٔ قابل پیگیری ثبت شد: kill-word با
    interceptSendMessage (پلاگین چندخطی JS) و ماسک «اسکرین‌شات تمیز»
  - **M²Gram** (`marwintg12-wq/M-Gram-Plugin`) → **N (بدون عملکرد)** — کل پلاگین یک
    صفحهٔ تنظیمات ۸۰ خطی پایتونی است: سوییچ/سلکتور که فقط کلید ذخیره می‌کنند، صفر
    منطق پشت‌شان («پریمیوم فیک»)؛ هر قابلیت تبلیغ‌شده بومی داریم
  - **ocean_tools** (`ilitovdanya/exteraocean`) → **N (کم‌ارزش)** — ریپو خودِ کلاینت
    exteraGram-فورک است؛ تنها پلاگین یگانه‌اش `ocean_tools.plugin` دموی ۱۲۳ خطی است
    (.ping/.calc/.rev/.caps/کپی ID پیام) — معادل باندل‌شده داریم (advcalc، text-styler،
    IDهای بومی)
  - **bot_account_router** (@oaxat، از کانال @exteraPlugins) → **معلق بر سورس** — مخزنی
    روی گیت‌هاب یافت نشد (اکانت oaxat بی‌ریپو؛ توزیع فقط کانال، فرمت .plugin/PySdk)؛
    مفهوم (مسیریابی پیام/مدیریت بات بین اکانت‌ها) به API چند-اکانته نیاز دارد که
    account.* فعلی (اسکوپ اکانت جاری) ندارد؛ اگر سورس آمد آدیت می‌شود

**جمع Tier B: صف پورت خالی است** — ۶ مورد با Stage D گشوده شد (برای پورت‌های
UI-محور آماده)، ۴ مورد آدیت شد (۳×N، ۱ معلق بر سورس). کار بعدی این فهرست:
پورت‌های حقیقی روی API تازه، یا وسواس کاربر.

### Tier C — رد (فقط ثبت)

Shell Executor، Python Interpreter، Exit process، Spamify، Chimera NFT، Resident Evil 7 cards،
Bunker Proxy Publisher، Plugin creator/Exporter، Olbanskiy Lang، xf-topic-notifications،
Empty Chats Fix، Nothing Ear fix، پلاگین‌های تستی (testzalupa، NEXUS TEST، Repo Counter/Hello).

### زائد — بومی یا باندل‌شده (۲۵+ مورد)

Chat Translator، Local Renamer، Avatar Online Ring، Plugin Updater، auto-otvet، Privacy Cleaner،
LegacyGram/LiteGram، No More/Vanilla/Succubus MusicPlayer، MusicPlus، DotFi، Liquid Glass Fork،
Folders Below، Reach Text، Rounder، Custom Name & Icon، MoonInfo، Foreground service، tg_ws،
Chat-Export، Forward-Plus/Kuplu، TalkMetrics، whois_checker، no_typing، Auto Forwarder، ExteraMax (بیشترش).
