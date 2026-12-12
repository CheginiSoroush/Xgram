# Board of Open Missions

## در جریان — فاز ۴: ادغام Privacy/حالت شبح
- [x] کامیت `232e0fb`: استثنا کردن دیالوگ‌های typing-spoof فعال از suppress تایپ
      (`TypingSpoofHelper.setTypingSpoofActive` ↔ `GhostHelper`) — push شده
- [ ] Audit پچ‌های `patches/privacy/` ×۱۳ در برابر لایهٔ helper (تکرار عملکردی؟)
      فهرست: allow-screenshots، content-protection-bypass، ghost-read-mentions، device-spoof،
      ghost-mode، bypass-integrity-check، privacy-contacts، story-ghost-alert،
      ghost-schedule-send، copy-restricted، save-self-destruct، disable-analytics،
      suppress-screenshot-notification
- [ ] پوشش UI همهٔ کلیدهای GHOST_* در `GhostModeSettingsActivity` —
      کدام کلیدها toggle ندارند؟ (حدس اولیه: `GHOST_READ_ON_SEND`، `GHOST_MARK_READ_LOCALLY`،
      `GHOST_SCOPE_*` و مدیریت `GHOST_CHAT_OVERRIDES`)
- [ ] مرز مسئولیت `ParanoiaHelper` با `GhostHelper` (هم‌پوشانی یا مسئولیت مجزا؟) +
      `patches/feature/paranoia.patch`
- [ ] استرینگ‌های Ghost در ۱۰ لوکیل `src/res/values*/strings_xg.xml` — وجود و کیفیت ترجمه
- [ ] اُورراید per-chat (`GHOST_CHAT_OVERRIDES`) — آیا ورودی افزودن/حذف در UI هست یا فقط API؟
- [ ] هم‌سازی سه نقطهٔ ورودی toggle (GhostPill / صفحهٔ تنظیمات / shortcut لانچر) —
      آیا همه یک مسیر مشترک (`GhostHelper.toggle`) را صدا می‌زنند؟
- [ ] بعد از گزارش یافته‌ها: فیکس → اعتبارسنجی → commit+push

## فاز ۵ — Media/Player
- [ ] یکپارچه‌سازی `helpers/media/*` و `helpers/player/*` (Md3Player*)
- [ ] بازبینی `patches/media/` (~65 پچ) برای تکرار عملکردی
- [ ] Audit کلیدهای config پلیر و plural های آهنگ (`XgMd3PlayerTracks_*`)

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
- [ ] lint-patches: مقایسه با نرمال‌سازی whitespace برای حذف false-positive های
      re-indentation (134 finding فعلی اکثراً نویزند)
- [ ] photo-viewer-keyboard-dismiss: اگر upstream در نسخه‌های بعدی فیکس شد، پچ حذف شود
      (فعلاً عمدی و مستندشده — نگه داشته می‌شود)
