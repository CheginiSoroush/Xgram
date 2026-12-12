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

## فاز ۶ — Bot و خط release
- [ ] بازبینی `bot/index.ts` + `bot/release.ts` + `bot/supervise.sh` + `bot/apk_upload.py`
- [ ] مسیر assets/release/*.ts (notes، send، version، changelog، post، site، commits، lib)
- [ ] CI: config image tag، generate-grants، xgramchecker
- [ ] بررسی سلامت watcher (ثبت v13.4.6-release.1 در watcher قبلاً دیده شد)

## فاز ۷ — ترجمه و زبان‌ها
- [ ] `assets/scripts/check-translations.ts` + پوشش ۱۰ لوکیل strings_xg.xml
- [ ] `assets/scripts/sort-strings.ts` (در pre-commit) — رعایت شدن؟
- [ ] استرینگ‌های fork که فقط انگلیسی مانده‌اند؛ کیفیت ar/fa/ru
- [ ] قرارداد plural flat-string در همهٔ لوکیل‌ها

## Follow-up ها (از فازهای قبل — غیر urgent)
- [ ] (فاز ۵ — جزئی) `MD3_PLAYER_ONLINE_LYRICS` فقط با پذیرش پیشنهاد lyrics روشن می‌شود
      (`Md3PlayerSheet.kt:342`) ولی هیچ toggle خاموش‌کردنی ندارد — پیشنهاد: یک toggle در
      `Material3SettingsActivity` (فایل fork → بدون refresh استک؛ یک toggle + یک رشتهٔ
      `XgOnlineLyrics` در ۱۰ لوکیل). با تأیید کاربر.
- [ ] (اختیاری — با تأیید کاربر) جابه‌جایی `privacy/privacy-contacts.patch` → `profile/`:
      نیاز به ویرایش یک خط در `series` + تغییر نام stgit `privacy__privacy-contacts` →
      `profile__privacy-contacts` + re-export. سود: صرفاً cosmetic.
- [ ] lint-patches: مقایسه با نرمال‌سازی whitespace برای حذف false-positive های
      re-indentation (134 finding فعلی اکثراً نویزند)
- [ ] photo-viewer-keyboard-dismiss: اگر upstream در نسخه‌های بعدی فیکس شد، پچ حذف شود
      (فعلاً عمدی و مستندشده — نگه داشته می‌شود)
