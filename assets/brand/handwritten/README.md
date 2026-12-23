# Xgram brand — hand-written vector set (وکتورهای دست‌نویس)

هر لوگوی قبلی Xgram به‌صورت یک فایل SVG تمیزِ دست‌نویس بازنویسی شده است؛ بدون اسکریپت مولد، بدون بلوک defs تکراری، با شناسه‌های معنادار، `title`/`desc` برای دسترس‌پذیری، و پالت رنگ مستند‌شده در کامنت بالای هر فایل. هندسهٔ همهٔ مسیرها عیناً از منابع تأییدشده منتقل شده است تا خروجی بیت‌به‌یت با پیش‌نمایش‌های قبلی یکسان بماند (WYSIWYG).

---

## نگاشت فایل‌ها (file map)

### خانوادهٔ Prism — از `xgram-brand/prism-master.svg` و واریانت‌ها
| فایل دست‌نویس | منبع اصلی | کاربرد |
|---|---|---|
| `prism-flagship.svg` | `prism-master.svg` | منبع حقیقت مارک؛ فول‌بیلد ۶۴۰ |
| `prism-squircle.svg` | `prism-squircle-final.svg` | آیکون اپ با کلیپ اسکویرکل + لبهٔ شیشه‌ای |
| `prism-sunset.svg` | `prism-sunset-final.svg` | واریانت غروب (کهربایی/مرجانی) |
| `prism-light.svg` | `prism-light-final.svg` | واریانت پس‌زمینهٔ روشن |
| `prism-mono.svg` | `prism-mono.svg` | نقره‌ای روی ابسیدین؛ آواتار/واترمارک |
| `prism-mark-dark.svg` | `prism-mark-dark.svg` | مارک خالص برای سطوح تیره (مقیاس ۱٫۷) |
| `prism-mark-mono-black.svg` | `prism-mark-mono-black.svg` | استنسیل تک‌رنگ مشکی |
| `prism-mark-mono-white.svg` | `prism-mark-mono-white.svg` | استنسیل تک‌رنگ سفید |
| `prism-adaptive-fg.svg` | `prism-fg-only.svg` | لایهٔ foreground آیکون تطبیقی اندروید (مقیاس ۱٫۳۴، داخل safe-zone) |
| `prism-adaptive-bg.svg` | `prism-bg-only.svg` | لایهٔ background آیکون تطبیقی |

### کاندیداهای دور انتخاب لوگو — از `scripts/brand/out/`
| فایل دست‌نویس | منبع اصلی | مفهوم |
|---|---|---|
| `candidate-a-crossed-planes.svg` | `candA-crossed-planes.svg` | دو هواپیمای کاغذی متقاطع = X |
| `candidate-b-origami-knot.svg` | `candB-origami-x.svg` | اریگامی X با گرهٔ لوزی براق |
| `candidate-b2-origami-connected.svg` | `candB2-origami-connected.svg` | دو ریبون به‌هم‌پیوستهٔ تاشده |
| `candidate-b3-woven-x.svg` | `candB3-woven-x.svg` | بافت روی/زیر دو ریبون |
| `candidate-c-ribbon-plane-head.svg` | `candC-ribbon-x-plane-head.svg` | ریبون X + سرِ هواپیما از گوشهٔ بالا-چپ |
| `candidate-c2-woven-plane-head.svg` | `candC2-woven-x-plane-head.svg` | بافت X + سرِ هواپیما از بالا-راست |
| `candidate-d-woven-head.svg` | `candD-woven-head.svg` | بافت X + هواپیما + درزهای سفید |
| `candidate-e-pure-woven.svg` | `candE-pure-woven.svg` | خالص‌ترین کاهش: فقط بافت + درز |

### آیکون‌های قدیمی لانچر — از `src/res/launcher/`
| فایل دست‌نویس | منبع اصلی | توضیح |
|---|---|---|
| `legacy-icon-x.svg` | `icon.svg` | گلیف پیش‌فرض: دو خط X با کلاهک گرد (خط ۲٫۳) |
| `legacy-icon-x-mono.svg` | `icon-mono.svg` | لایهٔ مونوکروم همان گلیف |
| `legacy-icon-circle-x.svg` | `icon-old.svg` | «Old Xgram»: دایرهٔ نازک + X (خط ۱٫۸) |
| `legacy-icon-circle-x-mono.svg` | `icon-old-mono.svg` | لایهٔ مونوکروم همان گلیف |

### دارایی‌های مخزن — از `assets/`
| فایل دست‌نویس | منبع اصلی | توضیح |
|---|---|---|
| `repo-logo.svg` | `assets/logo.svg` | مارک Prism داخل اسکویرکل؛ لوگوی برند/سایت (README مخزن از `assets/banner.svg` استفاده می‌کند) |
| `repo-banner.svg` | `assets/banner.svg` | بنر ۱۲۸۰×۳۲۰ با وردمارک و تگ‌لاین |

> یادداشت ابزار: اسکریپت `tools/verify_handwritten.py` و فایل‌های اصلیِ مقایسهٔ کاندیداها در سندباکس توسعه
> زندگی می‌کنند، نه در این مخزن — مسیرها با `XG_BRAND_ROOT` / `XG_ORIGINALS` / `XG_REPO` قابل بازنویسی‌اند؛
> مسیرهای درون `parity-report.json` تاریخی‌اند.

---

## پالت مرکزی (central palette)

| نقش | رنگ‌ها |
|---|---|
| پس‌زمینهٔ فضای عمیق | `#0D0F1E → #12102A → #1B0F2E` (کاندیداها: `#0B0E20 → #131031 → #1B0F38`) |
| ریبون A (بالا-چپ → پایین-راست) | `#4FE3C1 → #22D3EE → #8B5CF6` (فیروزه‌ای → فیروزه‌ای روشن → بنفش) |
| ریبون B (پایین-چپ → بالا-راست) | `#A78BFA → #C084FC → #F472B6` (بنفش → بنفش روشن → صورتی) |
| هواپیما | `#FFFFFF → #DCE4FF`، هالهٔ `#BFA8FF` |
| نور مرکزی | `#FFFFFF 0.22 → #C4B5FD 0.10 → 0` |
| Sunset | ریبون A: `#FDE68A → #FB923C → #C026D3`، ریبون B: `#F0ABFC → #FB7185 → #7C3AED` |
| Mono | ریبون A: `#F4F4F6 → #DCDCE4 → #9A9AA8`، ریبون B: `#FFFFFF → #E4E4EC → #B9B9C6` |

---

## قواعد نگارش (authoring rules)

1. **بدون مولد** — همهٔ فایل‌ها دستی نوشته شده‌اند؛ یک بلوک `defs` با شناسه‌های معنادار.
2. **هندسهٔ عیناً حفظ‌شده** — `d=`ها، فیلترها، گرادیان‌ها و ترنسفورم‌ها بیت‌به‌یت از منابع تأییدشده؛ هیچ تغییری در رنگ یا ترکیب.
3. **دسترس‌پذیری** — هر فایل `role="img"` + `title`/`desc` با `aria-labelledby` دارد.
4. **مستندسازی پالت** — جدول رنگ در کامنت سرآغاز هر فایل.
5. **تک‌منبعی** — مارک Prism همیشه در گرید داخلی ۴۳۲ تعریف شده (ریبون‌ها ۱۲۸→۳۰۴) و فقط با `translate/scale` جابه‌جا می‌شود.

## تضمین یکسانی (parity proof)

هر فایل با همان موتور کرومیومِ پیش‌نمایش‌های تأییدشده رندر و پیکسل‌به‌پیکسل با منبع اصلی مقایسه شده است — نتیجه در `handwritten/parity-report.json` و شیت مقایسه ثبت است.
