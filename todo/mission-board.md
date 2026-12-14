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
- [ ] تشخیص گفتار **آفلاین Vosk** به‌عنوان provider پنجم transcribe (بدون API key) — نکتهٔ بازبینی (۲۰۲۶-۱۲-۱۴): AAR رسمی `vosk-android` (Maven Central) مدل‌های Kaldi را برای ۴ ABI حمل می‌کند (~۵۰MB رشد APK) و مدل فارسی (~۴۵MB) باید runtime دانلود شود؛ نیازمند تصمیم کاربر روی رشد حجم APK یا ساختن AAR سبک‌تر
- [ ] quick admin shortcuts در چت
- [x] **پلیر: canvas + rhythm + قواعد pause-on-minimize** — **حکم (۲۰۲۶-۱۲-۱۴): پورت مستقیم از extera ممکن نبود (پلیر آن‌ها روی پایهٔ 13.2.2؛ سیستم MD3 خودمان جایگزین)؛ طراحی خودمان روی زیرساخت موجود** (`bb8675c`):
      **canvas** (`MD3_PLAYER_CANVAS` انتخابی: خاموش/ملایم/متحرک) — ملایم = گرادیان ثابت از رنگ کاور روی سطح شیت (Spotify-style)؛ متحرک = مش ۴ blob شعاعی با رنگ‌های پالت (`colors.primary/primaryContainer/secondaryContainer`) روی بیت‌مپ ⅛-ریزولوشن + scale-up با BitmapShader (بلور طبیعی)، شیدرهای cache با translate (صفر allocation در فریم)، حلقهٔ Choreographer فقط وقتی شیت باز، رنگ‌ها با `applyColors` موجود هنگام تعویض آهنگ crossfade می‌شوند +
      **rhythm** (`MD3_PLAYER_RHYTHM` خاموش) — `Md3PlayerRhythm` روی خط visualizer موجود MediaController (ExoPlayer `TeeAudioProcessor`→FFT، بدون مجوز؛ همان الگوی IosProfileMusic + دو خط در delegate) با نرم‌سازی attack/release؛ glow پالس‌دار دور کاور + شدت blobها؛ **رفع اشکال گِیت گرسنگی‌خوردن pipeline**: پنجرهٔ زمانی recent-draw که IosProfileMusic دارد هرگز re-arm نمی‌شد چون روی invalidate خودش تکیه می‌کند — گِیت ما فقط on/off شیت است +
      **pause-on-minimize** (سه کلید با پیش‌فرضِ حفظِ رفتار امروز: video روشن، voice/round خاموش) — `LaunchActivity.onStop → PauseOnMinimize.onAppBackgrounded` برای voice/round (گاردهای PiP/multiwindow مثل PhotoViewer) + gate در `PhotoViewer.onStop` برای video؛ سکشن «پخش در پس‌زمینه» در صفحهٔ Media + انتخابی canvas و ردیف دوخطی rhythm در Material3 زیر MD3 player (شرطی)؛ نکتهٔ SDK: `Canvas.eraseColor` از stubهای API 36 حذف شده است (Bitmap.eraseColor) و `BottomSheet` در پایه `Dialog` است نه View (width/height باید از root container گرفته شود)؛ پچ‌های `media__player-rhythm-hook` + `media__pause-on-minimize`؛ استک 767/767؛ ۱۳ استرینگ ×۱۰ لوکیل؛ دو دور CI شکست (همان دو نکتهٔ SDK) و دور سوم سبز؛ منتشرشده در release.9
- [x] تفکیک hide-reactions بر اساس نوع چت — **حکم (۲۰۲۶-۱۲-۱۳): پیاده‌سازی extera پیکربندی مرده است؛ طراحی خودمان تحویل شد** (`31ab021`): helper `ReactionsHideScope` با mapping مشابه GhostHelper + ۳ کلید scope (users/groups/channels، پیش‌فرض همه) + gate در ۶ نقطهٔ ۴ پچ (badges DialogCell، set ×۲ ChatActivity، display ReactionsLayoutInBubble، overlay startAnimation، animateReaction) + sync context در non-selected-account-media + گروه ExpandableBoolGroup در بخش Reactions + ۵ استرینگ ×۱۰ لوکیل؛ منتشرشده در release.4
- [ ] سیستم‌سازی استایل‌های glass/blur (message menu، header blur، gooey avatar)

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
- [ ] دوربین: شدت/گرمای فلاش، zoom slider، wide-angle پیش‌فرض
- [x] swipe actions سفارشی per-direction — **اجرا شد (۲۰۲۶-۱۲-۱۴، `dd7f9e2`)**: پورت کامل سیستم extera (۹ اکشن با اسکراب عمودی + loop/reversed، موتور رسم spring در `src/fork/ui/swipe`، صفحهٔ تنظیمات با پریویو زنده و reorder، ردیف در «ناوبری چت»)؛ REPEAT طراحی خودمان (کپی بدون هدر forward) و TRANSLATE روی موتور ترجمهٔ فورک؛ master toggle پیش‌فرض خاموش (سوایپ استوک محفوظ)؛ استک 764/764؛ ۱۳ استرینگ ×۱۰؛ منتشرشده در release.7
- [ ] unmute با دکمه‌های volume برای **چت‌های mute** (نسخهٔ چت، نه ویدیو) — در extera وجود ندارد؛ فقط اگر کاربر بخواهد

### چیزی که پذیرش نمی‌شود
- زبان پلاگین Python (QuickJS خودمان سبک‌تر و sandbox-شده است؛ dev server هم داریم)
- WebAdBlocker وب‌ویو (نیچ؛ ما sponsored را از قبل می‌پوشانیم)
- هر چیز پایهٔ upstream (ما ۲ نسخه جلوتریم)
