#!/bin/bash
# Send the complete hand-written Xgram vector set to the admin via @xgramci_bot.
set -e
TOKEN="${TELEGRAM_BOT_TOKEN:-}"
# xgram: admin id is not committed — provide it at runtime (security audit 2026-12-27, item 2)
ADMIN="${XG_ADMIN_ID:-}"
[ -n "$ADMIN" ] || { echo "set XG_ADMIN_ID (numeric Telegram user id) first"; exit 1; }
API="https://api.telegram.org/bot$TOKEN"
# xgram: proof assets live in the dev sandbox, not this repo — override via XG_BRAND_ROOT
BRAND_ROOT="${XG_BRAND_ROOT:-/home/z/my-project/xgram-brand}"
P="$BRAND_ROOT/handwritten/_proof/photos"
S="$BRAND_ROOT/handwritten/_proof"
H="$BRAND_ROOT/handwritten"

post() { local ep="$1"; shift; curl -sS "$API/$ep" "$@"; echo; }

# ── intro ──────────────────────────────────────────────────────────
post sendMessage \
  --data-urlencode chat_id="$ADMIN" --data-urlencode parse_mode=HTML --data-urlencode text=$'<b>🎨 لوگوسازی Xgram — مجموعهٔ کامل وکتورهای دست‌نویس</b>

همهٔ لوگوهای قبلی به‌صورت SVG تمیزِ دست‌نویس بازنویسی شدند — ۲۴ فایل، بدون اسکریپت مولد:
• خانوادهٔ Prism (۱۰ واریانت)
• ۸ کاندیدای دور انتخاب لوگو
• ۴ آیکون قدیمی لانچر
• لوگو و بنر مخزن

هر فایل: یک بلوک defs، شناسه‌های معنادار، title/desc برای دسترس‌پذیری، پالت رنگ مستند در سرآغاز، و هندسهٔ عیناً حفظ‌شدهٔ منابع تأییدشده.

<b>تضمین یکسانی (WYSIWYG):</b> هر فایل با همان موتور کرومیومِ پیش‌نمایش‌های تأییدشده رندر و پیکسل‌به‌پیکسل با نسخهٔ اصلی مقایسه شد → <b>۲۴/۲۴ اختلاف ۰٫۰۰۰٪ (maxDelta = 0)</b>. یعنی دقیقاً همان چیزی که می‌بینی همان چیزی است که فایل می‌سازد.

ابتدا آلبوم‌های پیش‌نمایش، بعد فایل‌های سورس SVG ارسال می‌شود 👇'
sleep 1

# ── album 1: Prism family (10 photos) ──────────────────────────────
post sendMediaGroup -F chat_id="$ADMIN" \
  -F 'media=[
 {"type":"photo","media":"attach://p1","caption":"۱/۱۰ — <b>prism-flagship</b> | پرچمدار: منبع حقیقت مارک، فول‌بیلد ۶۴۰"},
 {"type":"photo","media":"attach://p2","caption":"۲/۱۰ — <b>prism-squircle</b> | آیکون اپ: کلیپ اسکویرکل + لبهٔ شیشه‌ای"},
 {"type":"photo","media":"attach://p3","caption":"۳/۱۰ — <b>prism-sunset</b> | واریانت غروب: کهربایی/مرجانی"},
 {"type":"photo","media":"attach://p4","caption":"۴/۱۰ — <b>prism-light</b> | واریانت روشن: پس‌زمینهٔ چینی کم‌رنگ"},
 {"type":"photo","media":"attach://p5","caption":"۵/۱۰ — <b>prism-mono</b> | مونو: نقره‌ای روی ابسیدین؛ آواتار/واترمارک"},
 {"type":"photo","media":"attach://p6","caption":"۶/۱۰ — <b>prism-mark-dark</b> | مارک خالص برای سطوح تیره (شفاف)"},
 {"type":"photo","media":"attach://p7","caption":"۷/۱۰ — <b>prism-mark-mono-black</b> | استنسیل تک‌رنگ مشکی: حکاکی/چاپ"},
 {"type":"photo","media":"attach://p8","caption":"۸/۱۰ — <b>prism-mark-mono-white</b> | استنسیل تک‌رنگ سفید: سطوح تیره/تینت نوتیفیکیشن"},
 {"type":"photo","media":"attach://p9","caption":"۹/۱۰ — <b>prism-adaptive-fg</b> | لایهٔ foreground آیکون تطبیقی اندروید، داخل safe-zone"},
 {"type":"photo","media":"attach://p10","caption":"۱۰/۱۰ — <b>prism-adaptive-bg</b> | لایهٔ background آیکون تطبیقی: گرادیان فضای عمیق"}]' \
  -F "p1=@$P/prism-flagship.png" \
  -F "p2=@$P/prism-squircle.png" \
  -F "p3=@$P/prism-sunset.png" \
  -F "p4=@$P/prism-light.png" \
  -F "p5=@$P/prism-mono.png" \
  -F "p6=@$P/prism-mark-dark.png" \
  -F "p7=@$P/prism-mark-mono-black.png" \
  -F "p8=@$P/prism-mark-mono-white.png" \
  -F "p9=@$P/prism-adaptive-fg.png" \
  -F "p10=@$P/prism-adaptive-bg.png" | head -c 200
echo " <- album1"
sleep 2

# ── album 2: candidates (8 photos) ─────────────────────────────────
post sendMediaGroup -F chat_id="$ADMIN" \
  -F 'media=[
 {"type":"photo","media":"attach://p1","caption":"کاندید A — <b>crossed-planes</b> | دو هواپیمای کاغذی متقاطع = X"},
 {"type":"photo","media":"attach://p2","caption":"کاندید B — <b>origami-knot</b> | اریگامی X با گرهٔ لوزی براق"},
 {"type":"photo","media":"attach://p3","caption":"کاندید B2 — <b>origami-connected</b> | دو ریبون تاشدهٔ به‌هم‌پیوسته"},
 {"type":"photo","media":"attach://p4","caption":"کاندید B3 — <b>woven-x</b> | بافت روی/زیر دو ریبون"},
 {"type":"photo","media":"attach://p5","caption":"کاندید C — <b>ribbon-plane-head</b> | ریبون X + سرِ هواپیما از بالا-چپ"},
 {"type":"photo","media":"attach://p6","caption":"کاندید C2 — <b>woven-plane-head</b> | بافت X + سرِ هواپیما از بالا-راست"},
 {"type":"photo","media":"attach://p7","caption":"کاندید D — <b>woven-head</b> | بافت X + هواپیما + درزهای سفید"},
 {"type":"photo","media":"attach://p8","caption":"کاندید E — <b>pure-woven</b> | خالص‌ترین کاهش: فقط بافت + درز"}]' \
  -F "p1=@$P/candidate-a-crossed-planes.png" \
  -F "p2=@$P/candidate-b-origami-knot.png" \
  -F "p3=@$P/candidate-b2-origami-connected.png" \
  -F "p4=@$P/candidate-b3-woven-x.png" \
  -F "p5=@$P/candidate-c-ribbon-plane-head.png" \
  -F "p6=@$P/candidate-c2-woven-plane-head.png" \
  -F "p7=@$P/candidate-d-woven-head.png" \
  -F "p8=@$P/candidate-e-pure-woven.png" | head -c 200
echo " <- album2"
sleep 2

# ── album 3: legacy + repo assets + proof sheets (8 photos) ────────
post sendMediaGroup -F chat_id="$ADMIN" \
  -F 'media=[
 {"type":"photo","media":"attach://p1","caption":"قدیمی ۱/۴ — <b>legacy-x</b> | گلیف پیش‌فرض فعلی: دو خط X (خط ۲٫۳)"},
 {"type":"photo","media":"attach://p2","caption":"قدیمی ۲/۴ — <b>legacy-x-mono</b> | لایهٔ مونوکروم همان گلیف"},
 {"type":"photo","media":"attach://p3","caption":"قدیمی ۳/۴ — <b>legacy-circle-x</b> | گلیف «Old Xgram»: دایره + X (خط ۱٫۸)"},
 {"type":"photo","media":"attach://p4","caption":"قدیمی ۴/۴ — <b>legacy-circle-x-mono</b> | لایهٔ مونوکروم همان گلیف"},
 {"type":"photo","media":"attach://p5","caption":"دارایی مخزن — <b>repo-logo</b> | مارک Prism داخل اسکویرکل؛ لوگوی README/سایت"},
 {"type":"photo","media":"attach://p6","caption":"دارایی مخزن — <b>repo-banner</b> | بنر ۱۲۸۰×۳۲۰ با وردمارک و تگ‌لاین"},
 {"type":"photo","media":"attach://p7","caption":"<b>شیت کلی</b> — هر ۲۴ لوگوی دست‌نویس در یک نگاه"},
 {"type":"photo","media":"attach://p8","caption":"<b>شیت مقایسه</b> — اصلی (چپ) در برابر دست‌نویس (راست)؛ هر ۲۴ جفت اختلاف ۰٫۰۰۰٪"}]' \
  -F "p1=@$P/legacy-icon-x.png" \
  -F "p2=@$P/legacy-icon-x-mono.png" \
  -F "p3=@$P/legacy-icon-circle-x.png" \
  -F "p4=@$P/legacy-icon-circle-x-mono.png" \
  -F "p5=@$P/repo-logo.png" \
  -F "p6=@$P/repo-banner.png" \
  -F "p7=@$S/contact-sheet.png" \
  -F "p8=@$S/compare-sheet.png" | head -c 200
echo " <- album3"
sleep 2

# ── documents 1: Prism sources (10 SVG) ────────────────────────────
post sendMediaGroup -F chat_id="$ADMIN" \
  -F 'media=[
 {"type":"document","media":"attach://d1","caption":"سورس ۱/۲۴ — prism-flagship.svg (منبع حقیقت)"},
 {"type":"document","media":"attach://d2","caption":"سورس ۲/۲۴ — prism-squircle.svg"},
 {"type":"document","media":"attach://d3","caption":"سورس ۳/۲۴ — prism-sunset.svg"},
 {"type":"document","media":"attach://d4","caption":"سورس ۴/۲۴ — prism-light.svg"},
 {"type":"document","media":"attach://d5","caption":"سورس ۵/۲۴ — prism-mono.svg"},
 {"type":"document","media":"attach://d6","caption":"سورس ۶/۲۴ — prism-mark-dark.svg"},
 {"type":"document","media":"attach://d7","caption":"سورس ۷/۲۴ — prism-mark-mono-black.svg"},
 {"type":"document","media":"attach://d8","caption":"سورس ۸/۲۴ — prism-mark-mono-white.svg"},
 {"type":"document","media":"attach://d9","caption":"سورس ۹/۲۴ — prism-adaptive-fg.svg"},
 {"type":"document","media":"attach://d10","caption":"سورس ۱۰/۲۴ — prism-adaptive-bg.svg"}]' \
  -F "d1=@$H/prism-flagship.svg" \
  -F "d2=@$H/prism-squircle.svg" \
  -F "d3=@$H/prism-sunset.svg" \
  -F "d4=@$H/prism-light.svg" \
  -F "d5=@$H/prism-mono.svg" \
  -F "d6=@$H/prism-mark-dark.svg" \
  -F "d7=@$H/prism-mark-mono-black.svg" \
  -F "d8=@$H/prism-mark-mono-white.svg" \
  -F "d9=@$H/prism-adaptive-fg.svg" \
  -F "d10=@$H/prism-adaptive-bg.svg" | head -c 200
echo " <- docs1"
sleep 2

# ── documents 2: candidate sources (8 SVG) ─────────────────────────
post sendMediaGroup -F chat_id="$ADMIN" \
  -F 'media=[
 {"type":"document","media":"attach://d1","caption":"سورس ۱۱/۲۴ — candidate-a-crossed-planes.svg"},
 {"type":"document","media":"attach://d2","caption":"سورس ۱۲/۲۴ — candidate-b-origami-knot.svg"},
 {"type":"document","media":"attach://d3","caption":"سورس ۱۳/۲۴ — candidate-b2-origami-connected.svg"},
 {"type":"document","media":"attach://d4","caption":"سورس ۱۴/۲۴ — candidate-b3-woven-x.svg"},
 {"type":"document","media":"attach://d5","caption":"سورس ۱۵/۲۴ — candidate-c-ribbon-plane-head.svg"},
 {"type":"document","media":"attach://d6","caption":"سورس ۱۶/۲۴ — candidate-c2-woven-plane-head.svg"},
 {"type":"document","media":"attach://d7","caption":"سورس ۱۷/۲۴ — candidate-d-woven-head.svg"},
 {"type":"document","media":"attach://d8","caption":"سورس ۱۸/۲۴ — candidate-e-pure-woven.svg"}]' \
  -F "d1=@$H/candidate-a-crossed-planes.svg" \
  -F "d2=@$H/candidate-b-origami-knot.svg" \
  -F "d3=@$H/candidate-b2-origami-connected.svg" \
  -F "d4=@$H/candidate-b3-woven-x.svg" \
  -F "d5=@$H/candidate-c-ribbon-plane-head.svg" \
  -F "d6=@$H/candidate-c2-woven-plane-head.svg" \
  -F "d7=@$H/candidate-d-woven-head.svg" \
  -F "d8=@$H/candidate-e-pure-woven.svg" | head -c 200
echo " <- docs2"
sleep 2

# ── documents 3: legacy + repo + README + report + zip (9) ─────────
post sendMediaGroup -F chat_id="$ADMIN" \
  -F 'media=[
 {"type":"document","media":"attach://d1","caption":"سورس ۱۹/۲۴ — legacy-icon-x.svg"},
 {"type":"document","media":"attach://d2","caption":"سورس ۲۰/۲۴ — legacy-icon-x-mono.svg"},
 {"type":"document","media":"attach://d3","caption":"سورس ۲۱/۲۴ — legacy-icon-circle-x.svg"},
 {"type":"document","media":"attach://d4","caption":"سورس ۲۲/۲۴ — legacy-icon-circle-x-mono.svg"},
 {"type":"document","media":"attach://d5","caption":"سورس ۲۳/۲۴ — repo-logo.svg"},
 {"type":"document","media":"attach://d6","caption":"سورس ۲۴/۲۴ — repo-banner.svg"},
 {"type":"document","media":"attach://d7","caption":"README — نگاشت کامل + پالت + قواعد نگارش (فارسی)"},
 {"type":"document","media":"attach://d8","caption":"parity-report.json — گزارش پیکسلی ۲۴/۲۴: اختلاف ۰٫۰۰۰٪"},
 {"type":"document","media":"attach://d9","caption":"بستهٔ کامل ZIP — هر ۲۴ SVG + README + گزارش"}]' \
  -F "d1=@$H/legacy-icon-x.svg" \
  -F "d2=@$H/legacy-icon-x-mono.svg" \
  -F "d3=@$H/legacy-icon-circle-x.svg" \
  -F "d4=@$H/legacy-icon-circle-x-mono.svg" \
  -F "d5=@$H/repo-logo.svg" \
  -F "d6=@$H/repo-banner.svg" \
  -F "d7=@$H/README.md" \
  -F "d8=@$S/parity-report.json" \
  -F "d9=@$S/xgram-handwritten-vectors.zip" | head -c 200
echo " <- docs3"
sleep 2

# ── closing message ────────────────────────────────────────────────
post sendMessage \
  --data-urlencode chat_id="$ADMIN" --data-urlencode parse_mode=HTML --data-urlencode text=$'<b>✅ ارسال کامل شد</b>

<b>خلاصهٔ تحویل:</b>
• ۲۴ فایل SVG دست‌نویس (خانوادهٔ Prism ×۱۰، کاندیداها ×۸، آیکون‌های قدیمی ×۴، لوگو+بنر مخزن ×۲)
• ۳ آلبوم پیش‌نمایش + شیت کلی + شیت مقایسهٔ اصلی/دست‌نویس
• README فارسی + parity-report.json + بستهٔ ZIP

<b>سنجش یکسانی:</b> میانگین اختلاف پیکسلی ۰٫۰۰۰٪ — بدترین جفت هم ۰٫۰۰۰٪ با maxDelta = 0 (اثبات: شیت مقایسهٔ آلبوم سوم)

<b>مسیرها:</b>
• سورس‌ها: xgram-brand/handwritten/ (این سندباکس)
• مخزن: assets/brand/handwritten/ (کامیت بعدی)
• رندر و سنجش: scripts/brand/verify_handwritten.py

قابل استفاده در Figma/Illustrator/مرورگر و کامپایل مستقیم به VectorDrawable. اگر واریانتی را برای آیکون پیش‌فرض انتخاب کردی بگو تا در اپ سیم‌کشی‌اش کنم.'
