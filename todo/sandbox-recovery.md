# پلی‌بوک ادامهٔ کار بعد از ریست سندباکس

این فایل دقیقاً برای لحظه‌ای است که حافظهٔ مکالمه پاک شده ولی ریپو هست.
ترتیب اجرا: این فایل → `phases.md` → `mission-board.md`.

## ۰) هویت پروژه
- **نکتهٔ کلیدی ریست:** بعد از ریست سندباکس فقط `/home/z/my-project/` می‌ماند؛ `/home/z/Xgram`
  و همهٔ پروسه‌ها پاک می‌شوند. بازیابی یک‌مرحله‌ای:
  `bash /home/z/my-project/xgram-restore.sh` — کلون + git identity + ساخت `bot/.env` +
  شروع supervise را در یک دستور انجام می‌دهد (توکن‌ها در `xgram-token.txt` و همین اسکریپت،
  هر دو داخل my-project — هرگز به ریپو منتقل نشوند).
- کلون محلی: `/home/z/Xgram` (repo: `CheginiSoroush/Xgram`، ریپو upstream مستقل نیست —
  fork از Telegram-Android با pin `4a0740dc` که در فایل `upstream-commit` ریشه ذخیره است)
- زبان کاربر: فارسی — گزارش‌ها و پاسخ‌ها فارسی بده
- کانال: IM gateway (channel=zai-web، session_id=web-081f620a-90be-4772-82c4-de299aa4ba7b)
- کاربر هر فاز را با «پردازش کن» تریگر می‌کند؛ برچسب‌گذاری فاز را از `phases.md` بخوان

## ۱) چک سلامت ریپو
```bash
git -C /home/z/Xgram log -1 --oneline                        # باید ≥ f9e30de باشد
git -C /home/z/Xgram status --short                          # باید خالی باشد
git -C /home/z/Xgram log origin/main..main --oneline         # باید خالی باشد (همه push شده)
```
اگر remote جلوتر است: `git -C /home/z/Xgram pull --ff-only`

## ۲) اعتبارنامه‌ها
- **GitHub PAT**: توسط کاربر در مکالمه داده می‌شود (این فایل عمداً شامل آن نیست).
  اگر ریموت قفل بود:
  ```bash
  git -C /home/z/Xgram remote set-url origin https://CheginiSoroush:<PAT>@github.com/CheginiSoroush/Xgram.git
  ```
- نمونهٔ REST:
  ```bash
  curl -s -H "Authorization: Bearer $PAT" https://api.github.com/repos/CheginiSoroush/Xgram
  ```
- gh CLI و GitHub MCP **ممنوع** — فقط PAT + curl/REST.
- **توکن بات**: فقط از کاربر/محیط بگیر؛ هرگز در ریپو یا داکیومنت ننویس.

## ۳) بات production
- اجرا: `cd /home/z/Xgram/bot && nohup bash supervise.sh ...` (الگوی فعلی را از supervise.sh بخوان)
- Health: `curl -s https://api.telegram.org/bot<TOKEN>/getMe` — pgrep قابل اعتماد نیست
- لاگ: `bot/bot.log` (فقط tail بخوان)
- بات production واقعی است — restart/stop بدون اجازهٔ کاربر ممنوع

## ۴) اعتبارسنجی patch stack (فقط وقتی فایل upstream تغییر می‌کند)
```bash
# pristine pin را دوباره بساز (چون /tmp بعد از ریست خالی است):
rm -rf /tmp/tg-upstream
git clone --no-checkout https://github.com/TelegramMessenger/Telegram-Android.git /tmp/tg-upstream
git -C /tmp/tg-upstream checkout 4a0740dc

# اعمال ترتیبی با فیلتر کامنت‌ها:
cd /tmp/tg-upstream
while IFS= read -r p; do
  case "$p" in ''|'#'*) continue;; esac
  git apply --allow-empty --whitespace=nowarn "/home/z/Xgram/patches/$p" || echo "FAIL: $p"
done < /home/z/Xgram/series

# همیشه بعد از تست:
git reset --hard && git clean -fd
```
- فایل ترتیب، `series` در **ریشهٔ ریپو** است (نه patches/series).
- محتوا ۱۲۳۹ خط / ۲۴۱ کامنت `#`.
- انتظار: 757/757 بدون FAIL.

## ۵) فایل‌های fork (بدون نیاز به اعتبارسنجی استک)
مسیرهای منبع → مقصد طبق `forkSyncFiles` در `assets/scripts/config.ts`:
- `src/fork` → `TMessagesProj/src/xg/kotlin/com/xgram`
- `src/fork-app` → `TMessagesProj_App/src/main/kotlin/com/xgram`
- `src/res/values*/strings_xg.xml` و بقیهٔ res های xg → `TMessagesProj*/res`
- لوکیل‌ها: ru uk ja zh-rCN tr ar fa es it (+values پیش‌فرض)
- تغییر این مسیرها = فقط کامیت معمولی؛ استک پچ دست نمی‌خورد.

## ۶) روش بررسی dangling reference (تجربهٔ فاز ۳)
- ریشه‌ها: `src/fork`، `src/fork-app`، `src/core` (سه ریشهٔ مستقل)
- `src/fork` خودش ریشهٔ پکیج `com.xgram` است — پیشوند `com.xgram/` باید از class_file حذف شود
- یک فایل Kotlin می‌تواند چند کلاس داشته باشد — چکر باید پشتیبانی کند
- اسکریپت پایتون (نه bash) به‌خاطر quoting امن‌تر است

## ۷) قرارداد کامیت
- بدون کلمهٔ `[release]` (تریگر CI)
- سبک موجود: lowercase، scope کوتاه — نمونه‌ها:
  - `ghost: exempt active typing-spoof dialogs from the hide-typing toggle`
  - `patches: point auto-marquee's center-title at the real config item`
  - `settings: complete missing plural variants, drop dead whats-new config items`
- push مستقیم به `main`

## ۸) ابزارها و قراردادهای کمکی
- stgit: نام‌گذاری `group__name` تک‌سطحی
- lint-patches: `bun assets/scripts/lint-patches.ts` — خروجی‌اش noise دارد (whitespace)؛
  قبل از هر نتیجه‌گیری با `diff -w` چک کن
- plural ها: flat-string با پسوند quantity (`XgMd3PlayerTracks_zero`) — `<plurals>` نداریم
- صفحهٔ تنظیمات: ۱۳ صفحه در `src/fork/ui/settings/Schemas.kt` + صفحات اختصاصی مثل
  `GhostModeSettingsActivity.kt`

## ۹) یادآوری دائمی (cron) — **لغو شد (۲۰۲۶-۱۲-۱۶)**
- تسک روزانهٔ «Xgram mission check — todo folder reminder» به درخواست صریح کاربر حذف شد؛
  **بازسازی بعد از ریست سندباکس ممنوع** (خواستهٔ پایدار کاربر: «منصرف شدم بیخیال»).
- تنها تسک cron باقی‌مانده: «Xgram upstream sync check» هر ۳ روز (چک TelegramMessenger/Telegram-Android master
  با curl؛ اگر چیزی جدید بود فقط گزارش فارسی و توصیه؛ بدون push و build بدون دستور کاربر).
- اگر کاربر بعداً خواست یادآور برگردد: name=«Xgram mission check — todo folder reminder»،
  schedule=`kind=cron`, `expr=0 0 9 * * ?`, `tz=Asia/Tehran`، `payload.kind=agentTurn`؛
  پیام: خواندن todo/ از raw.githubusercontent (بدون احراز هویت) → چک سلامت ریپو و بات
  (بات روی Cloudflare Workers — بات محلی ممنوع) → گزارش فارسی → آپدیت و push فولدر todo.
  کلمهٔ `[release]` در کامیت ممنوع؛ secrets ممنوع.
