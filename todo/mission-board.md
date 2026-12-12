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
- [ ] (اختیاری — با تأیید کاربر) جابه‌جایی `privacy/privacy-contacts.patch` → `profile/`:
      نیاز به ویرایش یک خط در `series` + تغییر نام stgit `privacy__privacy-contacts` →
      `profile__privacy-contacts` + re-export. سود: صرفاً cosmetic.
- [ ] lint-patches: مقایسه با نرمال‌سازی whitespace برای حذف false-positive های
      re-indentation (134 finding فعلی اکثراً نویزند)
- [ ] photo-viewer-keyboard-dismiss: اگر upstream در نسخه‌های بعدی فیکس شد، پچ حذف شود
      (فعلاً عمدی و مستندشده — نگه داشته می‌شود)
