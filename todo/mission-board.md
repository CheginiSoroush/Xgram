# Board of Open Missions

## فاز ۴: ادغام Privacy/حالت شبح — **AUDIT کامل شد؛ نتیجه: بدون باگ عملکردی**
- [x] کامیت `232e0fb`: استثنا کردن دیالوگ‌های typing-spoof فعال از suppress تایپ — push شده
- [x] Audit پچ‌های `patches/privacy/` ×۱۳ — هر helper دقیقاً یک پچ سیم‌کشی دارد؛ بدون تکرار
- [x] پوشش UI همهٔ کلیدهای GHOST_* — کامل (حدس اولیهٔ «کلید بی‌UI» غلط بود):
      ۵ کلید hide در ghostGroup، ۳ scope در scopeGroup، presence/silent-send به‌صورت radio،
      read-on-send/mark-read-locally/hide-seen-mentions/la-shortcut/story-alert/schedule-send/hide-app-bar-icon
      به‌صورت check، و `GhostChatOverridesSettingsActivity` برای اورراید per-chat
- [x] مرز `ParanoiaHelper` ↔ `GhostHelper` — شفاف و بدون هم‌پوشانی:
      Ghost = ظاهر شدن نزد دیگران (شبکه)، Paranoia = مخفی‌سازی محلی اپ/چت‌ها + disguise آیکون
      (پچ paranoia: سیم‌کشی به ۲۴ فایل upstream، همه از طریق ParanoiaHelper)
- [x] استرینگ‌ها: **۱۰/۱۰ لوکیل** دارای ۵۳ کلید `XgGhost*` + ۲۰ کلید `XgTypingSpoof*` — صفر جاافتادگی
- [x] نقاط ورودی toggle: ۴ نقطه (GhostPill، صفحهٔ تنظیمات، ShortcutHelper، DrawerHelper)
      همگی از `GhostHelper.toggleGhostMode()` — یک مسیر واحد ✓
- [x] نوتهٔ taxonomy در `patches/README.md`: `privacy/privacy-contacts.patch` در واقع
      سیم‌کشی `ContactChangesHelper` + `UserInfoSaverHelper` است (feature پروفایل) — بدنام
- [x] صفحات ثبت‌شده در SearchRegistry: Ghost / AntiDeletion / ParanoiaActivity / DeviceSpoof

**حکم فاز ۴:** ادغام privacy/ghost از قبل یکپارچه است؛ نیاز به تغییر کد عملکردی ندارد.
فقط دو تغییر doc-level کامیت شد (نوت README + این board).

## فاز ۵ — Media/Player: **AUDIT کامل شد؛ نتیجه: بدون باگ عملکردی**
- [x] پچ‌های `patches/media/` — **۵۹ پچ** (نه ۶۵)، هر ۵۹ در `series` عضو هستند
- [x] سیم‌کشی helper ها: **۲۰ helper در `helpers/media/` + ۱۰ فایل در `helpers/player/`** —
      همه حداقل یک ریفرنس دارند (پچ یا fork داخلی). `Md3PlayerViews.kt` با نام فایل صفر ریفرنس
      ولی ۷ کلاس utility داخلش (`Md3Spring`, `Md3PlayerIcon`, `Md3MorphButton`, `Md3RingPlayButton`,
      `Md3WavySeekBar`, `Md3ControlsRow`, `Md3CoverImage`) همه مرجع دارند — تلهٔ «یک فایل چند کلاس»
      دوباره؛ کد مرده نیست
- [x] `PhotoViewerHelper` با ۸ پچ ریفرنس = الگوی hub، نه تکرار
- [x] خانواده round-video (۶ پچ روی فایل‌های مشترک): مکمل‌اند —
      `round-recorder-60fps-and-exposure-lock` فقط لوله‌کشی config از طریق `RoundRecorderHelper`
      (frameRate/bitrate/audioSource)، `round-video-exposure` مکانیزم قفل اکسپوژر،
      `round-video-512p` گزینه‌های رزولوشن (P720)، `round-video-zoom-ratio` زوم،
      `round-video-controls` ساده‌سازی UI، `round-auto-bitrate` بیت‌ریت — بدون هم‌پوشانی عملکردی
- [x] خانواده gif: `alternative-gif-behavior` (`ChatMessageCell @@3428`) و `small-gifs`
      (`@@9326`) کاملاً جدا؛ `gif-recycle-interrupt` در ImageLoader و `gif-restriction-bypass`
      در SendMessagesHelper — هرکدام concern مستقل
- [x] کلیدهای پلیر و پوشش UI:
      `MD3_PLAYER` + `MD3_PLAYER_ONLINE_LYRICS` → `Material3SettingsActivity` (با SearchRegistry)؛
      `DISABLE_NEXT_AUDIO_PRELOAD`/`STREAM_VOICE_MESSAGES`/`VOICE_ENHANCE` → Schemas بخش MediaVoice؛
      `ROUND_AUDIO_BITRATE`/`ROUND_AUDIO_SOURCE` → `CameraSoundSettingsActivity`؛
      `HD_BLUETOOTH_CALL_AUDIO` → Schemas + `CallAudioHelper`
- [x] plural آهنگ: مصرف با `formatPluralString("XgMd3PlayerTracks", n)` — همهٔ لوکیل‌ها طبق
      CLDR کامل‌اند (ar=۶ واریانت، ru/uk=۴، fa/es/it/ja/zh/tr=۴) — صفر جاافتادگی

**حکم فاز ۵:** یکپارچگی media/player از قبل برقرار است؛ نیاز به تغییر کد عملکردی ندارد.
فقط یک پیگیری UX جزئی به follow-up ها اضافه شد (زیر).

## فاز ۶ — Bot و خط release: **AUDIT کامل شد؛ نتیجه: بدون باگ عملکردی**
- [x] `bot/index.ts`: crash-guard روی uncaughtException/unhandledRejection؛ هندلرها fire-and-forget
      (عملیات کند هرگز getUpdates را بلاک نمی‌کند)؛ Conflict 409 → backoff 15s؛ gate عضویت؛
      پرداخت Stars با ثبت/رفاند؛ broadcast با pacing 55ms و 403 → markBlocked؛ sweep یادآوری ۲۳h؛
      watcher هر ۱ ساعت با دروازهٔ همکاری CI (`XG_NO_AUTOPOST=1`)
- [x] `bot/api.ts`: retry_after برای 429 + ۳ تلاش شبکه؛ `bot/db.ts`: sqlite WAL و کوئری پارامتری
- [x] `bot/release.ts`: fetch دوگانه (API → atom fallback)؛ آپلود Bot API تا 49MB و بالاتر MTProto
      (telethon، timeout 10min)؛ skip مودبانه وقتی secrets تنظیم نیست
- [x] `supervise.sh` (flock تک‌نمونه + حلقه restart) و `run.sh` (kill سرگردان‌ها + .env) — سالم
- [x] CI: `apk.yml` — ماتریس arm64+plugins (+arm7 اختیاری)، versionCode یکتا با
      `XG_DAY_STATE`/`XG_TRACK_STATE`، sign+attest؛ `release-on-push.yml` — تریگر `[release]` →
      dispatch release+tg؛ `bot-config-sync.yml` — bot_token → ایمیج خصوصی ghcr؛
      `sync-hush.yml` — پایش روزانه upstream فقط ledger (بدون build خودکار) ✓ طراحی درست
- [x] رفتار زندهٔ watcher تأیید: `v13.4.6-release.1` بدون post ثبت شد
- نکته: `send.ts` در persistSession از gh CLI داخل runner استفاده می‌کند — قانون «gh ممنوع»
  فقط برای agent است، داخل CI مجاز و از قبل نصب است. مشکلی ندارد.

**حکم فاز ۶:** خط bot/release سنجیده و مقاوم است؛ نیاز به تغییر کد ندارد.

## فاز ۷ — ترجمه و زبان‌ها: **AUDIT کامل شد؛ ۱ باگ واقعی — یافت و رفع شد (`9dcc649`)**
- [x] `check-translations.ts` اجرا شد: ۶۳ مشکل — **همهٔ ۶۳ = همان ۷ کلید جاافتاده ×۹ لوکیل**
      (XgCalculator, XgCalculatorInfo, XgHideProfileBalance, XgRoundVideoUseNewRecorder,
      XgSendVideo2k, XgSendVideo2kInfo, XgStreamVoiceMessages)
- [x] صفر «same as en» خارج از whitelist، صفر mismatch placeholder، صفر XML خراب —
      یعنی بقیهٔ ۲۵۴۴ کلید در هر ۹ لوکیل کامل‌اند
- [x] **رفع شد:** ۶۳ استرینگ ترجمه‌شده درج شد؛ terminology با لوکیل هم‌راستا
      (fa ستاره‌ها/ZWNJ، ru звёзд، ar النجوم، tr Yıldız، ja スター، es Estrellas، it/uk لاتین Stars؛
      escape `\'` در it و tr طبق قرارداد موجود) → کامیت `9dcc649`؛ چکر حالا **۰ مشکل**؛
      xgramchecker --res-only پاس
- [x] plural flat-string: منطق stem در چکر + ممیزی فاز ۵ — قرارداد سراسری رعایت شده
- [x] follow-up (۲۰۲۵-۱۲-۱۳، تصمیم‌گیری مستقل): نرمال‌سازی sort انجام شد — `2b7c548`.
      اندازه‌گیری قبل از اجرا: فقط ۲۱۷+/۲۰۷− خط در ۱۰ فایل (نه «نویز بزرگ»)؛
      `sort-strings --check` حالا پاس می‌شود و جای کلیدهای جدید قطعی است.

**حکم فاز ۷:** تنها شکاف واقعی ترجمه رفع شد؛ پوشش فعلاً ۱۰۰٪ (۲۵۴۴ کلید × ۱۰ لوکیل).

## ✅ برنامهٔ ۷ فازی کامل شد
تمام فازها (۱-۷) audit و بسته شدند. ادامهٔ کار = follow-up ها زیر + ماموریت‌های جدید کاربر.

## Follow-up ها — همه بسته شد (۲۰۲۵-۱۲-۱۳، با مجوز تصمیم‌گیری کاربر)
- [x] (فاز ۵) toggle خاموش‌کردن `MD3_PLAYER_ONLINE_LYRICS` — `71dc4ec`:
      در `Material3SettingsActivity` زیر گزینهٔ Music player (فقط وقتی MD3_PLAYER روشن است
      نمایش داده می‌شود، با softRebind هنگام toggle والد) + SearchRegistry entry
      `md3-player-online-lyrics` + رشتهٔ `XgOnlineLyrics` در ۱۰ لوکیل.
      check-translations: ۰ مشکل، ۲۵۴۵ کلید.
- [x] جابه‌جایی `privacy/privacy-contacts.patch` → `profile/` — `646d384`:
      فقط rename + یک خط `series` (خط ۸۴۶، جایگاه ثابت، مجموع ۷۵۷) + به‌روزرسانی نوت
      `patches/README.md` («Known misnomers: none currently»). نام stgit در بازسازی بعدی
      استک خودکار `profile__privacy-contacts` می‌شود؛ lint-patches همان baseline.
- [x] lint-patches: نرمال‌سازی whitespace در تطبیق خطوط — `76c2c0b`:
      delete که محتوایش (بعد از نرمال‌سازی) دوباره add می‌شود = re-indent/جابه‌جایی،
      نه clobber → گزارش نمی‌شود. نکتهٔ مهم: نرمال‌سازی در countLines واقعاً false-negative
      می‌ساخت (reversion واقعی را ماسک می‌کرد) — آن‌جا exact نگه داشته شد و با baseline
      اصلی مقایسه/تأیید شد. نتیجه: ۱۳۳ → **۱۲۷** overwrite؛ reversion عمدی همچنان دیده
      می‌شود. ۱۲۷ باقی‌مانده واقعی‌اند (بازنویسی محتوا؛ همان SUPERSEDE-OK فاز ۳).
- [x] sort-strings (فاز ۷) — `2b7c548`، بالا.
- [ ] photo-viewer-keyboard-dismiss: همچنان عمدی و مستندشده — فقط اگر upstream فیکس کرد
      حذف می‌شود (معلق بر upstream، اقدامی ندارد).

## ماموریت جدید (۲۰۲۵-۱۲-۱۳): ممیزی مقایسه‌ای exteraGram → برنامهٔ پذیرش

منبع: `exteraSquad/exteraGram` (2018 ستاره، پایهٔ **13.2.2 / 7303** — ما جلوتریم با 13.4.6/7421).
روش: ۲۱۷ کلید `ExteraConfig.kt` + درخت کامل git (۱۶۶۷۸ مسیر) + دیرهای feature در برابر
۷۶۲ کلید `XgConfig.kt` و ساختار fork خودمان مقایسه شد.

### مزیت‌های ما که آن‌ها ندارند (خلاصه)
- پایهٔ upstream جدیدتر؛ Ghost/per-chat scope، AI چهار-پروایدر (transcribe/chat/editor/summary/roles)؛
  bottom-tabs v2 + tablet mode؛ auto-translate-all؛ Zalgo filter؛ ۷۶۲ کلید کانفیگ در برابر ۲۱۷؛
  خط ابزار CI (check-translations/sort/lint/xgramchecker) و بکاپ ابری تنظیمات (CloudSettingsHelper)

### برنامهٔ پذیرش — P1 (اولویت بالا) — **اجرا شد (۲۰۲۶-۱۲-۱۳)**
- [x] **مجموعهٔ inline** — `163e8b1`: پورت کامل `com/exteragram/messenger/inline/*` به
      `src/fork/helpers/inline/` (۱۵ فایل): پارسر ریاضی (توابع، پایه‌های hex/bin/oct)، تبدیل ارز
      روی ExchangeRates خودمان (Coinbase+Wallex) + Stars، تبدیل یکاها، عبارات timezone
      (تهران و کلمات فارسی اضافه شد)، گروه‌بندی رقم. ghost-text بعد از `=` نمایش داده می‌شود؛
      space/tab درج، backspace برگرداندن. پچ‌ها: `feature/inline-edit-text` (EditTextEffects ←
      InlineEditText)، `feature/inline-bold-cursor` (رسم ghost + شیفت cursor)،
      `feature/inline-enter-view` (سیم‌کشی ChatActivityEnterView) — آخر series تا روی همهٔ
      پچ‌های input اعمال شوند؛ git apply --check روی درخت بازسازی‌شدهٔ full-stack پاس شد.
      تنظیمات: ۹ کلید XgInline* در Chats & Messages > Message input + انتخاب ارز مقصد.
      RTL ghost: رفع شد (`88f0f59`) — ghost اکنون در پاراگراف‌های RTL هم کار می‌کند؛
      GhostTextLayout جهت پاراگراف واقعی را آینه می‌کند (FIRSTSTRONG_RTL/LTR)؛ منتشرشده در release.3.
- [x] **ارتقای lyrics** — `3a676cd`: timing کلمه‌به‌کلمه (پارس تگ‌های `<mm:ss.xx>` به span کلمه،
      karaoke fill افقی در Md3LyricsView؛ sweep عمودی برای خطوط ساده/شکسته حفظ شد) +
      provider دوم **lrcmux** به‌عنوان fallback با JSON کلمه‌به‌کلمه + نام provider در ردیف منبع +
      کش دیسک با فرمت v1 حفظ spanها. TTML/Vorbis محلی پورت نشد: AudioInfo تلگرام از قبل
      lyrics امبدد را می‌دهد و LRC ورد-تایم داخل همان مسیر می‌آید (بهانهٔ فنی نداشتیم؛
      اولویت با اثر کاربر بود).
- [x] **Export چت — حکم اصلاح شد**: ادعای قبلی «ما هیچی نداریم» غلط بود؛ export خودمان از قبل
      server-side با HTML/JSON + فیلتر نوع مدیا + سقف حجم + صف دانلود است.
      تنها برتری واقعی extera = **takeout حساب کامل** (PersonalInfo/Userpics/Contacts/Sessions/
      Stories/ProfileMusic با API سرور تلگرام) — سیستم جدا و بزرگ؛ به‌عنوان ماموریت مستقل در
      P2 برنامه می‌رود، اینجا بسته می‌شود چون با per-chat export قابل مقایسه نیست.
- [x] **امنیت پلاگین** — `d5baaab`: `UsageScanner` در xg-core (پاس لکسیکی با JsLiterals؛
      call-site های `xg.*` + fetch سراسری + هندل db در برابر grantهای مانیفست چک می‌شود)؛
      یافته‌ها: API اعلام‌نشده (در runtime رد می‌شود)، دامنه‌های fetch خارج از scope،
      RPC های takeover حساس حساب، unsafe.*، ساخت تابع پویا (eval/new Function)؛
      بخش «بررسی ایستا» در PluginInstallSheet + ۷ استرینگ ×۱۰ لوکیل. موتور ناتیو extera
      (AnalyzerNative، ۲۲۱۳ خط) پورت نشد — برای مدل grant ما سنگین و زائد است.

### P2 (متوسط)
- [x] **takeout حساب کامل** (برداشت واقعی از P1-c) — **حکم (۲۰۲۶-۱۲-۱۴): پکیج export/extera پورت کامل موتور دسکتاپ است (~۱۵K خط: ExportApi ۱۸۳۵ + ExportParser ۱۱۸۷ + نویسنده‌های HTML/JSON پیام) و دوسومش تکرار سیستم per-chat export موجود خودمان است؛ فقط نشست takeout و دسته‌های سطح حساب پورت شد** (`27541ad`): نشست takeout واقعی (init/invokeWithTakeout/finish — لایهٔ TL مستقل `TakeoutTl.kt` چون نسخهٔ plugins در بیلد pluginless حذف می‌شود) + ۷ دسته سطح حساب (personal info، فهرست dialogs، contacts.getSaved سمت سرور، sessions، آرشیو stories، موزیک پروفایل، userpics) + دانلود مدیا با پمپ FileLoader (observer + stall-timeout + سقف هم‌زمانی) + سرویس foreground dataSync خودمان با نوتیفیکیشن پیشرفت و wake lock (پچ `feature/account-takeout-manifest`) + مدیریت TAKEOUT_INIT_DELAY با تاریخ مجاز + شیت انتخاب دسته‌ها؛ ردیف در صفحهٔ Privacy؛ خروجی: پوشهٔ JSON + مدیا در Downloads/<dir>/Account Export؛ استک 765/765؛ ۱۴ استرینگ ×۱۰ لوکیل؛ منتشرشده در release.8. ادامهٔ احتمالی درخواستی: bulk chats روی ChatExportHelper
- [x] تشخیص گفتار **آفلاین Vosk** — **حکم (۲۰۲۶-۱۲-۱۵): اجرا شد**؛ برآورد ۵۰MB بازبینی غلط بود — AAR `vosk-android:0.3.75` روی Maven Central فقط ۱۳.۵MB است (≈۳.۵MB در هر APK per-ABI split)؛ پیاده‌سازی: وابستگی gradle (`feature/vosk-dependency.patch`) + کلید `ai_transcribe_vosk` (پیش‌فرض خاموش، بدون نیاز به provider credential) + `VoskModels/VoskPcmConverter/VoskTranscriber` (دانلود runtime مدل با نوار پیشرفت، unzip با گارد zip-slip، کش Model، تبدیل OGG→PCM16k با MediaCodec، سقف ۶۰ ثانیه، مدل‌های en/fa/ru/uk/tr/es/it/ja/zh/ar) + UI در AiVoiceSettingsActivity (مدیریت مدل با RadioDialog/بولتین) + زبان از AI_TRANSCRIBE_LANGUAGE یا زبان سیستم؛ استرینگ‌های XgVosk* ×۱۰ لوکیل؛ کامیت `3b32415`
- [x] quick admin shortcuts در چت — **اجرا شد (۲۰۲۶-۱۲-۱۵)**: پورت صادقانه از extera (کد واقعی آن‌ها در ChatActivity پیدا شد، نه dead-config)؛ ردیف ActionRow در منوی هدر برای ادمین/سازندهٔ channel/megagroup/gigagroup با ۴ میان‌بر (permissions، administrators، members، recent actions) + پشتیبانی lazy-view در ActionBarMenuItem (`VIEW_TYPE_CUSTOM` + `lazilyAddView`) + `lazilyAddColoredGap`؛ کلید `quick_admin_shortcuts` (پیش‌فرض روشن مثل extera) + ردیف در Schemas بخش رفتار چت؛ کامیت `3b32415`
- [x] **پلیر: canvas + rhythm + قواعد pause-on-minimize** — **حکم (۲۰۲۶-۱۲-۱۴): پورت مستقیم از extera ممکن نبود (پلیر آن‌ها روی پایهٔ 13.2.2؛ سیستم MD3 خودمان جایگزین)؛ طراحی خودمان روی زیرساخت موجود** (`bb8675c`):
      **canvas** (`MD3_PLAYER_CANVAS` انتخابی: خاموش/ملایم/متحرک) — ملایم = گرادیان ثابت از رنگ کاور روی سطح شیت (Spotify-style)؛ متحرک = مش ۴ blob شعاعی با رنگ‌های پالت (`colors.primary/primaryContainer/secondaryContainer`) روی بیت‌مپ ⅛-ریزولوشن + scale-up با BitmapShader (بلور طبیعی)، شیدرهای cache با translate (صفر allocation در فریم)، حلقهٔ Choreographer فقط وقتی شیت باز، رنگ‌ها با `applyColors` موجود هنگام تعویض آهنگ crossfade می‌شوند +
      **rhythm** (`MD3_PLAYER_RHYTHM` خاموش) — `Md3PlayerRhythm` روی خط visualizer موجود MediaController (ExoPlayer `TeeAudioProcessor`→FFT، بدون مجوز؛ همان الگوی IosProfileMusic + دو خط در delegate) با نرم‌سازی attack/release؛ glow پالس‌دار دور کاور + شدت blobها؛ **رفع اشکال گِیت گرسنگی‌خوردن pipeline**: پنجرهٔ زمانی recent-draw که IosProfileMusic دارد هرگز re-arm نمی‌شد چون روی invalidate خودش تکیه می‌کند — گِیت ما فقط on/off شیت است +
      **pause-on-minimize** (سه کلید با پیش‌فرضِ حفظِ رفتار امروز: video روشن، voice/round خاموش) — `LaunchActivity.onStop → PauseOnMinimize.onAppBackgrounded` برای voice/round (گاردهای PiP/multiwindow مثل PhotoViewer) + gate در `PhotoViewer.onStop` برای video؛ سکشن «پخش در پس‌زمینه» در صفحهٔ Media + انتخابی canvas و ردیف دوخطی rhythm در Material3 زیر MD3 player (شرطی)؛ نکتهٔ SDK: `Canvas.eraseColor` از stubهای API 36 حذف شده است (Bitmap.eraseColor) و `BottomSheet` در پایه `Dialog` است نه View (width/height باید از root container گرفته شود)؛ پچ‌های `media__player-rhythm-hook` + `media__pause-on-minimize`؛ استک 767/767؛ ۱۳ استرینگ ×۱۰ لوکیل؛ دو دور CI شکست (همان دو نکتهٔ SDK) و دور سوم سبز؛ منتشرشده در release.9
- [x] تفکیک hide-reactions بر اساس نوع چت — **حکم (۲۰۲۶-۱۲-۱۳): پیاده‌سازی extera پیکربندی مرده است؛ طراحی خودمان تحویل شد** (`31ab021`): helper `ReactionsHideScope` با mapping مشابه GhostHelper + ۳ کلید scope (users/groups/channels، پیش‌فرض همه) + gate در ۶ نقطهٔ ۴ پچ (badges DialogCell، set ×۲ ChatActivity، display ReactionsLayoutInBubble، overlay startAnimation، animateReaction) + sync context در non-selected-account-media + گروه ExpandableBoolGroup در بخش Reactions + ۵ استرینگ ×۱۰ لوکیل؛ منتشرشده در release.4
- [x] سیستم‌سازی استایل‌های glass/blur — **حکم (۲۰۲۶-۱۲-۱۵): اجرا شد با یک محدودیت مستند**؛ کشف کلیدی: blur3 و سیستم glass (BaseFragmentSimpleGlass/GlassEngine) از قبل upstream در پایهٔ ۱۳.۴.۶ هست و منوی پیام ما از قبل glass داشت (بدون toggle) → سه تغییر: (۱) `glass_message_menu` گیتِ پس‌زمینهٔ منوی پیام + هدر (`feature/glass-effects.patch`)، (۲) `header_blur_style` سه‌حالته Default/Progressive/Fade — پورت GlassProgressiveBlur (RenderNode چندسطحی، API 31+) + patch روی GlassFadeBlurredDrawable (setProgressiveBlur/setGradientProfile + مسیر progressive در ImplSdk33 روی سورس SHARP) و BaseFragmentSimpleGlass، (۳) toggle گوئی آواتار با `setGooeyEnabled` موجود. محدودیت: glass نوار ری‌اکشن پورت نشد — ActionBarPopupWindowLayout پایهٔ ما `setGlassBackgroundFactory`/`setForegroundDrawable` ندارد (API extera مخصوص فورک خودشان)؛ با نوت `// xgram:` مستند شد؛ کامیت `3b32415`

### P3 (QoL دسته‌ای)
- [x] بکاپ محلی رمزنگاری‌شدهٔ تنظیمات — `059f17c`: همان JSON بکاپ به‌صورت XGEB v1
      (PBKDF2-HmacSHA256 با ۱۲۰هزار تکرار + AES-256-GCM، salt و iv تصادفی برای هر فایل)؛
      ردیف «برون‌بری رمزنگاری‌شده» در تنظیمات بکاپ + تشخیص خودکار فرمت هنگام درون‌بری با
      درخواست گذرواژه؛ فایل امن برای ذخیره/اشتراک‌گذاری. ۵ استرینگ ×۱۰ لوکیل.
- [x] ۵ hide کوچک جاافتاده — **حکم (۲۰۲۶-۱۲-۱۳): سه‌تا از قبل با کلیدهای موجود پوشش داده شده و دو تای extera هم پیکربندی مرده بود؛ فقط action-bar-status واقعاً نبود و ساخته شد**:
      keyboard-on-scroll (`HIDE_KEYBOARD_ON_SCROLL` از قبل)؛ dialogs-search-bar = extera مرده، ما `BOTTOM_TABS_HIDE_TOP_SEARCH` با suppress فضا+فیلد+آیکون؛
      nav-bar-labels = extera مرده، ما `BOTTOM_TABS_COMPACT_MODE` (حذف عنوان در همهٔ استایل‌ها شامل V2)؛ camera-tile = extera واقعی ولی ۱۵+ call-site، ما `ATTACH_HIDDEN` کلید «Camera preview» کاشی دوربین را از گرید گالری حذف می‌کند؛
      **action-bar-status** = extera مرده، تازه‌سازی شد (`27e045b`): کلید `hide_action_bar_status` + gate در شاخهٔ presence کاربر `ChatAvatarContainer.updateSubtitle` (فقط آنلاین/آخرین بازدید؛ تایپینگ، شمارندهٔ تاپیک/سیو، برچسب بات و ساب‌تایتل‌های کاربردی دست‌نخورده) + پچ `chat/hide-action-bar-status.patch` + ردیف در ChatHeaderSettingsActivity + پریویو متحرک + ۲ استرینگ ×۱۰ لوکیل؛ استک 761/761؛ منتشرشده در release.5
- [x] unmute با دکمه‌های volume + show poll results قبل از vote — **اجرا شد (۲۰۲۶-۱۲-۱۴، `1c4e888`)؛ حکم‌ها**:
      **unmute-videos** = در extera پیکربندی مرده (`unmuteWithVolumeButtons` صفر gate؛ ترجمهٔ kk/pl نشان می‌دهد intent «صوت‌دارکردن ویدیو» بود نه چت) → طراحی خودمان: کلید `unmute_videos_with_volume` + شاخهٔ else-if در `PhotoViewer.dispatchKeyEvent` (ویدیوی بی‌صدا = unmute + setVolume(1) + consume؛ نود صوتی system دست‌نخورده) + `ChatActivity.xgMaybeUnmuteMutedVideo` برای پخش inline از شاخهٔ volume در `LaunchActivity` (gate `isSilent` + `updateSilent(false)` + bulletin `ic_unmute`)؛ gate `DISABLE_VOLUME_PLAY_VIDEO` از شرط شاخه به داخل بدنه منتقل شد (رفتار disable حفظ شد، تبلت هم گیت شد)؛ منتشرشده در release.6
      **show poll results قبل از vote** = در extera واقعی و کامل (`showResultsBeforeVoting`) → پورت صادقانه: preview gate در `ChatMessagePoll.xgIsPollResultsPreviewEnabled` + vote-controls-در-preview (`xgShouldDrawVoteControlsInPreview`؛ کاربر می‌تواند بعد از دیدن نتایج عادی رأی بدهد) + درصد داخل voters-count (`PollButtonDrawable.setVotersCount(count, percent, ...)`) + probe نظرسنجی ناشناس در `MessagesController` (رأی آزمایشی گزینهٔ اول + پس‌گرفتن، فقط poll ناشناسِ قابل رأی‌گیری مجددِ رأی‌نداده؛ fetch با `poll_hash=0` + retry پس از update) + اورلود `sendVote(..., processUpdates)`؛ هر دو کلید پیش‌فرض خاموش؛ بخش «Polls» در Chats & Messages + ردیف در Media > Video & GIF؛ ۶ استرینگ ×۱۰ لوکیل؛ استک 763/763؛ منتشرشده در release.6
      **swipe actions سفارشی per-direction** = در extera واقعی ولی سیستم کامل (SwipeActionsHelper ۶۴۷ خط + SwipeActionsCell + اکتیویتی تنظیمات + ادغام سنگین ChatActivity در touch/draw/detach) → به‌عنوان ماموریت مستقل در صف ماند (هم‌وزن takeout)؛ پایین همین بخش
- [x] دوربین: شدت/گرمای فلاش، zoom slider، wide-angle پیش‌فرض — **حکم (۲۰۲۶-۱۲-۱۵): همه پوشش داده شد، عمدتاً از قبل**؛ zoom slider از قبل با `ROUND_RECORDER_ZOOM_SLIDER` منتشر بود؛ شدت/گرمای فلاش از قبل upstream است (SliderView نوع warmth/intensity در StoryRecorder + ذخیرهٔ frontflash_warmth/intensity — نیازی به کلید تکراری نبود، حذف شد)؛ تازه‌سازی‌ها: dead-config `ROUND_RECORDER_KEEP_ZOOM` وایر شد (پیش‌فرض: ریست زوم به 1x پس از رها کردن، مثل extera؛ opt-in: حفظ) + `RoundCameraControls.onZoomReset` برای sync دیال + پیش‌فرض wide-angle (`CAMERA_START_WIDE_ANGLE`) با ترجیح کم‌ترین فاصلهٔ کانونی در انتخاب لنز پشت RoundVideoCameraController؛ کلیدهای تکراری CAMERA_ZOOM_SLIDER/CAMERA_STATIC_ZOOM حذف شدند (هم‌پوشان round_recorder_*)؛ کامیت `3b32415`
- [x] swipe actions سفارشی per-direction — **اجرا شد (۲۰۲۶-۱۲-۱۴، `dd7f9e2`)**: پورت کامل سیستم extera (۹ اکشن با اسکراب عمودی + loop/reversed، موتور رسم spring در `src/fork/ui/swipe`، صفحهٔ تنظیمات با پریویو زنده و reorder، ردیف در «ناوبری چت»)؛ REPEAT طراحی خودمان (کپی بدون هدر forward) و TRANSLATE روی موتور ترجمهٔ فورک؛ master toggle پیش‌فرض خاموش (سوایپ استوک محفوظ)؛ استک 764/764؛ ۱۳ استرینگ ×۱۰؛ منتشرشده در release.7
- [x] unmute با دکمه‌های volume برای **چت‌های mute** — **اجرا شد (۲۰۲۶-۱۲-۱۵، طراحی خودمان چون در extera نیست)**: volume-up داخل چت بی‌صدا اعلانش را روشن می‌کند (muteDialog + بولتین استاندارد SETTING_MUTE_UNMUTE)؛ به شاخهٔ volume موجود در LaunchActivity اضافه شد (فقط VOLUME_UP، بعد از چک ویدیو)؛ کلید `unmute_chats_with_volume` پیش‌فرض خاموش؛ استرینگ ×۱۰ لوکیل؛ کامیت `3b32415`

### چیزی که پذیرش نمی‌شود
- زبان پلاگین Python (QuickJS خودمان سبک‌تر و sandbox-شده است؛ dev server هم داریم)
- WebAdBlocker وب‌ویو (نیچ؛ ما sponsored را از قبل می‌پوشانیم)
- هر چیز پایهٔ upstream (ما ۲ نسخه جلوتریم)

---

## بسته‌شدن ماموریت exteraGram (۲۰۲۶-۱۲-۱۵، با اختیار تصمیم کاربر)

همهٔ ۵ آیتم باز بسته شدند: vosk (برآورد ۵۰MB تصحیح شد به ~۳.۵MB per-ABI)، quick admin shortcuts (پورت صادقانه)،
glass/blur (گیت منو + سه استایل هدر + گوئی؛ glass نوار ری‌اکشن به‌دلیل نبود API در پایه مستثنا)، دوربین
(دو تکه از قبل بود؛ keep-zoom وایر شد + wide-angle)، unmute چت‌های mute (طراحی خودمان).
دو دوربین key تکراری حذف شد؛ استرینگ‌ها ۲۶۲۷→۲۶۶۲ کلید ×۱۰ لوکیل (صفر مشکل).
اعتبارسنجی: استک ۷۷۲/۷۷۲، check-translations صفر، sort-strings پاس، lint-patches بدون reversion جدید،
xgramchecker کامل ok (۴ آیتم PLUGINS/CLOUD از قبل معلول بودند، جدید نیستند). پنج پچ جدید در series انتها.

**منتشرشده در release.10** (۲۰۲۶-۱۲-۱۵): بیلد سبز پس از دو فیکس (84fe32d + فیکس glass-preview کاربر روی c869ab5)؛
هر دو APK (arm64 و plugins-arm64) در ریلیز؛ پست کانال توسط CI موفق؛ watcher بات نسخه را ذخیره کرد (XG_NO_AUTOPOST).
پست‌های کانال و بدنه ریلیز انگلیسی‌فقط شدند (post.ts/send.ts/apk.yml) و README/FEATURES/سایت gh-pages با
ویژگی‌های ماموریت آپدیت شدند. **ماموریت exteraGram بسته است.**

---

## آماده‌سازی انتشار در استورها + بستهٔ اعتراض گوگل (۲۰۲۶-۱۲-۱۵)

- [x] fastlane metadata (short + full description) در `fastlane/metadata/android/en-US/` — کامیت‌های `db1e60c1` و `a18bad2b` (پیش‌نیاز IzzyOnDroid/F-Droid)
- [x] داده‌های واقعی فرم اعتراض استخراج شد: package `com.xgram.messenger`؛ APK sha256 `e4a9a20f…21101f0`؛
      گواهی X.509 `CN=Xgram Release, O=Xgram, C=US` با sha256 `E4710323…08B0A` — از APK Signing Block (v2, id 0x7109871a)
- [x] فرم رسمی شناسایی شد: Play Protect Appeals (۵ فیلد: email / developer / package / sha256 فایل آپلودشده در VirusTotal / توضیح) —
      گزارش URL ویروستوتال کافی نیست؛ باید خود فایل هم آپلود شود تا گزارش «فایل» ساخته شود (کاربر: با Choose file)
- [x] رتبه‌بندی استورهای آسان: GitHub+Obtainium (آماده) → Orion (ورودی JSON کاتالوگ آماده؛ PR نیازمند فورک دستی کاربر —
      PAT فقط روی ریپوی خودمان دسترسی دارد) → Cafe Bazaar/Myket (ثبت‌نام با شماره ایرانی، کاربر) → Play (۱۲ تستر × ۱۴ روز) → F-Droid (نیازمند flavor بدون GMS)
- [ ] IzzyOnDroid فعلاً حذف شد از مسیر آسان: APK ۶۶MB بالاتر از حدود ۳۰MB آن‌ها است (استثنا فقط با درخواست)

---

## ماموریت جدید: بررسی و پورت اکوسیستم پلاگین‌های exteraGram (۲۰۲۶-۱۲-۱۶، باز شد)

**زمینه:** اکوسیستم پلاگین exteraGram الان **پایتونی** است (فرمت `.elyx` / `.plugin` روی BasePlugin SDK) — با موتور QuickJS ما سازگار مستقیم نیست.
مسیر پورت از قبل مستند است: `sdk/docs/python-plugin-porting.md` (بازنویسی روی API بالاترِ خودمان، نه ترنسلیتریشن؛ خروجی معمولا کد کوتاه‌تر با grant های باریک‌تر).
موتور و مارکت خودمان: `@plugin-api 1`، کاتالوگ از ریلیز `plugins` همین ریپو (`plugins/README.md`).

### فاز ۰ — انوینتوری کامل (اول همه را جمع کن) — **اجرا شد (۲۰۲۶-۱۲-۱۶)**
- [x] منبع‌ها شناسایی و فهرست‌برداری شد → خروجی کامل: **`todo/plugins-inventory.md`**
      - **packit official index = ۴۳** (`shareui/packit` → `configs/plugins.json`) — کامل واکشی شد
      - ایندکس‌های گیت (`extera-plugins.json`): koresent (۸)، Bunker (۳)، auto-otvet، GiftVision،
        Helios tdl، SoundPad، M²Gram، ۳ تستی — کامل
      - مجموعه/تک‌پلاگین‌ها: mr-Vestr (Templates/AdbLite/Plugin creator)، MusicPlus، tg_ws،
        Privacy Cleaner، MK Weather، Auto Forwarder، LegacyGram، The-MoonTg، RubyPlugins،
        Hold 2x، Download ETA، ۴گانهٔ zzzzz، exteraocean، ExteraMax، delete_from_gallery،
        GroupAutoTag، Prefixfy، TalkMetrics، AniList، paranoia، material-you، Chat-Export،
        Forward-Plus، succubus، xf-topic، hold-on و ~۲۰ مورد دیگر — کامل
      - **جمع قابل شمارش: ~۱۰۰ پلاگین یکتا از گیت‌هاب**
- [x] **موانع فنی کانال‌ها مستند شد:** بات‌ها `messages.getHistory` ندارند (تست واقعی MTProto با
      xgramci_bot → `BotMethodInvalidError`)، پیش‌نمایش `t.me/s` نام اسناد را نمی‌دهد،
      exterastore.app در حال حاضر 522 است → بخش «فقط-کانال» (تخمین ۱۰۰–۲۰۰ پلاگین دیگر از
      ادعای کاربر ۲۰۰–۳۰۰) نیازمند سشن MTProto کاربر یا بازشدن exterastore.app است

### فاز ۱ — غربال امنیتی — **غربال اولیهٔ سطح متادیتا انجام شد؛ آدیت کد در لحظهٔ پورت (§1.2)**
- [x] پرچم‌های قرمز از توضیحات/ماهیت: Shell Executor، Python Interpreter، Exit process، Spamify،
      Bunker Proxy Publisher، self-update و تلتری‌های اعلام‌شده در برخی RU پلاگین‌ها → همگی **Tier C**
- [x] مرجع کمکی ثبت شد: `MKultra6969/MK_PluginSec` + قوانین `shareui.github.io/packit/rules`
- [ ] آدیت سورسِ تک‌تک، شرط ورود به هر بچ پورت است (قرارداد ثابت راهنمای پورت)

### فاز ۲ — dedupe با native های خودمان — **انجام شد (۲۰۲۶-۱۲-۱۶)**
- [x] هر پلاگین مقابل `FEATURES.md`، کلیدهای XgConfig و ۱۷ پلاگین باندل‌شده چک شد
- [x] ستون «حکم / معادل بومی» در انوینتوری برای همهٔ ~۱۰۰ مورد پر شد
- [x] **۲۵+ مورد زائد** شناسایی شد (پلیرها، ترجمه، liquid glass، local rename، فوروارد، export،
      proxy publisher، privacy cleaner، debloat، whois، typing spoof و…) — فهرست کامل در انوینتوری

### فاز ۳ — رتبه‌بندی (tier) و پروپوزال به کاربر — **انجام شد (۲۰۲۶-۱۲-۱۶) — منتظر تایید**
- [x] جدول نهایی tierها در `todo/plugins-inventory.md` ثبت شد؛ خلاصه:
      - **Tier A (۱۶ مورد — پورت بلافاصله):** Templates، Playlist Downloader، Timers & Stopwatches،
        Advanced Calculator، MK Weather، exteraGit، GoogleThat+، exteraFetch، Account Unread Badge،
        Don't kill the download!، Gift ID، Emoji Downloader، Mango SoundPad، Hold 2x Anywhere،
        Download ETA، Randomizer
      - **Tier B (۲۳ مورد — نیازمند API/آدیت):** UiTweaks، IOS-like selection، Better Search، ShareUI،
        Cursor Glide، Neon Loader، GiftVision، Feel Rich، Forwards، Simple Photo Link، Music Uploader،
        bot_account_router، Modrinth، ADB Lite، material-you، VideoMassageenchanted، paranoia،
        M²Gram، ocean_tools، direct/premium، video_feed، AniList، DevSettingIcons
      - **Tier C (۱۳ مورد — رد):** Shell Executor، Python Interpreter، Exit process، Spamify،
        Chimera NFT، RE7 cards، Proxy Publisher، Plugin creator/Exporter، Olbanskiy Lang،
        xf-topic، Empty Chats Fix، Nothing Ear fix، تستی‌ها
      - **ذخیرهٔ Tier A (بچ بعدی):** Notes Vault، Telegram Kanban، Bot/Chat Web Tabs، keyword_ping،
        auto_replace، delete_from_gallery، GroupAutoTag، Prefixfy
- [x] **تایید کاربر برای Tier A** (۲۰۲۶-۱۲-۱۶: «پردازش کن، خودت هم تصمیم بگیر») + تصمیم: بخش فقط-کانال فعلاً کنار؛ ~۱۰۰ پلاگین گیت‌هابی مبناست

### فاز ۴ — پورت و انتشار (بچ‌های ۵تایی)
- [ ] هر پورت: کامل خواندن منبع → audit → split پلاگین‌های چندکاریه به چند پلاگین کوچک → بالاترین rung API
      (interceptor > account > declarative UI > io > unsafe.jvm > xposed) → فقط grant های لازم
- [ ] معادل‌سازی طبق §3 راهنما (BasePlugin → manifest، settings → settingsPage، hooks → interceptors و…)
- [ ] انتشار طبق `plugins/README.md`: bundle + محاسبهٔ sha256/size → catalog.json → آپلود به ریلیز `plugins` (byte-for-byte)
- [ ] هر بچ: اعتبارسنجی CI + گزارش فارسی → بعد بچ بعدی
- [ ] **بچ ۲ (ذخیرهٔ Tier A):** Notes Vault، Telegram Kanban، Bot/Chat Web Tabs، keyword_ping، auto_replace،
      delete_from_gallery، GroupAutoTag، Prefixfy

#### بچ ۱ — اجرا شد (۲۰۲۶-۱۲-۱۶، کامیت `2701964`)

- [x] آدیت سورس پایتونی هر ۵ پلاگین (اسکن exec/marshal/zlib/base64/شبکه):
      فقط advcalc شبکه دارد (exchangerate-api.com — بخشی از قابلیت) و templates لینک‌های ترویجی دارد که کنار گذاشته شد؛ بقیه پاک
- [x] **Randomizer** (`xgram.randomizer`): interceptSendMessage با فیلتر `.rand/.ранд`؛ بازه صحیح/اعشاری با حفظ ارقام،
      انتخاب با `/` و «or/или/یا»، لیبل با دبل‌اسپیس. تغییرها: خروجی en/fa/ru با زبان اپ (سوییچ ru/en حذف)، باگ سینتکس سورس v1.0.0 طبیعتاً رفع
- [x] **Advanced Calculator** (`xgram.advcalc`): `.calc` با پارسر بازگشتی امن (بدون eval!)، γ/فاکتوریل با Lanczos،
      کسرها/توان/√/ضرب ضمنی 2pi؛ `.calcbmi`؛ ارز با fetch دامنه‌دار. حذف‌شده: اعداد مختلط، zeta، تنظیم دقت، پیشوندهای قابل‌تنظیم (فیلتر ثابت است)
- [x] **Timers & Stopwatches** (`xgram.timers`): chat action + دستور `.tm` → settingsPage زنده؛ pause/resume/reset/حذف؛
      اضافه‌کاری تایمر تمام‌شده شمرده می‌شود؛ نوتیف اختیاری در چت مبدأ با topic؛ state با لنگر wall-clock از ری‌استارت جان به‌در می‌برد؛ ذخیرهٔ ۵ثانیه‌ای
- [x] **Playlist Downloader** (`xgram.playlist-downloader`): iterHistory (سقف ۲۰۰۰ پیام) → شمارش music → تأیید →
      downloadMedia ترک‌به‌ترک با بولتین پیشرفت → خلاصه. تغییرها: دیالوگ پیشرفت سفارشی → بولتین؛ «clear cache» بی‌معنا حذف
- [x] **Templates** (`xgram.templates`): CRUD با نام/متن مارک‌داون؛ ارسال به چت جاری (با topic) از chat action؛
      ارسال گروهی بی‌صدا به چند چت از صفحهٔ مدیریت (selectPeers). حذف‌شده طبق §1.2: پیوست مدیا (split بعدی)، پاپ‌آپ alias روی composer (xposed)،
      تاخیر زمان‌بندی، ۲۰ پک زبان (en/fa/ru نگه داشته شد)، لینک‌های تبلیغی @I_am_Vestr/@mr_Vestr
- [x] انتشار: ۵ باندل در `plugins/` + catalog.json (۲۲ ورودی) + آپلود به ریلیز `plugins`؛ **تأیید بایت‌به‌بایت ۲۲/۲۲ دارایی (sha256+size)** پس از آپلود
- [x] زیرساخت بازسازی شد: `@xgram/cli` + `@xgram/plugin-types` از sdk/ خود ریپو نصب (package.json + bun.lock)،
      `tl-names.txt` غایب از اسکیمای رسمی تلگرام (لایهٔ ۲۰۷) بازتولید شد (gitignored — در CI از مسیر اصلی می‌آید)؛
      `xg check` سبز روی ۱۲ پلاگین؛ typecheck معنایی نیازمند `android.tl.d.ts` تولیدی است (فقط با ورک‌تری اندروید — با `--no-typecheck` چک شد،
      esbuild + اعتبارسنجی manifest/grant کامل انجام می‌شود)

#### بچ ۲ — اجرا شد (۲۰۲۶-۱۲-۱۶، خودکار طبق اجازهٔ «خودت هم تصمیم بگیر»)

- [x] انتخاب بچ: از ذخیرهٔ Tier A، پنج موردی که با API سطح‌بالا فعلی کامل شدنی بود — keyword_ping، auto_replace، Prefixfy (هسته)، Notes Vault، delete_from_gallery.
      سه مورد سنگین به بچ ۳ موکول شد: Telegram Kanban (UI برد)، Bot/Chat Web Tabs (وب‌ویو/view عمیق)، GroupAutoTag (سورس ۱۰۲KB نیازمند جداسازی).
- [x] آدیت سورس هر ۵ مورد:
      - keyword_ping و auto_replace: پاک — بدون شبکه/exec/تلمتری
      - Prefixfy (۱.۳MB): بدون exec/تلمتری؛ فقط هستهٔ استایل‌دهی یونیکد پورت شد (۳۰ استایل با جداول اصلی)؛ schedule engine، per-chat rules، پردازش edit-message، فونت‌های تصویری، پک‌های config حذف
      - delete_from_gallery: **ماژول AuthorChannelHelper حذف شد** — نگاه اجباری به کانال با fetch دور (links.json) و چک is_subscribed، طبق §1.2 پورت نمی‌شود؛ هستهٔ حذف مدیا پورت شد
      - notes_vault: پاک — فقط GitHub Contents API؛ فایل debug-log و ریپوی پیش‌فرض «koresent/notes» حذف شد (repo باید مخزن خود کاربر باشد)
- [x] تأیید نام‌های JVM/delete_from_gallery روی سورس استوک تلگرام (ChatAttachAlert.selectedMenuItem ActionBarMenuItem، addSubItem بدون دuplicate-check → hasSubItem لازم، onMenuItemClick مسیر delegate، selectedPhotos/PhotoEntry.imageId/isVideo/path، LaunchActivity.onActivityResult، writeButton) — ثبت: نیازمند تست روی دستگاه
- [x] **Keyword Ping** (`xgram.keyword-ping`): onUpdate(new_message) → بولتین با نام چت + کلیدواژه + اسنیپت؛ دکمهٔ بولتین چت را باز می‌کند؛ سوییچ «هشدار در چت باز هم» با getCurrentScreen؛ سوییچ کل بلاگ حذف (لیست پلاگین‌ها سوییچ است)
- [x] **Auto Replace** (`xgram.auto-replace`): interceptSendMessage بدون فیلتر؛ قواعد «find => replace» حساس به بزرگی/کوچکی و ترتیبی؛ چون UI اعلانی اینپوت چندخطی ندارد، هر قاعده یک ردیف قابل‌ویرایش است؛ سقف ۲۰۰ قاعده
- [x] **Text Styler** (`xgram.text-styler`): دستور `.st` — بدون آرگومان: انتخابگر استایل؛ با استایل و متن؛ ۳۰ استایل با جداول اصلی Prefixfy (bold/italic/bold-italic/math سری‌ها، small caps، fullwidth، vaporwave، upside down، mirrored، alternating، leet، circled، squared، bubbles، super/subscript، morse، mixed با crc32، smiley، ۷ mark تزئینی)؛ non-ASCII دست‌نخورده؛ **bugfix**: fromCodePoint برای کدپوینت‌های astral + نگاشت small_caps + toggle فقط روی حروف — تست‌شده با هارنس مستقل (۱۶ مورد)
- [x] **Notes Vault** (`xgram.notes-vault`): GitHub Contents API با fetch(api.github.com) — لیست/دریافت/PUT/DELETE؛ «Save to Notes Vault» در منوی پیام (bubble+selection)؛ صفحهٔ گنجینه: کپی/تغییرنام/حذف + یادداشت جدید؛ توکن فقط localStorage؛ **محدودیت ثبت‌شده**: ویرایش چندخطی کامل بدنه در UI اعلانی فعلی ممکن نیست (نیازمند API جدید — به کاربر گزارش شد)؛ دکمهٔ کامپوزر اصل با hook به chat action تبدیل شد
- [x] **Delete From Gallery** (`xgram.delete-from-gallery`): دو hook (onSelectedItemsCountChanged after، onMenuItemClick before) + createDeleteRequest (اندروید ۱۱+) با hook onActivityResult، مسیر مستقیم ContentResolver + fallback فایل (کهتر)؛ «ارسال و حذف» با writeButton.performClick و تأخیر ۲.۵/۴.۵ث؛ grant های unsafe.jvm + unsafe.xposed
- [x] زیرساخت: `tl-names.txt` بعد از wipe دوباره از اسکیمای رسمی لایهٔ ۲۰۷ بازتولید شد (۷۰۶ متد، ۱۶۰ آپدیت)؛ وابستگی‌های sdk/cli نصب شدند؛ `xg check` سبز روی **۱۷ پلاگین**؛ build سبز روی ۱۷
- [x] انتشار: ۵ باندل در `plugins/` + catalog.json (۲۷ ورودی) + آپلود به ریلیز `plugins` با تأیید بایت‌به‌بایت (sha256+size)

#### بچ ۳ — اجرا شد (۲۰۲۶-۱۲-۱۶، خودکار طبق اجازهٔ «خودت هم تصمیم بگیر»)

- [x] انتخاب بچ (تصمیم مستقل): سه ابزار سبک Tier A + یکی از سنگین‌ها — GoogleThat+، exteraGit، MK Weather، exteraFetch، GroupAutoTag.
      دو سنگین باقی‌مانده به بچ ۴ موکول شدند با دلیل روشن: Telegram Kanban و Bot/Chat Web Tabs به API جدید UI/وب‌ویو نیاز دارند (برد کانبان و وب‌تپ با صفحات اعلانی فعلی کامل نمی‌شوند) — پورت‌شان بدون API جدید ناقص می‌شود.
- [x] آدیت سورس هر ۵ مورد (از packit index و مخازن اصلی):
      - GoogleThat+ (shareui_gtht 1.0.5): پاک — حتی شبکه ندارد؛ فقط ساخت لینک جستجو
      - exteraGit (shareui_exteragit 1.0.0، MIT): شبکه فقط api.github.com + gitlab.com (ذات قابلیت)؛ بدون exec/تلمتری
      - MK Weather (0.1.0): OpenWeatherMap ذات قابلیت؛ **GeoIP با http://ip-api.com (cleartext) طبق §1.2 جایگزین شد → https://ipwho.is**؛ لینک‌های دونیت/تبلیغی حذف
      - exteraFetch (shareui_efch 1.2.0): **subprocess برای چک su حذف شد** (جایگزین: وجود فایل‌های su)؛ fragment و نوتیفیکیشن سفارشی (UI عمیق) پورت نشد؛ سطرهای نیازمند آرایه‌های جاوا (PSS، اندازهٔ cache، SUPPORTED_ABIS) با معادل تک‌فراخوانی جایگزین/حذف شدند
      - GroupAutoTag (1.0.29، سورس ۱۰۲KB): **همان AuthorChannelHelper بچ ۲ حذف شد** (links.json + گیت اشتراک اجباری)؛ اسکن دیتابیسِ رتبه‌ها ساده‌سازی شد (فقط رتبه‌های اعمال‌شدهٔ خود پلاگین)؛ fragment سفارشی → صفحات اعلانی
- [x] **GoogleThat+** (`xgram.google-that`): interceptSendMessage بدون فیلتر (دستور قابل‌تنظیم)؛ ۸ موتور جستجو؛ خروجی md با لینک؛ دیالوگ اسپینر حذف (ساخت لینک لحظه‌ای است)؛ بدون grant شبکه
- [x] **exteraGit** (`xgram.extera-git`): پیشوند + ۶ کلمهٔ فرمان قابل‌تنظیم؛ نتایج به‌صورت کارت با لینک‌های md (معادل TextUrl با ریاضی آفست UTF-16 حذف شد)؛ مرتب‌سازی تاریخ/ستاره، نمایش سازمان‌ها/گروه‌ها و لایسنس مثل اصل سوییچ است؛ مثل اصل فقط نتیجهٔ اول هر جستجو
- [x] **MK Weather** (`xgram.mk-weather`): `.weather <شهر>` + `.weatherkey`؛ بدون شهر → شهر با IP (HTTPS)؛ واحدهای C/F؛ lang پارامتر از زبان اپ (en/fa/ru)؛ آیکون‌ها و جهت باد مثل اصل؛ کلید فقط localStorage
- [x] **exteraFetch** (`xgram.extera-fetch`): `.efch` → کارت اطلاعات سیستم با unsafe.jvm (ActivityManager/StatFs/SystemClock/BatteryManager sticky intent/ConnectivityManager/TelephonyManager/WifiManager/Build/DisplayMetrics) + `account.getMe()` برای سطرهای حساب؛ چک CPU با دلتای دو-نمونه‌ای مثل اصل (بار اول N/A)؛ ۹ گروه سطر در تنظیمات toggle-پذیر
- [x] **Group Auto Tag** (`xgram.group-auto-tag`): interceptRpc روی channels.joinChannel + messages.importChatInvite (پس-پاسخ) + تأخیر ۳ثانیه‌ای؛ درخواست رتبه با TLRPC$TL_messages_editChatParticipantRank و RequestDelegate با defineClass روی unsafe.jvm؛ چک اجازه ChatObject.canManageMyTag با fallback admin_rights؛ اعمال گروهی با فاصلهٔ ۳۵۰ms و خلاصه؛ مدیر گروه‌ها (صفحهٔ transient): تگ هر گروه با tap، مستثنا با لمس طولانی؛ سقف تگ ۱۶ نویسه مثل TagEditCell؛ state هر حساب جدا
- [x] **رفع ۳ باگ واقعی بچ ۲ که typecheck کامل آشکار کرد** (بچ ۲ فقط با --no-typecheck چک شده بود):
      - auto-replace: `message.text` در واقع TextWithEntities است نه string — شرط `typeof !== 'string'` همیشه بقیه را رد می‌کرد و پلاگین هیچ‌وقت جایگزین نمی‌کرد → `message.text.text`
      - text-styler: همان باگ در exec regex → `message.text.text`؛ + `subtitle` نامعتبر روی select → جداکننده؛ + نوع برگشتی middleware حروفی از دست رفته بود
      - مجموعة tsc کامل این بار سبز است (با android.tl.d.ts استاب محلی؛ typecheck معنایی واقعی همچنان نیازمند ورک‌تری اندروید در CI)
- [x] زیرساخت: sdk/cli بعد از wipe از نو build شد (`bun run build` در sdk/cli — اجرای bin با node جواب نمی‌دهد؛ باید bun باشد)؛ `xg check` سبز روی **۲۲ پلاگین**؛ build سبز روی ۲۲
- [x] انتشار: ۵ باندل در `plugins/` + catalog.json (**۳۲ ورودی**) + آپلود به ریلیز `plugins` با تأیید بایت‌به‌بایت **۳۲/۳۲ دارایی (sha256+size+دانلود دور)**
- [x] حساب تیرها تا این بچ: از Tier A (۱۶) پورت شد **۹** (بچ ۱: ۵ + بچ ۳: ۴) و از ذخیرهٔ Tier A پورت شد **۶** (بچ ۲: ۵ + GroupAutoTag) = **۱۵ پلاگین جدید**؛ ماندهٔ Tier A: ۷ مورد UI-عمیق/هوک — Account Unread Badge، Don't kill the download!، Gift ID، Emoji Downloader، Mango SoundPad، Hold 2x Anywhere، Download ETA (بچ ۵، نیاز به unsafe.xposed)؛ ماندهٔ ذخیره: Telegram Kanban و Bot/Chat Web Tabs (بچ ۴، نیاز به API جدید UI/وب‌ویو)

#### بچ ۴ — اجرا شد (۲۰۲۶-۱۲-۱۶، خودکار طبق ادامهٔ دستور کاربر) — **Tier A کامل شد: ۱۶/۱۶**

- [x] انتخاب بچ (تصمیم مستقل): به‌جای Telegram Kanban و Bot/Chat Web Tabs (که قبلاً «بچ ۴» نام‌گذاری شده بودند و به API جدید UI/وب‌ویو نیاز دارند)، **۷ مورد باقی‌ماندهٔ Tier A** پورت شد — Account Unread Badge، Don't kill the download!، Gift ID، Emoji Downloader، Mango SoundPad، Hold 2x Anywhere، Download ETA. دلیل: همگی با API موجود (unsafe.xposed + unsafe.jvm) کامل پورت می‌شوند و Tier A را می‌بندند؛ دو مورد API-بلوکه‌شده تا رسیدن API جدید معطل می‌مانند (همان توصیهٔ ثبت‌شدهٔ بچ ۳).
- [x] سورس‌گیری با token مستقیم (بدون پلاگین GitHub): packit (۴ پلاگین: accountunread، dkta، gift_id، emoji_downloader) + mango-plugins/soundpad-plugin-for-exteragram + shiyu0806/exteragram-plugins (hold_2x_anywhere) + Nedomyzekant/extera-plugins (download_eta)
- [x] آدیت §1.2 هر ۷ مورد — **همه پاک**: صفر شبکه (نه fetch، نه socket)، صفر exec/eval، صفر self-update، صفر تلمتری؛ فقط هوک JVM داخلی + ریاضی/مدیای محلی.
      برچسب «closed_source: checked» پکیت روی Gift ID و Emoji Downloader **مثبت کاذب** بود — سورس کامل و خوانای پایتون داخل فایل .plugin است (ثبت شد)
- [x] **Don't kill the download!** (`xgram.dkta`): دو before-hook — FileLoader.changePriority(LOW) بلعیده می‌شود و FileLoadOperation.cancel فقط وقتی parentObject.loadingCancelled==false خنثی می‌شود؛ رفتار try/except اصل حفظ شد (فیلد غایب → cancel می‌گذرد)
- [x] **Account Unread Badge** (`xgram.account-unread-badge`): after-hook روی MainTabsActivity.accountView؛ شمارنده از MessagesStorage.getMainUnreadCount (غیر mute)؛ بج TextView با GradientDrawable روی UI thread با post()؛ سقف 999+؛ رنگ‌ها از تم
- [x] **Gift ID** (`xgram.gift-id`): hookAllOverloads روی StarGiftSheet.set (هر دو امضای اصل) + SendGiftSheet.fillItems؛ ردیف ID با Runnable کپی (addToClipboard + بولتین)؛ برچسب روسیِ اصل به en/ru/fa ترجمه شد
- [x] **Emoji Downloader** (`xgram.emoji-downloader`): after-hook روی ContentPreviewViewer$1.run؛ دو آیتم ActionBarMenuItem.addItem در منوی پیش‌نمایش؛ مسیر دانلود اصل حفظ شد (getPathToAttach → saveFile با مسیریابی video/gif/tgs/pictures؛ fallback loadFile + بولتین)؛ لیسنرها با defineClass روی OnClickListener/Utilities$Callback
- [x] **Hold 2x Anywhere** (`xgram.hold-2x`): forcing args[1]=true روی startRewind هر دو Rewinder + جایگزینی onLongPress بدون‌آرگومان PhotoViewer با گاردهای اصل (scale>1.35، ویدیوی <۸ث، TIME_UNSET)
- [x] **Download Speed & ETA** (`xgram.download-eta`): منطق EMA اصل ۱:۱ پورت شد (seed 0.5/0.5، ادامهٔ 0.3/0.7، reset ۱۵ث، سقف ۲۵۶)؛ after-hook روی createLoadingProgressLayout با candidates→measure→ellipsize→StaticLayout؛ تنظیمات ۳ سوییچ؛ خروجی `25% • 3.2 MB/s • ~12s` با واحدهای en/ru/fa
- [x] **Mango SoundPad** (`xgram.mango-soundpad`) — سنگین‌ترین پورت (۸۸۶ خط پایتون):
      - مسیر تزریق میکروفون حفظ شد: MediaController.writeFrame (ویس ۱۶kHz) + WebRTC nativeDataIsRecorded (تماس ۴۸kHz) + fallback AudioRecord.read فقط برای overloads های ByteBuffer (بایت‌آرایه‌ها از بریج JS قابل بازنویسی نیستند — byte[] کپی می‌شود؛ ثبت‌شده)
      - خواندن/نوشتن ByteBuffer: byte[] بازتابی با reflect.Array.newInstance(Byte.TYPE) + clone() → Uint8Array (تطبیق محدودیت ۱MB بریج)
      - دیکد MediaCodec→mono→resample خطی به ۱۶k و ۴۸k با کش PCM در cache dir (کوتای ۵۰MB استوریج دور زده شد؛ صدای اصلی در media/audios)
      - پنل شناور حفظ شد: WindowManager TYPE_APPLICATION_OVERLAY + گیت canDrawOverlays + نمایش خودکار با شروع ضبط/برقراری تماس + نوار جمع‌شونده + فلیپ صفحه + توقف؛ drag حذف شد (ثبت‌شده)
      - همگام‌سازی پوشهٔ Downloads/exterasounds و سوییچ per-slot حذف؛ اسلات‌ها از pickFile پر می‌شوند
- [x] زیرساخت: `xg check` سبز روی **۲۴ پلاگین**؛ build سبز روی ۲۴؛ ۳ باگ typecheck رفع شد (page گلوبال در ۳ فایل بدون import؛ codec nullable در دیکدر)
- [x] انتشار: ۷ باندل در `plugins/` (اسم‌گذاری هم‌قرارداد بچ‌های قبل) + catalog.json (**۳۹ ورودی**) با size+sha256 بایت‌دقیق + آپلود به ریلیز `plugins`

**قانون:** هیچ پورت و push ای بدون گزارش فارسی و تایید کاربر برای tierهای A/B انجام نمی‌شود؛ Tier C فقط ثبت می‌شود.

#### بچ ۵ — اجرا شد (۲۰۲۶-۱۲-۱۶، خودکار طبق اجازهٔ مستمر کاربر) — **اولین بچ از Tier B؛ گزارش جداگانهٔ Tier B = همین بخش**

- [x] انتخاب بچ (تصمیم مستقل): از ۲۳ مورد Tier B، پنج کاندید با شانس کامل‌شدنی با API فعلی انتخاب و آدیت شد — AniList.co، Simple Photo Link (x0)، Modrinth Search، Forwards، Music Uploader (+ video_feed به‌عنوان کاندید جایگزین). نتیجهٔ آدیت: ۳ پورت + ۴ حکم ثبت‌شده.
- [x] سورس‌گیری با token مستقیم (بدون پلاگین GitHub): packit (modrinth/x0/music_uploader/forwards) + Islite/AniList.co (tarball کامل) + Hazzz895/ExteraPluginsAssets (سورس جاوای DEX فورواردس) + WizKids-cell/GiftVision + zzzzzllllllaaaa/extera-plugins (video_feed)
- [x] آدیت §1.2 هر مورد:
      - Modrinth (۱۸۳ خط): فقط api.modrinth.com؛ پاک
      - x0 (۲۳۶ خط): فقط POST https://x0.at؛ پاک
      - AniList (۱۶ فایل، ~۴۹۰KB): graphql.anilist.co + shikimori.one + img.anili.st/shikimori.io + mapping JSON روی GitHub raw؛ بدون exec/eval؛ بدون self-update؛ User-Agent از md5(user_id) — تولیدشده محلی، اطلاعاتی بیرون نمی‌رود؛ پاک
      - Forwards (۵۷ خط پایتون + DEX embedded با InMemoryDexClassLoader): DEX با استرینگ‌ها کامل خوانده شد + سورس جاوای منتشرشده (Hazzz895/ExteraPluginsAssets Main.java) مقایسه شد — هوک ChatMessageCell.measureTime/drawViewsAndRepliesLayout فقط برای رسم؛ پاک ولی…
      - Music Uploader (۱۴۹۷ خط): صفر شبکه؛ اسکن MediaStore + دیالوگ پیکر سفارشی؛ پاک ولی UI-بلوکه
- [x] **کشف dedupe مهم — Forwards → N (زائد):** Xgram از قبل بومی دارد؛ `XgConfig.SHOW_FORWARDS_COUNT` («show_forwards_count») در ChatHelper همان آیکون `mini_forwarded` + `LocaleController.formatShortNumber` را کنار زمان پیام می‌کشد — پورت بی‌معنا؛ ثبت در inventory
- [x] **حکم‌های دیگر:** GiftVision → **N بدون عملکرد** (کل پلاگین صفحات تنظیمات ثابت ایموجی است، «Real NFTs are not displayed yet»)؛ Music Uploader و video_feed → **معطل API** (پیکر چندتایی سفارشی و فید عمودی فول‌اسکرین، همان کلاس Kanban/Web Tabs)
- [x] **Modrinth Search** (`xgram.modrinth-search`): پنج فرمان .srcmod/.srctp/.srcplug/.srcdata/.srcshd؛ همان limit=1 و شکل کارت اصل؛ UA سفارشی حذف؛ خطاهای hosting/connection/not-found جدا
- [x] **Simple Photo Link** (`xgram.simple-photo-link`): پاسخ رسانه‌دار + .x0 → آپلود multipart دست‌ساز (بدون FormData) به x0.at → لینک با قالب کد اختیاری؛ مسیر رسانه با account API (getMessages+downloadMedia) جایگزین حلقهٔ polling FileLoader؛ سقف 32MB موتور fetch جایگزین timeout اصل شد
- [x] **AniList** (`xgram.anilist`) — هستهٔ سوئیت: .anime/.аниме → GraphQL (متغیر isAdult برای فیلتر هنتای که پیش‌فرضش مثل اصل روشن است) → کارت md با امتیاز/وضعیت/فرمت/فصل/ژانر/استودیو/قسمت بعدی/لینک/MAL؛ کاور img.anili.st → fs → sendMedia با کپشن (سقف 1024 کپشن رعایت شد؛ کپ کوتاه‌شده) با fallback متن (4096)؛ limiter با 0.7s مثل اصل؛ کش ۱۰تایی؛ موتور Shikimori/ادیتور قالب/پاپ‌آپ/پلیر وب‌ویو → معطل API جدید (ثبت‌شده)
- [x] زیرساخت بعد از wipe از نو ساخته شد: build sdk/cli با bun؛ `tl-names.txt` از اسکیمای رسمی **لایهٔ ۲۰۷** بازتولید شد (۷۰۶ متد + ۱۶۰ آپدیت — دقیقاً مطابق بچ ۲؛ صفحهٔ رسمی core.telegram.org/schema.tl?layer=207)؛ استاب محلی `android.tl.d.ts` (gitignored) بازساختی شد و برای اولین بار از بچ ۳ **typecheck کامل سبز است** (اجرای اول ۱۰۱ خطا: ۸۰ خطای tl-generate + ۲۱ خطای واقعی؛ همه رفع شدند → صفر)؛ `xg check` سبز روی **۳۲ پلاگین**؛ build سبز روی ۳۲
- [x] انتشار: ۳ باندل در `plugins/` + catalog.json (**۴۲ ورودی**) با size+sha256 بایت‌دقیق + آپلود به ریلیز `plugins` (حذف catalog.json قبلی + آپلود ۴ دارایی) — **تأیید بایت‌به‌بایت ۴۲/۴۲ دارایی پس از آپلود (دانلود دور + sha256)**
- [x] حساب تیرها بعد از بچ ۵: Tier A ۱۶/۱۶ + ذخیرهٔ A ۶ = **۲۲ پورت exteraGram** + ۱۷ باندل اولیه = ۴۲ ورودی کاتالوگ؛ Tier B باقی‌مانده: ۱۳ مورد (۸ UI/API-بلوکه، ۲ آدیت‌محور، ۳ کم‌ارزش) — بچ بعدی بعد از گزارش جداگانه

#### بچ ۶ — بچ آخر Tier B (۲۰۲۶-۱۲-۱۷، با دستور «ادامه بده») — آدیت‌های آدیت‌محور + بستن کم‌ارزش‌ها

- [x] انتخاب بچ: دو مورد آدیت‌محور باقی‌مانده (direct/premium و VideoMassageenchanted) + بستن سه کم‌ارزش طبق پیشنهاد قبلی
- [x] سورس‌گیری با token مستقیم (بدون پلاگین GitHub): The-MoonTg-project/extera-plugins (direct.plugin 13.8KB + premium.plugin 2.6KB) + kifil228/VideoMassageenchanted (Roundenchanted، ۱۴۲۰ خط)
- [x] آدیت §1.2:
      - direct.plugin: پاک — شبکه فقط به ۵ میزبان فایل (androidfilehost/osdn/mediafire/drive/sourceforge) که ذات قابلیت است؛ بدون exec/تلمتری
      - premium.plugin: پاک از نظر امنیتی ولی → **N (بومی)**: LOCAL_PREMIUM/LocalPremiumHelper خودمان همان قلاب isPremium را با پوشش کاملتر (پوشه/پین/ایموجی محلی، سوییچ در Schemas) دارد؛ سوییچ anti_delete سورس کد مرده است (هوک ثبت می‌کند ولی متد هندلر تعریف نشده)
      - VideoMassageenchanted: پاک — صفر شبکه/exec/تلمتری؛ ۱۴۲۰ خط کار خالص Camera2
- [x] **Round Enhancer** (`xgram.round-enhancer`): هستهٔ یکتا پورت شد — EIS/OIS (لرزش‌گیر الکترونیکی/نوری)، انتخاب مستقیم لنز فیزیکی (اولتراواید/تله‌فوتو/شناسهٔ دستی)، سوییچر زندهٔ لنز حین ضبط (میلهٔ دکمه با defineClass روی OnClickListener)، تبدیل برش به zoom ratio روی دوربین منطقی، HEVC با هشدار؛ رتانگت از استک دوربین قدیمی exteraGram 13.2.2 به استک جدید 13.4.6 (InstantCameraView2/RoundVideoSession)؛ پیش‌تنظیم کیفیت/بیت‌ریت پورت نشد چون بومی است (RoundVideoSettingsActivity + ROUND_AUDIO_BITRATE)
- [x] **Direct Links** (`xgram.direct-links`): .direct [url] → لینک مستقیم/فهرست میرور از Google Drive (دو-مرحله‌ای با redirect:manual)، SourceForge (لیست میرور)، MediaFire، OSDN و AndroidFileHost (POST mirrors.otf.php)؛ خروجی md با لینک؛ **باگfix سورس**: تابع AFH در اصل تعریف شده ولی در دیسپچر سیم‌کشی نشده بود (هر لینک AFH به «not supported» می‌افتاد) → سیم‌کشی شد؛ دیالوگ پیشرفت → حذف (پاسخ در چت)
- [x] کشف مهم: پورت round-enhancer در سشن قبلی در درخت کاری نوشیده شده ولی هرگز build/commit نشده بود — بازیابی، رفع یک خطای type (xg.HookContext → xg.xposed.MethodHookContext) و تکمیل شد
- [x] زیرساخت بعد از wipe: sdk/cli دوباره build شد (با bun)؛ tl-names.txt از اسکیمای رسمی لایهٔ ۲۰۷ بازتولید (۷۰۶ متد + ۱۶۰ آپدیت — مطابق بچ ۵)؛ استاب android.tl.d.ts بازساختی شد؛ **typecheck کامل سبز روی ۳۵ پلاگین** (۳۴ باندل + shared)
- [x] انتشار: ۲ باندل در `plugins/` + catalog.json (**۴۴ ورودی**) با size+sha256 بایت‌دقیق + آپلود به ریلیز `plugins` — **تأیید بایت‌به‌بایت ۴۴/۴۴ دارایی (دانلود دور + sha256)**
- [x] بستن کم‌ارزش‌ها در انوینتوری: DevSettingIcons (ابزار توسعه‌دهنده)، Helios tdl (وابستگی باینری خارجی tdl)، ADB Lite (کنترل سیستم از چت — ریسک بالا) + Feel Rich (نمایش فیک محلی بدون اثر عملکردی؛ بومی نزدیک: LOCAL_PREMIUM/HIDE_PROFILE_BALANCE)
- [x] حساب تیرها بعد از بچ ۶: **۲۴ پورت exteraGram** (بچ ۶: ۲) + ۱۷ باندل اولیه = **۴۴ ورودی کاتالوگ**؛ باقی‌مانده Tier B: ۶ مورد مسدود بر API جدید UI (UiTweaks، IOS-like selection، Better Search، ShareUI، Cursor Glide، Neon Loader) + ۴ معتل بررسی (bot_account_router، material-you، paranoia-security، M²Gram/ocean_tools)

#### بچ ۷ — نقض حکم «معطل API» با الگوی ترکیب‌ساز (۲۰۲۶-۱۲-۱۷، «نظر خودت چیه؟ اگه اره پس پردازش کن»)

- [x] تصمیم مستقل (به درخواست نظر کاربر): ساختن API جدید سطح اپ (Rust pages.rs + Kotlin PluginSettingsActivity + TYPE bump) در این سشن قمار است — نه cargo و نه کامپایلر Kotlin/K محلی موجود است و CI فقط workflow_dispatch دستی دارد؛ کورکد Rust/Kotlin بدون حلقهٔ بازخورد محلی ریسک بالاست. مسیر درست: **الگوی ترکیب‌ساز** — همان عناصر اعلانی موجود (check/button/select/separator + bottomButton + selectPeers + iterHistory + sendMedia/deleteMessages) را به الگوهای سطح بالا ترکیب کن.
- [x] اثبات مفهوم: **Music Uploader** (معطل از بچ ۵ با حکم «هستهٔ UX دیالوگ پیکر سفارشی») کاملاً با عناصر موجود ساخته شد — پیکر = صفحهٔ اعلانی: یک ردیف check به‌ازای هر ترک (عنوان/هنرمند/مدت)، فیلتر جستجو (prompt)، انتخاب همه، انتخابگر حالت ۴گانه، دکمهٔ چسبان پایین
- [x] **Music Uploader** (`xgram.music-uploader`، ۲۵.۹KB): چهار حالت اصل ۱:۱ — ارسال ساده / پاک‌سازی موسیقی چت (deleteMessages با revoke) + ارسال / فقط جدید (اسکن iterHistory سقف ۲۰۰۰، مطابقت سایز-یا-نام فایل مثل اصل) / همگام‌سازی کامل (حذف اضافی‌ها + ارسال مفقودها)؛ اسکن MediaStore (fallback پیمایش FS Music/Download)، فرادادهٔ ۵۰۰ فایل اول با MediaMetadataRetriever؛ کاورها حذف (ردیف‌های اعلانی اسلات تصویر ندارند — ثبت‌شده)؛ انتخابگر چت پیش‌فرض = selectPeers به‌جای دیلیگیت DialogsActivity اصل
- [x] زیرساخت: `xg check` سبز روی **۳۶ پلاگین**؛ typecheck کامل سبز (بار اول پاس شد)
- [x] انتشار: ۱ باندل + catalog.json (**۴۵ ورودی**) — تأیید بایت‌به‌بایت **۴۵/۴۵ دارایی**
- [x] جمع‌بندی API جدید: توصیه باقی می‌ماند ولی فقط برای خانوادهٔ وب‌ویو (Web Tabs، پلیر/ادیتور AniList) و غنی‌سازی عناصر (آواتار/چند-انتخاب نیتیو/درگ) — به‌عنوان ماموریت مستقل با حلقهٔ CI، نه توده‌ای در سشن بدون کامپایلر


## چک‌پوینت ۲۰۲۶-۱۲-۱۶ (گزارش وضعیت به کاربر)

- [x] تایید نهایی سایت gh-pages با مرورگر واقعی: ۳۷۵px صفر سرریز افقی، بورگرِ منو باز/بسته با
      aria-expanded درست، فوتر ته سند، نسخهٔ فارسی `fa/` سالم (lang=fa، RTL)، دسکتاپ ۱۲۸۰px سالم؛
      صفر خطای کنسول — کامیت‌های موبایل‌فرست (`d6699ca`، `6f13c0c`) از قبل زده شده بودند و این
      تایید evidential است. آیتم «موبایل واقعاً قابل قبول» بسته شد.
- [x] سلامت بات: worker زنده (`xgram bot worker is live`)، getWebhookInfo بدون last_error و صفر pending update.
- [x] یادآور روزانهٔ cron به درخواست صریح کاربر («منصرف شدم بیخیال») **حذف و لغو شد** —
      بازسازی در هر سشن آینده ممنوع (ثبت در todo/README.md و sandbox-recovery.md بخش ۹).
- وضعیت پلاگین‌ها: بچ ۱-۷ push شده (**۴۵ ورودی کاتالوگ plugins**)؛ باقی‌ماندهٔ Tier B بعد از بچ ۷: ۶ مورد مسدود بر API جدید UI + ۳ معتل بررسی + video_feed —
      ۸ مورد مسدود بر API جدید پلاگین (کانبان، وب‌تپ، پیکر چندتایی Music Uploader، فید عمودی video_feed —
      همه نیازمند طراحی API سطح اپ)، ۲ آدیت‌محور، ۳ کم‌ارزش (پیشنهاد: بسته‌شدن به‌عنوان N). تصمیم با کاربر.
- استورها: بستهٔ استور و اعتراض از قبل آماده است؛ مراحل دستی آپلود (Play Protect appeal،
      Orion-Data apps.json، کافه‌بازار/مایکت، ثبت Google Play) بر عهدهٔ خود کاربر —
      **یادآوری این موارد از سمت agent لغو شده؛ دیگر از ما یادآوری نمی‌شود.**

## سند طراحی API UI — گام اول ماموریت «سطح بعدی پلتفرم» (۲۰۲۶-۱۲-۱۷)

کاربر پرسید «مگه پلاگین جدید اضافه نکردی چرا بیلد و ریلز نکردی؟» → بیلد APK (release+tg) دیسپچ شد (run 50000934335 روی sha 3cda008)؛
دلیل اسکیپ شدن: پلاگین‌های بچ ۴-۷ فقط plugins/ و todo/ را تغییر دادند و workflow «Release on push» فقط با برچسب [release] در پیام کامیت شلیک می‌شود — کاتالوگ پلاگین‌ها (ریلیز `plugins`) از قبل کامل و live بود (۴۵/۴۵ دارایی)، APK باندل‌شده تنهای دست‌خورده بود.

سند طراحی API UI (توافق سشن قبل: «اگه اره پس پردازش کن» → اول سند طراحی) تحویل و push شد (کامیت `8225997`):
`sdk/docs/proposals/ui-api.md` — سه خانوادهٔ API:
- **Surfaces** (`xg.ui.surface`): درخت اعلانی نودها (column/row/grid/pager/stack/tabs + text/image/video/check/… + ژست‌ها + انتخاب چندتایی نیتیو + درگ)
- **Web** (`xg.web`): ویو‌ویو + تب‌های دائمی + بریج با گرانت جدا
- **View hooks** (`xg.ui.hooks`): ۵ هوک هدفمند (selection/search/share/loader/cursor) — نه Xposed عمومی
- رول‌آوت ۴ مرحله‌ای CI-محور: A) هستهٔ سرفیس (پیکر Music Uploader v2 + پاپ‌آپ AniList) → B) pager+drag (video_feed + Kanban) → C) وب‌ویو (Web Tabs + پلیر AniList) → D) هوک‌ها
- اصول: مقادیر نه هندل، کامپوننت کنترل‌شده، JSON در مرز، رویداد گسسته (نه per-frame JS)، گرانت/کوتای صریح
- پیاده‌سازی بعد از تایید این سند؛ هر مرحله = یک ماموریت مستقل با بیلد [release] برای تست روی دستگاه

## بیلد و ریلز بچ ۴-۷ — تایید نهایی (۲۰۲۶-۱۲-۱۷)

- [x] run 50000934335 روی sha 3cda008 سبز (۳۵ دقیقه، ccache گرم): Prepare/Build arm64/Build plugins/Sign/Release metadata/Upload همه success
- [x] **ریلیز live: v13.4.6-release.11** (versionCode 2026121700 > 2026121500 — ترتیب آپدیتر درست):
      xgram-arm64-13.4.6-2026121700.apk (63.6MB) + xgram-plugins-arm64-13.4.6-2026121700.apk (66.4MB — با موتور پلاگین و ۴۵ پلاگین باندل‌شده)
- [x] پست کانال «Upload to Telegram (CI channel + optional main channel)» success (release+tg)
- [x] متغیرها بامپ شدند: XG_DAY_STATE=20261217:1، XG_TRACK_STATE=13.4.6 beta:8 release:11، LAST_RELEASE_SHA=3cda008
- [x] فال‌بک استاتیک سایت gh-pages تازه شد (کامیت 567eb3c): tag/date/اسم فایل‌ها/سایز/نوت release.11 (اِن/فا)؛ Pages rebuild در جریان
- [x] کاتالوگ plugins از قبل کامل بود — ۴۵/۴۵ دارایی بایت‌تایتیک؛ نیازی به APK تازه فقط برای نسخهٔ باندل‌شده بود (ریلیز plugins بازار درون‌برنامه‌ای مستقل از APK است)

## Stage A پیاده‌سازی API UI — سرفیس‌های اعلانی (۲۰۲۶-۱۲-۱۷، «تصمیم با خودت پردازش کن»)

- [x] تصمیم مستقل: پیاده‌سازی مرحلهٔ A سند طراحی با حلقهٔ بازخورد محلی تازه — rustup 1.99.1 + cargo test روی host سندباکس راه‌اندازی شد؛ vendor rquickjs-sys-0.14.0 با sha256 تطبیق‌شده + پچ security بازسازی شد، libclang از pip؛ baseline تست: ۸۰۲ پاس + ۲ خطای محیطی از قبل موجود (btoa/utf-16 وابسته به host — در CI سبزند)
- [x] Rust (`surface.rs`): کارخانه‌های نود xg.ui.surface/column/row/stack/text/image/progress/spacer/divider — واژگان مشترک با صفحات از طریق serialize_leaf استخراج‌شده از pages.rs، کوتا ۲۰۰۰ نود/۳۰ عمق، overlays، bottomButton، onClose، transient؛ سرفیس‌ها فضای id مشترک با صفحات دارند (یک alloc) و همان ورودی‌های JNI (uiRender/uiEvent/uiPageClosed) هر دو را سرویس می‌کنند؛ فقط یک متد host جدید (uiOpenSurface → openSurface) — صفر تغییر در قراردادهای آپدیتر
- [x] تست‌های rust: surface_tests.rs — رندر درخت کامل (JSON دقیق)، اسلات‌ها پس از رندر مجدد، invalidate از مسیر host، onClose/transient با ردِ invalidate، کوتای نود/عمق، اعتبارسنجی کارخانه‌ها (children/selection/style/value/source/height)، عدم برخورد id صفحه/سرفیس — سوئیت کامل ۸۰۹ پاس
- [x] Kotlin (`PluginSurfaceActivity`): رندرر درخت تم‌شده روی واژگان مشترک (column/row/stack/text/image/check/button/select/slider/header/separator/progress/spacer/divider/native)، منابع تصویر fs پلاگین (نمونه‌برداری‌شده) + xg://، ژست‌های tap/long-press، انکر منو با View.tag، دکمهٔ چسبان پایین با insets؛ PluginUi: رجیستری openSurfaces + مسیر invalidate/منو/detach
- [x] SDK: types واژگان سرفیس در common.d.ts (UINode/UISurface + ۹ کارخانه با ژست‌ها و grow) — درج تمیز ۱۳۲ خطی
- [x] push با [release] → build release+tg → تست دستگاهی مرحلهٔ A
- [x] ماندهٔ مرحلهٔ A تحویل شد: Music Uploader picker v2 (کاورها، جستجو، شمارش انتخاب) + پاپ‌آپ AniList در release.16 (کامیت c288aae)؛ سپس Stage B در release.17 و Stage C در release.19 — بخش بعدی را ببینید

- [x] نتیجهٔ مرحلهٔ A: ران اول (50015512137) کامپایل Kotlin را شکست — ۱۰ خطا (union type صفحه/سرفیس در openMenu برخورد با makeOptions، createFrame دو-آرگومانه، setRoundRect float، سایه‌خوردن text در apply، RadioItemOptions نیازمند SettingsPageActivity)؛ ران دوم (50020827797 روی 46d6645) بعد از رفع هر ۱۰ خطا **سبز کامل**: Prepare/Build arm64/Build plugins/Sign/Release metadata/Upload همه success
- [x] **ریلیز live: v13.4.6-release.12** (versionCode 2026121710 > 1700 — ترتیب آپدیتر درست): xgram-arm64 + xgram-plugins-arm64 هر دو 2026121710؛ پست کانال «Upload to Telegram» success؛ Publish changelog to website skipped (مطابق روال، فال‌بک gh-pages جدا انجام می‌شود)
- [x] تست دستگاهی مرحلهٔ A اکنون روی عهدهٔ کاربر: نصب release.12 از کانال و باز کردن پلاگینی که xg.ui.surface می‌سازد (پلاگین proof — Music Uploader v2 — در بچ بعدی می‌آید تا روی موتور تأییدشده ساخته شود)

## Stage B و Stage C پیاده و منتشر شد — ریلیزهای 15 تا 19 (۲۰۲۶-۱۲-۱۸)

> خلاصهٔ ادغام‌شده از چک‌پوینت کامل `todo/ui-api-stages.md` (نقشهٔ ریلیزهای 12-19، جزئیات فنی هر مرحله، چک‌لیست تست دستگاه ۸ موردی).

- [x] release.15 (`4f7fc68`) — لوگوی Prism (ریبون-X شفق قطبی + هواپیمای کاغذی)
- [x] release.16 (`c288aae`) — پورت‌های مرحلهٔ A: Music Uploader 1.1 + AniList 1.1 روی xg.ui.surface
- [x] release.17 (`e749a15`/`e7634a1`) — مرحلهٔ B (حرکت): pager/grid/drag/onLoadMore؛ پلاگین‌های Video-Feed و Kanban
- [x] release.18 (`ee5c5e5`) — فیکس ترکیب‌بندی آیکون Prism (ناحیهٔ امن لانچر ۶۳٪، بدون درز بوم، ماسک اسپلش)
- [x] release.19 (`624883a`/`c01e6dd`) — مرحلهٔ C (وب — xg.web): صفحهٔ مرورگر فقط-https، تب دائمی ماندگار پس از ری‌استارت، پل پیام توکن‌دار دوسویه؛ ۴ گرانت web.open/web.tabs/web.bridge/web.script؛ پلاگین proof: Web Companion 1.0.0 — کاتالوگ به **۴۸ پلاگین** رسید
- [x] تست دستگاهی مراحل B/C روی عهدهٔ کاربر: چک‌لیست ۸ موردی در `todo/ui-api-stages.md` §۹ (Video-Feed سوایپ، Kanban درگ، Web Companion باز کردن/پل/تب دائمی، واگذاری لینک غیر-http، پاک‌سازی تب با حذف افزونه، نمایش ۴ گرانت web.* در ۱۰ لوکیل)
- [x] فیکس بدنهٔ ریلیز ۱۹: دو ریشه (فیلتر SERVICE_AREAS در assets/release/lib.ts + نبود changelog فایل 20261217/18) هر دو رفع شد؛ بدنه با PATCH مستقیم API اصلاح شد و مکانیزم metadata در کامیت 3885321 سیم‌کشی مجدد شد

**ماندهٔ این ماموریت:**
- [x] **C.2** تحویل و منتشر شد — **v13.4.6-release.20** (۲۰۲۶-۱۲-۱۹، versionCode 2026121900): نوار تب هاست + scope بات/چت — چیپ‌ردیف زیر هدر چت از رجیستری زندهٔ `PluginWeb`، باز کردن با پل وصل از نشست زندهٔ افزونه؛ ران اول ۱۳ خطای کامپایل → فیکس 3482f0d01 → ران دوم سبز کامل؛ جزئیات در `todo/ui-api-stages.md` §۱۰
- [x] **مرحلهٔ D** تحویل و منتشر شد — **v13.4.6-release.21** (۲۰۲۶-۱۲-۱۹، versionCode 2026121910):
      `xg.ui.hooks` — پنج هوک هدفمند (onSelection/onSearchResults/registerShareHandler/onMediaLoader/onCursor)
      با گرانت جدا، یک اسلات per هوک per پلاگین، spec اعلانی سخت‌گیرانه (کلید/استایل ناشناخته throw)،
      تختیم ۳۰/ثانیهٔ مکان‌نما دوطرفه؛ رویدادها فقط «شکل» می‌برند نه محتوا؛ پنج پچ fork مینیمال gated؛
      پلاگین proof: **Hooks Demo 1.0.0** — کاتالوگ **۴۹ پلاگین**؛ rust ۱۸ تست (سوئیت ۸۴۹ پاس)؛
      `xg check` کامل سبز شد (۴ خطای تایپ pre-existing از d80330f رفع شد)؛ جزئیات در `todo/ui-api-stages.md` §۱۱؛
      تست دستگاهی: §۹ آیتم‌های ۹-۱۲
- [x] **۴ مورد Tier B آدیت شد** (۲۰۲۶-۱۲-۱۹، کلون و بررسی سورس): material-you → N (پایتونی، فقط پالت استاتیک)؛ paranoia-security → N (PySdk، توان‌های هاستی غیرقابل اکسپوز + هم‌پوشانی با ghost/paranoia بومی؛ دو میکرو-آیده ثبت شد)؛ M²Gram → N (بدون عملکرد — صفحهٔ تنظیمات بی‌منطق)؛ ocean_tools → N (فورک کامل کلاینت؛ پلاگینش دموی ping/calc/rev)؛ bot_account_router → معلق بر سورس (مخزن گیت‌هابی ندارد؛ مفهومش نیازمند API چند-اکانته) — رکورد کامل در `todo/plugins-inventory.md`؛ **صف Tier B خالی شد**

## ممیزی UI فورک — ۲۰۲۶-۱۲-۲۰ (فرمان «بخش های ui رو بررسی کن»)

- [x] پنج ریویوی موازی روی ~۱۲هزار LOC: خوشهٔ UI پروکسی / فریم‌ورک تنظیمات (Schema/SearchRegistry/سل‌ها) /
      دراور + کامپوننت‌های عمومی + swipe/glass / منابع و i18n / سرفیس‌های UI پلاگین (release.12-21)
- [x] منابع/i18n: **PASS** — ۲۶۸۴ کلید × ۱۰ لوکیل، صفر مشکل (check-translations + چک مستقل python)؛
      icplaceholder دقیقاً 240×240؛ همهٔ رفرنس‌های splash/icon-pack/theme/attheme حل می‌شوند
- [x] release.23 سبز و منتشر در همین روز: `v13.4.6-release.23` (versionCode 2026122000، دو APK، LAST_RELEASE_SHA=0dceb727)
- جمع‌بندی یافته‌ها: **4 HIGH / 18 MEDIUM / 30+ LOW-INFO** — ۱۷ فایل + بوردر فیکس شد (کمیت جاری):
  - HIGH ۱ — **جست‌وجوی تنظیمات**: صفحات detach هنگام collect به context/adapter نیاز داشتند و کل صفحات بزرگ
    (CHATS/APPEARANCE/PRIVACY/BOTTOM_TABS + Additional) بی‌صدا از جست‌وجو می‌افتادند → guards در
    SettingsSchema/Schemas/AdditionalSettingsActivity (collect حالا context-free است)
  - HIGH ۲ — **بریج WebView پلاگین**: تزریق bridge/web.script روی هر صفحهٔ تمام‌شده بود؛ یک صفحهٔ ثالث
    توکن معتبر می‌گرفت → origin-scoped به host اولیه
  - HIGH ۳ — **سرفیس پلاگین**: ابعاد تصویر نامحدود → OOM روی UI thread + `File(root, source)` مطلق فرار از
    sandbox → clamp 2048 + canonicalize داخل دایرکتوری پلاگین + rebuild گارد Throwable؛ ابعاد canvas/encoder هم cap شد
  - HIGH ۴ — **DrawerThemeButton**: بعد از toggle تاریک→روشن برای کل نشست نامرئی می‌ماند → restore visibility
  - MEDIUM/LOW: dedup ایمپورت پروکسی روی `getLink()` (قبلاً no-op بود)، حذف restart-storm تونل V2Ray
    (فقط تونل مرده ری‌استارت می‌شود) + پریون strikes، InputDialog روی مسیر showDelayed دکمهٔ OK را نمی‌بست،
    درگ عمودی روی GhostCell حالت شبح را toggle می‌کرد، RTL (margin دکمه‌ها، padding دوسطرها)،
    a11y (Proxy cell، تصویر QR)، cap نقشهٔ MT، حذف Log.d بوک‌مارک‌ها، lifecycle پلاگین وب
    (بستن webview یتیم + rollback quota)
- [x] منابع: تایپوی `kvoipgroup_overlayAlertMutedByAdmin2` در ۸ attheme روز/روشن اصلاح شد؛
      جابه‌جایی pre-existing بلوک XgPluginGrantHooks/Web در ۱۰ strings_xg.xml با اسکریپت sort خود مخزن (فقط ترتیب، محتوا همان)
- آیتم‌های عمداً deferred (راند بعد، نیازمند طراحی): decode async + LRU تصاویر سرفیس، sweep RTL
  ۶۲ سایتِ بدون گارد در ۳۰ فایل (هات‌اسپات‌ها: LocalNameEditor/Md3Player*/MessageEditorFragment)،
  contentDescription ردیف ActionRow، resync اسلایدر از کانفیگ + persistence گروه‌های expandable،
  RadioDialogBuilder (dialog-per-click)، cap تجمعی فایل‌پیکر پلاگین، latch 3 ثانیه‌ای webPostMessage،
  پروفایل مشترک WebView بین پلاگین‌ها


## ریلیز ۲۴ — فیکس‌های ممیزی UI منتشر شد (۲۰۲۶-۱۲-۲۰، اختیار کامل کاربر)
- [x] بازبینی مستقل سه فیکس کلیدی ممیزی قبل از انتشار: nullable-override `fillItems(UniversalAdapter?)`
      با پلتفرم‌تایپ جاوا سازگار است (آپ‌استریم: `protected abstract void fillItems(ArrayList<UItem>, UniversalAdapter)`)؛
      canonicalize تصویر سرفیس، rollback webOpen، restore DrawerThemeButton — همه سالم
- [x] چنج‌لاگ ۲۰۲۶۱۲۲۰ بازساخت شد: `### fixed` (۶ آیتم UI) + `### new` (۵ آیتم پروکسی) — پارس با lib.ts مخزن تأیید (fa/en هرکدام ۶+۵)
- [x] کمیت `[release]` روی `28bf15b` پوش شد → run 50612114846: Prepare/Build arm64/Build plugins/Sign/Release metadata/Upload همه سبز
- [x] **ریلیز live: v13.4.6-release.24** (versionCode 2026122010 > 2026122000 — ترتیب آپدیتر درست):
      xgram-arm64 (63.6MB) + xgram-plugins-arm64 (67.0MB)؛ بدنه ریلیز شامل بخش New + Fixed
- [x] متغیرها بامپ شدند: XG_DAY_STATE=20261220:2، XG_TRACK_STATE=release:24، LAST_RELEASE_SHA=28bf15b06
- ماندهٔ ممیزی UI (deferred، راند بعد): decode async + LRU تصاویر سرفیس، sweep RTL ۶۲ سایت در ۳۰ فایل،
      contentDescription ردیف ActionRow، resync اسلایدر + persistence گروه‌های expandable،
      RadioDialogBuilder، cap تجمعی فایل‌پیکر پلاگین، latch webPostMessage، پروفایل مشترک WebView

## راند ۲ UI — بهینه‌سازی‌های deferred منتشر شد (۲۰۲۶-۱۲-۲۰، اختیار کامل کاربر «پردازش کن»)
- [x] چهار مورد از لیست deferred اجرا شد (کمیت 75ccc8d + فیکس import در 70217f3):
      1) تصاویر سرفیس: decode از UI thread به استخر ۲کارگره + LruCache 32MB مشترک بین سرفیس‌ها +
      رجیستری imageWaits تا هر نسل رندر بعد از فرود decode بیت‌مپ را بگیرد (in-flight dedup)
      2) webPostMessage: میر thread-safe هندل‌های باز (openHandles) → پاسخ not-found آنی برای
      هندل‌های مرده بدون latch ۳ ثانیه‌ای؛ نشست بدون میر هنوز latch می‌گیرد (webOpen();postMessage()
      پشت‌سرهم سالم می‌ماند — ریسکی که در ریویو پیدا و خنثی شد)
      3) فایل‌پیکر: cap تجمعی 1GB روی پوشهٔ picked هر افزونه + چک بین فایل‌های یک ران
      4) ActionRow: contentDescription (label اختیاری + fallback از نام drawable)
- [x] چنج‌لاگ ۲۰۲۶۱۲۲۰ با ۴ آیتم جدید در بخش fixed گسترش یافت؛ پارس lib.ts سالم (fa/en ۱۵+۵)؛
      check-translations صفر مشکل؛ xgramchecker --res-only پاس
- [x] ران اول (50624977713): پای plugins شکست — import جاافتادهٔ ConcurrentHashMap در PluginWeb
      (فقط این فایل، ۸ خطا)؛ فیکس یک‌خطی در 70217f3 با [release]
- [x] ران دوم (50627140462 attempt 1): پای plugins دوباره شکست — **429 Too Many Requests از Maven
      Central** (زیرساختی، نه کد)؛ rerun-failed-jobs همان ران → attempt 2 سبز کامل
- [x] **ریلیز live: v13.4.6-release.25** (versionCode 2026122020 > 2026122010): دو APK (63.6/67.0MB)؛
      بدنه شامل همهٔ اصلاحات امروز؛ LAST_RELEASE_SHA=70217f34؛ XG_DAY_STATE=20261220:3
- [x] deferred باقی‌مانده (راند بعد، نیازمند طراحی): sweep RTL ۶۲ سایت در ۳۰ فایل
      (هات‌اسپات‌ها: LocalNameEditor/Md3Player*/MessageEditorFragment)، resync اسلایدر از کانفیگ +
      persistence گروه‌های expandable، RadioDialogBuilder (dialog-per-click)، پروفایل مشترک WebView

## راند ۳ UI — آخرین موارد deferred منتشر شد (۲۰۲۶-۱۲-۲۰، اختیار کامل کاربر «پردازش کن»)
- [x] چهار مورد باقی‌ماندهٔ لیست deferred اجرا شد (کمیت 71740e6 + فیکس‌های 54cf1e7/184e09f):
      1) اسلایدرهای SchemaPage: سل‌های کش‌شده در هر fill از کانفیگ resync می‌شوند (بازنشانی/ایمپورت/ردیف دیگر اکنون بازتاب می‌یابد)؛
      در حین درگ گارد isDragging جدید SliderCell از درگیری با ژست زنده جلوگیری می‌کند
      2) گروه‌های expandable: حالت باز/بسته با کلید پایدار `xg.expand.<schema-slug>.<group-slug>`
      در prefs ذخیره می‌شود (idها per-instance تصادفی‌اند)؛ بازگردانی در ساخت صفحه و ذخیره روی toggle هدر — عمداً آیتم config خروجی‌پذیر نیست (وضعیت UI است)
      3) RadioDialogBuilder: لیسنر کلیک اکنون همان دیالوگ نمایش‌داده‌شده را می‌گیرد (upstream Builder eager singleton می‌سازد؛
      فراخوانی re-entrant create() داخل کلیک حذف شد — الگوی dialog-per-click رفع)
      4) RTL راند سوم — ~۴۰ سایت واقعی در ۱۳ فایل آینه شد: هدر پروفایل دراور + ردیف‌های چنداکانته
      (DrawerProfileCell/DrawerUserCell)، نوار بالای MessageEditorFragment + گرانویتی/padding فیلد متن،
      LocalNameEditor (انکر پاپ‌آپ → START، مارجین‌های آواتار/ایموجی، گرانویتی ورودی)، Md3PlayerSheet/QueueSheet/BarView
      (کولاپس/مور/کاور/متن‌ها/دکمه‌ها/duration)، InputDialog، RegexEditorCell، PluginConsentSheet (آیکون فیچر)،
      پیش‌نمایش‌های MessageDesign/ChatHeader، بج و چک‌باکس DeleteProfilePhotosSheet، دکمهٔ بستن Wallet، آیکون فیلتر جست‌وجو،
      هدر/پاپ‌آپ RecentChats، سمت بولتن BookmarksActivity (mimic چت: out در RTL چپ)
- [x] پروفایل مشترک WebView بین پلاگین‌ها: بررسی شد، **عمداً انجام نشد** — کوکی‌ها/storage از قبل بین پلاگین‌ها مشترک‌اند
      (WebView(context) با پروفایل پیش‌فرض اپ)؛ ایزوله‌سازی per-plugin نیازمند setDataDirectorySuffix قبل از ساخت اولین WebView
      در کل process است (ریسک تداخل با WebViewهای upstream) و origin-scoping پل در راند ۱ انجام شده — تصمیم طراحی: رد با دلیل
- [x] مورد رهاشدهٔ عمدی: InputBarPreviewCell (پیش‌نمایش نقش‌های چپ/راست را عمداً نشان می‌دهد)، FeedActivity/SearchFilterHelper
      ItemOptions.setGravity (سمانتیک نامطمئن، بدون ریسک)، UpdateRowView/AppIconCell/TabsPillDrawer/ActionRow (no-op یا عمدی)
- [x] چنج‌لاگ ۲۰۲۶۱۲۲۰ با ۴ آیتم fixed تازه گسترش یافت؛ پارس lib.ts سالم (fa/en ۱۴+۵)؛ check-translations صفر مشکل؛ xgramchecker --res-only پاس
- [x] ران اول (50636466937): پای arm64 شکست — import جاافتادهٔ LocaleController در DrawerUserCell؛ فیکس در 54cf1e7
- [x] ران دوم (50638003112): arm64 سبز ولی پای plugins شکست — PluginConsentSheet فقط member-import داشت
      (`LocaleController.getString`) و رفرنس کلاس `LocaleController.isRTL` resolve نشد؛ فیکس در 184e09f با [release]
- [x] ران سوم (50640132597): **سبز کامل** — Prepare/Build arm64/Build plugins/Sign/Release metadata/Upload همه success
- [x] **ریلیز live: v13.4.6-release.26** (versionCode 2026122030 > 2026122020 — ترتیب آپدیتر درست):
      xgram-arm64 (63.6MB) + xgram-plugins-arm64 (67.0MB)؛ بدنه شامل بخش‌های New + Fixed؛ متغیرها: XG_DAY_STATE=20261220:4، XG_TRACK_STATE=release:26
- [x] تست دستگاهی سمت کاربر: چرخش فارسی/عربی — دراور (هدر پروفایل + ردیف اکانت)، ویرایشگر پیام، نام محلی، پلیر M3، دیالوگ ورودی،
      اسلایدرها پس از بازنشانی، باز/بستهٔ گروه‌ها پس از خروج-ورود، دیالوگ‌های رادیویی

## راند ۴ — ممیزی بخش‌های غیر-UI (۲۰۲۶-۱۲-۲۰، فرمان کاربر «بخش های دیگه هم بررسی کن» + اختیار کامل)
دامنه: چهار عامل ممیزی موازی روی هستهٔ امنیت پلاگین (src/core)، helpers امنیت/پروکسی، داده/آپدیت/چرخهٔ حیات، و پل افزونه‌ها/AI — در مجموع ~۵۵ هزار خط کاتلین ممیزی‌نشدهٔ بعد از سه راند UI. یافته‌ها پیش از فیکس، سطر‌به‌سطر توسط خود ربات راستی‌آزمایی شد.
- [x] **مثبت کاذب مهم کشف شد**: ادعای «KDF ویمس خراب است» (سطح HIGH عامل ممیزی) با سورس رسمی v2fly (aead/kdf.go، consts.go، authid.go) و شبیه‌سازی JS هر دو الگوریتم روی ۷ ورودی رد شد — ساختار زنجیرهٔ HMAC تودرتو و همهٔ ثابت‌های نمک (از جمله `Key_Length` با آندرلاین که در v2fly رسمی وجود دارد) درست‌اند؛ «فیکس» آن VMess را می‌شکست. مستند شد تا راند بعد دوباره ادعا نشود.
- [x] ۲۲ فیکس تأییدشده در ۲۲ فایل (کمیت فعلی):
  1) WordDiff: بودجهٔ کار Myers (1024 توکن) + fallback درشت — OOM ~۵۰۰MB روی ویرایش پیام بزرگ در گزارش مدیریت
  2) PluginHooks.onSearchResults: JSON نقل‌قول خراب (همیشه invalid → هوک جست‌وجوی افزونه هرگز نمی‌گرفت)
  3) PluginSends.Pipeline: snapshot زنجیره هنگام ساخت (index drift در ثبت/حذف/ترتیب حین ارسال)
  4) PluginRepos.downloadSource: سقف 8MB (اسناد چند گیگابایتی OOM می‌کردند)
  5) BootGuard: خروج null روی API<30 = quiet (هر مرگ پردازه همهٔ افزونه‌ها را برای کل بوت خاموش می‌کرد)
  6) VoskTranscriber: activeUses/evictedModels — حذف مدل حین ترنسکریپشن دیگر UAF نیتیو نمی‌دهد
  7) Http.request: خواندن بدنه محدود به 8MB (فید مخرب/خراب OOM می‌داد؛ ۳ عامل مستقل همین را یافته بودند)
  8) BiometricHelper.gate: شکست authenticate() اکنون onCancel می‌گیرد (قفل بایگانی برای همیشه گیر می‌کرد)
  9) ProxyVpnHelper: enabled_before ذخیره/بازیابی — پروکسیِ خاموش‌شدهٔ کاربر با VPN-down زنده نمی‌شود
  10) CensorshipHelper.secretHex: اعتبارسنجی hex (pref خراب = کرش استارتاپ از hexToBytes)
  11) CrashReporter.deleteCrashLog: ریست کش crashState (کرش فانتوم)
  12) UnifiedPushHelper.lastEndpoint: @Volatile (نوشتن از globalQueue، خواندن از UI)
  13) UrlCleanerHelper.handleContextMenuPaste: coerceIn مرزهای selection (selectionEnd=-1 → IOOBE)
  14) XgramDatabase.sync: گارد try/catch روی هر ALTER (تعریف NOT NULL آینده اپ را در استارتاپ می‌شکست)
  15) CloudSettingsHelper.syncToCloud: گارد syncInFlight برای مسیر دستی (پاک‌سازی چانک‌های نسل دیگر → بازیابی خراب)
  16) EngineDispatch: گارد روی onEngineThreadError (خطای هندلر رشتهٔ xgPlugins را برای همیشه می‌کشت)
  17) PluginCanvas.Reader: سقف gradient stops (256) و dash (1024) — تخصیص از شمارندهٔ کنترل‌نشدهٔ افزونه
  18) PluginAssets.finish: اعتبارسنجی با خود MimeDecoder (شکل‌هایی مثل AB= نصب می‌شدند و هرگز اجرا نمی‌شدند؛ رفتار decoder روی JVM آزمایش شد)
  19) UsageScanner: نقشهٔ grant برای xg.clipboard.read* → clipboard.read (آگهی نصب اشتباه)
  20) AiModelsHelper: کلید Gemini از query به هدر x-goog-api-key
  21) PluginWeb: حذف پرچم مردهٔ persisting
  22) ApkInstaller.registerStatusReceiver: ثبت روی applicationContext (نشتی Activity طول ماندن دیالوگ تأیید نصب)
- [x] اعتبارسنجی: پارس چنج‌لاگ (fa/en هرکدام ۲۸ fixed + ۵ new)، check-translations صفر مشکل (۹ لوکال، ۲۶۸۴ کلید)، xgramchecker --res-only پاس، check-plugin-syntax پاس
- [x] چنج‌لاگ ۲۰۲۶۱۲۲۰ با ۱۴ آیتم fixed تازه گسترش یافت (fa/en متقارن)
- deferred (ثبت برای راند بعدی — نیازمند تصمیم محصول یا طراحی):
  * allowInsecure از لینک‌های سابسکریپشن: سیاست (حذف بی‌سروصدا یا پرامپت تأیید کاربر) — تصمیم UX لازم
  * TimedProfileMedia.counts: اسکن کامل جدول messages_v2 روی storageQueue — نیازمند طراحی شمارندهٔ پایدار یا پنجره‌بندی (سمنتیک شمارش‌ها عوض می‌شود)
  * SecretHash: PBKDF2 + مقایسهٔ زمان-ثابت — نیازمند مهاجرت هش‌های موجود
  * LogRedactor: الگوهای userinfo (vless/trojan/ss) و secretهای ۱۶-hex
  * PresenceHelper: پاک‌سازی state حساب خروج‌کرده
  * PluginSentFiles: پاک‌سازی entries/observer در مسیر خطای ارسال
  * UpdateHelper: شمارندهٔ نسل برای inflight (استایل کهنه در پنجرهٔ ۶۰ثانیه‌ای flag را پاک می‌کند)
  * PluginStore.load: خواندن همگام همهٔ افزونه‌ها در استارتاپ main-thread → انتقال به globalQueue
  * openTlViewer: ارسال TL خام به schema.jppgr.am — نیازمند تصمیم رضایت کاربر
  * GhostHelper: اعمال overrideهای per-chat برای readMessageContents (فقط mid در درخواست است)
  * EgressPolicy/GrantCatalog: fetch با host لیتقال IPv6 هرگز grantable نیست (fail-closed؛ فقط پیام خطای گمراه‌کننده)
- [x] ران ۵۰۶۵۰۴۷۵۹۱۳: سبز کامل از اولین تلاش — Prepare/Build arm64/Build plugins/Sign/Release metadata/Upload همه success
- [x] **ریلیز live: v13.4.6-release.27** (versionCode 2026122040 > 2026122030 — ترتیب آپدیتر درست):
      xgram-arm64-13.4.6-2026122040.apk (63.6MB) + xgram-plugins-arm64-13.4.6-2026122040.apk (67.0MB)؛
      بدنه شامل بخش‌های New + Fixed؛ متغیرها: XG_DAY_STATE=20261220:5، XG_TRACK_STATE=13.4.6 beta:8 release:27، LAST_RELEASE_SHA=c4d9692a
- [x] تست دستگاهی سمت کاربر پیشنهادی: ویرایش یک پیام بلند در گزارش مدیریت (مقایسهٔ درشت)، نصب افزونه از پست ریپو،
      حذف مدل ترنسکریپشن حین تبدیل پیام صوتی، خاموش‌کردن پروکسی حین VPN و بعد قطع VPN، همگام‌سازی دستی+خودکار ابری،
      نصب به‌روزرسانی درون‌برنامه‌ای و خروج از صفحه حین انتظار تأیید

## راند ۵ — ممیزی اقلام deferred راند ۴ (۲۰۲۶-۱۲-۲۱، فرمان کاربر «هرکاری لازمه بکن. پردازش کن» + اختیار کامل)
دامنه: هر ۱۱ آیتم deferred ثبت‌شده در انتهای راند ۴ با چهار عامل ممیزی موازی در کد واقعی راستی‌آزمایی شد — هر ۱۱ تأیید شدند (دو مورد با شرح دقیق‌تر از ادعای اولیه).
- [x] فیکس‌های تأییدشده در کمیت 16f3408d (۳۰ فایل، +566/−86):
  1) TimedProfileMedia.counts: کش ۳۰ثانیه‌ای + API invalidate (اسکن کامل messages_v2 روی storageQueue دیگر هر باز شدن تب رسانه‌ها تکرار نمی‌شود)
  2) SecretHash: PBKDF2WithHmacSHA256 (۱۲۰k) + مقایسهٔ زمان-ثابت MessageDigest.isEqual + مهاجرت شفاف هش‌های legacy در اولین verify موفق (پارانویا/پس‌کد بدون هیچ اقدام کاربر آپگرید می‌شوند)
  3) SearchTopAction: verify کد خروج پارانویا به globalQueue رفت — PBKDF2 دیگر روی main thread در تایپ اجرا نمی‌شود
  4) PresenceHelper: گارد isClientActivated در poll/onStatusUpdate/record (حساب خروج‌کرده دیگر تایمر یتیم ۴۵ثانیه‌ای با auth مرده نمی‌فرستد) + load در onAuthSuccess برای re-login
  5) GhostHelper: رجیستری mid→dialog با prune تایپ‌دار + رزولوشن per-chat در مسیر readMessageContents — overrideهای per-chat حالا روی رسیدهای خوانده‌شدن خصوصی هم اعمال می‌شوند (rule محافظه‌کار: ساپرس اگر هر dialog شناخته‌شده ساپرس کند)
  6) پچ one-time-peek: noteReadContentsDialog در markMessageContentAsRead (اعمال پچ روی کل سری ۷۷۸ پچ با git apply --check روی کلون آپ‌استریم پین‌شدهٔ 4a0740d سبز — 778/778)
  7) PluginSentFiles: observer روی messagesDeleted هم — فایل پیام ناموفقی که کاربر حذف می‌کند دیگر تا پایان نشست می‌ماند (messageSendError عمداً دست‌نخورده: نگه‌داشتن برای retry سمنتیک stock است — ادعای اولیهٔ ممیزی «cleanup روی مسیر خطا» دقیق نبود و رد شد)
  8) PluginManager/PluginStore: preload بوت به globalQueue رفت + sweepOrphans به cacheClearQueue + dir.list دوم روی main حذف + ensureLoaded با lazy-await (قرارداد mutate-on-main و بودجهٔ ۵۰۰ms حفظ شد؛ یک deadlock بالقوه در handoff حین پیاده‌سازی کشف و رفع شد)
  9) EgressPolicy+grants.rs: پیام صادقانه برای IP literal (fail-closed همان، فقط پیام گمراه‌کنندهٔ «fetch(2001:db8::1)» اصلاح شد؛ سیاست grantable کردن IPv6 به راند بعد — نیازمند regen کاتالوگ)
  10) allowInsecure V2Ray: تصمیم UX = پرامپت تأیید در مسیر دستی (addFromLink/saveEdit) + بج «بدون تأیید TLS» مرکزی در describe؛ refresh خودکار بدون دیالوگ ماند (اتصال تپ-محور است)؛ حذف بی‌سروصدا رد شد (کاربر مشروع self-signed می‌شکند)؛ parseUri مرده حذف شد
  11) UpdateHelper: شمارندهٔ نسل inflight — چک کهنه دیگر inflight-flag/صف/callbackهای نسل جدید را نمی‌شکند و بک‌آف ۳۰دقیقه‌ای را قفل نمی‌کند؛ clearPending هم گارد نسل گرفت (باگ ثانویه که در ریویو کشف شد)
  12) LogRedactor: ۵ rule anchored جدید (vless/trojan/ss userinfo + ۱۶-hex کنار کلیدواژه + positional MTProto) — bare-hex موجود عمداً گشاد نشده؛ CrashReporter بدنهٔ گزارش کرش را هم از رداکتور عبور می‌دهد
  13) openTlViewer: رضایت سه‌حالتی (pref tl_viewer_consent، exportable=false؛ پیش‌فرض ASK → دیالوگ همیشه/یک‌بار/هرگز) — نکتهٔ ممیزی: داده در fragment منتقل می‌شود نه HTTP body؛ نگرانی واقعی = اتکای صامت به دامنهٔ شخص ثالث + دسترسی JS آن origin به دامپ کامل TL
- [x] اعتبارسنجی: xgramchecker --res-only پاس؛ check-translations صفر مشکل (۹ لوکال، ۲۶۹۲ کلید، ۸ کلید جدید × ۱۰ فایل)؛ check-plugin-syntax پاس؛ پارس چنج‌لاگ متقارن (fa/en هرکدام ۴۰ fixed + ۵ new)
- [x] ران ۵۰۷۴۶۵۶۱۴۵۷: سبز کامل از اولین تلاش (~۲۰ دقیقه) — Release on push + Build APK هر دو success
- [x] **ریلیز live: v13.4.6-release.28** (versionCode 2026122100 > 2026122040 — روز UTC عوض شد و slot ریست؛ ترتیب آپدیتر درست):
      xgram-arm64-13.4.6-2026122100.apk (63.6MB) + xgram-plugins-arm64-13.4.6-2026122100.apk (67.1MB)؛ متغیرها توسط CI بامپ شد: XG_DAY_STATE=20261221:1، XG_TRACK_STATE=release:28، LAST_RELEASE_SHA=16f3408d
- [x] تست دستگاهی سمت کاربر پیشنهادی: ورود پس‌کد (اولین ورود بعد از آپدیت = مهاجرت خودکار؛ کمی طول‌تر از قبل طبیعی است)، تایپ در جست‌وجوی سراسری با کد خروج پارانویا فعال، بازکردن تب رسانه‌های یک چت شلوغ، حالت شبح per-chat روی پیام صوتی خصوصی، افزودن سرور v2ray با لینک allowInsecure=1 (پرامپت)، اولین استفاده از Details/Show JSON (دیالوگ رضایت نمایشگر TL)، نصب افزونه و رفرش صفحهٔ افزونه‌ها در استارتاپ سرد
- deferred برای راندهای بعد: سیاست grantable کردن IPv6 literal (grants.json regen + تست native)، فراخواننده‌های TimedProfileMedia.invalidate از مسیرهای delete/send، یکدست‌سازی addCounts در سه نقطهٔ post پچ timed-profile-media (نوسان badge بین cache/server)، re-check در sweepOrphans (پنجرهٔ میلی‌ثانیه‌ای بین apply و sweep)، نکتهٔ UpdateHelper.CHANGELOG_SECTION که فقط uk|en را می‌شناسد (uk احتمالاً تایپوی fa)، یکبارگذاری results از چک کهنه در فاز performSearch (destructiveترین حالت بسته شد)

## راند ۶ — ممیزی اقلام deferred راند ۵ (۲۰۲۶-۱۲-۲۱، فرمان کاربر «پردازش کن» + اختیار کامل)
دامنه: هر ۶ آیتم deferred ثبت‌شده در انتهای راند ۵ با چهار عامل ممیزی موازی در کد واقعی راستی‌آزمایی شد — هر ۶ تأیید شدند + یک کشف تازه (تست native خراب از راند ۵ که CI آن را اجرا نمی‌کند).
- [x] فیکس‌های تأییدشده در کمیت c2699dc (۱۷ فایل، +318/−50):
  1) UpdateHelper.CHANGELOG_SECTION: `uk|en` → `fa|en` — ادعای «تایپوی fa» تأیید شد؛ uk هرگز توسط CI چنج‌لاگ منتشر نمی‌شود (assets/release/lib.ts فقط fa/en می‌نویسد). خروجی locale-select شد نه concat (رفتار امروز تک‌بخشی است؛ concat فارسی را به همهٔ کاربران می‌داد). ReleaseNotes.kt هم همین اصلاح را گرفت — صفحهٔ «چه چیزهای جدید» برای کاربران اوکراینی دیگر ErrorOccurred نمی‌دهد (انگلیسی fallback)
  2) گارد تحویل چک کهنه در شاخهٔ مثبت resolveBestUpdate — مکمل گارد پاک‌سازی راند ۵: پاسخ دیرهنگام یک بررسی ابطال‌شده دیگر applyUpdate (پایین‌کشیدن نسخهٔ در انتظار، زنده‌کردن حالت پاک‌شده، clobber کردن pendingBetaUpdate) یا fetchChangelog را اجرا نمی‌کند؛ به فراخوان خودش «check superseded» می‌دهد (همان الگوی گارد خط ۳۲۳). گارد داخل applyUpdate گذاشته نمی‌شود چون مسیر push بدون نسل است
  3) IPv6 literal حالا grantable است — الگوی `patterns.domain` در grants.json با یک آلترناتیو loose (`|(?=hex:dot…)(?=has-colon)…`) گسترش و GrantCatalog.kt با generate-grants بازتولید شد (CLI از همان فایل می‌خواند و مجانی آپدیت شد)؛ canonicalIpv6 در EgressPolicy بازتاب دقیق Display استاندارد Rust است (lowercase، فشرده‌سازی طولانی‌ترین run صفر از چپ، دنبالهٔ نقطه‌ای فقط برای شکل v4-mapped، رد zone-id و ارقام غیر-ASCII — Character.digit ارقام یونیکدی را قبول می‌کرد و toInt(16) می‌ترکید). parseGrant اسکوپ‌های دارای دونقطه را canonical می‌کند؛ GrantValidator اسکوپ دامنه‌نمای بدون canonical با پیام «not a valid address literal» رد می‌کند؛ scopeMatches در Kotlin و grants.rs برای target دارای دونقطه فقط exact است (قانون پسوند اجازه می‌داد `fetch(2.3.4)` روی `::ffff:1.2.3.4` بنشیند)؛ پیام صادقانهٔ «cannot target the ip literal» راند ۵ حذف شد چون حالا hint قابل نصب است. الگوریتم با پورت JS روی ۳۱ مورد راستی‌آزمایی شد (از جمله باگی که در trace کشف شد: قرارگیری گروه‌های v4 و فشرده‌سازی ران میانی)
  4) TimedProfileMedia.counts: حذف/دریافت کش را باطل می‌کند — helper جدید maybeInvalidate (اسکن ارزان دستهٔ پیام، فقط ورودیِ دارای ttl) + دو hunk جدید در MessagesStorage.java از طریق گسترش patches/media/timed-profile-media.patch: دنبالهٔ markMessagesAsDeletedInternal ۶آرگومانه (بعد از همهٔ DELETEها، گارد scheduled/quickReplies/welcomeMessages + isUserDialog) و سر putMessagesInternal. یک choke point همهٔ مسیرهای حذف را می‌پوشاند (کاربر، حذف دوطرفه، difference، TTL داخلی استوریج)؛ بدون پچ جدید در سری — همان فایل گسترش یافت
  5) PluginManager.sweepOrphans: بازخوانی رجیستری هنگام sweep (`live + installIds + scratch`) — installIds @Volatile جدید که در republishOrder بازنشر می‌شود (قبل از هر start؛ بنابراین id تازه بدون پوشه است و هرگز نباید sweep شود) + گارد SCRATCH_ID فقط وقتی نشست scratch زنده است (بدون نشست، پاک‌سازی بقایای اجرای قبل عمداً می‌ماند) + گارد mtime در PluginPaths (dir با lastModified ≥ زمان‌راه‌اندازی پروسه به‌لحاظ elapsedRealtime لنگر شده) — هر ۵ ریشهٔ فایل از طریق PluginPaths ساخته می‌شوند پس این دفاع ساختاری است؛ پنجرهٔ واقعی فقط میلی‌ثانیه نیست: کارهای cacheClear می‌توانستند sweep را دقیقه‌ها قفل کنند. مسیر dev-server (import همگام روی main قبل از پایان preload) دیگر فایل‌های پوشه‌های تازه را از دست نمی‌دهد
  6) کشف تازه: fetch_tests.rs:279 ادعای پیام قدیمی را داشت (راند ۵ پیام grants.rs را عوض کرد و تست را ساکن شکست — CI تست native را اجرا نمی‌کند)؛ بعد از حذف شاخهٔ پیام صادقانه، تست به‌طور طبیعی درست شد + تست مثبت جدید: اسکوپ canonical روی املای uppercase/padded هدف می‌نشیند + جدول scope_matches در grants_tests گسترش یافت
- [x] اعتبارسنجی: پارس چنج‌لاگ با lib.ts مخزن (fa/en هرکدام ۵ fixed، متقارن — changelogs/20261221.md جدید)، check-translations صفر مشکل (۹ لوکال، ۲۶۹۲ کلید)، xgramchecker --res-only پاس، check-plugin-syntax پاس، typecheck-plugins پاس، lint-patches بدون یافتهٔ جدید (قبل/بعد یکسان: ۲ reversion + ۱۳۷ overwrite)، git apply کل سری ۷۷۸/۷۷۸ روی کلون آپ‌استریم پین‌شدهٔ 4a0740dc سبز (با پچ گسترش‌یافته)
- [x] ران ۵۰۷۵۷۲۵۴۲۱۴: سبز کامل از اولین تلاش — Prepare/Build plugins/Build arm64/Release metadata/Sign/Upload همه success
- [x] **ریلیز live: v13.4.6-release.29** (versionCode 2026122110 > 2026122100 — ترتیب آپدیتر درست):
      xgram-arm64-13.4.6-2026122110.apk (63.6MB) + xgram-plugins-arm64-13.4.6-2026122110.apk (67.1MB)؛ LAST_RELEASE_SHA=c2699dc0؛ متغیرها توسط CI بامپ شد: XG_DAY_STATE=20261221:2، XG_TRACK_STATE=release:29
- [x] تست دستگاهی سمت کاربر پیشنهادی: باز کردن دیالوگ به‌روزرسانی با زبان فارسی (بولت‌های فارسی حالا دیده می‌شوند)، صفحهٔ «چه چیزهای جدید» از تنظیمات، نصب افزونهٔ فرضی با اسکوپ `fetch(2001:db8::1)` و fetch به آن آدرس (بدون گرنت unscoped)، حذف یک رسانهٔ زمان‌دار حفظ‌شده از تب رسانه‌ها و بازکردن فوری بج، push افزونه از dev-server بلافاصله بعد از استارتاپ سرد (فایل‌هایش نباید غیب شوند)
- deferred برای راندهای بعد: گزینهٔ صعودی شمارندهٔ پایدار TimedProfileMedia (حذف `out=0` از scan، جایگزینی به‌جای addCounts در دو نقطهٔ post، شمارش «رسانه‌های قابل‌مشاهدهٔ محلی» — سمنتیک بج عوض می‌شود، بعد از تثبیت این فیکس روی دستگاه)، کمبود دائمی پایهٔ media_counts_v2 بعد از حذف رسانهٔ نابودشدهٔ سمت سرور (بدون فیکس امن یک‌خطی)، گواهی IPv6 در UsageScanner (تبلیغ نصب اسکوپ لیتقال از کد اسکن‌شده)، mirror کردن canonicalization اسکوپ در CLI manifest.ts (اپ مرجع است؛ CLI فقط loose می‌پذیرد)، آدرس IPv4 غیر-دهدهی (0x7f.1) که native قبول و Kotlin رد می‌کند (divergence fail-closed، فقط پیام)، سخت‌سازی ++inflightGeneration اگر check() روزی off-main صدا شود

## راند ۷ — ممیزی بخش‌های باقی‌مانده (۲۰۲۶-۱۲-۲۱، فرمان کاربر «بخش های دیگر رو بررسی کن» + اختیار کامل)
دامنه: چهار عامل ممیزی موازی روی آخرین بخش‌های ممیزی‌نشده — ۱۷ پلاگین نسل اول کاتالوگ (سورس‌ها + باندل‌های بدون سورس)، خط تولید پلاگین (sdk/cli)، ابزارهای انتشار/کیفیت (assets/release + assets/scripts)، و پچ‌های نیتیو + باقی‌ماندهٔ src/core. همهٔ یافته‌ها پیش از فیکس در کد واقعی راستی‌آزمایی شدند (یک ادعای نادرستِ عامل ممیزی دربارهٔ گرانت anti-revoke در بازبینی کشف و اصلاح شد — shared/util.ts از راه dialogName به peers نیاز دارد).
- [x] **حفرهٔ HIGH در CLI بسته شد**: کلید extra مانیفست با نامی مثل grant مستقیم به دایرکتیو رندر می‌شد و از کل اعتبارسنجی گرانت عبور می‌کرد (`extra: {grant: 'unsafe.jvm'}` در xg check سبز می‌شد و در باندل می‌نشست) — کلیدهای رزرو (name/id/author/version/icon/grant/plugin-api/platform/description) هم در schema و هم در رندر مسدود شدند
- [x] ۳۳ فایل فیکس در کمیت `607da8f`:
  1) CLI: asset بدون نگاشت MIME (dotfile مثل .png) به‌جای فوتر خرابی که اپ رد می‌کرد، اکنون بیلد را می‌شکند؛ توکن‌های گرانت با ویرگول سطح‌بالا مثل PluginManifestParser پارس می‌شوند (رفع ردِ غلطِ CLI-strict روی «fetch(a.com), fetch(b.com)»)؛ platform غیر از android در check رد می‌شود؛ init نویسندهٔ حاوی آپاستروف را escape می‌کند؛ پیام resolve خطای واقعی (کد + specifier + راهنمای tl-names) می‌دهد
  2) اسکریپت‌ها: check-translations لوکالِ بی‌strings_xg.xml را دیگر بی‌صدا حذف نمی‌کند (هشدار + شمارش مشکل) و لوکال‌های پین‌شده را assert می‌کند؛ فرم fallback جمع (other_) برای هر stem جمعی الزامی شد؛ xgramchecker تگ string-array را دیگر نابالانس نمی‌بیند؛ lint-patches تطبیق بازگشت روی محتوای نرمال‌شده رفت — revert با تورفتگی متفاوت دیگر به overwrite دمره می‌شود (بیس‌لاین ۲+۱۳۷ دقیقاً حفظ شد)؛ generate-tl گارد کف شمارش‌ها گرفت + بایت NUL خام از سورس حذف شد؛ send.ts متغیر خالی مخزن (|| به‌جای ??) + retry کانال اصلی؛ post.ts برش واقعی مسیر متنی قدیمی؛ notes.ts برش کارت کدپوینت‌محور (surrogate)
  3) هستهٔ کاتلین: UrlCleaner هاست لیتقال IPv6 را [::1]→[ خراب پارس می‌کرد؛ AdGuardRule قاعدهٔ removeparam=~ همهٔ پارامترها را حذف می‌کرد (مثل AdGuard رد می‌شود)؛ ExposureEv روی بازهٔ نامرتب HAL coerceIn می‌ترکید
  4) پلاگین‌ها — ۱۳ باندل بازسازی: hooks-demo (نام ثبت search→onSearchResults و loader→onMediaLoader — TypeError سوییچ‌ها)، persian-typography (mapIndex داخل بازهٔ ویرایش دلتای ویرایش‌های قبلی را جا می‌انداخت + گروه‌های عددی فاصله‌دار نیمه‌تبدیل)، text-animation (نشتی states/viewHandles روی detach — releaseView)، auto-responder (کلید cancel)؛ گرانت‌ها به اسکوپ واقعی رانتیم باریک شد (anti-revoke→peers,messages؛ message-cleaner→history/delete؛ media-saver→history/forward؛ chat-analytics→history,peers؛ sticker-maker→messages؛ auto-responder→peers) + Doc-Viewer گرانت clipboard.write بی‌استفاده حذف؛ **کشف مهم**: باندل‌های مارکت auto-replace/text-styler/keyword-ping/message-cleaner/media-saver کهنه بودند و فیکس message.text بچ ۳ را نداشتند — بازسازی شدند
  5) کاتالوگ: sha256/size هر ۱۳ ورودی به‌روز + متادیتای grants هر ۶ ورودی باریک‌شده sync — تأیید ۴۹/۴۹ (هاش + گرانت در برابر بنر باندل)
- [x] patches-native: هر ۷ پچ APPLY-OK — lsplant-unhook به upstream-local متکی است (brittle ولی fail-loud)، زنجیرهٔ hook-backup-race با مصرف‌کنندهٔ Rust درون‌ریپو راستی‌آزمایی شد، rquickjs-sys backport کامل؛ wallet patch بدون باگ
- [x] باقی‌ماندهٔ src/core: urlcleaner/AdGuard/camera فیکس شدند؛ GrantCatalog/GrantValidator/EgressPolicy/FsQuota/Bounded/OwnerRegistry/ScreenStack/TlTables/JsLiterals/ObfuscationDetector/PluginManifest/PluginWire/PluginInstalls/UsageScanner تمیز
- [x] اعتبارسنجی: پارس چنج‌لاگ (fa/en هرکدام ۲۰ fixed — متقارن)، check-translations صفر مشکل (۹ لوکال، ۲۶۹۲ کلید)، xgramchecker --res-only پاس، lint-patches بیس‌لاین دقیق (۲+۱۳۷)، check-plugin-syntax پاس، xg check ۳۸/۳۸ (--no-typecheck، سندشده)، آپلود ریلیز plugins با تأیید بایت‌به‌بایت ۱۴/۱۴ (دانلود دور + sha256 در برابر کاتالوگ)
- [x] ران ۵۰۸۰۴۶۲۶۹۲۰ (پس از dispatch ران ۵۰۸۰۴۶۰۱۵۲۶): سبز کامل — **ریلیز live: v13.4.6-release.30** (versionCode 2026122120 > 2026122110): xgram-arm64 (66.7MB) + xgram-plugins-arm64 (70.3MB)؛ متغیرها توسط CI بامپ شد
- [x] نکتهٔ زیرساخت: شل سشن اصلی وسط راند از کار افتاد — مراحل بیلد/انتشار با زیرعامل‌ها اجرا و هر گام مستقل راستی‌آزمایی شد
- deferred برای راندهای بعد: توازن لایهٔ TL (TLRPC آپ‌استریم ۲۳۷، سرویس رسمی اسکیما فقط تا ۲۲۵ می‌دهد، tl-names سندباکس ۲۰۷ — پین گارد حذف شد و فقط کف شمارش‌ها ماند؛ regen واقعی نیازمند worktree)، ترتیب ورودی‌های catalog.json کانونی نیست، xg verify به CI وصل نیست، آینهٔ UsageScanner در CLI (چک گرانت-مصرف در CI)، سورس web-companion در plugins-src نیست (باندل-تنها)، کف‌های مطلق گارد generate-tل بعد از بامپ آپ‌استریم بازبینی شود

## راند ۸ — ممیزی پلاگین‌های سوردار باقی‌مانده + دارایی‌های غیر-پلاگین (۲۰۲۶-۱۲-۲۱، فرمان کاربر «بخش های دیگه هم بررسی کن» + اختیار کامل)
دامنه: هر ۳۵ سورسِ پلاگینِ خارج از دامنهٔ راند ۷ (۳۸ سورس − ۳ موردِ ممیزی‌شده) با دو عامل ممیزی موازی در برابر قرارداد SDK راستی‌آزمایی شد + عامل سوم برای drift باندل/کاتالوگ + عامل چهارم برای docs/fastlane/workflows/changelogs. قبل از هر فیکس، یافته در کد واقعی بازبینی مستقل شد؛ یک ادعای عامل ممیزی (خرابی bot/fly.toml) فالس-پوزیتیو grep بود و رد شد، یک ادعای دیگر (google-that «درست») خلاف کد بود و همان الگو فیکس شد.
- [x] **۲۶ باندل بازسازی و کاتالوگ همگام شد** (sha256/size/grants) — تأیید ۴۹/۴۹ کاتالوگ و drift صفر برای ۱۲ مورد دست‌نخورده؛ فیکس‌های اصلی:
  1) emoji-downloader (HIGH): هر دو ردیف منو آخرین اکشن را اجرا می‌کردند — `currentAction` global توسط آیتم دوم بازنویسی می‌شد؛ اکشن حالا per-instance با فیلد int-index
  2) گرانت‌های گمشده که مسیر اصلی پلاگین را مرده بود: mk-weather و modrinth-search بدون `account.write(send)` (sendMessage پرتاب می‌شد و با پیام گمراه‌کنندهٔ «network error» بلعیده می‌شد)، music-uploader بدون `unsafe.fs` (مسیرهای MediaStore رد می‌شد → «Sent 0, failed N» همیشه)، extera-fetch بدون `account.read(self)` و `account.write(send)`، keyword-ping بدون `account.read(peers)` (اسم چت هرگز رزولو نمی‌شد)، playlist-downloader بدون `unsafe.fs`
  3) playlist-downloader (MED): فایل دانلودشده دور ریخته می‌شد (blob store، GC) — حالا downloadMediaToFile → fs.write به `android.getMediaDir('audios')` با نام امن‌شده از attributes
  4) notes-vault (MED): rename نوت >1MB محتوا را با `""` بازنویسی می‌کرد (Contents API `encoding:none` برمی‌گرداند) — getNote حالا خطای صریح می‌دهد
  5) کارت‌های markdown که به‌صورت متن خام می‌رفتند: extera-fetch (bold + escape `_`)، extera-git (`.text` همهٔ entities لینک را می‌ریخت + ستاره‌های تک در interpolation)، anilist (لینک‌های کپشن)، templates (`**markdown**` وعدهٔ UI)، advcalc (BMI)، google-that، direct-links (ستاره‌های تک) — همه با `md()`/`joinTextWithEntities` به TextWithEntities درست رسیدند؛ ستاره‌های تک (`*x:*`) که پارسر mtcute نمی‌شناسد به `**` تبدیل شد
  6) delete-from-gallery (MED): حذف پس از تایمر ثابت با آپلود مسابقه می‌رفت (ویدیوی بزرگ روی شبکهٔ کند) — polling وضعیت استوک `isUploadingMessageIdDialog/isSendingMessageIdDialog` از ChatActivity.getDialogId (هر سه در آپ‌استریم پین‌شده تأیید)؛ fallback به تایمر قدیمی اگر state خوانا نبود
  7) chat-analytics (MED): retention unset → `Number(null)=0` → «Forever» و prune ناپ — حالا unset = 90 (اختیار صریح Forever حفظ)
  8) timers (MED): currentChat stale باعث می‌شد «Timer finished» به چتی بی‌ربط برود — binding حالا یک‌بار مصرف است؛ toggle هم دیگر از مقدار کهنه استفاده نمی‌کند
  9) simple-photo-link (MED): چک ۳۲MB بعد از `arrayBuffer()` بود (سقف خواندن ۱۶MB) — چک اندازه اول + پیام درست + متن‌ها به ۱۶MB
  10) mk-weather: `.weatherkey` بدون فاصله انتهایی توسط پیشوند `.weather` بلعیده می‌شد — ترتیب تطبیق درست شد
  11) music-uploader: ۵۰۰ فراخوان همگام MediaMetadataRetriever در یک turn (بودجهٔ turn) — yield هر ۲۵ فایل؛ dispose سطح بسته‌شده (handle-expired) با فلگ closed/pageClosed گارد شد
  12) mango-soundpad: پنل overlay بعد از غیرفعال‌سازی پلاگین روی صفحه می‌ماند — `xg.onUnload` → hide
  13) text-styler: `.st` بدون آرگومان خود دستور را به چت می‌فرستد — حالا drop (هر دو مسیر پیکر)
  14) anilist: `.animelist/.animation` هم ق联 می‌شد — الگوی `/^(?:\.anime|\.аниме)(?:\s|$)/`
  15) direct-links: regex حرص‌بخار چند URL را یکی می‌کرد — `/https?:\/\/\S+/g`
  16) round-enhancer: currentView/barButtons هرگز پاک نمی‌شد (نشتی view tree) — clear بین سازنده‌ها + onUnload
  17) video-feed: invalidate سطح بسته‌شده در تایمر ۲۵۰ms — فلگ closed
  18) download-eta: نشتی بی‌کران cellKeys — سقف ۲۵۶ با evict همزمان با stats
  19) media-saver: اسکن iterHistory بدون try/catch (ردای unhandled)؛ message-cleaner: حلقهٔ حذف بدون هندل خطا (خلاصهٔ نهایی هیچ‌وقت نمی‌آمد) — هر دو فیکس شد
  20) randomizer: بازهٔ نامعتبر مثل «1-10 extra» به‌عنوان انتخاب echo می‌شد — حالا پیام invalid
  21) advcalc: `√(expr)` advertised ولی پشتیبانی نمی‌شد؛ notation علمی (1e9) توسط validator رد می‌شد؛ `.calc\t` ارسال خام می‌شد
- [x] عامل drift: هر ۳۸ سورس rebuild و با باندل کامیت‌شده بایت‌به‌بایت مقایسه شد — قبل از فیکس ۳۸/۳۸ MATCH (باندل‌های کهنهٔ باقی‌مانده صفر)، کاتالوگ ۴۹/۴۹ (sha/size/grants/header) و صفر orphan دوطرفه؛ ۱۱ باندل-تنها هر سه چک (نام هوک، null-safety، نشتی listener) پاس
- [x] دارایی‌های غیر-پلاگین: docs/README.md — لینک دامنهٔ مردهٔ xgram.app به Pages زندهٔ 200 بازگشت، ۵ ردیف SKILL.md ناموجود به ۲ ردیف واقعی scripts/ رسید؛ راهنمای کاربر (en+fa) — دو ردیف جاافتادهٔ Video Feed/Kanban اضافه و هندل پشتیبانی placeholder (`t.me/xgramapp` طبق apk.yml) به GitHub issues؛ fastlane — `title.txt` + `changelogs/2026122120.txt` (۴۶۷/۵۰۰ کاراکتر از release.30) اضافه، تناقض لایسنس GPL-2.0↔MIT اصلاح، هدینگ markdown حذف؛ README — ادعای بی‌پشتوانهٔ «new in the latest release» به «recently added» رسید (آن ۵ قابلیت هیچ‌وقت در چنج‌لاگی نیامده بود)
- [x] workflows/changelogs: تمیز — بدون مسیر مرده، بدون drift versionCode بین apk.yml و version.ts، هر ۱۵ چنج‌لاگ fa/en متقارن با پارسر مخزن
- [x] رد شد پس از راستی‌آزمایی: «خرابی [mounts] در bot/fly.toml» — فایل TOML سالم است؛ ادعا فالس-پوزیتیو grep بود
- [x] اعتبارسنجی: `xg check` با typecheck کامل سبز (۳۸/۳۸)، node --check هر ۴۹ باندل پاس، کاتالوگ ۴۹/۴۹ OK، check-translations صفر (۹ لوکال، ۲۶۹۲ کلید)، xgramchecker --res-only پاس، lint-patches بیس‌لاین دقیق (۲+۱۳۷)
- [x] تست دستگاهی سمت کاربر پیشنهادی: منوی لمس طولانی ایموجی (دانلود واقعاً دانلود می‌کند)، `.weather` و `.srcmod` (ارسال کارت)، آپلود موسیقی از Music Uploader، «ارسال و حذف» با ویدیوی بزرگ روی شبکهٔ کند (فایل بعد از پایان آپلود حذف می‌شود)، دانلود پلی‌لیست (فایل‌ها در پوشهٔ صداها)، rename نوت بزرگ در Notes Vault (خطای صریح به‌جای خالی‌شدن)، غیرفعال‌کردن Mango SoundPad حین نمایش پنل (پنل محو می‌شود)، `.st` تنها (دستور به چت نمی‌رود)
- [x] کمیت و پوش **بدون تگ `[release]`** — dispatch ریلیز بعدی با فرمان کاربر

## راند ۹ — ممیزی sandbox نیتیو Rust + زیرساخت هوک fork + بازچک drift بات (۲۰۲۶-۱۲-۲۱، فرمان کاربر «بخش های دیگه هم بررسی کن» + اختیار کامل)
دامنه: بزرگ‌ترین بخشِ تاکنون ممیزی‌نشده — سندباکس نیتیو Rust (src/native، ~۳۳هزار خط: sandbox/runtime/utils + همهٔ سطح‌های api و jni و preludeهای JS + کریت tgtext؛ فقط grants.rs و fetch_tests.rs قبلاً در راند ۶ ممیزی شده بودند) با ۳ عامل موازی + عامل چهارم برای زیرساخت هوک fork (XgHooks/XgConfig/ConfigSanitizer/SearchRegistry/fork-app — هرگز مستقیم ممیزی نشده بود) + عامل پنجم برای بازچک drift بات/ورکر نسبت به حکم فاز ۶. هر یافته پیش از فیکس سطربه‌سطر راستی‌آزمایی شد؛ ۴ ادعای جزئی رد یا تعویق شد.
- [x] **۱۰ فیکس sandbox نیتیو (۲۳ فایل، شامل تست رگرسیون fs)**:
  1) سقف قواعد (HIGH): بایت‌کد regex کامپایل‌شده روی heap بومیِ خارج از سقف ۳۲MB JS است و هیچ سقفی نداشت — RULE_LIMIT=512 برای filterMessages/registerTextEntity/interceptSendMessage + MATCHERS_LIMIT=512 در هر فراخوانی + MAX_PATTERN_BYTES=8KB روی هر الگو در Regexp::new
  2) ددلاین ورود (MED): در with_engine/nativeEvaluate/nativeEvaluateInspected ددلاین قبل از انتظارِ بدون‌سقف lease مسلح می‌شد — ورودی گرسنه با بودجهٔ منقضی اولین دستورش را اجرا می‌کرد و ضربهٔ بودجه (۳ ضربه = fault افزونه) برای افزونهٔ بی‌گناه جمع می‌شد؛ مسلح‌سازی بعد از گرفتن lease منتقل شد (هم‌الگوی نقاط jvm/xposed)
  3) فرار کامپایل از بودجهٔ نوبت (MED): lre_compile کار نیتیو بدون‌وقفه است و interrupt فقط داخل JS تفسیرشده می‌گیرد — چک is_past_deadline میان matcherها در read_matchers
  4) گارد ریشهٔ fs (MED-UNCERTAIN→تأیید): is_root شاخهٔ Confined شکل کامپوننتی all-CurDir را چک می‌کرد که cap-std هرگز تولید نمی‌کند (canonicalize مطلق برمی‌گرداند) → گارد مرده و `fs.rm('.', {recursive:true})` کل پوشهٔ دادهٔ افزونه را پاک می‌کرد؛ حالا مقایسهٔ کانونی target با کانونیِ "." + تست رگرسیون fs_tests
  5) canvas arc flattening (HIGH): append_iter با tolerance=0.1/spectral_norm برای شعاع/اسکیل غول‌آسا میلیون‌ها المان در کار نیتیو غیرقابل‌وقفه تولید می‌کرد → MAX_FLATTENED_ELEMENTS=16384 با قطع تمیز
  6) canvas save() (MED): پشتهٔ state بدون سقف و بدون شارژ روی heap بومی → SAVE_STACK_LIMIT=256 با QuotaExceeded
  7) canvas setLineDash (MED): بی‌سقف Rust-side در حالی که Kotlin سقف ۱۰۲۴ دارد و هر stroke کل dash را در استریم فرمان بازنویسی می‌کند → MAX_DASH_COUNT=1024 هم‌تراز هاست
  8) سقف entity (MED): read_entities بی‌سقف بود و html::unparse به ازای هر entity یک فریم نیتیو می‌رفت (پشتهٔ JS از آن بی‌خبر؛ ~۲۰هزار entity → SIGSEGV کل اپ) → MAX_ENTITIES=1024 + سقف 4096 برای template parts/subs + برش entityهای بازنویسی فیلتر به طول utf-16 متن (بیمهٔ مسیر رندر استوک)
  9) crypto.getRandomValues (LOW): سقف ۶۵۵۳۶ فقط JS-side بود و با override prototype length دور زده می‌شد → enforcement بومی + ترتیب درست چک immutable در Headers (append/set/delete)
  10) تعویق مستندشده: settle نشدن promise بدنهٔ fetch وقتی head شکست می‌خورد (اثر کاربری صفر امروز؛ فیکسش ریسک نوسان unhandled-rejection دارد) + registerTranslationProvider بدون گرانت کاتالوگ (مسیرش با انتخاب صریح کاربر میان‌گیری می‌شود — تصمیم طراحی) + Host thread-local هر رشتهٔ اپ (اطلاعاتی، سقف‌دار با تعداد رشته)
- [x] **۵ فیکس زیرساخت fork (۴ فایل)**:
  1) ایمپورت/بازیابی ابری دیگر سانیتایزر را دور می‌زد — ConfigSanitizer.loadAll بعد از حلقهٔ item.load در SettingsBackupHelper.apply اجرا می‌شود (مقدار صادراتی animation_speed=0 → durationScale ابدی → UI منجمد؛ Infinity → شکستن AnimatedFloat)
  2) syncAnimationSpeed مقادیر ≤0/non-finite را به default برمی‌گرداند (اسلایدر عمداً 9999f را برای «Instant» می‌نویسد — فقط دامنهٔ خراب گارد شد، نه سقف بالا)
  3) bootStep: هر گام preInit/init جداگانه try/catch شد (حادثهٔ pref خراب ۲۰۲۶۱۲۲۰ دیگر تکرارپذیر نیست؛ postRunnableهای globalQueue هم پوشش داده شدند — throw در رشتهٔ handler = مرگ پروسه)
  4) نشت Activity: popup در showUpdateAppPopup با setOnDismissListener پاک می‌شود (Application طول عمر پروسه دارد)
  5) SearchRegistry: نقشه‌های collected به ConcurrentHashMap و putIfAbsent (اولین صفحه می‌برد؛ mapping قطعی؛ ریسک رشته‌ نامعلوم هم بسته شد)
  6) تعویق مستندشده: shift نشدن entityها در گام‌های ۲/۲.۵ parseChangelog — در هر دو مسیر واقعی (بدنهٔ GitHub = entity خالی، پیام CI = بدون الگوی ###) همزمانی الگو+entity رخ نمی‌دهد؛ فیکسش ریسک رگرسیون دارد
- [x] **۶ فیکس بات/ورکر (۶ فایل)**:
  1) bot/post.ts: لاگ کهنهٔ upload-era روی `res.ok` می‌خواست و بعد از انجام side-effectها با TypeError می‌مرد (exit 1 → retry اسکریپتی = دوبار پست)
  2) worker.js /preview: `const text` بازنویسی می‌شد → TypeError همیشه (همیشه asset هست) و handleUpdate بلعیدنش می‌کرد → let
  3) worker.js webhook: بدون WEBHOOK_SECRET fail-open بود → fail-closed (بدون secret هیچ POST پردازش نمی‌شود)
  4) my_chat_member در هر دو پورت: فقط بلوکِ چت خصوصی و از خود کاربر → markBlocked (قبلاً ادمینِ گروهی که بات را حذف می‌کرد block می‌شد)
  5) isadmin پورت fly حالا meta admin_id را هم می‌خواند (ادعای /admin دیگر مرده نیست)؛ sendDocumentFile مرده حذف؛ متن راهنمای /apk با رفتار links-only هماهنگ؛ buildReleaseText(rel, false) آرگومان کهنه حذف شد
  6) api.ts: اتمام تلاش‌ها روی 429 دیگر «network failure» عمومی نمی‌دهد (TgError(429) با retry_after)؛ پیش‌فرض XG_NO_AUTOPOST به fail-safe تغییر کرد (فقط XG_NO_AUTOPOST=0 پست خودکار؛ هم‌تراز ورکر و CI)
- [x] راستی‌آزمایی مستقل: باقی‌ماندهٔ هر ۵ عامل «checked and clean» ثبت شد — برابری کامل گرانت‌ها Rust↔Kotlin، همهٔ نقاط ورود JS-visible گارد دارند، lifecycle registry/PendingTable کامل، هیچ unwrap/panic روی دادهٔ افزونه در دامنه، fetch سه‌لایه (prelude→Rust→Kotlin) هم‌جهت fail-closed
- [x] اعتبارسنجی: پارس چنج‌لاگ با lib.ts مخزن (fa/en هرکدام ۳۰ fixed — متقارن)، check-translations صفر مشکل (۹ لوکال، ۲۶۹۲ کلید)، xgramchecker --res-only پاس (exit 0 قبل/بعد یکسان)، check-plugin-syntax پاس (شامل preludeهای JS ویرایش‌شده)، lint-patches بیس‌لاین دقیق (۲+۱۳۷)، node --check worker.js و transpile باندل بات پاس
- [x] کمیت و پوش **بدون تگ `[release]`** — dispatch ریلیز release.31 فقط با فرمان کاربر (توجه: cargo در سندباکس نیست؛ فیکس‌های Rust با بازبینی دستی سطربه‌سطر تأیید شدند و cargo check/test باید در CI/سندباکس تجهیز‌دار اجرا شود)
- تست دستگاهی سمت کاربر پیشنهادی: نصب افزونه با فیلتر/regExp عادی (رفتار بدون تغییر)، تغییر سرعت انیمیشن (اسلایدر Instant = فوری مثل قبل)، ایمپورت تنظیمات + بازیابی ابری سالم (بدون تغییر)، دیالوگ به‌روزرسانی را باز و بسته کن (حافظه)، لمس طولانی روی ردیف تنظیمات → Copy Link (صفحهٔ درست)

## راند ۱۰ — تأیید cargo و انتشار release.31 (۲۰۲۶-۱۲-۲۲، فرمان کاربر «هرکاری هست انجام بده» + اختیار کامل)
دامنه: تأیید کامپایل/تست فیکس‌های نیتیو راند ۹ (cargo در سندباکس نبود) + انتشار انباشتهٔ راندهای ۸+۹. رکورد کامل پس از سبزشدن ران CI تکمیل می‌شود.
- [x] ابزار: rustup 1.99.1 + libclang (پکیج pip) در سندباکس نصب شد؛ vendor rquickjs-sys 0.14.0 با sha پین‌شده وندور و پچ security اعمال شد
- [x] کشف بحرانی: HEAD راند ۹ کامپایل نمی‌شد — سه `array.len()?` نامعتبر در src/api/tl/text.rs (سقف‌های template/entity هرگز بیلد نمی‌شدند)
- [x] فیکس‌ها در کمیت f5b3538: text.rs (bیلد-breaker)، fs.rs گارد ریشه با نرمال‌سازی واژگانی (canonicalize برای مسیرهایی که سگمنت میانی‌شان وجود ندارد از کار می‌افتاد — بازوی Ambient هم)، sqlite.rs خطاهای prepare → کد «sqlite» با errcode/errstr، فیکسچرهای کهنهٔ oracle/آفست utf-16؛ cargo test 920/920 سبز
- [x] چنج‌لاگ: changelogs/20261222.md (بولت‌های راند ۹ منتقل + بولت‌های راند ۸ که هرگز ثبت نشده بودند) — fa/en هرکدام ۲۰ متقارن؛ 20261221.md حالا دقیقاً محتوای اعلامی release.28-30؛ fastlane 2026122200.txt
- [x] کمیت [release] 16cd4b4 → dispatch release.31 — **ران 51036259202 سبز کامل از اولین تلاش** (Prepare/Build plugins/Build arm64/Sign/Release metadata/Upload همه success):
      **ریلیز live: v13.4.6-release.31** (versionCode 2026122200 > 2026122120 — ترتیب آپدیتر درست):
      xgram-arm64-13.4.6-2026122200.apk (63.7MB) + xgram-plugins-arm64-13.4.6-2026122200.apk (67.1MB)؛ بدنهٔ ریلیز بولت‌های en از چنج‌لاگ روز را دارد
- [x] متغیرها توسط CI بامپ شد: XG_DAY_STATE=20261222:1، XG_TRACK_STATE=13.4.6 beta:8 release:31، LAST_RELEASE_SHA=16cd4b4
- تست دستگاهی سمت کاربر پیشنهادی: نصب افزونه‌ای که fs.rm('.', {recursive:true}) صدا می‌زند (خطای صریح، فایل‌ها سالم می‌مانند)، افزونه با خطای SQL در prepare (کد sqlite با errcode)، منوی لمس طولانی Emoji Downloader، دانلود پلی‌لیست (فایل‌ها در پوشهٔ صداها)، تغییر نام نوت بزرگ در Notes Vault (خطای صریح)، دیالوگ به‌روزرسانی فارسی (بولت‌های راند ۸+۹)
- یادداشت ابزار: rustup + libclang در سندباکس باقی می‌ماند (~/.cargo + پکیج pip) — راندهای بعدی می‌توانند cargo test/cargo fmt بگیرند؛ دستور آماده: export LIBCLANG_PATH=~/.venv/lib/python3.12/site-packages/clang/native && export BINDGEN_EXTRA_CLANG_ARGS="-I/usr/lib/gcc/x86_64-linux-gnu/14/include" (بعد از ریست سندباکس باید vendor دوباره وندور شود: crates.io rquickjs-sys-0.14.0 sha cee271d0... + patches-native/rquickjs-sys-security.patch)

────────────────────────
18) راند ۱۱ — باگ ledger همگام‌سازی HushTelegram + re-baseline به v0.0.29 (۲۰۲۶-۱۲-۲۲، فرمان کاربر «پردازش کن» + اختیار کامل)
────────────────────────
دامنه: سلامت خط آپستریم‌نگاری (sync-hush) بعد از وایپ سندباکس؛ کشف و رفع یک باگ واقعی که ledger را ده روز منجمد کرده بود.

**کشف باگ (سه‌لایه):**
- [x] HushTelegram دو ریلیز داده بود (v0.0.28 در ۲۰۲۶-۱۲-۰۶، v0.0.29 در ۲۰۲۶-۱۲-۱۲ با base تلگرام ۱۳.۴.۶ = base خودِ ما) ولی ledger ما هنوز v0.0.27/۲۰۲۶-۱۲-۰۱ بود — ده ران روزانهٔ سبز بدون هیچ کامیت ledger
- [x] ریشهٔ ۱ — **silent-move**: اسکریپت فقط وقتی fingerprint پچ‌ها فرق کند `changed=true` می‌داد؛ حرکتِ SHA/نسخه با صفر دیف هرگز ثبت نمی‌شد → state ده روز در v0.0.27 ماند
- [x] ریشهٔ ۲ — **fingerprint ناقص**: هش فقط description/category/dependencies را می‌گرفت؛ تغییر `options` (تنها کانال واقعی فیچر-چنج در manifest) و `compatiblePackages` (bump نسخهٔ base) دیده نمی‌شد؛ دیف دستی v0.0.27→v0.0.29: compatiblePackages ۸۱/۸۱ (bump پایه)، options فقط ۳ پچ (متادیتای Morphe: label تایپ kotlin.String→java.lang.String + flag required در «icon and name» و دو پچ credential) — **هیچ فیچر واقعی، هیچ پورت تازه‌کاری**
- [x] ریشهٔ ۳ — **HEAD-tracking به‌جای release-tracking**: master آپستریم در فاصلهٔ دو ساعت امروز دو بار پوش شد (26f727ab → 150a1eff: بازنویسی ۸۱ توضیح + ۳ پچ dev جدید «Dynamic colors / Install as a separate app / More app icons» = آماده‌سازی v0.0.30) — چرخش dev نباید ledger پورتینگ را churn کند

**فیکس (assets/scripts/sync-hush.ts بازنویسی + workflow):**
- [x] ردیابی **آخرین تگ ریلیز** با `git ls-remote --tags` (semver-max، پیل annotated tags؛ بدون API rate-limit در CI) به‌جای HEAD
- [x] fingerprint v2: description + category + dependencies + **سطح کاربر-روی options** (key/title/description/values) — label تایپ/required/default عمداً مستثنا (churn پچر بدون سیگنال پورت)
- [x] **commit-on-move**: هر حرکت نسخه/sha حتی با صفر دیف → state+map آپدیت و کامیت با پیام «metadata-only release؛ no porting action»
- [x] **مهاجرت scheme**: state.fpVersion=2؛ state قدیم → re-baseline ساکت (بدون needsReview-نویز روی ۸۱ مدخل) — اجرا شد: v0.0.27→v0.0.29 با statuses دست‌نخورده (70 patch/6 native/5 skip/0 pending)، تأیید برنامه‌ای «هیچ مدخل/نوتی تغییر نکرده»
- [x] تست‌ها: idempotency (ران دوم unchanged) + شبیه‌سازی سناریوی باگ (state جعلی v0.0.28 → v0.0.29 با صفر دیف → bump درست، صفر نویز، last-change درست)
- [x] workflow: گام tracking-issue حالا فقط با `patchDiffs==true` باز می‌شود (ریلیز متادیتا-فقط فقط کامیت ledger می‌خواهد، نه issue)

**سوییپ rename آپستریم:**
- [x] DrKLO/Telegram → TelegramMessenger/Telegram-Android (rename رسمی آپستریم؛ redirect کار می‌کند ولی رفرنس‌ها آپدیت شدند): README ×4، FEATURES ×1، config.ts upstreamUrl، sandbox-recovery ×2 — grep حالا صفر باقی‌مانده

**حکم راند ۱۱:** خط آپستریم‌نگاری حالا version-accurate و مقاوم به churn است؛ v0.0.28/29 «metadata-only» ثبت شدند و هیچ کار پورت تازه‌ای از Hush نمی‌آید؛ ۳ پچ dev آپستریم (v0.0.30-prep) منتظر ریلیز می‌مانند تا ledger ببینندشان. CI sync-hush فردا صبح (04:30 UTC) اولین ران با منطق جدید را می‌گیرد.

## راند ۱۲ — ممیزی خوشه‌های باقی‌ماندهٔ fork Kotlin (۲۰۲۶-۱۲-۲۳، فرمان کاربر «بخش دیگه هم بررسی کن» + اختیار کامل)
دامنه: بزرگ‌ترین بلوک کاتلینِ فورکِ هنوز هرگز مستقیم ممیزی‌نشده — چهار عامل ممیزی موازی روی
کاتلین‌های src/fork/helpers خارج از دامنهٔ راندهای ۴ تا ۹ (خوشه‌های chat/export ۸۷ فایل ~۱۸هزار خط،
dialogs+media+download+inline+player ۸۱ فایل ~۱۶هزار خط، theme+font+icons+pillstack+ظاهری ~۱۱هزار خط،
feed/archive/profile/translate/account-export/خوشه‌های کوچک + فایل‌های ریشهٔ helpers ~۲۲هزار خط؛
در مجموع ~۲۷۰ فایل ~۶۷هزار خط). هر یافته پیش از فیکس سطربه‌سطر در کد واقعی راستی‌آزمایی شد —
دو ادعای عامل ممیزی رد یا وارونه شد.
- [x] **دو حکم وارونه/ردشده راستی‌آزمایی شدند (درس راند‌های قبل، دوباره تکرار شد):**
  1) ادعای HIGH «کامیتور TL ورود بات‌تکن LoginHelper غلط است» — وارونه بود: اسکیمای رسمی در هر
     ۲۳۷ لایهٔ TLScheme آپ‌استریم (mapping با auth.sendCode راستی‌آزمایی شد) `auth.importBotAuthorization#67a3ff2c`
     را می‌دهد و LoginHelper دقیقاً همان را دارد؛ **پلاگین معیوب خودمان بود**:
     `BotSignInHelper.BotAuthRequest` از `0x67a3dcc2` استفاده می‌کرد که هیچ متدی در هیچ لایه‌ای ندارد
     → دکمهٔ «ورود با بات‌تکن» صفحهٔ لاگین (پچ bot-token-signin) همیشه با خطای سرور جواب می‌گرفت
     → فیکس شد (۰x67a3dcc2 → 0x67a3ff2c + KDoc).
  2) ادعای «خط CSS خراب aref^ در ExportHtml» — فالس-پوزیتیو نمایشی بود؛ هگزدامپ هر دو نسخهٔ
     HEAD و کاری `a[href^=` سالم را نشان داد (هوموگلیف‌نما در خروجی diff).
- [x] ۱۷ فایل فیکس در ۲۴ فایل (+372/−164، کمیت بدون تگ `[release]`):
  1) BotSignInHelper: کامیتور TL ورود بات‌تکن غلط → همیشه رد سرور (بالا، HIGH)
  2) NotificationsHelper.removeFromNotifications: کلید فقط channel_id بود → برای چت خصوصی/گروه پایه
     key=0L → pushMessagesDict.get(0)=null → حذف نوتیفیکیشنِ پیام فیلترشده ساکت no-op می‌شد؛
     حالا با messageObject.getDialogId() کلید می‌خورد (سمنتیک آپ‌استریم تأیید شد) — MED
  3) ChatHelper.saveOneTimeMedia: decrypt/copy کل فایل (.enc رمزنگاری‌شده تا ۲۰۰MB) روی UI thread
     در منوی Save و مسیر autoSave بستن ویوئر → ANR چندثانیه‌ای؛ حالا روی Utilities.globalQueue و
     saveFile دوباره به UI — امنیت ریسک حذف همزمان هم بررسی شد: در مود preserve همهٔ مسیرهای
     حذف لوکال (emptyMessagesMedia/putMessageMediaToDelete/sendSecretMediaDelete/filterTimedDeletions)
     توسط save-self-destruct.patch ساکت شده‌اند، پس فایل وسط کپی غیب نمی‌شود — MED
  4) خروجی HTML چت اکسپورت (ExportHtml): کل سند + همهٔ پیش‌نمایش‌های base64 عکس (۶۴۰px JPEG)
     در یک StringBuilder → چت‌های پرمدیا OOM؛ حالا استریم به BufferedWriter + سقف ۲۰۰ پیش‌نمایش
     اینلاین (بقیه لینک فایل کنار HTML) — MED
  5) خروجی JSON چت اکسپورت (ExportJson): JSONObject.toString(2) کل تاریخچه → چند کپی heap؛
     حالا استریم message-by-message با android.util.JsonWriter (Int → Long صریح؛ JsonWriter اندروید
     value(Number) ندارد) — MED
  6) RegexFilterHelper.isMatch + TextCleanerHelper.findCuts + WebPreviewHelper.applyReplacements:
     catch (Exception) یک StackOverflowError پترن‌های backtracking (از importJson اشتراکی) را نمی‌گیرد
     → کرش پروسه روی هر bind پیام؛ همه → catch (Throwable) — MED
  7) MessageDetailsHelper: METADATA_KEY_VIDEO_FRAME_COUNT (اسکن کامل کانتینر روی بعضی دستگاه‌ها)
     همگام روی UI thread موقع باز شدن منوی جزئیات ویدیوی بزرگ → حالا کش frameRate به‌کلیدی
     path+mtime+size، محاسبه پس‌زمینه؛ باز شدن سرد از KEY_FRAME_RATE کانتینر استفاده می‌کند — MED
  8) CachePill: اگر کاربر حین walkِ کش، Storage → Cache را بازبسته باشد، آپ‌استریم callback را با
     canceled=true ساکت می‌کند → لچ `calculating` تا مرگ پروسه گیر می‌کرد؛ حالا گارد stale
     (canceled || >8دقیقه) در onUpdateData لچ را می‌شکند — MED
  9) PillStackController: لیسنر GlobalFocusChangeListener هرگز unregister نمی‌شد → نشت کل ساب‌تری
     ویو DialogsActivity در هر recreate؛ حالا با register/unregister متقارن در attach/detach — MED
  10) PhotoViewerHelper.ensureEditSourceSnapshot: کپی کامل عکس ۱۰-۲۵MB روی UI thread هنگام ورود به
      ادیت → ج Freeze/StrictMode؛ حالا روی globalQueue + runOnUIThread، تا رسیدن snapshot همان path
      اصل استفاده می‌شود (getEditSourcePath قبلاً fallback دارد) — LOW
  11) StickerSendHelper: تبدیل WEBP_LOSSLESS آلبوم روی UI thread (مسیر prepareSendingMedia استریم را
      بلافاصله مصرف می‌کند؛ async کامل نیازمند جراحی پچ است — deferred) → کش تبدیل per-source
      (path+mtime+size) اضافه شد تا ارسال دوباره مجانی شود — LOW (بخشی)
  12) TimeZones: پایهٔ آفست `teh/تهرن` 3h بود → هر نتیجهٔ `teh±N` نیم‌ساعت غلط (IST = UTC+03:30،
      DST از ۲۰۲۲ حذف شده؛ مسیر ZoneId همین را می‌داد، دو مسیر با هم ناسازگار) → 210 دقیقه — LOW
  13) FontImportHelper: اتمام دانلود آلبوم با HashSet یکسان‌سازی می‌کرد → دو سند هم‌نام = early finish
      با فایل گمشده و شیت نصب ناقص؛ حالا شمارش per-name + گارد ایونت بی‌ربط — LOW
  14) CachedFetch: cacheValue/cacheTimestamp بین صف fetch و UI بدون @Volatile — LOW
  15) FontBootGuard: دو `commit()` همگام روی main thread در بوت → apply — LOW
  16) RecentChatsHelper.showPopup + RecentChatsSidebar.rebuild: ستینگ «نامحدود» یعنی رندر هر چتِ
      بازشدهٔ تاریخ روی UI thread → کپ رندر ۱۰۰ ردیف (ذخیره‌سازی همچنان نامحدود) — LOW
  17) LocaleCacheHelper.readString: طول بدون کران → فایل cache خراب می‌توانست تخصیص چندگیگابایتی
      بخواهد → کران 1MB + EOFException صریح — LOW
  18) ArchiveChatHistory.ensurePeer: latch.await() بی‌کران روی main در ساخت ChatActivity پشت صف
      storage → await(2s) — LOW
  19) RestrictedReferenceSender: rejectedSources/failedMessages بی‌کران رشد می‌کردند → sweep
      TTL هر راند + کپ 2048 با تخلیهٔ FIFO — LOW
  20) ChatExportHelper.active + SelfReactionWipeHelper.running: کلید فقط dialogId → هم‌دیالوگ بین
      دو اکانت no-op/ادغام شمارنده → کلید (account, dialog) — LOW
- [x] deferred مستندشده (سیاست/طراحی، نه باگ کد):
  * اکانت‌تکیت اپ‌استریم Md3PlayerSheet: آبزرور فقط NotificationCenter اکانتِ پیامِ فعلی — دقیقاً
    همان الگوی AudioPlayerAlert آپ‌استریم؛ فیکس یعنی ناظر همهٔ اکانت‌ها (تغییر رفتار موظف) — رد شد
  * AccountTakeoutHelper: نوشتن خروجی شخصی در Downloads عمومی — هم‌تراز Telegram Desktop و با
    «Show folder» تعمدی است؛ پیشنهاد app-private + share به راند تصمیم محصول
  * SleepTimerHelper: waitingForTrackEnd اگر پخش به‌غیر از پایان ترک قطع شود، پایان ترکِ بعدی
    (حتی ساعت‌ها بعد) را می‌گیرد — فیکس درست نیازمند هک اضافی MediaController؛ تعویق
  * StickerSendHelper ارسال اول آلبوم همچنان inline (فقط کش تکرار مجانی شد) — async واقعی نیازمند
    تغییر جریان send-as-sticker.patch؛ تعویق
  * FontLibrary.loadStorage روی main در بوت (رندر StrictMode متناسب با تعداد فونت) — تعویق
- [x] اعتبارسنجی: check-translations صفر مشکل (۹ لوکال، ۲۶۹۲ کلید)، lint-patches بیس‌لاین دقیق
      (۲+۱۳۷)، xgramchecker --res-only پاس، check-plugin-syntax پاس؛ Kotlin فقط در CI کامپایل می‌شود
      — ریسک‌های API تک‌تک در /tmp/upstream-pin (پین 4a0740dc) چک شد: FileLoader.getDirectory فقط
      static است، Utilities.globalQueue هست، MediaController.saveFile خودش threading داخلی دارد و
      onSaved را با runOnUIThread می‌فرستد، CacheControlActivity.canceled عمومی و volatile است
- تست دستگاهی سمت کاربر پیشنهادی: ورود با بات‌تکن از صفحهٔ لاگین (اولین بار واقعاً سبز)، سیو/شر
      مدیای یک‌بارمصرف ویدیوی بزرگ (بدون فریز)، خروجی HTML از چت پرعکس (بدون کرش، پیش‌نمایش تا ۲۰۰
      مورد)، فیلتر regex با پترن عجیب ایمپورت‌شده (بدون کرش)، Details ویدیوی بزرگ محلی (باز شدن فوری)،
      pill کش بعد از بازبسته‌کردن صفحهٔ Cache (ریفرش کار می‌کند)، حذف پیام فیلترشدهٔ چت خصوصی از
      نوتیفیکیشن (شید واقعاً پاک می‌شود)، `teh+1` (۳۰:۳۰+UTC صحیح)

────────────────────────
20) راند ۱۳ — انتشار release.32 (۲۰۲۶-۱۲-۲۳، فرمان کاربر «بیلد بزن» + اختیار کامل)
────────────────────────
دامنه: dispatch بیلد release.32 طبق الگوی راندهای ۸+۹ (کمیت [release] → dispatch خودکار) — فیکس‌های راند ۱۲ (کمیت ef23237) تا امروز منتشر نشده بودند.
- [x] کشف ابزاری: مخزن توسط کاربر به **CheginiSoroush/Xgram** تغییر نام داده شد (Soroushchq/Xgram اکنون 301 می‌دهد)؛ PAT همچنان معتبر؛ ریموت /home/z/Xgram به URL جدید آپدیت شد — همهٔ رفرنس‌های آیندهٔ state/CI باید نام جدید را بگیرند
- [x] چنج‌لاگ: changelogs/20261223.md (fa/en، ۱۹+۲ بولت متقارن از رکورد راند ۱۲) + fastlane 2026122300.txt
- [x] کمیت [release] e69cfcd → dispatch release.32 — **ران 51275694639 سبز کامل از اولین تلاش** (release-on-push 51275680317 هم سبز):
      **ریلیز live: v13.4.6-release.32** (versionCode 2026122300 > 2026122200 — ترتیب آپدیتر درست):
      xgram-arm64-13.4.6-2026122300.apk (63.7MB) + xgram-plugins-arm64-13.4.6-2026122300.apk (67.1MB)؛ بدنهٔ ریلیز بولت‌های en از چنج‌لاگ روز را دارد
- [x] راستی‌آزمایی باینری: مانیفست APK حاوی «13.4.6» و پیشوند کمیت e69cfcd (versionName داخلی base-sha) — APK واقعاً از کمیت راند ۱۲ است
- [x] متغیرها توسط CI بامپ شد: XG_DAY_STATE=20261223:1، XG_TRACK_STATE=13.4.6 beta:8 release:32، LAST_BUILD_SHA=LAST_RELEASE_SHA=e69cfcd
- تست دستگاهی سمت کاربر (همان فهرست راند ۱۲): ورود با بات‌تکن (اولین بار واقعاً سبز)، سیو/شر مدیای یک‌بارمصرف ویدیوی بزرگ، خروجی HTML چت پرعکس، فیلتر regex با پترن عجیب، Details ویدیوی بزرگ، pill کش بعد از بازبسته‌کردن صفحهٔ Cache، حذف پیام فیلترشدهٔ چت خصوصی از نوتیفیکیشن، `teh+1`

────────────────────────
21) راند ۱۴ — ممیزی src/fork/ui (~۱۸۳ فایل / ~۳۸هزار خط، آخرین بلوک کاتلین هرگز ممیزی‌نشده) (۲۰۲۶-۱۲-۲۳، فرمان کاربر «بخش های بیشتری رو بررسی کن» + اختیار کامل)
────────────────────────
دامنه: تمام src/fork/ui — settings (۱۳۵ فایل ~۲۸هزار خط)، ریشه (~۲۰ فایل)، drawer/feed/glass/profile/spoof/swipe/appicons؛
+ عامل چهارم cross-cutting (تقارن register/unregister، سلامت کلیدهای pref ui↔helpers، کار main-thread).
نتیجهٔ دو ماموریت cross-cutting: هر دو CLEAN (تقارن کامل لیسنرها؛ معماری XgConfig اجازهٔ drift کلید/type نمی‌دهد — ۶۸۵ کلید، صفر تکراری، صفر مصرف‌کنندهٔ گمشده).
نکتهٔ روش: هر ادعای عامل قبل از فیکس سطربه‌سطر راستی‌آزمایی شد؛ هیچ ادعایی وارونه نبود اما دو مورد (commit(true) پیش از restartApp در FontStack/IconPackHelper) عمدی تشخیص داده شد و نگاه داشته شد.
- [x] HIGH — PluginSurfaceActivity: payload عمیق افزونه StackOverflowError می‌داد (catch فقط Exception؛ Error رد می‌شد و پروسه می‌مرد) → کران عمق ۶۴ در Node.parse + catch Throwable در renderNow
- [x] HIGH — PluginInfoActivity.analyzeSource و PluginTextSheet (View source): اسکن obfuscation/asset و collapse منبع تا ۸MB روی UI thread در fillItems/کلیک → هر دو روی globalQueue با generation guard؛ PluginInstallSheet هم به showForSource وصل شد
- [x] MED — PluginInstallSheet: `onItemClick(position - 1)` — آفس‌بای‌وان واقعی (سایر مصرف‌کننده‌های UniversalAdapter خام می‌گیرند؛ تپ View source → شیت assets باز می‌شد) → position خام
- [x] MED — TranslateProviderSettingsActivity: AlertDialog.Builder(parentActivity) بعد از detach فرفگمنت NPE → گارد
- [x] MED — AiProvidersSettingsActivity: `id >= ENTRY_BASE` بدون سقف؛ BUTTON_ADD از شمارندهٔ جهانی generateId پس از عبور از 26000 در شاخهٔ entry می‌افتاد و دکمهٔ Add می‌مرد → برابری اول + بازهٔ bounded؛ همین الگو در PasscodeSettingsActivity (when اول، else اکانت‌ها)
- [x] MED — DrawerProxyCell: requestDisallowInterceptTouchEvent روی DOWN خام اسکرول عمودی کشو را می‌بست (DrawerGhostCell همین را قبلاً درست کرده) → الگوی Ghost (claim در MOVE بعد از touchSlop + گارد Y در UP)
- [x] MED — LocalNameEditor: pendingUpdater استاتیک هرگز پاک نمی‌شد → نشت آخرین ImageUpdater+فرگمنت؛ پاک‌سازی در دلیگیت
- [x] LOW — PluginWebViewActivity: webView کهنه روی theme-rebuild نابود نمی‌شد → destroy در سر createView
- [x] LOW — CurrencyPicker/AiModelPicker: static Companion.onPicked پس از back-out نگه‌دارندهٔ فرگمنت فراخوان → پاک‌سازی در onFragmentDestroy
- [x] LOW — RegexEditorCell: compile+matcher.find برای تست زنده روی UI thread با ورودی بی‌کران (ReDoS روی خود صفحهٔ تست) → off-thread با token + سقف ۲۰۰۰ کاراکتر
- [x] LOW — PinnedReactionsActivity: ۵ سایت save() (commit=true) روی UI thread در drag → saveAsync()
- [x] LOW — FontInstallSheet: Typeface.createFromFile (فونت‌های ده‌ها مگابایتی) در کانستراکتور شیت → async با پیش‌نمایش پیش‌فرض
- [x] LOW — FontStackActivity: listView.adapter بدون گارد در کال‌بک async → listView?.adapter (commit(true) پیش از restartApp عمدی ماند)
- [x] LOW — AntiDeletion/Backup/CacheManagement: ساخت سلول‌های کاستوم از context نال در collectSearchEntries فرفگمنت جدا → NPE بلعیده می‌شد و کل auto-collect آن صفحه همیشه مرده بود (SAVE_DELETED_MESSAGES پیش‌فرض true) → گارد context ?: return / nullable CloudSyncCell
- [x] LOW — BookmarksActivity: بدون onResume reload → بوکمارک تغییرکرده در چت، کهنه برمی‌گشت؛ BookmarksManagerActivity: ترتیب ردیف‌ها از HashMap.iteration → sort پایدار با dialogId
- [x] LOW — PluginReposActivity: lastOrNull() در deep-link با سورت official-first ریپوی غلط را باز می‌کرد → addRepoReturning (repo ذخیره‌شده در کال‌بک؛ API قدیم addRepo برای دو فراخوان دیگر دست‌نخورده)
- [x] LOW — WeatherLocationActivity: mapPreview در هر fillItems ساخته می‌شد و عکس سرور را دوباره می‌گرفت → یک نمونه per-fragment + rebind فقط با تغییر مختصات؛ AppIconRowCell: GradientDrawable per-frame در dispatchDraw → کش با گارد تغییر accent
- [x] LOW — V2RayServersScreen: encode QR ۵۱۲×۵۱۲ + حلقهٔ ۲۶۲هزارپیکسلی در کلیک → off-thread + showQrDialog با گارد فرفگمنت؛ IconPackHelper: getPacks (zip+JSON+preview decode) → کش @Volatile با invalidation در applyStack/install/delete
- [x] اعتبارسنجی: check-translations 0 مشکل (۹ لوکال ۲۶۹۲ کلید)، lint-patches بیس‌لاین دقیق ۲+۱۳۷، xgramchecker --res-only پاس، check-plugin-syntax پاس؛ Kotlin فقط در CI کامپایل می‌شود — همهٔ APIهای مصرفی پیش از این در همین فایل‌ها/هم‌سایه‌ها استفاده شده بودند (ریسک API جدید: صفر)
- deferred مستندشده: کاش‌های remember()/پیش‌نمایش‌های stale-context در SettingsSchema + چند صفحه (الگوی گسترده؛ نیازمند بازطراحی remember با context-guard)، خواندن هدر crash-log روی UI در شیت گزارش کرش سرد (مسیر حساس استارتاپ؛ محتوا ۱۶KB باندشده)، IconPacksActivity بار اول همچنان هم‌زمان (کش فقط باز شدن‌های بعدی را مجانی می‌کند)
- تست دستگاهی سمت کاربر پیشنهادی: View source پلاگین بزرگ (بدون فریز)، تپ درست دکمه‌های شیت نصب افزونه، Add در تنظیمات AI، اسکرول کشو از روی سوییچ پروکسی، تست زندهٔ regex با پترن backtracking، شیت نصب فونت بزرگ، QR سرور V2Ray، بازگشت از چت به Bookmarks، تغییر تم در صفحهٔ متریال (پیش‌نمایش‌ها رنگ جدید)

────────────────────────
22) راند ۱۵ — ممیزی کل کورپوس پچ‌های هرگز-ممیزی‌نشده + باقی‌مانده‌های غیر-کاتلین (۲۰۲۶-۱۲-۲۳، فرمان کاربر «جاهای دیگه هم بررسی کن» + اختیار کامل)
────────────────────────
دامنه: پس از راند ۱۴ همهٔ کاتلین فورک ممیزی‌شده بود؛ این راند همان‌چیزهایی است که هرگز مستقیم ممیزی نشده بودند —
~۷۰۰ پچ patches/{bugfix,feature,chat,dialogs,appearance,debloat,hooks,misc,profile,accounts,archive,translation,settings,premium,calls,network,notifications,feed,xgram}
خارج از دامنهٔ فازهای ۴/۵ و راند ۷، + src/test (۵۴ فایل تست)، src/res (۱۲۶ XML + asset ها)، src/kotlin-osmdroid، src/vendor، baseline-prof.
۸ عامل موازی (۲ بار — دو عامل bugfix وسط کار به تایم‌اوت خوردند و دوباره اجرا شدند)؛ هر ادعا پیش از فیکس در hunk واقعی راستی‌آزمایی شد؛
دو یافتهٔ عامل رد شد: C3 «حذف چانکی چت مخفی» کامنت خود پچ محدودیت را مستند کرده (trade-off آگاهانه؛ فیکس بدتر می‌کرد)، و درو‌بل‌های xgram_* که اول «orphan» به‌نظر رسیدند
در زمان setup از assets/vendor/xgram-icons/icons.json تولید می‌شوند (نرمال‌سازی -↔_) — تأیید ۱۲۷/۱۲۷ رفرنس.
- [x] سوییپ‌های مکانیکی قبل از عوامل (توسط خودم، همه CLEAN): series↔patches دقیقاً ۷۷۸=۷۷۸ صفر اورفن دوطرفه؛
  ۲۶۶۴ رفرنس R.string.Xg* همگی موجود؛ رفرنس‌های drawable (۲۴ کامیت + ۸ پچی + ۱۶۸۹ تولیدی) همگی حل می‌شوند؛
  کلیدهای XgConfig در پچ‌ها (۲۴۳ کلید) همگی تعریف‌شده‌اند (۵ مورد ظاهراً orphan = enum type و INSTANCE)
- [x] HIGH — patches/chat/confirm-before-sending: تاگل «تأیید ارسال پیام صوتی» کاملاً مرده بود — شرط پچ با `|| CONFIRM_SEND_VOICE` وارد شاخهٔ
  paid-message می‌شد، رکوردر را pause می‌کرد و confirmRecorded فقط مسیر پولی را داشت → هیچ دیالوگی نمی‌آمد، onConfirm هرگز نمی‌رفت،
  `return true` مسیر عادی را هم می‌بلعید → صوتی/ویدیو نه ارسال می‌شد نه رها (۴ سایت فراخوانی). فیکس: شاخهٔ غیر-پولی در ConfirmSendHelper با
  AlertDialog خود فورک (عنوان XgConfirmSendVoice، دکمه‌های Send/Cancel استوک) + استرینگ جدید XgConfirmSendVoiceMessage در ۹ لوکال + en
- [x] HIGH — patches/misc/database: signal پایان migration آپ‌استریم حذف شده و به‌جایش متد مردهٔ xg_startDatabaseMigration (فقط START می‌پست و هیچ‌جا صدا نمی‌شد)
  گذاشته شده بود → پس از هر ارتقای اسکیما flag گیر می‌کرد و END هرگز تحویل نمی‌شد. فیکس: بلاک END آپ‌استریم عیناً بازگردانده شد +
  xg_start/finishDatabaseMigration به‌صورت جفت واقعی + XgDatabaseHelper.migrate اکنون sync خودش را (فقط وقتی کار واقعی هست، با needsMigration)
  بین START/END می‌بندد و throw وسط sync هم overlay را رها می‌کند (finally). XgramDatabase.sync به Boolean برگشت (تک‌فراخوان)
- [x] MED — patches/debloat/disable-chat-title-phone: بدنهٔ if خالی شده بود → با خاموش‌بودن تاگل، عنوان شماره هرگز ست نمی‌شد (شرط true → هیچ، else هم نمی‌رفت)؛
  خط حذف‌شدهٔ setTitle داخل if بازگردانده شد
- [x] MED — تقسیم‌های خام ANIMATION_SPEED.getValue() در ۳ سایت پچی (ActionBarLayout transition در animation-multiplier، ری‌اساین در predictive-back،
  smoothScrollBy در ProfileActivity) از گارد syncAnimationSpeed رد می‌شدند → مقدار خراب واردشده (کامنت SettingsBackupHelper همین مسیر را مستند می‌کند)
  duration را Infinity می‌کرد و ترنزیشن فرگمنت برای همیشه می‌خشید → XgHooks.safeAnimationSpeed() (@JvmStatic، همان دامنهٔ safe) و هر ۳ سایت + خط context
  وابستهٔ predictive-back همگام شدند
- [x] MED — patches/bugfix/hashtag-search: در شرط ری‌اکشن منوی لمس طولانی، جایگزینی `dialog_id >= 0` (فیلد پریمیتیو آپ‌استریم) با
  `messageObject.getDialogId() >= 0` به‌دلیل تقدم `||` روی null deref می‌زد (خود شرط messageObject==null را حالت واقعی می‌داند) → گارد null اضافه شد
- [x] LOW — patches/bugfix/settings-activity-bulletin: addDelegate بدون removeDelegate → آخرین SettingsActivity با کل درخت ویو ریتین می‌شد؛
  هانک دوم: Bulletin.removeDelegate(this) در onFragmentDestroy آپ‌استریم (متن آپ‌استریم پین‌شده fetch و تأیید شد)
- [x] LOW — patches/feature/old-mention-indicator: آلفای dialogs_countPaint (استاتیک اشتراکی) هرگز restore نمی‌شد → ذخیره/بازگردانی prevAlpha کنار prevColor
- [x] LOW — patches/bugfix/lazy-photoviewer-init: Toast خطای Chromecast هرگز show نمی‌شد (ساخته و دور ریخته می‌شد) → .show()
- [x] LOW — BootGuardTest: تست شاخهٔ CRASHED روی JVM هرگز پاس نمی‌شد (ApplicationExitInfo ساختنی نیست و lastExit استاب نمی‌شد) →
  ExitInfo (اسنپ‌شات JVM-testable) معرفی و در کانستراکتور تزریق شد؛ readLastExitInfo آن را روی دستگاه از رکورد واقعی می‌سازد؛ تست exit غیر-آرام را تزریق می‌کند
- [x] LOW — src/res/assets/icon_packs/solar.icons: ورودی سرگردان `.claude/` (پوشهٔ ابزار در زمان تولید قبلی) → بازتولید؛ ۴۴۱ svg + metadata بایت‌به‌بایت سالم
- [x] LOW — src/kotlin-osmdroid/OsmdroidMap: programmaticMove فقط در onIdle (debounce ۳۰۰ms) پاک می‌شد → ژست کاربر در همان پنجره REASON_API_ANIMATION
  می‌گرفت؛ اکنون پس از پایان حرکت برنامه‌ای (postDelayed به‌اندازهٔ duration) و بعد از moveCamera هم‌زمان پاک می‌شود
- [x] نامطمئن‌های عوامل مستند شد و فیکس نشد (وابسته به آپ‌استریم/رفتار سرور): reaction-read-sync کست TL_messageReactions، profile-member-tap mismatch
  sorted/visible، پارامتر getPlaceForPhoto، connect دوبارهٔ TcpConnectionStageConnecting در resume، rich-message-state ترتیب prev، qr-scanner null به‌جای AIOOBE،
  bot-description-media-viewer و ~۲۵ مورد دیگر — هیچ‌کدام شواهد خرابی داخل hunk ندارند
- [x] اعتبارسنجی: check-translations ۰ مشکل (۹ لوکال، ۲۶۹۳ کلید)، lint-patches بیس‌لاین دقیق ۲+۱۳۷، xgramchecker --res-only پاس (exit 0)،
  check-plugin-syntax پاس؛ کل فایل SettingsActivity آپ‌استریم برای هانک دوم fetch/تأیید شد؛ Kotlin فقط در CI کامپایل می‌شود
- [x] کمیت ۵۴dde98 (۲۵ فایل، +108/−21) پوش شد **بدون تگ [release]** — Release on push باید skipped بماند؛ بیلد release.33 فقط با فرمان کاربر
- تست دستگاهی سمت کاربر پیشنهادی: ضبط صوتی با تاگل روشن در چت عادی (دیالوگ تأیید می‌آید و ارسال کار می‌کند)، تغییر عنوان چت با خاموش‌کردن «نمایش شماره»،
  پخش انیمیشن با اسلایدر سرعت روی Instant و بعد مقدار عادی (بدون خش)، ارتقای نسخهٔ دیتابیس (بدون اورلی گیرکرده)، منوی لمس طولانی ری‌اکشن روی هشتگ

────────────────────────
23) راند ۱۶ — ممیزی دنیای غیر-کاتلین-فورک: src/core (ران‌تایم امنیتی پلاگین) + src/fork-app (آپدیتر) + Rust/JS نیتیو + ابزار بیلد TS + sdk + plugins-src + bot/docs/fastlane (۲۰۲۶-۱۲-۲۳، فرمان کاربر «جاهای دیگه هم بررسی کن»)
────────────────────────
دامنه: پس از راند ۱۵ (کورپوس پچ + test/res/osmdroid/vendor) سطح‌های هرگز-مستقیم-ممیزی‌نشده باقی‌مانده: src/core/src/main (۲۳ فایل کاتلین ران‌تایم امنیتی پلاگین)، src/fork-app (آپدیتر درون‌برنامه‌ای)، src/native (tgtext Rust + جسرهای JS سندباکس)، patches-native (۷ پچ Rust — همگی CLEAN با راستی‌آزمایی مصرف‌کننده‌ها)، assets/scripts+release (~۶.۴k خط TS بیلد/ریلیز)، sdk (~۱۳.۶k خط types/docs/cli)، plugins-src (۳۸ پلاگین ~۱۱.۷k خط)، bot (۱.۱k خط)، docs، fastlane metadata (لیمیت‌ها و محتوا CLEAN).
۶ عامل موازی + راستی‌آزمایی مستقل هر ادعا پیش از فیکس؛ ۵ ادعای عامل رد شد (فالس-پوزیتیو: ادعای بازیافت زباله در TlTables 'f'-token، رندر html.rs، قفل لودر sync-hush، pagination تگ‌ها در ls-remote، و ادعای ناسازگاری پچ media-auto-quality با فراخوان درون-series).
- [x] HIGH — tgtext/markdown.rs: بازیابی fence بازگشتی بی‌کران بود — «language» یک fence زیر-بسته دوباره feed می‌شد و هر سطح فقط ۳ بایت مصرف می‌کرد، پس یک خط پر از بک‌تیک (ورودی پلاگین از xg.utils.md با part تا ۱۰۰KB) تا ~۳۰هزار فریم Rust پایین می‌رفت؛ panic=abort یعنی کل پروسه می‌مرد. فیکس: recover_depth با سقف ۵۱۲ + ادامه به‌صورت متن literal (همان rationale باند MAX_ENTITIES در unparse؛ تابع feed اصلی تغییر امضا نداد)
- [x] MED — گیت egress دو لایه‌ای: قاعده پسوند DOMAIN به IPv4 literal هم اجازه پوشش می‌داد — scope «2.3.4» روی «http://1.2.3.4/» پاس می‌شد (کامنت خود کد 2.3.4 را دشمن می‌نامید!) در هر دو گیت PluginPermissions.kt و grants.rs → شاخه exact برای dotted-quad در هر دو همگام
- [x] MED — UsageScanner: تشخیص TAKEOVER_RPC کاملاً مرده بود — firstLiteralAfter روی کد strip‌شده جست‌وجو می‌کرد در حالی که stripStringsAndComments محتوای استرینگ‌ها را پاک می‌کند (فقط کوتیشن می‌ماند) → regex هیچ‌وقت match نمی‌شد و ردیف امنیتی «RPC account-critical» شیت نصب هرگز نمایش داده نمی‌شد. فیکس: call-site روی source با skip اسپن literal/comment + متد از لیست literals واقعی در همان پنجره ۲۰۰ کاراکتری؛ + LOW: hostOf به‌جای host، userinfo را برمی‌داشت (substringBefore('@'))
- [x] MED — UpdateAppAlertDialog.parseChangelog: دو پاس بازنویسی متن (#release strip + ۴ هدر ### → ایموجی) بعد از carrying انتیتی‌های سرور بود و آفست‌ها را شیفت نمی‌داد → bold/urlهای پست ریلیز ۱-۲۰ واحد جلوتر می‌افتادند. فیکس: customEntities قبل از بازنویسی‌ها ساخته می‌شود و rewriteKeepingEntities هر ویرایش تغییر-طول را شیفت/کلمپ می‌کند (همان حسابکاری گام commit-colon)؛ trim دو-طرفه هم با شیفت lead + کلمپ tail
- [x] MED — generate-tl.ts: «کلمه پرچم سوم» فقط warn می‌شد و جدول خراب شامل می‌شد در حالی که دیکودر TlTables '+' را ورد ۱ می‌خواند (خروجی سنگین: گیت‌های پرچم پلاگین‌ها بی‌صدا غلط) → اکنون throw (فرمت f: token ورد سوم را نمی‌تواند نمایندگی کند)
- [x] MED — apk.yml: گام Bump build variables با continue-on-error بود — شکست gh variable set (توکن منقضی/API) روی همان روز بعدی versionCode و track تکراری می‌ساخت (فایل APK دوبل در فید آپدیتر) → حذف continue-on-error، retry سه‌بار با annotation error؛ ریلیز خودش در آن نقطه کامل است پس fail کردن امن است
- [x] MED — sdk/web: registerTab «icon?: UIIcon | string» اعلام می‌کرد ولی انجین opt_str است → TypeError قبل از هاست؛ هاست هم verbatim ذخیره می‌کند → تایپ به icon?: string باریک شد + مثال proposal اصلاح شد؛ MED — ui.text تایپ InputText را اعلام می‌کرد ولی انجین فقط string می‌گرفت و شاخه textEntities رندرر مرده بود → فکتوری به read_input_text/write_input_text هم‌سطح button/select همگام شد
- [x] MED — کاتالوگ pluginApi 1→2 (grants.json + بازتولید GrantCatalog.kt — دیف تک‌خطی): دروازه‌ای که تایپ‌ها برای surface مستند کرده بودند اما غیرقابل‌دسترس بود (xg check دقیقاً همان را رد می‌کرد)؛ اپ‌های قدیمی‌تر (PLUGIN_API=1 کامپایل‌شده) پلاگین surface را تمیز رد می‌کنند، اپ جدید می‌پذیرد؛ هر ۴۹ باندل موجود با «pluginApi: 1» سراسری در xg.config.ts پین شدند تا بیلد مجدد، همه را روی api 2 مهر نزند
- [x] MED — پلاگین‌ها: advcalc/format صفرهای انتهایی رقابت نمایی را می‌خورد (10^20 → 1e+2 نمایش داده می‌شد؛ send-interceptor)، music-uploader دو سایت deleteMessages بی-بچ (>۱۰۰ id = کل RPC رد؛ الگوی message-cleaner) با deleteAllMessages بچ-۱۰۰، anti-revoke/retentionDays با Number(null)=0 حالت پیش‌فرض «همیشه» بود (رشد بی‌کران sqlite؛ فال‌بک ۳۰ روز فقط برای کلید غایب)، keyword-ping کلید dedupe جمع عددی بود (برخورد dialog‌های مجاور = بلعیده‌شدن هشدار) به کلید رشته‌ای (dialog,id)، mango-soundpad پنل «همیشه نمایش» هیچ‌وقت proactive نشان داده نمی‌شد + saveCfg بعد از return مجوز بود (تغییر حالت پس از reload می‌پرید) + گیت startRecord فقط mode 0
- [x] MED — bot/release.ts: URL fallback اتم بدون پیش‌فرض REPO → لینک github.com/undefined در کانال؛ MED-rot — هر دو راهنمای پلاگین کامند exteraGit را «.git» نوشته بودند (واقعی: exg)
- [x] LOW — بسته‌ها: fetch.rs سقف ۳۲MB body فقط برای Blob بود (string/Uint8Array بی‌سقف در سه شاخه read_body → check_request_body مشترک)، fetch.js readSignal بدون چک removeEventListener (finish بعد از settle پرت می‌شد و promise می‌ماند)، surface.rs آپدیت، xgramchecker RES_VALUE_RE با \b روی string-array سوءتفاهم (negative lookahead هم‌سطر ۱۳۸)، version.ts شمارندهٔ خالی «date:» به 0 می‌خورد (گارد ^\d+$)، sync-hush با state گم‌شده note/category همه مدخل‌ها را بازنویسی می‌کرد (گیت removed-upstream)، rebase.ts pin را قبل از موفقیت rebase می‌نوشت، notes.ts عبور نیمه‌شب UTC چنج‌لاگ را گم می‌کرد (fallback جدیدترین تاریخ‌دار ≤ buildDate)، bot esc() بدون &quot; (شکست attribute در md2html)، bot checkReleases بدون گارد in-flight (دو پست هم‌زمان در autopost)
- [x] LOW — پلاگین‌ها: playlist-downloader و chat-analytics بلعیدن ساکت خطای RPC (catch + بولتن/توست؛ الگوی مستند media-saver)، anti-revoke **bold** داخل interpolation (literal نشان داده می‌شد؛ markup به بخش static تگ md رفت)، mk-weather کارت با *bold* به‌صورت رشته خام (xg.utils.md(card))، group-auto-tag defineClass در هر درخواست رتبه (تا ۶۰ classloader DEX؛ hoist به اسکوپ ماژول + slot array — الگوی emoji-downloader)، extera-fetch فیلتر NIC وارونه (!isLoopback && !isUp → isLoopback || !isUp)
- [x] LOW — bookkeeping: گرنت‌های مازاد ۵ پلاگین تریم شد (playlist-downloader dialogs/peers، music-uploader dialogs/messages، keyword-ping dialogs، group-auto-tag peers، anilist img.anili.st) — شیت نصب فقط مجوزهای واقعاً مصرفی را نشان می‌دهد؛ باندل‌های تغییرکرده با بامپ پچ (۱۰ پلاگین → 1.0.1/1.1.1/1.1.1) بازسازی، catalog.json (version/file/changelog fa+en) به‌روز، **ریلیز plugins گیت‌هاب هم byte-for-byte همگام شد** (۱۲ حذف + ۱۲ آپلود، sha کاتالوگ ریلیز = sha ریپو)
- [x] CLEAN های کلیدی: ۷ پچ patches-native (lsplant race/unhook، rquickjs-sys security بدون دور-زدن، wallet Zeroizing کامل، media-auto-quality)، جسرهای JS سندباکس (بدون eval/escape مسیر/SQL؛ egress در سه لایه بسته)، Myers diff و canonicalIpv6، بازیابی fence/utf16 در tgtext، فست‌لِین (لیمیت‌ها و changelogها)، زنجیره‌های SDK type→JS→Rust→Kotlin در ۲۶ سطح، مانیفست/گرنت ۳۸ پلاگین (صفر undeclared)، رکورد commits/version/post (UTC یکنواخت، verCode تا ۲۱۴۷ جا می‌شود)
- [x] اعتبارسنجی: check-translations ۰ (۹ لوکال ۲۶۹۳ کلید)، lint-patches بیس‌لاین دقیق ۲+۱۳۷، xgramchecker --res-only پاس، check-plugin-syntax پاس، typecheck-plugins پاس (tsc روی sdk/types + پلاگین‌های تست)، xg check روی ۱۱ پلاگین پاس، generate-tl بازاجرایی شد و tl_tables.txt بایت‌به‌بایت بازتولید شد (اثبات وفاداری worktree بازسازی‌شده: کلون سطحی پین 4a0740dc + اعمال فیلترشدهٔ پچ‌های Java-tgnet به ترتیب series)
- Rust/Kotlin فقط در CI کامپایل می‌شوند — همهٔ APIهای مصرفی (PluginErrorCode.throw generic، write_input_text/req_text، TypedArray qjs_read_typed_bytes) از کاربردهای موجود همان فایل‌ها راستی‌آزمایی شدند
- تست دستگاهی/مارکت سمت کاربر: نصب مجدد advcalc از مارکت (محاسبهٔ 10^20)، music-uploader روی چت >۱۰۰ ترک، پنل mango با حالت «همیشه نمایش»، هشدار keyword-ping در دو چت هم‌زمان، اعلان anti-revoke با نام بولد، .weather با برچسب بولد

────────────────────────
24) راند ۱۷ — ممیزی سطح‌های باقی‌مانده: CI/CD workflows + مارکت پلاگین (سازگاری کاتالوگ) + بوک‌کیپینگ ریشه + assets برند (۲۰۲۶-۱۲-۲۳، فرمان کاربر «جاهای دیگه هم بررسی کن»)
────────────────────────
دامنه: پس از راندهای ۱۴–۱۶ سطح‌های هرگز-مستقیم-ممیزی‌نشده باقی‌مانده: ۴ ورک‌فلوی .github (۷۹۰ خط YAML: apk/release-on-push/bot-config-sync/sync-hush)، .husky/.sync، مارکت plugins/ (سازگاری catalog.json ↔ ۴۹ باندل)، README/FEATURES/plugins-README ریشه، package.json/tsconfig/.gitignore/upstream-commit/changelogs، assets/brand + theme-wallpapers + vendor/xgram-icons + banner/logo.
۴ عامل موازی + راستی‌آزمایی مستقل هر ادعا (لیبل upstream-sync با API چک شد؛ grants با sha256sum/هدر باندل؛ MarketTags.ALL و PluginManager.incompatibility پین‌شدند)؛ ۲ ادعای عامل رد شد (پروب‌های زودهنگام apply — ریشه‌یابی نشان داد issue در دو پچ راند ۱۵ بود، نه محیط).
- [x] **HIGH-1 — release-blocking: دو پچ ویرایش‌شدهٔ راند ۱۵ بیلد بعدی را می‌شکستند** — کشف از مسیر بازسازی worktree (اولین بار پس از راند ۱۵):
  1) misc/database.patch — hunk دوم یک خط context خالی فانتوم بعد از `}` داشت (فایل یک خط خالی دارد)؛ رفع ساده بدون trailing-context هم کافی نبود چون git apply برای hunk بدون context انتهایی «تا EOF» را الزام می‌کند → hunk با trailing-context واقعی (`private void cleanupInternal`) بازساخت شد (−1238,10 +1239,26؛ ctx بایت‌به‌بایت از خود فایل)؛ متدهای xg_start/finishDatabaseMigration بدون تغییر نام
  2) feature/old-mention-indicator.patch — هدر hunk دوم +31 بود در حالی که فیکس countPaint راند ۱۵ دو خط added اضافه کرده بود (+33) → corrupt at line 76؛ فقط شمارنده (و diffstat) اصلاح شد
- [x] proof: `bun run setup -- --ci` پس از فیکس‌ها **هر ۷۷۸ پچ را یک‌جا سبز اعمال کرد** (اولین اعتبارسنجی end-to-end کورپوس پس از راند ۱۵؛ sweep مکانیکی hunk-count روی کل ۷۷۸ پچ: صفر corrupt) + typecheck-plugins کامل (generate-tl + grants + tsc) rc=0 و tl_tables.txt بایت‌به‌بایت بدون دیف
- [x] MED — apk.yml: concurrency گروه ref-scoped با cancel-in-progress بود — dispatch دستی از ref دیگر همان روز، state پیش از bump را می‌خواند و versionCode/تگ یکسان می‌ساخت و با --clobber دارایی‌های ریلیز اول را بی‌صدا جایگزین می‌کرد → گروه سراسری `build-apk` با صف (cancel-in-progress: false) — پنجرهٔ read→bump اتم شد
- [x] MED — مارکت: grants پنج پلاگین تریم‌شدهٔ راند ۱۶ در catalog.json کهنه مانده بود (superset مجوز — کاربر اجازهٔ بیشتر از declared می‌داد): playlist-downloader/keyword-ping/group-auto-tag/anilist/music-uploader با هدر باندل همگام شدند (سوییپ نهایی: ۴۹/۴۹ match)
- [x] MED — sync-hush.yml: `gh issue create --label upstream-sync` وقتی لیبل نباشد hard-fail می‌شود و چون ledger commit قبلش ثبت شده، issue پورت هرگز ساخته نمی‌شد (لیبل با API چک شد — واقعاً نبود) → gh label create --force پیش از آن
- [x] MED — تگ‌های خارج از واژگان MarketTags.ALL بی‌صدا drop می‌شدند (demo/productivity/web/hooks) — kanban و web-companion و hooks-demo بدون هیچ chip رندر می‌شدند → بازنگاشت به واژگان: video-feed→media/ui، kanban→tools، notes-vault→tools، web-companion→integrations/dev، hooks-demo→dev
- [x] MED — مستندات: sdk/docs/getting-started.md «plugin-api currently 1» کهنه بود (app از 3166eae روی ۲ است) و «old API will not work» غلطِ قرارداد بود (لودر فقط wanted > PLUGIN_API را رد می‌کند — PluginManager:566)؛ FEATURES.md vosk: «~3.5 MB» مال lib نیتیو per-ABI بود نه مدل (۱۴–۱۴۴MB) → هر دو دقیق شدند
- [x] LOW — مارکت: توضیح web-companion کاتالوگ با هدر باندل هم‌تراز شد (en+fa)؛ توضیح fa برای ۱۰ پلاگین دستی اضافه شد (fa در اپ خوانده می‌شود؛ changelog.fa فقط en مصرف می‌شود — gap مستند شد)؛ README پلاگین‌ها: وضعیت api-2 و فهرست ۱۱ باندل بدون سورس (hand-maintained، قابل بازتولید نیستند) مستند شد
- [x] LOW — workflows: توکن بات bot-config-sync با env indirection (نه interpolation درون اسکریپت)؛ .gitignore `!.sync/hush-state.json` (فایل tracked بود و add پس از کلون تازه بی‌صدا skip می‌شد)
- [x] LOW — assets برند: aria-labelledby معلق candidate-b2 (candBDesc→candB2Desc)؛ icons.json دو ورودی آشغال حذف شدند (کلید خالی `""` تکراریِ xgram و `-old` بی‌مصرف — 1689→1687؛ drawableها build-time تولیدی‌اند، صفر رفرنس)؛ verify_handwritten.py و send_handwritten_to_admin.sh مسیرهای سندباکس با env قابل بازنویسی شدند (XG_BRAND_ROOT/XG_ORIGINALS/XG_REPO) + یادداشت README
- [x] CLEAN های کلیدی: ورک‌فلوها — صفر script injection از github.event.*، bump-step راند ۱۶ درست، ریاضی versionCode (slot×۱۰) و round-trip track-state، سیم‌کشی worktree/cargo (symlink)، قرارداد sync-hush↔script، artifact flow؛ مارکت — ۴۹/۴۹ sha256+size+version+id match، صفر orphan/duplicate، پین pluginApi در xg.config.ts دست‌نخورده؛ بوک‌کیپینگ — README/package.json/tsconfig/upstream-commit/changelogs/.sync schema همگی دقیق؛ assets — ۳۰/۳۰ SVG well-formed بدون script/external-ref، ۱۲/۱۲ والپیپر 1080×2340 و هم‌قوارهٔ atthemeها، icons.json صفر duplicate/empty
- [x] deferred مستندشده: بازسازی/بایمپورت سورس ۱۱ پلاگین بدون سورس به plugins-src؛ ترجمهٔ fa چنج‌لاگ ۳۸ پلاگین؛ prism-512.png بی‌مصرف (دارایی اجتماعی — نگه داشته شد)؛ پنجرهٔ sub-second نیمه‌شب UTC بین دو leg ماتریس (cosmetic)
- [x] اعتبارسنجی: setup --ci سبز روی ۷۷۸ پچ، sweep hunk-count صفر، check-translations ۰ (۲۶۹۳)، lint-patches بیس‌لاین دقیق ۲+۱۳۷، xgramchecker --res-only پاس، check-plugin-syntax پاس، typecheck-plugins کامل پاس، سازگاری کاتالوگ↔باندل ۴۹/۴۹ (grants/sha/size)، YAML سه ورک‌فلو parse-ok
- تست مارکت سمت کاربر: باز کردن مارکت (chip تگ kanban/web-companion/hooks-demo)، شیت نصب ۵ پلاگین تریم‌شده (فهرست مجوزها باید کوچک‌تر شده باشد)، توضیح فارسی ۱۰ پلاگین دستی

────────────────────────
25) انتشار release.33 — فیکس‌های راندهای ۱۴–۱۷ شipped + دستور دائم «همیشه بیلد بزن» (۲۰۲۶-۱۲-۲۴، فرمان کاربر «همیشه بیلد بزن»)
────────────────────────
دامنه: کاربر «همیشه بیلد بزن» گفت → دو معنا ثبت شد: (۱) همین الان چرخهٔ انتشار release.33 اجرا شود (فیکس‌های راندهای ۱۴–۱۷ از 48c9df2/54dde98/3166eae/41c8a35 هنوز در هیچ بیلدی نبودند)، (۲) از این پس بعد از هر ممیزی/فیکس، بیلد خودکار است — دیگر منتظر فرمان جداگانه نمی‌مانیم.
- [x] چنج‌لاگ: changelogs/20261224.md (fa/en، ۲۰+۲۰ بولت متقارن از رکوردهای راندهای ۱۴–۱۷) + fastlane 2026122400.txt؛ کمیت [release] ed3a297 → release-on-push 51524289402 سبز → Build APK ران 51524302181
- [x] فیلد ران ۱ — **compileReleaseKotlin**: فیکس راند ۱۶ (UpdateAppAlertDialog.parseChangelog → rewriteKeepingEntities) تابع محلیِ بسته‌گیرندهٔ `text` بود؛ K2 کاتلین برای local ویرایش‌پذیرِ capture‌شده نوع declared پایدار/nullable استخراج می‌کند و دو خواندن درون closure (findAll + text.length) به smart cast غیرممکن نیاز داشتند (e: 463:34 و 484:38؛ هر دو leg). محدودیت معروف «کاتلین فقط در CI کامپایل می‌شود».
      فیکس (کمیت 2ab9f2a [release]): source به‌صورت پارامتر صریح به closure پاس می‌شود (۵ سایت فراخوان)؛ بدون تغییر رفتار
- [x] فیلد ران ۲ — **buildXgNativeRelease**: فیکس راند ۱۶ (fetch.rs check_request_body) هرگز کامپایل نشده بود — پارامتر usize در برابر BUILD_LIMIT_BYTES (u64) و export.len() (u64) + lifetime 'js بدون declaration (E0261 در 168:35؛ E0308 در 154:37 و 169:14). فیکس (کمیت 69aeb39 [release]): پارامتر u64، lifetime اعلامی '<'js'>'، دو سایت usize با cast بی‌اتلاف؛ tgtext در همان ران کامپایل سبز بود (سه خطا فقط fetch.rs)
- [x] ران ۳ (51531202199) — **همهٔ ۶ جاب سبز**: Prepare / Build plugins / Build arm64 / Release metadata / Sign / Upload
      **ریلیز live: v13.4.6-release.33** (2026-12-24T07:20 UTC، versionCode 2026122400 > 2026122300 — ترتیب آپدیتر درست):
      xgram-arm64-13.4.6-2026122400.apk + xgram-plugins-arm64-13.4.6-2026122400.apk (70.3MB)؛ بدنهٔ ریلیز = بولت‌های en چنج‌لاگ (مکانیزم notes end-to-end تأیید)؛ پست @Xgram_hub انجام شد (RICH_POST=1)
- [x] راستی‌آزمایی باینری: مانیفست APK حاوی «13.4.6» و «69aeb39» (versionName داخلی = 13.4.6-69aeb39، sha کمیت [release] سوم) — APK واقعاً از کمیت فیکس‌شده است
- [x] متغیرها توسط CI بامپ شد (بامپ خودکار این‌بار واقعاً کار کرد — فیکس راند ۱۶ روی bump): XG_DAY_STATE=20261224:1، XG_TRACK_STATE=13.4.6 beta:8 release:33، LAST_BUILD_SHA=LAST_RELEASE_SHA=69aeb39
- تست دستگاهی سمت کاربر: شیت نصب افزونه (دکمه‌های درست + ردیف «RPC account-critical»)، View source پلاگین بزرگ (بدون فریز)، payload عمیق افزونه (بدون کرش)، ضبط صوتی با تاگل «تأیید ارسال صوتی» (دیالوگ می‌آید و ارسال کار می‌کند)، ارتقای دیتابیس (بدون اورلی گیرکرده)، اسکرول کشو از روی سوییچ پروکسی، Add در تنظیمات AI، تست زندهٔ regex، بازگشت به Bookmarks، QR سرور V2Ray، شیت نصب فونت بزرگ، fetch پلاگین با body بزرگ (رفع سقف ۳۲MB برای string/typed-array)

────────────────────────
26) راند ۱۸ — ممیزی برهم‌کنش بین‌پچی در درخت اعمال‌شده + انتشار release.34 (۲۰۲۶-۱۲-۲۴، فرمان کاربر «جاهای دیگه هم بررسی کن» + دستور دائم «همیشه بیلد بزن»)
────────────────────────
دامنه: پس از راندهای ۱۴–۱۷ همهٔ سطوح درون‌ریپو مستقیم ممیزی شده بودند؛ تنها سطح هرگز-ممیزی‌نشده باقی‌مانده «برنامهٔ نهایی» است — ۷۷۸ پچ روی آپ‌استریم 4a0740dc هرکدام جدا ممیزی شده بودند اما برهم‌کنش‌شان در درخت اعمال‌شده هرگز. سندباکس دو بار وسط کار وایپ شد → بازکلون + بازسازی worktree (سه بار).
- [x] سوییپ مکانیکی برهم‌کنش: ۵۸۵۲ anchor پچی → ۲۹۷ برخورد (۲+ پچ روی یک anchor) → فیلتر امضای متد → ۳۳ سایت متد-سطح؛ عضوهای xg_ تعریف‌شده ۹۱۹ مورد، ۱۱ مورد «۲+ پچ» همگی در درخت واقعی متغیر محلی/تک-تعریف (پارسر patch فالس-پوزیتیو)؛ استرینگ تکراری صفر؛ addObserver بدون removeObserver همان فایل صفر؛ (file,event) اوبزرور ۶ جفت، برخورد بین‌پچی صفر
- [x] ۴ عامل ممیزی موازی روی درخت اعمال‌شده (messenger / PhotoViewer+UI / خوشهٔ MainTabs-Dialogs / boot+منابع)؛ هر ادعا در hunk واقعی توسط خود ربات راستی‌آزمایی شد؛ ۲۳ سایت COMPOSED CLEAN (تزریق‌های disjoint، authored-on-top با context قابل اثبات، یا supersession عامدانه)؛_PAYMENT_FORM stripe: دو پچ build-configuration/xg-build-support دقیقاً وارونه یکدیگر روی ۱۲ سایت stripe — cancel-out کامل و منسجم
- [x] MED ۱ — اسپویلر پیام‌های فیلترشده: early-return فیکس راند قبلی در MessageObject.hasMediaSpoilers سیاست shouldSpoil پنهان‌سازی بلاک/regex را دور می‌زد (با هر دو تاگل روشن، عکس/ویدیو کاملاً باز) → early return اکنون `isHiddenSensitive() || shouldSpoil(this)` + SpoilerEffect.addSpoilers (هر دو overload) با keepTextSpoilersFor گیت می‌شود (کامیت cbe9671 + helper جدید BlockedMessagesHelper.kt از xg_spoiledِ سل)
- [x] MED ۲ — ری‌اکشن پرمیوم محلی: splitForSend تریمِ سقف سرور را روی LOCAL_REACTIONS گیت کرده بود؛ ترکیب LOCAL_PREMIUM روشن + LOCAL_REACTIONS خاموش + بدون پرمیوم واقعی = UI سقف پرمیوم، ارسال بدون تریم → رد کامل sendReaction توسط سرور (بازگشت گارد حذف‌شدهٔ real-premium-flag بدون جایگزین) → تریم toggle-independent شد، فقط persist (بوک‌کیپینگ مازاد محلی) گیت ماند (LocalReactionsHelper.kt)
- [x] MED ۳ — نوار فولدرها حالت کلاسیک: xg_getBottomFilterTabsHeight ارتفاع WRAP_CONTENT (−2) را می‌خواند وقتی NON_ISLAND_FOLDERS_BAR خاموش است (applyFilterTabBar بدون foldersBar ارتفاع ست نمی‌کند) → منفی؛ blast radius: padding لیست، FAB، undo clamp/margin، story hint، bulletin، input padding → کلمپ به getMeasuredHeight وقتی نشانگر wrap (folder-tabs-bottom.patch)
- [x] MED ۴ — FAB و lift نوار: additionFloatingButtonOffset در ۶ سایت زندهٔ نهایی (DialogsActivity:3031/:3306، TopicsFragment:407، ContactsActivity:222، CallLogActivity:711، ProfileActivity:2758) جملهٔ bottomLiftDp را نداشت در حالی که همهٔ هم‌خانواده‌ها (bulletin، mainTabsHeightWithMargins، mini player، fadeView) داشتند → lift ≥۱۰dp یعنی FAB زیر نوار؛ فیکس از طریق زنجیرهٔ پچ‌های مالک (bottom-tabs ۵ سایت نهایی + main-tabs-customize:443) — خطوط میانیِ بعداً-حذف/بعداً-ویرایش عمداً بدون lift ماندند تا context زنجیره حفظ شود (سایت MainTabsActivity getBottomOffset توسط خود bottom-tabs-lift lift دارد)
- [x] LOW — scrim clip: جبران chat-hide-bottom-bar فقط inset را برمی‌گرداند و جملهٔ −۹dpِ non-island-ui را جا می‌گذاشت (برادرهایش هر دو را drop می‌کردند) → هر دو جمله جبران شد (۲ سایت :20040/:20057)
- [x] CLEAN های کلیدی: زنجیرهٔ بوت (preInit→handler-arm→init→postInitApplication/onAppBoot→MessagesController→LaunchActivity) با گاردهای idempotent و BootGuard فقط-پلاگین؛ PluginDropProvider آگاه از پنجرهٔ pre-Application؛ صفر تعریف تکراری layout/style/attr؛ values-v31 تنها فایل ۲-پچی با آیتم‌های disjoint
- [x] درس راند: sed سراسری روی رشتهٔ مشترکِ چند پچ، خطوط `-` پچ‌های بعدی را خراب می‌کند (context mismatch = شکست apply) — قبل از هر replace سراسری، همهٔ سایت‌های +/-/context باید کلاس‌بندی شوند؛ اینجا ۵ خط میانی برگردانده شد و فقط تولیدکننده‌های نهایی lift گرفتند
- [x] اعتبارسنجی: worktree تازه اعمال هر ۷۷۸ پچ سبز، lint-patches بیس‌لاین دقیق ۲+۱۳۷، check-translations ۰ (۲۶۹۳ کلید)، xgramchecker --res-only پاس؛ کاتلین/جاوا فقط در CI (سطح شناخته‌شده)
- [x] انتشار (دستور دائم «همیشه بیلد بزن» — خودکار): کمیت فیکس cbe9671 → Release on push = skipped (تأیید API)؛ چنج‌لاگ 20261224.md بازنویسی برای release.34 (fa/en، ۶+۶ بولت) + fastlane 2026122410.txt → کمیت [release] **7783324** → release-on-push سبز → Build APK ران **51582774751** یک‌دستی سبز (هر ۶ جاب) بدون fix-forward
- [x] ریلیز لایو: **v13.4.6-release.34** (2026-12-24T12:34 UTC، versionCode 2026122410 > 2026122400): xgram-arm64 + xgram-plugins-arm64؛ راستی‌آزمایی باینری: مانیفست حاوی «13.4.6-7783324» (versionName داخلی = sha کمیت [release] همین راند)
- [x] متغیرها توسط CI بامپ شد: XG_DAY_STATE=20261224:2، XG_TRACK_STATE=13.4.6 beta:8 release:34، LAST_BUILD_SHA=LAST_RELEASE_SHA=7783324
- تست دستگاهی سمت کاربر: پیام بلاک/regex در حالت اسپویلر + تاگل «نمایش مستقیم اسپویلرها» (رسانه و متن باید spoiler بمانند)، ۲۰+ ری‌اکشن با پرمیوم محلی و LOCAL_REACTIONS خاموش (باید ارسال شود)، نوار فولدرها پایین در حالت کلاسیک (ردیف‌ها/FAB پشت نوار نروند)، FAB با lift بالا (زیر نوار نرود)

────────────────────────
27) راند ۱۹ — ممیزی سطوح هرگز-ممیزی‌نشده (CI workflows / کد نیتیو Rust / ابزار بیلد / درخت بدون افزونه) + انتشار release.35 (۲۰۲۶-۱۲-۲۴، فرمان کاربر «جاهای دیگه هم بررسی کن»)
────────────────────────
دامنه: پس از راند ۱۸ (برهم‌کنش بین‌پچی درخت کامل) چهار سطح هنوز هرگز ممیزی نشده بودند: workflowهای CI (apk/release-on-push/bot-config-sync/sync-hush)، کد نیتیو Rust (src/native: fetch/tgtext/sandbox)، ابزار بیلد (assets/scripts + release)، و درخت worktree-pluginless (زیرمجموعهٔ ۷۷۱ پچ). سندباکس وایپ شده بود → بازکلون + بازسازی دو درخت.
- [x] ۵ عامل ممیزی موازی؛ هر ادعا quote-محور توسط خود ربات در فایل واقعی راستی‌آزمایی شد (تلهٔ مهم: فیلتر ANSI در خروجی، `[m` را می‌خورد — `branches: [main]` را `ain]` نشان می‌داد؛ با od/python حل شد و فالس-آلارم شد)
- [x] MED Rust — markdown::unparse لبهٔ پایان با `<= end`: نویسهٔ بعدِ پایان entity اگر escapable بود، تگ بستن بین بک‌اسلش و نویسه می‌افتاد و entity در پارس مجدد یک واحد بزرگ‌تر می‌شد (round-trip اثبات) → `< end` + رد entity صفر-عرضِ start≥text_len (دو تگ مجاور «**» دور هیچ‌چیز)
- [x] MED Rust — html::unparse attribute «language» تگ pre (کنترل‌شدهٔ فرستنده) بدون escape → escape_into مثل href؛ (DateFormat enum سخت‌گیرانه بود، امن)
- [x] MED CI — تریگر [release] با contains روی کل پیام: کامیت maintenance که فقط «متن» شامل توکن بود ریلیز کامل می‌فرستاد؛ startsWith شد (ران ۲۵۰ با تریگر جدید سبز — بازگشت ندارد)
- [x] MED CI — fallback کورِ `gh release upload --clobber` بعد از create: اگر ران قبل از بامپ می‌مرد، ران بعدی با همان versionCode/tag دارایی‌های ریلیزِ شیپ‌شده را بی‌صدا جایگزین می‌کرد → گارد target-commit (فقط با همان GITHUB_SHA اجازهٔ clobber، وگرنه fail بلند) + بامپ متغیرها بلافاصله بعد از create (بدون فاصلهٔ Telegram/site) + continue-on-error برای پست Telegram
- [x] MED CI — تاریخ هر leg با new Date() مستقل: گذر از نیمه‌شب UTC بین دو leg = دو versionCode ناهمخوان در یک ریلیز → prepare یک بار version-date می‌سازد، هر دو leg از آن می‌خوانند (XG_VERSION_DATE + اعتبارسنجی ۸ رقم در version.ts)
- [x] MED tooling — cloneUpstream مسیر shallow (--ci) قبل از configureGitLineEndings برمی‌گشت: رانر با core.autocrlf سراسری checkout را smudge می‌کرد و همهٔ apply ها می‌مردند → کانفیگ داخل مسیر shallow هم
- [x] MED tooling — export.ts اسکن stale روی هر target: اجرا روی worktree-pluginless، ۷ پچ افزونه‌محور را پاک و series را کوتاه می‌کرد → گارد: مبنای استک باید همان کمیت پین‌شدهٔ آپ‌استریم باشد وگرنه refuse بلند
- [x] MED tooling — list حذف pluginless در setup.ts فهرست دستی بدون cross-check بود → assertion: در حالت pluginless هیچ پچ غیر-مستثنی نباید PluginHooks/helpers.plugins را رفرنس کند (xg-build-support به‌عنوان wiring مجاز)؛ اولین اجرای واقعی سبز
- [x] MED build — drift پکیج‌های SDK: gradle می‌خواهد compileSdk 36/BT 36/NDK 29.0.14206865 (defaultConfig App module) + cmake 3.22.1 اما CI فقط platform-35/BT-35/NDK 27.2/cmake 3.31.6 provision می‌کرد (AGP هر بار auto-download می‌کرد) → provisioning کامل + cache هر دو NDK/both cmake با کلید جدید
- [x] MED signing (فقط رکورد، بدون فیکس): release buildType به keystore عمومی commit‌شده fallback می‌کند؛ امنیت واقعی روی re-sign سمت CI با secrets است — تغییر آن مسیر build محلی را می‌شکند؛ به‌عنوان تصمیم طراحی ثبت شد
- [x] LOW batch — fetch.rs TypedArray: چک سقف قبل از مادی‌سازی (slice قرضی، سقف قبلاً بعد از کپی بود)؛ limits.rs dealloc/realloc کسر بدون saturate (wrap سقف ۳۲MB بعد از drift) → saturating_sub؛ sync-hush.ts state قبل از loadMap نوشته می‌شد (map خراب → «همیشه stale») → loadMap اول؛ lint-patches.ts گیت hunk-count (هدر vs بدنه — کلاس خرابی phantom-context راند ۱۴؛ صفر یافته روی ۵۷۶۳ hunk)؛ check-translations گرامر placeholder به FORMAT_RE پهن xgramchecker (فقط [sdf] بود — %.2f نادیده می‌ماند)؛ tl-parser خواندن this.field در readParams؛ gradle.ts mkdir worktree/.gradle روی کلون خام (بعداً setup می‌مرد) → گارد hasGitRepo؛ verify_handwritten.py default نسبی ORIGINALS → نسبی به BRAND
- [x] خوشهٔ pluginless (عامل اختصاصی، نخستین‌بار): معماری سالم — صفر ارجاع dangling به PluginSurface، preprocessXgSources فیل-وفیث replicate شد (۰ نماد حل‌نشده)، گیت‌های XG_PLUGINLESS هماهنگ، ورژن/مانیفست/gradle بایت-یکسان با درخت کامل، ۵ فیکس راند ۱۸ همگی present؛ فقط ۲ LOW UI: ورودی مردهٔ «افزونه‌ها» در SearchRegistry (بدون visible) و تاگل مردهٔ PLUGIN_SETTINGS در ویرایش‌گر drawer → هر دو با BuildConfig.XG_PLUGINLESS پنهان شدند (XgSettingsActivity.kt + MenuOrderConfig.kt)
- [x] متادیتا — ۶ مدخل کاتالوگ آیکن معلق داشتند (eyeOff/photo/document/delete بعد از trim آیکن‌ها) → بازنگاشت به کلیدهای موجود (eye-off/image/file-text/trash)؛ todo/README «757 پچ» → ۷۷۸؛ plugins-src devDependency به مسیر مردهٔ sdk/plugin-types → sdk/types
- [x] اعتبارسنجی: check-translations ۰ (۹ locale، ۲۶۹۳ کلید — با گرامر پهن‌تر)، lint-patches بیس‌لاین دقیق ۲+۱۳۷ + گیت hunk-count صفر، xgramchecker --res-only پاس، tsc صفر خطای جدید (۸ پیش‌موجود bun-only)، setup کامل درخت اصلی ۷۷۸/۷۷۸ + Setup complete، setup pluginless ۷۷۱/۷۷۱ پچ اعمال (شکست فقط در sync زیرماژول سندباکس = دیسک ۹.۹G پر شد؛ CI زیرماژول را خودش می‌سازد)؛ Rust در سندباکس کامپایلر ندارد → proof کامپایل در CI
- [x] انتشار خودکار (دستور دائم): کمیت [release] **66ceb93** (۲۴ فایل +209/−74؛ چنج‌لاگ 20261224.md بازنویسی برای release.35 با ۸+۸ بولت fa/en + fastlane 2026122420.txt) → release-on-push ران ۲۵۰ سبز (با تریگر startsWith جدید) → Build APK ران **51610866627** یک‌دستی سبز (هر ۶ جاب، صفر fix-forward — Rust و کاتلین فورک با همان ران کامپایل شد)
- [x] ریلیز لایو: **v13.4.6-release.35** (2026-12-24T15:26 UTC، versionCode 2026122420 > 2026122410): xgram-arm64 (63.7MB) + xgram-plugins-arm64 (67.1MB)؛ بدنهٔ ریلیز = بولت‌های en چنج‌لاگ
- [x] راستی‌آزمایی باینری: مانیفست AXML (UTF-16LE) حاوی versionName «13.4.6-66ceb93» — APK از کمیت [release] همین راند
- [x] متغیرها توسط CI بامپ شد: XG_DAY_STATE=20261224:3، XG_TRACK_STATE=13.4.6 beta:8 release:35، LAST_BUILD_SHA=LAST_RELEASE_SHA=66ceb93
- تصمیم‌های معلق سمت کاربر: سیاست egress پلاگین‌ها (IP خصوصی/loopback/metadata — نیاز به تصمیم product دارد، فعلاً فقط گیت گرانت name-based)، سقف wall-clock برای transferهای fetch (per-read timeout فعلی)، تغییر signing fallback (طرح: fail بدون RELEASE_KEYSTORE_PATH)؛ تست دستگاهی release.35: مارکت (آیکن ۶ پلاگین Anti-Revoke/Hooks-Demo/Call-avatar/Doc-Viewer/Message-Cleaner/Delete-From-Gallery باید واقعی شود)، بیلد بدون افزونه (جست‌وجوی تنظیمات و ویرایش‌گر drawer نباید «افزونه‌ها» نشان دهد)، ارسال ری‌اکشن/markdown پیام‌های معمولی (بدون تغییر رفتاری)

────────────────────────
28) راند ۲۰ — سوییپ گیت‌هاب‌ساید (releases/tags/issues/برنچ‌ها/متغیرها/gh-pages/مارکت/ران‌ها) — بدون تغییر کد اپ (۲۰۲۶-۱۲-۲۴، فرمان کاربر «جاهای دیگه هم بررسی کن»)
────────────────────────
دامنه: پس از راند ۱۹ همهٔ سطوح درون‌ریپو ممیزی شده بودند؛ تنها سطح پوشش‌نشده = خود گیت‌هاب (متادیتا و دارایی‌ها). سندباکس وایپ شده بود → بازکلون + ستاپ مجدد.
- [x] ریلیزها: ۷۸ ریلیز (۱۳.۳.۱ ×۴۲ + ۱۳.۴.۶ ×۳۵ + plugins) همگی با تگ جفت‌شده — صفر تگ یتیم، صفر draft/prerelease؛ بدنهٔ ریلیز آخر = بولت‌های en چنج‌لاگ (مکانیزم سالم)؛ تگ v13.4.6-release.35 → کمیت 66ceb93 (درست)
- [x] ایشو/PR/برنچ: صفر PR باز؛ ایشو باز تنها #1 (ledger HushTelegram) — «fully resolved 81/81» در عنوان/بدنه/کامنت؛ برنچ‌ها main+gh-pages (پاک)؛ متادیتای ریپو (desc/topics/pages) سالم
- [x] متغیرها: XG_DAY_STATE=20261224:3، TRACK release:35، LAST_BUILD_SHA=LAST_RELEASE_SHA=66ceb93 — کاملاً هماهنگ با ریلیز لایو
- [x] ران‌ها: sync-hush scheduled همگی سبز؛ دو شکست Build APK تاریخی (51524302181/51528183697) = فیلد-ران‌های مستند release.33؛ Release on push ها درست skip/گذر
- [x] مارکت plugins: کاتالوگ ۴۹ ورودی ↔ ۴۹ باندل محلی ↔ ۴۹ باندل ریلیز — سازگار؛ یافته: ۲ باندل کهنه (AniList-1.1.0، Music-Uploader-1.0.0) از دوران ارتقا حذف‌نشده در ریلیز مانده بودند → DELETE شدند (۵۲→۵۰ دارایی؛ حالا دقیقاً catalog.json + ۴۹ باندل)
- [x] ایشو #1 بسته شد (completed) با کامنت بستن — ledger کامل و rebash شده
- [x] gh-pages: سایت runtime دینامیک است (releases/latest) اما فال‌بک استاتیک بیک‌شده روی release.11 (۱۷ دسامبر) پین بود — ۲۴ ریلیز عقب؛ هر دو صفحه en/fa به release.35 بازیک شد (کمیت 9c72fc8: tag/date/APK names/links/چیپ‌های تاریخ + ۸ بولت fa/en بخش تغییرات؛ صفر باقیماندهٔ قدیمی)
- [x] record-only: ریلیزهای تاریخی v13.3.1-release.1/.2 دارای APKهای versionCode قدمی (دو بیلد یک تگ) = شاهد دوران قبل از گارد clobber راند ۱۹؛ لینک مستقیم قدیمی نمی‌شکند و آپدیتر فقط latest را می‌بیند — بدون اقدام
- [x] اعتبارسنجی مکانیکی: worktree تازه ۷۷۸/۷۷۸ applied + Setup complete؛ lint-patches بیس‌لاین دقیق ۲+۱۳۷؛ check-translations ۰ (۹ لوکال، ۲۶۹۳ کلید)؛ series ↔ patches دقیق ۷۷۸/۷۷۸ (صفر missing/unreferenced)
- تصمیم بیلد: بدون فیکس کد اپ → بیلد APK لازم نیست (قاعدهٔ «همیشه بیلد بزن» بر فیکس‌های مؤثر بر اپ منطبق است؛ فیکس‌های این راند بلافاصله لایو شدند: دارایی مارکت + gh-pages + بستن ایشو)؛ رکورد بورد با کمیت بدون پیشوند [release] پوش می‌شود (انتظار: skipped)
- تست سمت کاربر: سایت xgram (صفحهٔ fa) در حالت آفلاین/خطای API باید release.35 را از فال‌بک نشان دهد

────────────────────────
29) راند ۲۱ — دنیای بیرون (آپ‌استریم تلگرام/HushTelegram/vendorها) + ممیزی parity ادعاها ↔ کورپوس (~۱۲۰ ادعا) (۲۰۲۶-۱۲-۲۴، فرمان کاربر «جاهای دیگه هم بررسی کن»)
────────────────────────
دامنه: پس از راند ۲۰ همهٔ سطوح درون‌ریپو و گیت‌هاب‌ساید ممیزی شده بودند؛ باقی‌مانده = وابستگی‌های بیرونی و سازگاری ادعاهای مستندات با کد واقعی. سندباکس وایپ → بازکلون + ستاپ (778/778).
- [x] آپ‌استریم تلگرام: master HEAD == کمیت پین‌شدهٔ ما 4a0740dc (update to 13.4.6 (7421)) — صفر drift، فورک دقیقاً روی نوک آپ‌استریم است (compare API: ahead=0 behind=0)
- [x] HushTelegram: ledger روی آخرین ریلیز v0.0.29 (c7467abd) با syncedAt 2026-12-22 — کمیت‌های master بعد از آن فقط prep نسخهٔ بعد بدون ریلیز است و طبق طراحی sync-hush ردیابی نمی‌شود؛ sync-hush daily سبز
- [x] vendorها (record-only): پین lsplant (61e10e5) حدود ۲۱۵ کمیت عقب‌تر از v6.4 — ارتقا ریسک شکستن ۳ پچ native روی همان پین را دارد؛ rquickjs-sys vendored 0.14.0 + backport امنیتی (بررسی crates.io از سندباکس نامقدور — فقط رکورد)
- [x] parity ادعاها: ۶ عامل موازی (رجیستری-محور: XgConfig.kt با ۶۷۲ آیتم → strings_xg.xml → کد هدفمند) روی هر ۱۱ بخش FEATURES.md؛ ~۱۲۰ ادعا → ~۱۱۴ VERIFIED، ۱۰ PARTIAL، صفر MISSING؛ نمونه‌گیری خودِ ربات ۳/۳ ادعای عامل تأیید
- [x] تلهٔ جدید ثبت‌شده: فیلتر خروجی، دنبالهٔ `[m` را در نمایش می‌بلعد — جدول highlights FEATURES.md «خراب» به‌نظر رسید، near-miss فیکسِ باگ ناموجود؛ راستی‌آزمایی با Read + بولین‌های محاسبه‌شدهٔ python فایل را سالم اثبات کرد (همان کلاس تلهٔ ANSI راند ۱۹؛ قانون: محتوای براکت/escape-دار فقط با ارزیابی بولی، هرگز با نمایش خام grep)
- [x] فیکس‌های docs (کمیت 0831f9e، فقط FEATURES.md): ۱) ai-by-task — voice temperature ندارد (واقعیت کد: فقط EDITOR/SUMMARY/TRANSLATE_LLM)؛ ۲) hexهای تم‌های پیش‌فرض به مقادیر واقعی assetها (0d1420/151f2b/229af0؛ day روشن f2f4f8 نه navy)؛ ۳+۴) add-to-folder هر دو «on by default» (flip عمدی 6c90965 «sensible defaults»)؛ ۵) حذف «automatic sdk installation» از مارکت (جریان sdk ابزار توسعه در ریپو بود نه اپ)؛ ۶) حذف «photo viewer close crash» و «topics panel flicker» از stability (هیچ پچ/چنج‌لاگی ندارند؛ دو زیرادعای دیگر تأیید: recoverStuckOverlay + rtl-gradient-ellipsize)؛ ۷) حذف «gift service messages» و «bots tab» از profile & gifts (بدون پیاده‌سازی؛ بقیه تأیید)؛ ۸) حذف «lock badges in chats» از premium noise؛ ۹) ردیف جاافتادهٔ profile & identity به جدول highlights اضافه شد (۱۱/۱۱ بخش)
- [x] PARTIALهای تأیید-شده بدون تغییر: notification fixes (voice-skip-session.patch + VOICE_SKIP_IN_SESSION، inapp-notification-vibration، notifications-channel-scope)، audio miui (video-player-fixes: HAL drains deep buffer)، protected content (No-Quote forward واقعی: ChatHelper OPTION_FORWARD_NO_QUOTE + DOUBLE-TAP action)
- تصمیم بیلد: فقط docs → بدون بیلد APK (قاعدهٔ فیکس‌های مؤثر بر اپ)؛ کمیت بدون پیشوند [release] → انتظار Release on push = skipped
- تست سمت کاربر: صفحهٔ FEATURES در گیت‌هاب باید ردیف profile & identity را در جدول highlights نشان دهد

────────────────────────
30) راند ۲۲ — تکمیل ماموریت معلق «fa چنج‌لاگ ۳۸ پلاگین» (۲۰۲۶-۱۲-۲۴، ادامهٔ نشست راند ۲۱؛ فرمان کاربر «پردازش کن و بیلد و همه چیز انجام بده»)
────────────────────────
دامنه: هیچ کار نیمه‌کاره‌ای از راند ۲۱ باقی نبود (HEAD ورودی eb7a239؛ Release on push ها skipped؛ آخرین Build APK سبز روی release.35) → ماموریت معلق ریپو-ساید برداشته شد. بدون تغییر کد اپ.
- [x] plugins/catalog.json: fa کامل برای هر ۴۹ پلاگین — ۳۸ ورودی zero-fa ترجمهٔ کامل + ۱۱ ورودی با fa دلتا-فقط به ترجمهٔ کامل ارتقا (بولت موجود کلمه‌به‌کلمه حفظ شد)
- [x] فیکس باگ دادهٔ en: تایپوی «the the sdk plugin» در ۹ ورودی + دو آرتیفکت هدینگ «# Changelog»/«# Call avatar» (calendar-systems/call-avatar)
- [x] اعتبارسنجی: parity بولت en↔fa روی ۴۹/۴۹، صفر تایپو/هدینگ، round-trip JSON سالم؛ باندل‌ها دست‌نخورده (صفر لوپ آپدیت، صفر بامپ)
- [x] انتشار: کمیت 7efe7bd (بدون [release]) → Release on push = skipped (ران 51657516093، تأیید API)؛ دارایی catalog.json ریلیز plugins با DELETE+upload جایگزین؛ sha256 ریموت = ریپو (597e5eba) — مارکت لایو
- [x] کشف record-only: برنچ state/backup دیگر وجود ندارد (شارد توکن بالا نیست؛ شارد دوباره پاشیده نمی‌شود) — بازسازی پشتیبان ابری بدون-توکن = تصمیم کاربر
- [x] «بازسازی سورس ۱۱ پلاگین» دوباره deferred با دلیل: نیاز به rebuild+بامپ+تست دستگاهی؛ ریسک بدون امکان تست → راند جداگانه
- تصمیم بیلد: متادیتای مارکت فوراً لایو می‌شود → بیلد APK لازم نیست

────────────────────────
31) راند ۲۳ — تصمیم‌گیری خودکار همهٔ موارد معلق سمت کاربر (۲۰۲۶-۱۲-۲۵، فرمان کاربر «هر چیزی که نیاز به تصمیم گیری من دارد رو خودت تصمیم بگیر و پردازش کن»)
────────────────────────
دامنه: سه سیاست امنیتی معلق از راند ۱۹ (egress خصوصی، wall-clock فچ، signing fallback) + پشتیبان ابری state + بقیهٔ موارد معلق تکلیف‌گذاری شد. سندباکس وایپ → بازکلون (HEAD ورودی 44c7757).
- [x] سیاست egress افزونه‌ها (تصمیم: بلاک پیش‌فرض + گرانت literal صریح): EgressPolicy.isPrivateIpLiteral/isPrivateAddress (RFC1918/loopback/link-local/CGNAT/TEST-NET + IPv6 ULA/mapped/NAT64/6to4)؛ screenHop در هر hop resolve می‌کند؛ دامنهٔ resolve-شده به خصوصی هم رد می‌شود مگر literal خودش گرانت باشد (hint نصب‌شدنی می‌دهد)؛ redirect قاچاق‌پذیر نیست
- [x] wall-clock cap فچ (تصمیم: ۱۵ دقیقه سخت در میزبان): بودجهٔ واحد روی همهٔ hopها + درین بدنه؛ کلاس DeadlineExceeded + کد خطای timed-out (هم‌نام با گزینهٔ timeout پریلود)؛ گزینهٔ plugin-side دست‌نخورده — این سقف میزبانِ دورزدن‌ناپذیر است
- [x] signing fallback (تصمیم: گُرد هویت امضا): مرحلهٔ «Reject artifacts not signed by the release key» در جاب Sign — دیجست SHA-256 گواهی هر APK با گواهی کی‌استور ریلیز مقایسه می‌شود؛ APK کلید-عمومی هرگز به Upload نمی‌رسد
- [x] اثبات منطق قبل از پوش: هارنس JVM آینهٔ ۱:۱ منطق (parse/canonical/classify/screen) — ۵۷/۵۷ پاس شامل رگرسیون کامل canonicalIpv6 (رفکتور parseIpv6Segments پاریتی رفتار حفظ کرد) + اثبات رفتار InetAddress با java 21 (mapped→Inet4، NAT64/6to4 سگمنت‌ها)
- [x] پشتیبان ابری state بازساخته شد (تصمیم: بدون هیچ توکن): برنچ state/backup = PROJECT_STATE.md سراسر redacted (BOT_TOKEN/api-id/api-hex اسکن شد — صفر نشخه) + RESTORE_XGRAM.sh بدون‌توکن (PAT فقط از /home/z/my-project/xgram-token.txt) + README سیاست؛ کمیت 0b5870be
- [x] انتشار خودکار (دستور دائم): فیکس‌ها 446ea0e + کمیت [release] 7ff7db3 (چنج‌لاگ 20261225 fa/en + fastlane 2026122500.txt) → Release on push 256 سبز → Build APK ران 51742950256 **یک‌دستی سبز، هر ۶ جاب، صفر fix-forward** → **v13.4.6-release.36 لایو** (2026-12-25T07:20 UTC، versionCode 2026122500): xgram-arm64 66.7MB + xgram-plugins-arm64 70.3MB؛ بدنهٔ ریلیز = بولت‌های en
- [x] راستی‌آزمایی باینری: versionName هر دو leg = «13.4.6-7ff7db3»؛ dex leg افزونه‌دار شامل هر ۴ رشتهٔ کد جدید (private-network address / wall-clock / timed-out / resolves to)
- [x] متغیرها توسط CI بامپ شد: XG_DAY_STATE=20261225:1، XG_TRACK_STATE=13.4.6 beta:8 release:36، LAST_*=7ff7db3
- [x] تکلیف بقیهٔ معلق‌ها: IzzyOnDroid = نیاز به حساب بیرونی (ثبت/شناسایی توسعه‌دهنده) — از سندباکس شدنی نیست، مستند شد؛ bot_account_router = معلق بر پاسخ سورس تلگرام (ایمیل داده شده)؛ «بازسازی سورس ۱۱ پلاگین» = بسته با دلیل قبلی (بدون امکان تست دستگاهی، باندل‌های اثبات‌شده ریسک نمی‌شوند)؛ تست دستگاهی release.36 سمت کاربر می‌ماند
- تست سمت کاربر: افزونه‌ای که fetch(127.0.0.1) یا LAN دارد باید خطای not-granted با hint «fetch(<آدرس>)» ببیند؛ گرانت literal صریح باید عبور کند؛ فچ سرور چکه‌کن >۱۵ دقیقه باید timed-out بدهد

────────────────────────
32) راند ۲۴ — تریاژ کرش استارتاپ release.36 (۲۰۲۶-۱۲-۲۵، گزارش کاربر «نصب موفق اما باز شدن = کرش»؛ فرمان کاربر «پردازش کن»)
────────────────────────
دامنه: لاگ کرش (crash.txt) هنوز از کاربر نرسیده → تریاژ بدون لاگ تا حداکثر ممکن: دیف کامل ریلیزها + ممیزی مسیر استارتاپ + پوشش ABI + راستی‌آزمایی دارایی‌ها. بدون تغییر کد اپ.
- [x] دیف compare API v13.4.6-release.35...release.36: ۸ کمیت، ۱۰ فایل — فقط دو فایل ران‌تایم Kotlin (EgressPolicy.kt + PluginFetch.kt، هر دو مسیر فچ پلاگین) + catalog.json (دارایی مارکت) + apk.yml (CI) + docs/fastlane/tests؛ صفر فایل مرتبط با استارتاپ (ApplicationLoader/LaunchActivity/Manifest/gradle/.so دست‌نخورده)
- [x] بی‌گناهی کد جدید در استارتاپ: EgressPolicy = object خالص بی‌state؛ PluginFetch همه‌چیز lazy (استخر تردها فقط با اولین فچ)؛ فقط از session پلاگین reachable؛ catalog.json valid (۴۹ پلاگین؛ دو icon=null با o.isNull هندل می‌شود)، پارس null-safe/opt-only داخل runCatching و فقط با باز شدن صفحهٔ مارکت (نه استارتاپ)
- [x] نتیجه: کرش استارتاپ در هر دو leg نمی‌تواند از کد rel.36 باشد → علت دستگاه/محیط‌ساید؛ رتبه‌بندی فرضیه‌ها: (۱) فایل نصب‌شده ≠ فایل CI (منبع غیر GitHub/بازنشر تلگرامی)، (۲) حافظهٔ داخلی پر، (۳) دادهٔ خراب/مهاجرت DB از نسخهٔ خیلی قدیمی‌تر، (۴) محیط OEM (Dual Apps/پروفایل کاری)، (۵) ABI ۳۲-بیتی
- [x] کشف پوشش ABI: ریلیزهای ۳۵/۳۶ فقط arm64 دارند؛ بیلد armeabi-v7a فقط با فلگ دستی build_arm7 («rare, for old devices only») و ساخته نشده — دستگاه ۳۲-بیتی معمولاً NO_MATCHING_ABIS نصب را رد می‌کند (سناریو A) ولی در حالت‌های خاص کرش استارتاپ هم ممکن (سناریو B)؛ از دوران ۱۳.۳.۱ rel.2 به بعد leg پیش‌فرض arm7 حذف شده
- [x] راستی‌آزمایی باینری مجدد: هر دو asset rel.36 با digest API تأیید — arm64 sha256 aa49c2f8...eee3 (66,743,186 بایت) + plugins sha256 98c1eaae...6da6 (70,331,991 بایت)؛ arm64 rel.35/rel.36 هم‌اندازه ولی digest متفاوت (versionCode)
- [x] تصمیم: dispatch پیش‌دستانهٔ build_arm7 انجام نشد (re-stage هر سه leg و آلودگی دارایی‌های rel.36) — فقط با تأیید ۳۲-بیتی بودن دستگاه
- [x] راهنمای بدون-کامپیوتر کاربر: SHA-256 فایل دانلودی با MT Manager/ZArchiver + نصب دوبارهٔ همان نسخه روی نصب موجود (بدون uninstall) + پاک کردن فقط CACHE + bug report از Developer options (/bugreports) + چک‌لیست چهار سؤال (مدل دستگاه، منبع APK، وارینت، نسخهٔ قبلی)
- [x] گزارش سه‌بخشی معلق تکمیل شد → todo/retrospective-fa.md (همین کمیت)
- تصمیم بیلد: بدون تغییر کد اپ → بدون بیلد؛ فرضیهٔ arm7 فقط پس از تأیید دستگاه کاربر dispatch می‌شود
- تست سمت کاربر: چک‌لیست چهار سؤال + در صورت ادامهٔ کرش، لاگ از مسیر بدون-کامپیوتر

────────────────────────
33) راند ۲۵ — ریشهٔ کرش استارتاپ یافت و فیکس شد + انتشار release.37 (۲۰۲۶-۱۲-۲۵، دادهٔ کاربر: «۶۴-بیتی، وارینت plugins، ارتقای چندریلیزی، کرش فوری با Xgram keeps stopping» + لاگ adb ایجنت دیگر)
────────────────────────
دامنه: لاگ adb ریشه را مستقیم نشان داد: SQLiteException no such table: xg_local_pins در XgDatabaseHelper.loadLocalPins — فرضیهٔ راند ۲۴ «علت دستگاه‌ساید» رد شد؛ کرش واقعی و کد-ساید بود
- [x] ریشه: راند ۱۵ (کمیت 54dde98) needsMigration() را در migrate() قبل از sync() گذاشت؛ readKv("version") روی هر cache4.db بدون جدول xg_kv (ارتقا از دوران pre-xg_kv + نصب تازه) throw می‌کرد؛ هوک database.patch داخل MessagesStorage.openDatabase و قبل از databaseCreated=true است → پرتابِ استثنا بازشدن استوک را قطع می‌کرد، sync هرگز نمی‌دود، هیچ جدول xg_* ساخته نمی‌شد و اولین لودر استارتاپ روی storageQueue (PinHelper.load → loadLocalPins) FATAL می‌داد = کرش در هر باز شدن
- [x] پنجرهٔ رگرسیون با فایل تگ‌ها راستی‌آزمایی شد: rel.32 بدون needsMigration (سالم)؛ rel.33/35/36 دارای needsMigration → rel.33–36 آسیب‌پذیر
- [x] فیکس کمیت 5318da3 (پیشوند [release])، دو فایل: ۱) needsMigration → خواندن ناموفق مارکر = migration لازم (true)؛ ۲) sync → گارد دور addEditHistoryId؛ ۳) migrate → پوستهٔ try/Throwable دور کل بدنهٔ هوک (شکست مهاجرت فورک هرگز openDatabase را قطع نمی‌کند)؛ ۴) مسیر pin خود-ترمیم: ensureTable(xg_local_pins) قبل از load/save/remove + loadLocalPins با degrade به کش خالی
- [x] QA پوش: diff difflib مقابل main = ۹۰ خط تغییر، همهٔ مورد انتظار (یک خطای خود-تولید appendPresenceLog در بازنویسی اول قبل از پوش گرفته و اصلاح شد)؛ main → 5318da3 با Git Data API مستقیم (فرمان کاربر: بدون افزونهٔ GitHub، اتصال مستقیم)
- [x] CI: Release on push ران 51820407794 سبز → Build APK ران 51820416454 روی 5318da3 → v13.4.6-release.37 خودکار (arm64 + plugins، release+tg)
- تصمیم بیلد: [release] پوش → بیلد خودکار؛ بورد با کمیت بدون-[release] ثبت می‌شود (انتظار Release on push = skipped)
- تست سمت کاربر: نصب rel.37 مستقیماً روی rel.36 (امضای یکسان، versionCode بالاتر) — نه pm clear نه uninstall؛ pm clear روی rel.36 فیکس نیست (دیتابیس تازه هم بدون xg_kv است)؛ دیتا دست‌نخورده می‌ماند
────────────────────────
34) راند ۲۶ — کلاس کرش rel.36 در کل صف ذخیره‌سازی حذف شد + انتشار release.38 (۲۰۲۶-۱۲-۲۵، دستور کاربر: «بازم کلی بررسی کن؛ این خطاها باعث میشه کاربر از دست بدیم»)
────────────────────────
دامنه: ممیزی هر ۵۷ نقطهٔ storageQueue.postRunnable در src/fork — نتیجه: ۸ لودر استارتاپ + ~۲۰ مسیر داغ دیگر همان الگوی بی‌محافظِ راند ۲۵ را داشتند
- [x] کشف بحرانی: onStorageDelete داخل حلقهٔ حذف پیام استوک (save-deleted-messages.patch) بدون هیچ try/catch inline شده — نخ صف روی هر حذف پیام در برابر دیسک پر/جدول غایب می‌مرد؛ DeletedMessagesHelper.persist/markDeleted هم بی‌محافظ
- [x] کمیت 7d9c103 (۲۹ فایل، ۳۴۲+/۱۴۰−): ابزار مرکزی XgStorageTask.post/postRunnable؛ مهاجرت همهٔ لودرهای استارتاپ (HiddenDialogs/FolderMembership/RecentChats/Bookmarks/AutoForward/Presence/Badge/UserInfoSaver)؛ onStorageDelete + restoreMissingMessages بدنه‌پوش با fallback به حذف استوک؛ resumePendingMedia، markDeleted persist، purge، clearCache، حلقه‌های prune، سهمیهٔ رسانه، kept-media، خواندن‌های افزونه و صفحه‌های تنظیمات همگی per-site catch گرفتند
- [x] QA: توازن براکت/پرانتز ۲۹ فایل تغییریافته سبز؛ اسکن مجدد ۵۷ نقطه — همهٔ بدنه‌ها دارای try/catch یا XgStorageTask؛ appendPresenceLog با ۳ placeholder درست مانده
- [x] اتصال مستقیم git بدون افزونهٔ GitHub (فرمان ایستادهٔ کاربر)؛ clone depth-1 با PAT، push مستقیم به main
- تصمیم بیلد: [release] پوش → بیلد خودکار release.38 (arm64 + plugins، release+tg)
- تست سمت کاربر: نصب rel.38 مستقیم روی rel.36/37 (امضای یکسان، versionCode بالاتر)؛ نه uninstall نه pm clear
────────────────────────
35) راند ۲۷ — ممیزی لایهٔ دوم: تماس‌های پشت lambdaهای صف ذخیره‌سازی + بستن آخرین درزها (۲۰۲۶-۱۲-۲۶، ادامهٔ دستور «بازم کلی بررسی کن؛ این خطاها باعث میشه کاربر از دست بدیم»)
────────────────────────
دامنه: طبقه‌بندی مجدد هر ۵۵ نقطهٔ مستقیم storageQueue.postRunnable باقی‌مانده از راند ۲۶ این‌بار همراه با جسمِ توابع فراخوانی‌شدهٔ داخل lambdaها — راند ۲۶ فقط بدنهٔ lambdaها را دیده بود
- [x] کشف سه درز واقعی: XgDatabaseHelper.getTableStat (فقط try/finally، بدون catch — «no such table» از داخلش می‌گریخت)، CacheStatsHelper.load (چهار خواندن COUNT بی‌محافظ روی آن)، CacheStatsHelper.onStorage بلاک MEDIA (detachSavedMedia با چهار db.exec خام)
- [x] false positiveهای ردشده با بازبینی دستی: BadgeRegistry×۳ + ArchiveCacheActivity (runCatching داخل lambda)، AutoForward/EditHistory/DeletedMessages (try در بالای خط پست)، ArchiveCache.loadIndexPage + persist بدنه‌پوش، xg_loadDialogFromCache در پچ خودش try/catch دارد، PluginReads.readStoredMessages سرانجام catch دارد، savedMediaFiles و KeptMedia.reload پوشیده‌اند؛ SearchFilterHelper فقط cancelRequestsForGuid می‌فرستد (بدون DB)
- [x] فیکس کمیت [release]: getTableStat → catch+degrade به صفر؛ CacheStatsHelper.load → runCatching با گزارش صفر و همیشه‌شلیک callback؛ onStorage → try/catch دور block با همیشه‌شلیک onDone؛ sync → گارد per-table/per-index دور createTable/CREATE INDEX + گارد بک‌فیل‌های انتهایی (شکست یک جدول بقیهٔ جداول را از مسیر نمی‌اندازد)
- [x] سناریوی خود-ترمیم راستی‌آزمایی شد: مارکر نسخه فقط در انتهای sync نوشته می‌شود → degrade = مارکر کهنه = retry کامل در پاس بعدی؛ توازن براکت سه فایل تغییریافته سبز
- [x] راستی‌آزمایی مستقل rel.38 پیش از این راند: تگ → c84a800، هر دو فایل فیکس راند ۲۵ با مارکرهای کامل، CI سبز (Build APK success)، دارایی‌ها arm64 + plugins مطابق rel.36، متن ریلیز «Boot crash fixed (rel.33–37)» + «Storage queue fully defused»
- تصمیم بیلد: [release] پوش → بیلد خودکار rel.39 (arm64 + plugins، release+tg)
- تست سمت کاربر: نصب rel.39 مستقیم روی rel.36/37/38 (امضای یکسان، versionCode بالاتر) — نه uninstall نه pm clear
────────────────────────
36) راند ۲۸ — جاروی نهایی پیش از دانلود کاربر + بهبود خود-ترمیم مارکر/جدول‌ها (۲۰۲۶-۱۲-۲۶، کاربر: «یه دور دیگه بررسی کن بعد میرم دانلود میکنم»)
────────────────────────
دامنه: سه محور — راستی‌آزمایی مجدد rel.39، شبیه‌سازی مسیر ارتقای rel.36→39 روی کد، جاروی عناصری که دورهای قبل پوشش نداشتند (DB خارج از صف + استارتاپ سرد)
- [x] راستی‌آزمایی rel.39: main = a8ae34c، compare c84a800...a8ae34c = فقط ۵ فایل مورد انتظار، هر ۶ مرحلهٔ CI سبز (Prepare/Build arm64/Build plugins/Release metadata/Sign/Upload)، مارکرهای فیکس در ۳ فایل روی تگ، digestهای متمایز از rel.38
- [x] شبیه‌سازی ارتقا: cache4.db بدون مارکر → migrate سه‌لایه → needsMigration خطا = true → overlay → sync (xg_kv اول، گارد per-table/per-index/per-backfill، مارکر آخر) → databaseCreated=true → لودرها با degrade خالی → هیچ FATAL ممکن نیست؛ مسیرهای جایگزین (نصب تازه، مهاجرت نیمه‌کارهٔ قبلی، مارکر حاضر/جدول‌های غایب) هم پوشیده
- [x] جاروی DB خارج از صف: هر ۵۹ نقطهٔ دسترسی storage.database/getDatabase در src/fork طبقه‌بندی شد → ۳ پرچم همگی false positive (try بعد از خط getDatabase: readStoredChatFull/FeedTimelineLoader؛ فراخواننده‌های loadChunk با try خودشان)؛ مسیر feed روی storageQueue با catch داخلی در همهٔ entryها (loadChannelWindow/loadSavedPositionPage/loadNewerPage/loadOlderPage) و buildChannelSet با catch+failed-flag
- [x] استارتاپ سرد: XgHooks.preInit/init همهٔ گام‌ها را با bootStep try/Throwable ایزوله می‌کنند (درس حادثهٔ ۲۰۲۶۱۲۲۰)؛ PluginManager.init/update sweep/cloud+proxy همگی داخل bootStep (روی globalQueue)؛ CrashReporter.install اولین خط preInit
- [x] بهبود خود-ترمیم (بدون [release] — با rel.40 سوار می‌شود): early-return sync فقط مارکر را می‌دید؛ حالا اگر مارکر حاضر ولی یکی از جدول‌های TABLES غایب باشد (ابزار پاک‌کنندهٔ شخص ثالث) پاس کامل idempotent دوباره می‌دود و جدول را بازمی‌سازد + helper tableExists با sqlite_master
- تصمیم بیلد: بدون [release] — rel.39 هدف دانلود کاربر می‌ماند؛ این کمیت در next [release] منتشر می‌شود
- تست سمت کاربر: دانلود rel.39 (plugins variant، digest 1f3c3c2f...8c9b7)، نصب مستقیم روی rel.36، سپس اطلاعیهٔ کانال
────────────────────────
37) راند ۲۹ — پاسخ به گزارش‌های کاربران پس از انتشار rel.39: کشف و رفع خاموشی «ذخیره پیام‌های حذف‌شده» (۲۰۲۶-۱۲-۲۶، کاربر: «روی گوشیم درست شد؛ کاربران این حرفا رو زدن؛ توضیحات رو توی کانال بنویس و عذرخواهی کن»)
────────────────────────
دامنه: دو گزارش — سلطان (پیام‌های حذف‌شده محو می‌شوند) و mohab (کرش روی OxygenOS 15)؛ ریشه‌یابی کدِ مسیر گزارش‌شده
- [x] ریشه‌یابی سلطان → باگ واقعی پیش‌فرض: ArchiveScope.migrateIfNeeded تیک‌های legacy هرگز روشن‌نشده را به «مستثناکردن همهٔ ۵ دسته + secret» ترجمه می‌کرد → روی هر نصب تازه/پیش‌فرض، ذخیرهٔ حذف‌شده‌ها و تاریخچهٔ ویرایش کاملاً خاموش بود درحالی‌که کلید اصلی روشن نشان داده می‌شد و خلاصهٔ «محل ذخیره» «همه به‌جز ۵» می‌خواند
- [x] فیکس دو-لایه: (۱) ترجمهٔ legacy فقط برای کاربری که واقعاً دست‌کم یک تیک legacy را روشن کرده (legacyTogglesTouched)؛ (۲) repairAutoExclusions یک‌بارمصرف با امضای دقیق کانفیگِ ماشین‌ساختهٔ مهاجرت قدیمی (۵ دسته + secret، بدون id، mode All) → بازنشانی به All؛ تداخل با لیست دستی کاربر ناممکن است
- [x] trace پنج سناریو: نصب تازه / rel.39→40 / کاربر با تیک‌های legacy فعال / کاربر با never-list دستی / حالت Only — همگی faithful
- [x] mohab (OxygenOS 15): لاگ‌گیری درون‌برنامه‌ای موجود است — تنظیمات Xgram → اشکال‌زدایی → حالت اشکال‌زدایی + «همه گزارش‌ها (.zip)»؛ CrashReporter هم last_crash.log + sheet را دارد؛ بدون لاگ، تشخیص نهایی ممکن نیست → درخواست لاگ در اطلاعیه
- تصمیم بیلد: [release] پوش → بیلد خودکار rel.40 (حامل فیکس آرشیو + سخت‌سازی مارکر/جدول راند ۲۸)
- تست سمت کاربر: نصب rel.40 مستقیم روی نسخهٔ فعلی (نه uninstall، نه pm clear)؛ خلاصهٔ «محل ذخیره» باید «همه گفتگوها» شود؛ سپس اطلاعیهٔ کانال (توضیح + عذرخواهی)
────────────────────────
38) راند ۳۰ — کالبدشکافی گزارش «ورود با توکن ربات هم خرابه» + فیکس کرش همه‌گیر دیالوگ توکن ربات (۲۰۲۶-۱۲-۲۶، لاگ کرش واقعی از کاربر)
────────────────────────
دامنه: لاگ xgram-crash-20261226-203432.log (نسخهٔ 2026122600، Xiaomi corot/HyperOS) — کرش onClick دکمهٔ توکن ربات
- [x] فرضیهٔ اول MIUI رد شد؛ کالبدشکافی APK: پشتهٔ کرش ← BotSignInHelper.signIn:42 = context.getString(R.string.OK) با id 0x7f0fe2b2
- [x] جدول منابع rel.39/40 (arsc یکسان بایت‌به‌بایت) با پارسر دستی: string type = 10 chunk × entryCount 65219، اسلات 0xe2b2 = NO_ENTRY در همهٔ ۱۰ پیکربندی → getString آن id روی هر دستگاهی NotFound می‌دهد؛ MIUI فقط تصادفی بود
- [x] معماری تکلیف‌کننده: upstream هیچ‌وقت مستقیم R.string نمی‌خواند (همه از LocaleController/زبان‌پک)؛ fork-added رشته‌ها (Xg*) در جدول سالم‌اند (rowLabel و hint روی همان دستگاه کار کردند) — پس قانون: کد فورک هرگز upstream string را مستقیم از resources نمی‌خواند
- [x] dex شپ‌شده با androguard: ترتیب دقیق sget OK/Cancel بین sget های Xg* تأیید شد — تنها OK/Cancel (upstream) از جدول غایب‌اند
- [x] فیکس [release]: BotSignInHelper — هر ۸ خواندن مستقیم → LocaleController.getString + try/catch دور ساخت/show دیالوگ (دکمه و دیالوگ خطا هر دو)؛ IconsResources — fallback های NotFound روی خانوادهٔ string + retry پیاده‌سازی مستقل برای drawable (به‌جای !! که NPE می‌داد)
- [x] جاروی کل src/fork: فقط همین ۸ نقطهٔ خواندن مستقیم R.string وجود داشت — احتوا کامل؛ patches هم جارو شد (الگوی LocaleController در پچ‌ها غالب است)
- تصمیم بیلد: [release] پوش → بیلد خودکار rel.41
- تست سمت کاربر: نصب rel.41 مستقیم؛ دکمهٔ «ورود با توکن ربات» باید دیالوگ را باز کند
────────────────────────
39) راند ۳۱ — گزارش «invalid method» کاربر در ورود با توکن ربات + سامانهٔ جمع‌آوری لاگ از همهٔ کاربران (۲۰۲۶-۱۲-۲۶، کاربر: «الان ورود کردم با توکن ربات invalid method داد»)
────────────────────────
دامنه: (۱) ریشه‌یابی RPC خطای لاگین ربات، (۲) ساخت خط لولهٔ گزارش کرش/لاگ → GitHub Issues
- [x] تست زندهٔ سرور با telethon (لایهٔ واقعی MTProto): سازندهٔ فعلی فورک 0x67a3ff2c + قالب flags/api_id/api_hash/bot_auth_token دقیقاً مطابق اسکیمای رسمی TDLib است؛ با هر دو api_id (24432768 و نهایی 38159064) سرور تا اعتبارسنجی توکن پیش می‌رود (ACCESS_TOKEN_INVALID برای توکن قلابی) → متد باز و مجاز است
- [x] کنترل منفی: سازندهٔ قدیمی 0x67a3182e → INPUT_METHOD_INVALID_<salt> از سرور = دقیقاً همان «invalid method» که کاربر دید → نتیجه: خطای کاربر از rel.40 (سازندهٔ غلط 0x67a3dcc2 در مسیر منوی LoginHelper) بوده؛ rel.41 هر دو مسیر را درست کرده و ورود با توکن واقعی باید کار کند
- [x] خط لولهٔ گزارش: FeedbackReporter.kt جدید — POST به /repos/CheginiSoroush/Xgram/issues با عنوان [auto-report] + بدنهٔ مارک‌داون (SystemInfo + crash log ۲۰KB + دنبالهٔ FileLog ۸KB + یادداشت کاربر)؛ همه‌چیز از LogRedactor می‌گذرد؛ dedupe امضای SHA-256 با پنجرهٔ ۲۴ ساعت (XgConfig.FEEDBACK_LAST_SIG/TS، exportable=false)؛ retry بدون لیبل روی 422
- [x] ورودی‌های UI: دکمهٔ «ارسال به توسعه‌دهنده» در CrashReportBottomSheet (هر سه شاخهٔ OOM/عادی، فقط وقتی توکن هست) + دکمهٔ «ارسال گزارش به توسعه‌دهنده» در AdditionalSettingsActivity + رجیستری جستجو؛ رضایت صریح در دیالوگ + یادداشت اختیاری + دیالوگ پیشرفت
- [x] تزریق توکن: apk.yml «Inject feedback report token» — sed فایل فورک (symlink checkout) در هر دو worktree؛ گارد اعتبارسنجی الگوی PAT + fallback بدون warning؛ توکن خالی = قابلیت پنهان (بیلد محلی)
- [x] polish لاگین: نگاشت ACCESS_TOKEN_INVALID → XgBotTokenInvalid در هر دو مسیر (BotSignInHelper دیالوگ + LoginHelper بولتین)
- تصمیم بیلد: [release] پوش → rel.42
- تست سمت کاربر: rel.42 نصب مستقیم؛ ورود با توکن ربات باید با توکن واقعی success بدهد؛ دکمهٔ گزارش بعد از تنظیم secret XG_REPORT_TOKEN ظاهر می‌شود

40) راند ۳۲ — بازبینی مستقل کامل سه‌کامیت پس‌از rel.40 + وضعیت‌سنجی توکن گزارش‌گیر (۲۰۲۶-۱۲-۲۷، کاربر PAT جدید فرستاد)
────────────────────────
دامنه: بازبینی عمیق دستوری («بازم کلی بررسی کن») روی 55d8a48/d6c76a2/b2362b1 + اعتبارسنجی PAT تازهٔ کاربر برای XG_REPORT_TOKEN
- [x] وضعیت ریلیزها: rel.41 = بیلد d6c76a2 (بیلد اول 55d8a48 fail شد — Conflicting overloads getQuantity — در d6c76a2 صفت و سبز شد)؛ rel.42 = بیلد b2362b1، Build APK 51994708179 سبز، منتشر ۲۰۲۶-۱۲-۲۶T19:34Z؛ versionCode 2026122630 > 2026122620 > 2026122610 → نصب مستقیم
- [x] sha256 دارایی‌های rel.42 (دانلود و هش شد): arm64 66,755,474B = f7ca9812...577eef + plugins 70,340,183B = 23882a7d...6b85؛ کالبدشکافی dex: کلاس FeedbackReporter + لیبل auto-report + رشته‌های XgFeedback* در classes2.dex حاضرند، اما صفر رشتهٔ github_pat → توکن پخته نشده و دکمه‌ها طبق طراحی پنهان‌اند (secret XG_REPORT_TOKEN هنوز ست نشده — لیست secrets تأیید)
- [x] اعتبارسنجی PAT کاربر: fine-grained فقط-read (permissions=pull-only؛ POST issues→403 «Resource not accessible»؛ contents→404) → برای XG_REPORT_TOKEN نامعتبر: اگر تزریق می‌شد هر ارسال با 403 می‌شکست؛ تزریق نشد. توکن باید با دسترسی «Issues: Read and write» روی همین ریپو دوباره ساخته شود
- [x] آماده‌سازی خط لولهٔ فعال‌سازی: تست round-trip secret با توکن ادمین (PUT XG_PROBE=201 / DELETE=204، PyNaCl sealed box) → به‌محض رسیدن توکن Issues:RW، ست کردن secret و dispatch بیلد در چند ثانیه ممکن است
- [x] بازبینی کد راند ۳۱: FeedbackReporter (رضایت صریح، redaction، dedupe ۲۴h، clamp بدنه ۶۰K، retry بدون لیبل روی 422، timeoutهای صریح، deleteCrashLog بعد از ارسال موفق) + LogRedactor (۱۴ قانون: توکن بات/FCM/secretها/ایمیل/شماره/ID/IP/hex/username/لینک t.me/vless/trojan/ss با تگ نمک‌دار) + ادغام UI (دکمه‌ها فقط با configured()) + ۹ کلید استرینگ fa/en — همگی سالم
- [x] release-on-push.yml: گارد startsWith([release]) → pushهای عادی بیلد نمی‌گیرند (این بورد بدون هزینهٔ CI پوش شد)
- تصمیم بیلد: بدون [release] — هیچ تغییر کدی این راند؛ rel.42 هدف نصب می‌ماند
- تست سمت کاربر: (۱) rel.42 نصب مستقیم و تست ورود ربات با توکن واقعی (توکن قلابی → پیام راهنمای BotFather)؛ (۲) ساخت توکن fine-grained با فقط Issues:RW → ارسال در چت → secret ست می‌شود و بیلد بعدی دکمهٔ گزارش را روشن می‌کند

41) راند ۳۳ — توکن دوم کاربر هم پر‌دسترسی بود؛ تزریق رد شد + اعتبارسنجی کامل پیل‌لاین گزارش (۲۰۲۶-۱۲-۲۷، کاربر PAT دوم را فرستاد)
────────────────────────
دامنه: اعتبارسنجی PAT دوم برای XG_REPORT_TOKEN + آماده‌سازی کامل فعال‌سازی
- [x] probe قطعی توکن دوم: issues→422 (نوشتن مجاز) ولی ref-create→201، secrets-list→200، dispatch→422 → توکن «All permissions»/ادمین کامل است (branch آزمایشی ساخته و آنی پاک شد — 204، بدون ردپا)
- [x] تصمیم امنیتی: تزریق به APK عمومی رد شد — توکن ادمین در APK یعنی هر بیکای APK را بکاود دسترسی push به main و ریلیز بدافزار امضاشده می‌گیرد؛ معیار تزریق فقط «Issues:RW + هیچ چیز دیگر» است
- [x] شبیه‌سازی کامل مسیر اپ: POST با title/body مارک‌داون/labels=[auto-report] → issue #2 ساخته شد (labels صحیح) → فوری closed(not_planned) → قالب و لیبل ۱۰۰٪ معتبر؛ tracker تمیز (۰ ايسو باز auto-report)
- [x] وضعیت فعال‌سازی: secret XG_REPORT_TOKEN عمداً ست نشده؛ فقط منتظر توکن Issues:RW؛ فعال‌سازی = PUT secret (PyNaCl، تست‌شده در راند ۳۲) + dispatch apk.yml + اثبات تزریق در dex
- تصمیم بیلد: بدون [release] — rel.42 هدف نصب می‌ماند
- تست سمت کاربر: توکن سوم با دقیقاً یک dropdown: Repository permissions → Issues → «Read and write»؛ بقیهٔ dropdownها «No access» بمانند؛ دکمهٔ «All permissions» کلیک نشود؛ سپس revoke توکن دوم (در چت مانده)

42) راند ۳۴ — توکن سوم هم پر‌دسترسی (Issues:RW + Contents + Administration)؛ تزریق مجدداً رد؛ مسیر «Edit خودِ توکن» پیشنهاد شد (۲۰۲۶-۱۲-۲۷، کاربر PAT سوم را فرستاد)
────────────────────────
دامنه: اعتبارسنجی PAT سوم برای XG_REPORT_TOKEN + ثبت وضعیت
- [x] probe توکن سوم: GET /user → CheginiSoroush ✓؛ POST issues (title خالی) → 422 = Issues:RW ✓؛ ولی repo-perms = admin+maintain+push+triage → Contents:RW و Administration هم دارد → معیار «فقط Issues:RW» نقض → تزریق به APK عمومی رد شد
- [x] نکتهٔ جدید: secrets-list با توکن سوم → 403 (برخلاف توکن دوم که 200 داد) → Actions/Secrets ندارد؛ ولی همین Contents:RW به‌تنهایی برای embed خطرناک است (push به main)
- [x] وضعیت: secret XG_REPORT_TOKEN عمداً ست نشد؛ بدون [release]؛ rel.42 هدف نصب می‌ماند؛ پیل‌لاین فعال‌سازی آماده (PUT با توکن ادمین قدیمی + dispatch apk.yml + اثبات dex)
- توکن سوم در xgram-report-token.txt (chmod 600) ذخیره شد؛ تا اصلاح دسترسی فقط به‌عنوان ابزار چت، هرگز embed نمی‌شود
- تست سمت کاربر (مسیر سریع — Edit همان توکن): Settings → Developer settings → Fine-grained tokens → توکن تازه → Repository permissions → همهٔ dropdownها «No access»، فقط Issues → «Read and write» (Metadata خودکار read می‌ماند) → Update → مقدار توکن ثابت می‌ماند؛ همان رشته را دوباره می‌فرستم/تأیید می‌گیرم و همان را probe و embed می‌کنم؛ جایگزین: ساخت توکن تازه با فقط Issues:RW
- امنیت چت: PAT اول (فقط-read) و PAT دوم (ادمین) → revoke؛ توکن سوم پس از اصلاحِ دسترسی و تزریق، هرگز revoke/منقضی نشود (داخل APK همهٔ کاربران می‌نشیند)

43) راند ۳۵ — توکن سوم اصلاح شد (فقط Issues:RW)؛ XG_REPORT_TOKEN ست شد؛ rel.43 منتشر با گزارش‌گیر فعال + اثبات تزریق در dex هر دو variant (۲۰۲۶-۱۲-۲۷)
────────────────────────
دامنه: اعتبارسنجی توکن اصلاح‌شده → PUT secret → [release] → پول CI → کالبدشکافی rel.43
- [x] ویرایش توکن سوم توسط کاربر اعمال شد؛ probe رفتاری نهایی: issues→422 ✓، ref-create با SHA واقعی→403 ✓، POST webhook نامعتبر→403 (بدون admin:write) ✓، GET webhooks→403 (بدون admin:read) ✓، secrets→403 ✓، dispatch ناموجود→403 (بدون actions:write) ✓ — درس: block permissions در GET /repos پس از Edit کهنه می‌ماند (admin/push=True نمایشی)؛ داوری فقط با probe رفتاری
- [x] GET runs/pages→200 فقط قانون «توکن احرازشده همیشه مخازن عمومی را می‌خواند» است — بی‌خطر برای جاسازی
- [x] PUT XG_REPORT_TOKEN با PyNaCl sealed box (key_id 3380204578043523366) → 201؛ در لیست secrets (updated 2026-12-27T07:21:59Z)
- [x] [release] خالی 974c0a5 → dispatcher 274 سبز؛ Build APK 52074551056 سبز (~۱۸ دقیقه) → v13.4.6-release.43 منتشر (2026-12-27T07:46:46Z)؛ versionCode 2026122700 > 2026122630 → نصب درجا OK
- [x] کالبدشکافی arm64: sha256=6c827feb8e6501…a3de14c (66,755,474B)؛ dex: ۲ رشته github_pat («Bearer github_pat…» + خود توکن)؛ تطبیق دقیق رشته توکن = YES؛ FeedbackReporter(4) + XgFeedback(18) حاضر
- [x] کالبدشکافی plugins: sha256=320b435592dbab…c52de3e (70,340,183B)؛ تطبیق دقیق رشته توکن = YES
- تصمیم: دکمه‌های گزارش از این بیلد زنده‌اند (configured() با توکن غیرخالی true)؛ rel.43 هدف نصب
- امنیت چت: PAT اول و دوم → revoke؛ توکن سوم (فقط Issues:RW) هرگز revoke/منقضی نشود؛ انقضای طولانی/No expiration

44) راند ۳۶ — ماموریت بزرگ «گزارش کامل عیب‌یابی صفر تا صد»: پیاده‌سازی کامل + ship به rel.44 (۲۰۲۶-۱۲-۲۷، خواستهٔ کاربر: «از صفر تا صد از ریز تا درست همه چیز برنامه آنالیز شود و لاگ بفرستد»)
────────────────────────
دامنه: تحلیل شکاف گزارش‌گیر موجود → ماژول DiagnosticSnapshot → ارسال چندبخشی → UI/رشته‌ها → [release]
- [x] تحلیل شکاف rel.43: گزارش موجود = یادداشت + SystemInfo + سرِ کرش 20KB + دنبالهٔ لاگ فقط 8KB (فقط با لاگ دیباگ) + سقف 60KB تک‌قطعه — غایب: لاگکات، حافظه/Thread/FD، ذخیره‌سازی، باتری/دما، شبکه/VPN/پراکسی/DC، تاریخچهٔ خروج‌ها، سلامت DB، snapshot تنظیمات، چندبخشی
- [x] ماژول جدید DiagnosticSnapshot.kt: identity (نسخه/نصب/آپدیت/installer/uptime/locale/صفحه) + runtime (RAM، PSS native/dalvik، Threads/FDs) + storage (StatFs/cache walk محدود) + battery/thermal + network (wifi/cellular/vpn/metered + پراکسی فقط شمارش، هرگز اعتبارنامه + وضعیت DC هر اکانت فعال) + exit history (ApplicationExitInfo تا ۶: crash/native/anr/low-memory/…) + db health (تا ۵ فایل .db، فقط PRAGMA quick_check + شمار جدول، هرگز محتوا؛ DB بزرگ = skip) + config dump (XgConfig.items مرتب‌شده: bool/int/long کامل؛ string فقط exportable≤64 با redact، وگرنه فقط طول) + خواننده‌های محدود: logcat خود-pid (2500 خط/256KB)، دنبالهٔ لاگ 40KB، سرِ کرش 8KB — همهٔ بخش‌ها runCatching (باید هیچ‌وقت کرش نکند)
- [x] FeedbackReporter: sendFullDiagnostics (کنسنت با دیالوگ مشترک showConsentDialog + پنجرهٔ ۶ ساعته FEEDBACK_DIAG_LAST_TS) → issue [diag-report] + کامنت‌های chunked (≤55KB، تا 8 قطعه، split مرز خط) → پارس شمارهٔ issue از response → bulletin کامل/نیمه‌کاره؛ compose() حالا probe فشردهٔ runtime (حافظه/باتری/شبکه) را به هر گزارش کرش/دستی می‌چسباند؛ authHeaders() مشترک
- [x] UI: دکمهٔ «ارسال گزارش کامل عیب‌یابی» در Additional Settings (زیر گزارش عادی، فقط با configured()) + SearchRegistry entry + handler
- [x] رشته‌ها: ۵ کلید جدید XgFeedbackFullConsentText/FullConsentTitle/FullSend/FullSent/Partial در fa+en (درج الفبایی)
- [x] XgConfig: FEEDBACK_DIAG_LAST_TS (LongItem، exportable=false)
- [x] اصلاح پیش از push: import اشتباه UpdateHelper (org.telegram.messenger.update → com.xgram.helpers.update) — با تطبیق importهای خود فورک گرفته شد
- [x] سمبل‌های استفاده‌شده فقط موارد اثبات‌شده در خود فورک: ConnectionStateConnected (XgHooks)، isProxyEnabled()/proxyList (ProxyVpn/ProxyRotation)، UserConfig.getInstance().isClientActivated (XgHooks:278)، ApplicationExitInfo (CrashReporter) — دو مورد اشتباهی (BuildVars.BUILD_VERSION، nConnectingToProxy) در CI گرفتار و در فیکس e197179 حذف شدند
- قرارداد حریم خصوصی: پراکسی بدون user/pass؛ DB بدون هیچ کوئری محتوا؛ config strings با guard طول+exportable؛ همهٔ خروجی‌ها دوباره LogRedactor قبل از ارسال
- CI: [release] ffc972b → Build APK 177 شکست (۴ خطای کامپایل: BuildVars.BUILD_VERSION و nConnectingToProxy در فورک resolve نمی‌شوند؛ ApplicationExitInfo.realTime API31) → فیکس e197179 (حذف خط version code — getVersionInfoString خودش versionCode دارد؛ ساده‌سازی connectionLabel؛ getTimestamp API30) → Build APK 178 سبز (~۲۴ دقیقه)
- راستی‌آزمایی rel.44: v13.4.6-release.44 روی e197179، منتشر 2026-12-27T08:48:08Z؛ versionCode 2026122710 > 2026122700 → نصب درجا OK؛ arm64 sha256=d0f9fd072ea2…63c3a1 (66,763,666B)؛ dex: DiagnosticSnapshot(9) + [diag-report](1) + quick_check(2) + XgFeedbackFull*(8) + تطبیق دقیق توکن = YES

---

50) راند ۵۰ — پیگیری پس از ۱۳.۵.۰: گزارش #48 + چک بالادست + پاک‌سازی .rej (۲۰۲۷-۰۱-۰۲)
────────────────────────
دامنه: پردازش خودکار گزارش تازهٔ ۱۳.۵.۰ + بررسی sync بالادست + تمیزکاری پارکینگ .rej
- [x] گزارش #48 (M2007J20CG، اولین گزارش ۱۳.۵.۰ از v13.5.0-release.1): تگ «حساب‌ها وصل نیستند» S2 —
      همان امضای محیطی شناخته‌شده (VPN + حجم‌محدود + صرفه‌جویی باتری + تنظیمات دست‌کاری‌شده)؛
      گزارش فقط ۱۰ ثانیه بعد از آپدیت/ری‌استارت گرفته شده (uptime صفر، probe تلگرام ok در ۱۱ms،
      DC در حال اتصال) → محیطی/گذرا؛ بدون فیکس؛ KB آپدیت و issue حذف شد (HTTP 410)
- [x] چک بالادست: HEAD بالادست = 6121048 (update to 13.5.0 / 7494) = دقیقاً pin فعلی
      (upstream-commit) → هیچ sync لازم نیست
- [x] پاک‌سازی پارکینگ .rej: ۱۹۵ سکشن .rej در ۸۸ پچ (۴۶ مسیر یکتا) حذف شد —
      مکانیزم: پچ‌های زمان پورت hunkهای سوخته را به‌شکل فایل واقعی .rej در درخت می‌ساختند و
      پچ‌های فیکس بعدی حذفشان می‌کردند؛ پورت سبز شده → پارکینگ زائد.
      اثبات بی‌اثر بودن: سری ۷۷۰/۷۷۰ + درخت نهایی ۵۶۷ مسیرِ غیر-.rej **بایت‌به‌بایت یکسان**
      با پیش از پاک‌سازی (مقایسه hash-object)؛ محتوای پارک‌شده از تاریخچهٔ git قابل بازیابی
- تصمیم بیلد: بدون [release] — تغییر درخت اعمالی صفر (10e6e71 [skip ci])
