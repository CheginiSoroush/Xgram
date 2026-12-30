# قالب اعلام ریلیز در کانال @Xgram_hub

## روش اجرا (اول این، بعد قالب)

```
python3 /home/z/my-project/scripts/post_release_rich.py <tag> [caption_file]
```

- اگر فایل‌های APK زیر ۵۰ مگابایت باشند → آلبوم فایل + کپشن می‌رود (قالب قدیمی قشنگ).
- اگر بزرگ‌تر باشند → خود اسکریپت پیام قشنگ با لینک مستقیم دانلود می‌فرستد. تلگرام سقف ارسال بات = ۵۰ مگابایت (مثال: rel.52 دو فایل ۶۴ و ۶۷ مگ — فایل نرفت، لینک رفت).
- کپشن دلخواه → فایل HTML بساز و به‌عنوان آرگومان دوم بده (نمونهٔ پایین).
- **هرگز sendMessage متنی ساده برای اعلام ریلیز نزن.** نسخهٔ ساده باعث گلایهٔ ادمین شد (۲۰۲۶-۱۲-۳۰).
- بعد از ارسال: گزارش فارسی ساده به ادمین (قالب `admin-bot-report.md`، حالت ویژه).

## ساختار پیام (انگلیسی، parse_mode=HTML)

1. عنوان: `🚀 <b>Xgram rel.NN is out</b>`
2. `<b>What's new:</b>` + ۴–۶ بولت. هر بولت: `• <b>عنوان کوتاه</b> — یک جملهٔ جمع‌بندی`
   - مأخذ بولت‌ها: بدنهٔ خود ریلیز در گیت‌هاب (اولین جملهٔ هر بولت چنج‌لاگ) — حداکثر ~۱۷۰ حرف.
3. لینک‌ها:
   - `🔗 <a href="…/releases/tag/TAG">GitHub TAG</a>`
   - `🔗 <a href="…/compare/PREV...TAG">rel.N-1 → rel.N changes</a>`
4. اگر فایل پیوست نیست: `<b>📥 Download (arm64):</b>` + برای هر APK:
   `• <a href="URL_ASSET">App APK</a> (63.7 MB)` — اسکریپت این بلاک را خودش می‌سازد.
5. هشتگ آخر: `#Xgram #relNN #update`

## قانون‌های فنی

- parse_mode همیشه HTML؛ کاراکتر `&` را `&amp;` بنویس.
- کپشن روی فایل ≤ ۱۰۲۴ حرف؛ پیام متنی ≤ ۴۰۹۶ حرف.
- پیام متنی: `disable_web_page_preview=true`.
- اسکریپت اول sendMediaGroup را امتحان می‌کند، اگر فایل‌ها از سقف بودند خودش به پیام متنی می‌افتد — دستی انتخاب نکن.

## نمونهٔ کامل (rel.52 — تست‌شده و در کانال رفته)

```html
🚀 <b>Xgram rel.52 is out</b>

<b>What's new:</b>
• In-app <b>Analysis screen</b> — live self-check with verdict card: memory, storage, battery, network &amp; proxy, plugins, push, config snapshot + "Send report to dev"
• <b>Auto-analysis in every report</b> — crashes, memory &amp; FD pressure, low storage, hot battery, proxy-dependent network, DB integrity, failed plugins ([!]/[i]/[ok])
• <b>History &amp; trends</b> — every check is recorded and compared with the previous one, in every report
• <b>Fewer false alarms</b> — swiping the app away, cleaner tools or an app update no longer trigger restart-loop alarms; duplicate exits counted once
• <b>DB corruption</b> — one clear line + the safe remedy (back up chats → log out / in to rebuild)

🔗 <a href="https://github.com/CheginiSoroush/Xgram/releases/tag/v13.4.6-release.52">GitHub v13.4.6-release.52</a>
🔗 <a href="https://github.com/CheginiSoroush/Xgram/compare/v13.4.6-release.51...v13.4.6-release.52">rel.51 → rel.52 changes</a>

#Xgram #rel52 #update
```

(وقتی فایل پیوست نمی‌شود، اسکریپت بعد از لینک‌ها این بلاک را اضافه می‌کند:)

```html
<b>📥 Download (arm64):</b>
• <a href="https://github.com/CheginiSoroush/Xgram/releases/download/v13.4.6-release.52/xgram-arm64-13.4.6-2026122920.apk">App APK</a> (63.7 MB)
• <a href="https://github.com/CheginiSoroush/Xgram/releases/download/v13.4.6-release.52/xgram-plugins-arm64-13.4.6-2026122920.apk">Plugins APK</a> (67.1 MB)
```
