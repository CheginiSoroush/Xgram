# TODO — Memory Board of Xgram Missions

این پوشه حافظهٔ دائمی ماموریت‌هاست تا اگر سندباکس ریست شد، هیچ چیزی فراموش نشود.
**قانون به‌روزرسانی:** پایان هر فاز یا بعد از هر کامیت مهم، این پوشه باید آپدیت شود.

آخرین به‌روزرسانی: **برنامهٔ ۷ فازی + همهٔ follow-up ها بسته شد** — فاز ۶ (بدون باگ)، فاز ۷ (`9dcc649` ۶۳ استرینگ) و ۴ follow-up (`2b7c548` sort، `646d384` move، `71dc4ec` lyrics-toggle، `76c2c0b` lint-patches). تنها آیتم باز: photo-viewer-keyboard-dismiss (معلق بر upstream).

## Snapshot پروژه
- Repo: `CheginiSoroush/Xgram` — fork از Telegram-Android **13.4.6 build 7421**
- Upstream pin: `4a0740dc` (در فایل `upstream-commit` ریشهٔ ریپو)
- Branch `main`: بعد از push، HEAD برابر `origin/main` است (تمیز؛ آخرین: `76c2c0b`)
- ریپو **public** است (fork count: 0)
- Patch stack: **757 پچ** + فایل ترتیب در ریشهٔ ریپو به اسم `series` (نه patches/series!)
  - `series` ۱۲۳۹ خط دارد که **۲۴۱ خط آن `#` کامنت است** — هنگام پیمایش حتماً فیلتر شود:
    ```bash
    case "$p" in ''|'#'*) continue;; esac
    ```
- Bot production: `@xgramci_bot` — لوکال، bun، لاگ `bot/bot.log`، health-check فقط با getMe
- توکن بات و PAT **هیچ‌کدام در ریپو نیستند** (بررسی شده با grep کل ریپو)

## یادآوری دائمی (cron — حفظ حافظه بین سشن‌ها)
- یک تسک cron روزانه ساعت **۰۹:۰۰ تهران** فعال است به اسم
  «Xgram mission check — todo folder reminder»:
  فولدر `todo/` را از `raw.githubusercontent.com/CheginiSoroush/Xgram/main/todo/...` می‌خواند
  (repo public است → بدون احراز هویت)، سلامت ریپو/بات را چک می‌کند و وضعیت فازها را گزارش می‌دهد.
- اگر بعد از ریست سندباکس این تسک موجود نبود → باید دوباره ساخته شود
  (مشخصات دقیق بازسازی: بخش ۹ در `sandbox-recovery.md`).

## فهرست فایل‌ها
| فایل | محتوا |
|---|---|
| `phases.md` | برنامهٔ ۷ فازی بازبینی + وضعیت هر فاز |
| `mission-board.md` | ماموریت‌های باز و follow-up ها (جزئیات فاز ۴) |
| `sandbox-recovery.md` | پلی‌بوک ادامهٔ کار بعد از ریست سندباکس |

## قوانین طلایی (غیرقابل مذاکره)
1. هر فاز: **اول گزارش بازبینی → بعد کد**.
2. کلمهٔ `[release]` در پیام کامیت **ممنوع** (تریگر CI است).
3. gh CLI ممنوع / GitHub MCP ممنوع — فقط **PAT + curl/REST**.
4. Secrets (PAT، توکن بات) هرگز داخل فایل‌ها/دوکیومنت‌ها نوشته نمی‌شوند.
5. فایل‌های fork (`src/fork/**`، `src/fork-app/**`، `src/res/**`) از `forkSyncFiles` در
   `assets/scripts/config.ts` مستقیم sync می‌شوند و **پچ‌ها رویشان نمی‌رود** —
   تغییرشان نیاز به refresh استک ندارد. هر تغییر در فایل upstream → اعتبارسنجی کامل استک لازم است.
6. اعتبارسنجی استک: pristine pin در `/tmp/tg-upstream` + اعمال ترتیبی با `git apply`
   + در پایان حتماً `git reset --hard` (جزئیات در `sandbox-recovery.md`).

## نقشهٔ مسیرها (مهم‌ترین‌ها)
| مسیر | نقش |
|---|---|
| `series` (ریشهٔ ریپو) | ترتیب اعمال پچ‌ها (با کامنت‌های `#`) |
| `patches/<topic>/*.patch` | ۷۵۷ پچ در ~۲۵ دایرکتوری موضوعی |
| `src/fork` | ریشهٔ پکیج `com.xgram` (helpers، ui، XgConfig.kt) |
| `src/fork-app` | کد fork سطح app |
| `src/res/values*/strings_xg.xml` | استرینگ‌های fork — ۱۰ لوکیل (values + ru uk ja zh-rCN tr ar fa es it) |
| `src/core` | ماژول مستقل (urlcleaner, diff, plugins, camera) |
| `bot/` | بات CI با bun (index.ts, release.ts, supervise.sh) |
| `assets/scripts/config.ts` | تعریف `seriesFile` و `forkSyncFiles` و لیست لوکیل‌ها |
| `docs/removed.md`, `patches/README.md` | مستندات طبقه‌بندی |
