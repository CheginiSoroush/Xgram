# TODO — Memory Board of Xgram Missions

این پوشه حافظهٔ دائمی ماموریت‌هاست تا اگر سندباکس ریست شد، هیچ چیزی فراموش نشود.
**قانون به‌روزرسانی:** پایان هر فاز یا بعد از هر کامیت مهم، این پوشه باید آپدیت شود.

آخرین به‌روزرسانی: **۲۰۲۶-۱۲-۱۸ — ماموریت UI API در چک‌پوینت**: سند طراحی (`sdk/docs/proposals/ui-api.md`) تحویل و مراحل A/B/C پیاده و تا **v13.4.6-release.19** منتشر شدند (سرفیس‌های اعلانی + pager/grid/drag + xg.web)؛ راهنمای کاربر پلاگین‌ها (fa/en + منوی درون‌برنامه‌ای) تحویل شد؛ فیکس sqlite موتور (release.13) و برند Prism (release.15/18) هم در این بازه؛ کاتالوگ plugins الان **۴۸ ورودی**. جزئیات کامل + چک‌لیست تست دستگاه: `todo/ui-api-stages.md`. مانده: C.2، Stage D، ۴ بررسی Tier B.

## Snapshot پروژه
- Repo: `CheginiSoroush/Xgram` — fork از Telegram-Android **13.4.6 build 7421**
- Upstream pin: `4a0740dc` (در فایل `upstream-commit` ریشهٔ ریپو)
- Branch `main`: بعد از push، HEAD برابر `origin/main` است (تمیز؛ آخرین: `c01e6dd` — Stage C + release.19)
- ریپو **public** است (fork count: 0)
- Patch stack: **757 پچ** + فایل ترتیب در ریشهٔ ریپو به اسم `series` (نه patches/series!)
  - `series` ۱۲۳۹ خط دارد که **۲۴۱ خط آن `#` کامنت است** — هنگام پیمایش حتماً فیلتر شود:
    ```bash
    case "$p" in ''|'#'*) continue;; esac
    ```
- Bot production: `@xgramci_bot` — روی **Cloudflare Workers** (webhook mode، `https://xgramci-bot.soc45308.workers.dev/`)؛ اجرای بات محلی **ممنوع** (تداخل 409 با webhook)؛ health-check: curl همان url باید `xgram bot worker is live` بدهد + getWebhookInfo بدون last_error
- توکن بات و PAT **هیچ‌کدام در ریپو نیستند** (بررسی شده با grep کل ریپو)

## یادآوری دائمی (cron) — **لغو شد به درخواست کاربر (۲۰۲۶-۱۲-۱۶)**
- تسک cron روزانهٔ «Xgram mission check — todo folder reminder» به درخواست صریح کاربر
  («منصرف شدم بیخیال») حذف شد. **بازسازی ممنوع** — این خواستهٔ پایدار کاربر است؛
  هیچ سشن آینده‌ای نباید آن را دوباره بسازد.
- تسک «Xgram upstream sync check» (هر ۳ روز) همچنان فعال است؛ لغو آن فقط با دستور صریح کاربر.

## فهرست فایل‌ها
| فایل | محتوا |
|---|---|
| `phases.md` | برنامهٔ ۷ فازی بازبینی + وضعیت هر فاز |
| `ui-api-stages.md` | چک‌پوینت ماموریت UI API — سند طرح + مراحل A/B/C + ریلیزهای 12-19 + چک‌لیست تست دستگاه |
| `mission-board.md` | ماموریت‌های باز و follow-up ها (جزئیات فاز ۴) |
| `sandbox-recovery.md` | پلی‌بوک ادامهٔ کار بعد از ریست سندباکس |

## قوانین طلایی (غیرقابل مذاکره)
1. هر فاز: **اول گزارش بازبینی → بعد کد**.
2. کلمهٔ `[release]` در پیام کامیت **ممنوع** (تریگر CI است).
   **حتی نقل‌قول یا شرحِ خودِ این واژه در متن پیام هم تریگر می‌شود** — شرط workflow یک
   `contains` ساده روی کل پیام است. رخداد واقعی ۲۰۲۶-۱۲-۱۸: کامیت `3885321` که می‌گفت
   «keep [release] feature commits…» بیلد release+tg شلیک کرد (run 50347164770، در ۴۸ ثانیه
   کنسل شد). برای اشاره به این قرارداد در پیام‌ها بنویس **«برچسب ریلیز»**، هرگز خود واژه را با
   کروشه تایپ نکن.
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
