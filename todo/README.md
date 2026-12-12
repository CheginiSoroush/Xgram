# TODO — Memory Board of Xgram Missions

این پوشه حافظهٔ دائمی ماموریت‌هاست تا اگر سندباکس ریست شد، هیچ چیزی فراموش نشود.
**قانون به‌روزرسانی:** پایان هر فاز یا بعد از هر کامیت مهم، این پوشه باید آپدیت شود.

آخرین به‌روزرسانی: بعد از کامیت `232e0fb` (شروع فاز ۴)

## Snapshot پروژه
- Repo: `CheginiSoroush/Xgram` — fork از Telegram-Android **13.4.6 build 7421**
- Upstream pin: `4a0740dc` (در فایل `upstream-commit` ریشهٔ ریپو)
- Branch `main`: `232e0fb` == `origin/main` (تمیز، push شده)
- ریپو **public** است (fork count: 0)
- Patch stack: **757 پچ** + فایل ترتیب در ریشهٔ ریپو به اسم `series` (نه patches/series!)
  - `series` ۱۲۳۹ خط دارد که **۲۴۱ خط آن `#` کامنت است** — هنگام پیمایش حتماً فیلتر شود:
    ```bash
    case "$p" in ''|'#'*) continue;; esac
    ```
- Bot production: `@xgramci_bot` — لوکال، bun، لاگ `bot/bot.log`، health-check فقط با getMe
- توکن بات و PAT **هیچ‌کدام در ریپو نیستند** (بررسی شده با grep کل ریپو)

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
