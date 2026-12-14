# برنامهٔ ۷ فازی بازبینی — وضعیت

روش کار: کاربر با «پردازش کن» فاز بعدی را تریگر می‌کند.
در پایان هر فاز، گزارش فارسی داده می‌شود و راهنمای تریگر فاز بعد اعلام می‌گردد.

| # | فاز | وضعیت | خروجی |
|---|---|---|---|
| 1 | طبقه‌بندی پچ‌ها (taxonomy) | انجام شد | `be80f24` (سازمان‌دهی موضوعی) + `86d396f` (`patches/README.md`) |
| 2 | UI/Settings | انجام شد | `c2e7963` — تکمیل plural های جاافتاده + حذف آیتم‌های مُرد WHATS_NEW_* ؛ لوکیل‌های XML سالم؛ صفر residual |
| 3 | شکار باگ | انجام شد | `b39c5f1` — فیکس `CENTER_TITLE_MAIN`→`CENTER_TITLE_DIALOGS`؛ ۷/۷ SUPERSEDE-OK؛ 1200 ریفرنس/0 dangling؛ 757/757؛ bot سالم |
| 4 | ادغام Privacy/حالت شبح | **Audit کامل شد — بدون باگ عملکردی** | `232e0fb` (استثنای typing-spoof) + نوت‌های doc؛ حکم: ادغام از قبل یکپارچه است (جزئیات در `mission-board.md`) |
| 5 | یکپارچه‌سازی Media/Player | **Audit کامل شد — بدون باگ عملکردی** | ۵۹ پچ media + ۳۰ helper (media/player) + کلیدهای پلیر + plural ها بررسی شد؛ حکم: همه سیم‌کشی‌شده و مکمل؛ ۱ پیگیری جزئی UX در `mission-board.md` |
| 6 | سخت‌سازی bot و خط تولید release | **Audit کامل شد — بدون باگ عملکردی** | bot (crash-guard، retry/429، fire-and-forget، flock تک‌نمونه، MTProto فال‌بک >49MB) + CI (apk.yml ماتریس، versionCode با XG_DAY/XG_TRACK_STATE، sign+attest، [release] dispatch، bot-config-sync، sync-hush) — حکم در `mission-board.md` |
| 7 | ترجمه و زبان‌ها | **Audit کامل شد — ۱ باگ واقعی: یافت و رفع شد** | `9dcc649` — ۷ کلید جاافتاده ×۹ لوکیل = ۶۳ استرینگ اضافه شد؛ check-translations از ۶۳ مشکل به **۰** رسید؛ xgramchecker res-only پاس؛ صفر «same as en» خارج از whitelist |

## معماری Privacy/Ghost (شناسنامهٔ فاز ۴)
- **هسته:** `src/fork/helpers/security/GhostHelper.kt` — enum `SuppressKind`
  (`READ, TYPING, ONLINE, VOICE_READ, STORY_READ, POST_VIEW`)،
  اسکوپ سراسری (`GHOST_SCOPE_USERS/GROUPS/CHANNELS`)، اُورراید per-chat (`GHOST_CHAT_OVERRIDES`)
- **صفحهٔ تنظیمات اختصاصی:** `src/fork/ui/settings/GhostModeSettingsActivity.kt`
- **کلیدهای XgConfig.kt** (خطوط ~2371-2437): `GHOST_MODE_ENABLED`, `GHOST_HIDE_READ`,
  `GHOST_READ_ON_SEND`, `GHOST_MARK_READ_LOCALLY`, `GHOST_HIDE_SEEN_MENTIONS`,
  `GHOST_HIDE_VOICE_READ`, `GHOST_HIDE_STORY_READ`, `GHOST_HIDE_POST_VIEWS`,
  `GHOST_HIDE_TYPING`, `GHOST_PRESENCE_MODE`, `GHOST_SILENT_SEND`, `GHOST_STORY_ALERT`,
  `GHOST_SCHEDULE_SEND`, `GHOST_HIDE_APP_BAR_ICON`, `GHOST_MODE_LAUNCHER_SHORTCUT`,
  `GHOST_CHAT_OVERRIDES`, `GHOST_SCOPE_*` ×3 + `TYPING_SPOOF_CHATS`
- **اکسسوری:** `GhostPill` (pillstack)، `GhostScheduleHelper`، `StoryGhostAlert`،
  `PresenceHelper`، `ParanoiaHelper`، `SelfDestructHelper`، `TimedProfileMedia`،
  `TypingSpoofHelper` (در `helpers/chat/`)، `ShortcutHelper` (لانچر)
- **پچ‌های مرتبط:** `patches/privacy/` ×13 و `patches/feature/paranoia.patch`،
  `feature/hide-my-phone.patch`، `feature/hide-blocked-messages.patch`

## یافته‌های محیطی مهم (ثبت‌شده در بازبینی‌های قبلی)
- lint-patches: 134 finding که اکثراً false-positive اند (حساسیت whitespace /
  re-indentation؛ نمونهٔ ۴۲۲ خطی که با `diff -w` فقط ۸ خط واقعی دارد)
- workaround عمدی: `patches/bugfix/photo-viewer-keyboard-dismiss.patch` (revert مستندشده — نگه داشته می‌شود)
- نام‌گذاری stgit: `group__name` تک‌سطحی
- plural ها: قرارداد flat-string با پسوند quantity (`XgMd3PlayerTracks_zero`) — نه عنصر `<plurals>`

## ماموریت پذیرش exteraGram + release — بسته شد (۲۰۲۶-۱۲-۱۳)

| آیتم | وضعیت | خروجی |
|---|---|---|
| P1 inline suite | انجام شد | `163e8b1` + فیکس کامپایل `3ee7025` — helpers/inline ×۱۵ فایل، ۳ پچ آخر series، ۹ کلید XgInline*، ۱۷ استرینگ ×۱۰ |
| P1 lyrics کلمه‌به‌کلمه + lrcmux | انجام شد | `3a676cd` — span کلمه، karaoke fill، provider دوم، کش v1 |
| P1 export | حکم اصلاح شد | export ما از قبل server-side کامل است؛ takeout حساب کامل به P2 رفت |
| P1 امنیت پلاگین | انجام شد | `d5baaab` + `68aec61` — UsageScanner در xg-core + بخش Static scan در sheet نصب، ۷ استرینگ ×۱۰ |
| P3 بکاپ رمزنگاری‌شده | انجام شد | `059f17c` + `35909b1` — XGEB v1 (PBKDF2 ۱۲۰k + AES-256-GCM)، ۵ استرینگ ×۱۰ |
| P2 hide-reactions per-type | حکم | در extera پیکربندی مرده است (کلیدها اکسپوز ولی بی‌مصرف) — اگر پیاده شود طراحی خودمان |
| release | انجام شد | CI validation ×۲ (یکی کامپایل‌فیکس خورد، بعد سبز) → **v13.4.6-release.2** با ۲ APK منتشر شد؛ بات پست کرد و APK 60MB را با MTProto بالا فرستاد |

نکتهٔ فرایند: apk.yml فقط workflow_dispatch است؛ build اعتبارسنجی با prerelease=true و release واقعی با mode=release اجرا شد. دو دور خطای کامپایل (XgConfig import، star-projection، Color import، internal constructor، takeIf، msg_locked، expression-body return) همان‌جا در CI گرفته و فیکس شد — چرخهٔ بازخورد CI ابزار اعتبارسنجی واقعی این ریپو است چون SDK اندروید محلی نیست.

## ماموریت RTL ghost + watcher retry — بسته شد (۲۰۲۶-۱۲-۱۳)

| آیتم | وضعیت | خروجی |
|---|---|---|
| ghost در پاراگراف‌های RTL | انجام شد | `88f0f59` — bail-out LTR حذف شد؛ `GhostTextLayout` جهت پاراگراف واقعی را از layout اصلی آینه می‌کند (`FIRSTSTRONG_RTL/LTR`)؛ بیلد اعتبارسنجی CI سبز (attempt ۲ بعد از قطع زیرساختی runner در attempt ۱) → **v13.4.6-release.3** با ۲ APK منتشر شد و بات هر دو APK را با MTProto پست کرد |
| retry پست release در بات | انجام شد | فیکس باگ watcher: `setMeta('last_release_tag')` فقط بعد از پست موفق ست می‌شود؛ catch حالا لاگ می‌کند؛ مسیر `XG_NO_AUTOPOST` جداگانه mark می‌شود — پستِ شکست‌خورده دیگر برای همیشه skip نمی‌شود و در poll بعدی retry می‌شود |

## ماموریت scope واکنش‌ها بر اساس نوع چت — بسته شد (۲۰۲۶-۱۲-۱۳)

| آیتم | وضعیت | خروجی |
|---|---|---|
| hide-reactions per-type (طراحی خودمان، نه پیکربندی مردهٔ extera) | انجام شد | `31ab021` — `ReactionsHideScope` (mapping نوع چت مشابه GhostHelper؛ رمزگذاری‌شده = خصوصی) + ۳ کلید `hide_reactions_scope_*` + gate در ۶ نقطهٔ ۴ پچ (badges، set ×۲، display، overlay، animateReaction) با sync خط context در non-selected-account-media؛ گروه scope در تنظیمات Reactions؛ ۵ استرینگ ×۱۰ لوکیل؛ چکرها پاس (sort، check-translations ۲۵۷۹ کلید ×۱۰، lint-patches baseline ۱+۱۲۷، xgramchecker res-only)؛ CI یک دور فیکس import خورد (`ChatObject`/`DialogObject` در `org.telegram.messenger` نه tgnet) و سبز شد → **v13.4.6-release.4** با ۲ APK منتشر شد و بات هر دو را با MTProto پست کرد (تست دوم live فیکس retry watcher) |

## ماموریت ۴ hide جاافتاده + بهداشت watcher — بسته شد (۲۰۲۶-۱۲-۱۳)

| آیتم | وضعیت | خروجی |
|---|---|---|
| بهداشت پس از ریست سندباکس | انجام شد | restore خودکار؛ release.4 را CI به `@Xgram_hub` پست کرده بود (گام «Upload to Telegram» سبز)؛ watcher با first-run درست فقط علامت زد؛ **ریسک پست تکراری بسته شد**: `XG_NO_AUTOPOST=1` در `bot/.env` محلی (CI پوستر اصلی است؛ watcher فقط notify ادمین؛ post.ts برای fallback دستی می‌ماند)؛ آپستریم چک شد: پین `4a0740dc` هنوز آخرین کامیت upstream است — photo-viewer-keyboard-dismiss همچنان معلق بر upstream |
| ممیزی ۴ hide جاافتاده (مقایسه با کلون کامل exteraGram) | انجام شد | dialogs-search-bar و nav-bar-labels و hideActionBarStatus/hideDialogsSearchBar/hideNavigationBarLabels در extera **پیکربندی مرده** (صفر gate در سورس)؛ سه‌تای اول از قبل با کلیدهای موجود خودمان پوشش دارند: `BOTTOM_TABS_HIDE_TOP_SEARCH`، `BOTTOM_TABS_COMPACT_MODE`، `ATTACH_HIDDEN` («Camera preview») |
| action-bar-status (تنها مورد واقعاً جاافتاده) | انجام شد | `27e045b` — کلید `hide_action_bar_status` + پچ `chat/hide-action-bar-status.patch` (gate در شاخهٔ presence کاربر `ChatAvatarContainer.updateSubtitle`؛ فقط آنلاین/آخرین بازدید مخفی، تایپینگ/شمارنده‌ها/برچسب بات دست‌نخورده) + ردیف در ChatHeaderSettingsActivity + پریویو هدر متحرک + ۲ استرینگ ×۱۰ لوکیل؛ استک **761/761** بدون FAIL؛ چکرها پاس (check-translations 2581 کلید ×۱۰ = ۰ مشکل، lint-patches baseline ۱+۱۲۷ ثابت، xgramchecker ok)؛ منتشرشده در release.5 |

## ماموریت P3 باقی‌مانده: نتایج نظرسنجی قبل از رأی + صوت‌دارکردن ویدیو با دکمه‌های صدا — بسته شد (۲۰۲۶-۱۲-۱۴)

| آیتم | وضعیت | خروجی |
|---|---|---|
| ارزیابی سه‌گانهٔ P3 در سورس extera | انجام شد | show poll results = واقعی و کامل (`showResultsBeforeVoting`)؛ unmute volume = پیکربندی مرده (صفر gate؛ intent از ترجمهٔ kk/pl: ویدیو نه چت)؛ swipe per-direction = واقعی ولی سیستم کامل (~۱۲۰۰ خط + ادغام سنگین ChatActivity) → ماموریت مستقل |
| show poll results قبل از vote (پورت extera) | انجام شد | `1c4e888` — پچ `feature/poll-results-before-voting.patch` (۵ فایل آپستریم، ۱۳۲+/۱۵−): gate preview `xgIsPollResultsPreviewEnabled` در ChatMessagePoll/ChatMessageCell + vote-controls-در-preview + درصد در voters-count (`PollButtonDrawable` اورلود ۳آرگومان) + probe ناشناس در MessagesController (رأی+پس‌گیری فقط poll ناشناسِ revotableِ رأی‌نداده؛ `poll_hash=0` + retry پس از update) + اورلود `sendVote(..., processUpdates)`؛ کلید `show_poll_results_before_voting` (خاموش) + بخش «Polls» در Chats & Messages |
| صوت‌دارکردن ویدیو با دکمه‌های صدا (طراحی خودمان) | انجام شد | پچ `feature/unmute-videos-with-volume.patch` (۳ فایل، ۳۳+/۴−): `PhotoViewer.dispatchKeyEvent` شاخهٔ muted→unmute+consume؛ `ChatActivity.xgMaybeUnmuteMutedVideo` برای inline (isSilent→updateSilent(false)+bulletin) از شاخهٔ volume در LaunchActivity؛ gate `DISABLE_VOLUME_PLAY_VIDEO` به داخل بدنه منتقل شد (رفتار قبلی حفظ، تبلت هم گیت)؛ کلید `unmute_videos_with_volume` (خاموش) + ردیف در Media > Video & GIF |
| اعتبارسنجی | انجام شد | درخت full-stack بازسازی شد (آپستریم پین‌شده + سری ۷۶۱؛ `git apply` ۷۶۱/۷۶۱) و دو پچ جدید آخر استک روی آن اعتبارسنجی و round-trip کامل یکسان شد؛ چکرها پاس (sort، check-translations ۲۵۸۷ کلید ×۱۰ = ۰ مشکل، lint-patches baseline ۱+۱۲۷، xgramchecker res-only)؛ استک **763/763**؛ ۶ استرینگ ×۱۰ لوکیل |
| release | انجام شد | بیلد اعتبارسنجی CI در اولین تلاش سبز (بدون فیکس کامپایل) → **v13.4.6-release.6** با ۲ APK منتشر شد و گام «Upload to Telegram» آن را به کانال پست کرد؛ جاب plugins یک بار قطعی زیرساختی runner خورد و با rerun-failed-jobs سبز شد |

## ماموریت swipe actions سفارشی در چت — بسته شد (۲۰۲۶-۱۲-۱۴)

| آیتم | وضعیت | خروجی |
|---|---|---|
| پورت سیستم swipe exteraGram | انجام شد | `dd7f9e2` — پورت صادقانه: enum ۹ اکشن (REACTION/REPLY/COPY/FORWARD/EDIT/SAVE/REPEAT/DELETE/TRANSLATE) + موتور رسم/اسکراب عمودی (bubbles با spring انیمیشن، icon-fit با GlyphBounds، reaction زندهٔ double-tap) + حلقهٔ loop و reversed؛ پچ `feature/swipe-actions.patch` روی ChatActivity با ۶ نقطهٔ ادغام (fields/helpers، ACTION_DOWN، MOVE، UP، drawReplyButton، onFragmentDestroy) — +۱۹۳ خط؛ سوایپ استوک پاسخ‌دادن با master toggle خاموش دست‌نخورده می‌ماند |
| فایل‌های fork (بدون refresh استک) | انجام شد | `src/fork/ui/swipe/` (XgSwipeAction، XgSwipeActionsHelper، XgSwipeGlyphBounds، XgSwipePreviewCell) + `SwipeActionsSettingsActivity` با پریویوی زندهٔ متحرک و لیست‌های reorderable (الگوی AccountOrderActivity)؛ ردیف ورودی در بخش «ناوبری چت» با آیکن `xgram_arrow_left_right`؛ SearchRegistry.Page برای جستجو |
| تصمیم‌های طراحی خودمان | انجام شد | REPEAT = `forwardMessages(fromMyName=true)` (ارسال مجدد کپی بدون هدر forward؛ extera از ChatUtils سنگین استفاده می‌کرد)؛ TRANSLATE = `TranslateHelper.startTranslate` فورک (موتور in-place خودمان؛ مسیر TranslateAlert2 آپستریم توسط پچ ترجمهٔ AI بازنویسی شده)؛ REACTION از مسیر double-tap پایه (`getDoubleTapReaction` + `selectReaction`)؛ REPEAT با آیکن `msg_retry` و استرینگ جدید (`msg_repeat`/`Repeat` در پایه نیست)؛ executor اکشن‌ها از `processSelectedOption` موجود پایه |
| اعتبارسنجی | انجام شد | چکرها پاس (check-translations ۲۶۰۰ کلید ×۱۰ = ۰ مشکل، lint-patches بدون تغییر baseline، xgramchecker ok + بدون dead string)؛ سری به فرمت کانونی export نرمال‌سازی شد (خلاصه‌های خراب پچ‌های قدیمی)؛ استک **764/764**؛ بیلد اعتبارسنجی CI بعد از ۴ دور فیکس کامپایل سبز شد (آیکن ناموجود، dpf2/0f، is-binding غیرمجاز Kotlin، smart-cast nullable، @JvmStatic، امضای showAlert با xg_provider، switch-expression برای definite assignment) |
| release | انجام شد | **v13.4.6-release.7** با ۲ APK منتشر شد (arm64 ۶۰MB + plugins ۶۳MB) و گام Upload (send.ts با MTProto) آن را به کانال پست کرد؛ ۱۳ استرینگ ×۱۰ لوکیل |

## ماموریت takeout حساب کامل — بسته شد (۲۰۲۶-۱۲-۱۴)

| آیتم | وضعیت | خروجی |
|---|---|---|
| بازبینی موتور export/exteraGram | انجام شد | پکیج `export/` = پورت کامل موتور دسکتاپ (۶۹۲۰ خط در ۱۱ فایل + `output/` با نویسنده‌های HTML ~۹۳KB و JSON ~۷۶KB)؛ **حکم: بخش dialogs/پیام‌ها تکرار سیستم per-chat export موجود خودمان است — فقط نشست takeout و دسته‌های سطح حساب پورت شد**؛ TAKEOUT_INIT_DELAY و دانلود chunked خود extera (۵۱۲KB) با FileLoader ما جایگزین شد |
| پیاده‌سازی | انجام شد | `27541ad` — `src/fork/helpers/account/export/` چهار فایل (Helper ~۱۰۵۰ خط: orchestration دسته‌به‌دسته + پمپ دانلود + JSON نویس؛ Sheet انتخاب ۷ دسته؛ Service foreground dataSync با wake lock و نوتیفیکیشن قابل به‌روزرسانی؛ TakeoutTl: init/finish/invokeWithTakeout + contacts.getSaved که در پایه نیست) + پچ manifest `feature/account-takeout-manifest.patch` + ردیف در Schemas PRIVACY + ۱۴ استرینگ ×۱۰ لوکیل |
| اعتبارسنجی | انجام شد | چکرها پاس (check-translations ۲۶۱۴ کلید ×۹ = ۰ مشکل، lint-patches baseline ثابت ۲+۱۳۳، xgramchecker بدون dead string)؛ استک **765/765**؛ بیلد اعتبارسنجی بعد از ۲ دور فیکس سبز شد (۱: performer/duration روی DocumentAttribute پایه هستند نه Document و duration آنجا double است؛ ۲: کامنت بلوکی تو در تو — mentions/plugins داخل کامنت جاوااسکریپتی‌وار، کامنت‌های Kotlin تو در تو هستند)؛ بیلد pluginless هم سبز (لایهٔ TL مستقل از پکیج plugins) |
| release | انجام شد | بیلد prerelease سبز (پست کانال CI) → **v13.4.6-release.8** با ۲ APK منتشر شد؛ خروجی: پوشهٔ `Account Export/<username>-<stamp>` با summary.json |

## ماموریت پلیر: canvas + rhythm + قواعد pause-on-minimize — بسته شد (۲۰۲۶-۱۲-۱۴)

| آیتم | وضعیت | خروجی |
|---|---|---|
| انتخاب و بازبینی | انجام شد | از صف P2 پلیر انتخاب شد (ادامهٔ سیستم MD3 player خودمان ~۵۰۰۰ خط؛ بدون وابستگی جدید؛ حکم Vosk ثبت شد: AAR رسمی ~۵۰MB برای ۴ ABI — نیازمند تصمیم کاربر)؛ رفتار پایه مستند شد: فقط video در PhotoViewer.onStop پاز می‌شود، voice/round با نوتیفیکیشن ادامه می‌دهند |
| canvas + rhythm (فایل‌های fork) | انجام شد | `bb8675c` — `Md3PlayerSheet`: دو حالت canvas (ملایم = گرادیان ثابت از رنگ کاور؛ متحرک = مش ۴ blob روی بیت‌مپ ⅛ + BitmapShader scale-up، شیدرهای cache، حلقهٔ Choreographer گارد شده) + glow پالس‌دار rhythm؛ `Md3PlayerRhythm` جدید روی خط visualizer موجود (FFT بدون مجوز؛ الگوی IosProfileMusic + دو خط در delegate) با نرم‌سازی attack/release و گِیت on/off شیت (رفع اشکال گرسنگی‌خوردن pipeline پنجره‌زمانی) |
| pause-on-minimize (پچ upstream) | انجام شد | پچ‌های `media__player-rhythm-hook` (hook دوخطی) + `media__pause-on-minimize` (LaunchActivity.onStop → PauseOnMinimize برای voice/round با گاردهای PiP/multiwindow + gate در PhotoViewer.onStop برای video)؛ `PauseOnMinimize.kt` جدید؛ سه کلید با پیش‌فرض حفظ رفتار امروز (video روشن، voice/round خاموش) |
| تنظیمات و لوکیل | انجام شد | سکشن «پخش در پس‌زمینه» در MEDIA schema + انتخابی canvas و ردیف دوخطی rhythm در Material3 (شرطی زیر MD3 player) + SearchRegistry؛ ۱۳ استرینگ ×۱۰ لوکیل |
| اعتبارسنجی | انجام شد | چکرها پاس (check-translations ۲۶۲۷ کلید ×۹ = ۰ مشکل، sort-strings، xgramchecker بدون dead string و بدون کلید بی‌hook جدید، lint-patches بدون یافته از پچ‌های جدید)؛ استک **767/767**؛ دو دور فیکس کامپایل: ۱) BottomSheet در پایه Dialog است نه View → width/height از root container؛ ۲) Canvas.eraseColor از stubهای API 36 حذف شده → Bitmap.eraseColor؛ دور سوم سبز |
| release | انجام شد | بیلد beta سبز (پست کانال CI) → **v13.4.6-release.9** با ۲ APK منتشر شد (arm64 60.4MB + plugins 63.1MB)؛ گام Upload آن را به کانال پست کرد |
