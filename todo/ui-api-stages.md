# ماموریت «سطح بعدی پلتفرم» — سند UI API و مراحل A/B/C/D — چک‌پوینت ۲۰۲۶-۱۲-۱۹

این فایل حافظهٔ ماموریت UI API است. خلاصهٔ ادغام‌شدهٔ آن در `todo/mission-board.md` هست؛
این فایل جزئیات فنی هر مرحله را نگه می‌دارد.

## نقشهٔ ریلیزهای این ماموریت (تأییدشده با API)

| ریلیز | کامیت | محتوا |
|---|---|---|
| 12 | `46d6645` | Stage A — سرفیس‌های اعلانی (فیکس کامپایل ران اول؛ ران اول run 50015512137، سبز run 50020827797) |
| 13 | `66226f5` | فیکس بحرانی موتور — sqlite باندل‌شده در libxg_native.so |
| 14 | `d6d0bb5` | راهنمای کاربر پلاگین‌ها (fa/en) + منوی درون‌برنامه‌ای |
| 15 | `4f7fc68` | کانسپت لوگوی Prism |
| 16 | `c288aae` | پورت‌های Stage A — Music Uploader 1.1.0 + AniList 1.1.0 |
| 17 | `e749a15` | Stage B — pager/grid/drag + Video-Feed و Kanban (با فیکس کامپایل) |
| 18 | `ee5c5e5` | فیکس ترکیب‌بندی آیکون Prism (شکایت «صورتی غالب») |
| 19 | `c01e6dd` | Stage C — xg.web + Web Companion (موتور `624883a` + فیکس کامپایل) |
| 20 | `3482f0d` | C.2 — نوار تب هاست + scope بات/چت (ران اول ۱۳ خطا، فیکس، ران دوم سبز) |
| 21 | این پوش | Stage D — xg.ui.hooks + Hooks Demo (رکورد در §۱۱) |

APK برای نصب/تست دستگاه: **xgram-plugins-arm64** در هر ریلیز (موتور پلاگین داخلش است).

## ۱. سند طراحی — تحویل شده (۲۰۲۶-۱۲-۱۷، کامیت `8225997`)
- مسیر: `sdk/docs/proposals/ui-api.md` — سه خانوادهٔ API:
  **Surfaces** (`xg.ui.surface` — درخت اعلانی نودها)، **Web** (`xg.web` — وب‌ویو + تب دائمی + بریج با گرانت جدا)،
  **View hooks** (`xg.ui.hooks` — ۵ هوک هدفمند، نه Xposed عمومی)
- اصول: مقادیر نه هندل، کامپوننت کنترل‌شده، JSON در مرز، رویداد گسسته، گرانت/کوتای صریح
- رول‌آوت ۴ مرحله‌ای با پلاگین proof در هر مرحله: A سرفیس‌ها → B pager/grid/drag → C وب‌ویو → D هوک‌ها

## ۲. Stage A — سرفیس‌های اعلانی (release.12 + مصرف‌کننده‌ها در release.16)
- موتور `bbe1a9a`: Rust `surface.rs` (کارخانه‌های نود، کوتا ۲۰۰۰ نود/۳۰ عمق، overlays، bottomButton، onClose،
  transient، فضای id مشترک با صفحات، فقط یک host op جدید uiOpenSurface) + Kotlin `PluginSurfaceActivity`
  (رندرر تم‌شده، تصویر fs/xg://، ژست‌های tap/long-press، لنگر منو با View.tag، دکمهٔ چسبان) + types سمت SDK
- ران اول CI شکست کامپایل خورد (۱۰ خطا: union type صفحه/سرفیس در openMenu، createFrame دو-آرگومانه،
  setRoundRect float، سایه‌خوردن text، RadioItemOptions نیازمند SettingsPageActivity)، فیکس `46d6645` → release.12 سبز
- مصرف‌کننده‌ها `c288aae`:
  - **Music Uploader 1.1.0** — پیکر تمام‌صفحهٔ اعلانی روی موتور سرفیس‌دار: کاورهای امبدد کش‌شده در `covers/`
    (MediaMetadataRetriever، ۲۵۰ ترک اول)، ردیف‌های tap-to-toggle با کاور، شمارش زندهٔ انتخاب، جستجو،
    انتخاب همه/هیچ، چهار حالت ارسال اصل؛ موتور بدون سرفیس = پیکر v1 (صفحهٔ تنظیمات)
  - **AniList 1.1.0** — پاپ‌آپ ۶ نتیجهٔ برتر با پوستر و ارسال یک‌لمسی (toggle پیش‌فرض روشن)؛
    رفتار مستقیمِ اولین نتیجه برای موتورهای بدون سرفیس؛ grant کاور `s4.anilist.co`

## ۳. فیکس بحرانی موتور — sqlite باندل‌شده (۲۰۲۶-۱۲-۱۷، `66226f5` → release.13)
- ریشه: بعد از ری‌بیس 13.4.6، `libxg_native.so` دارای ۴۴ نماد UND `sqlite3_*` بدون DT_NEEDED بود
  در حالی که `libtmessages.49.so` دیگر `sqlite3_*` را اکسپورت نمی‌کرد → UnsatisfiedLinkError در
  `QuickJs.<clinit>` → safe mode HOST_ERROR — همهٔ پلاگین‌ها از ۱۰ دسامبر مرده بودند
- فیکس: rusqlite bundled — کامپایل استاتیک amalgamation داخل موتور؛ صفر وابستگی sqlite بیرونی؛
  env های قدیمی SQLITE3_LIB_DIR بی‌اثر شدند
- CI حالا اظهار می‌کند: UND sqlite3_* = 0 و ساخته‌شدن libsqlite3.a باندل‌شده؛ host-verify:
  ۲۷۸ نماد defined در symtab، اکسپورت‌های Java_* سالم
- راهنمای کاربر همین را در بخش عیب‌یابی (HOST_ERROR) ارجاع می‌دهد

## ۴. راهنمای پلاگین‌ها — تحویل شده (۲۰۲۶-۱۲-۱۷، `d6d0bb5` → release.14)
- `docs/plugins-user-guide.fa.md` (فارسی، ~۲۵KB، ۱۳ بخش: فروشگاه، نصب فایل، مجوزها، مدیریت،
  کاتالوگ کامل با طرز استفاده، عیب‌یابی/حالت ایمن، سؤال‌های پرتکرار، بخش توسعه‌دهنده) + نسخهٔ انگلیسی
- **منوی «Plugin guide» در PluginsActivity** — باز کردن راهنما به زبان reader؛ استرینگ XgPluginsGuide در en+fa
- راهنما با هر بچ بعدی ردیف‌به‌ردیف آپدیت شده (Stage B/C، نسخه‌های 1.1.0)

## ۵. برند Prism — سه کامیت (release.15 و release.18)
- کانسپت `4f7fc68`: ریبون‌های aurora متقاطع (teal→cyan→violet / violet→pink) + هواپیمای کاغذی،
  پس‌زمینهٔ deep-space با glow و sparkle؛ art 432px lossless + اسپلش دایره‌ای 288px، mipmap انطباقی،
  v31 splash style، manifest alias، enum، AppIcons/SplashThemeHelper، استرینگ ×۹ لوکیل
- فیکس ترکیب‌بندی `ee5c5e5`: مارک ۶۳٪ دایرهٔ لانچر (قبل ۷۰٪)، پس‌زمینهٔ full-canvas بدون درز، ریماسک اسپلش
- مجموعهٔ وکتور `d842866`: ۲۴ سورس SVG تمیز (Prism ×۱۰، ۸ کاندید selection-round، ۴ گلیف لگاسی، لوگو+بنر ریپو)
  + ابزار رندر/parity وریفایر + parity-report ۲۴/۲۴ پیکسل‌عینیک (diff 0.000%)؛ تأیید باینری وب‌پی‌ها در release.18
  (res/FV4.webp ← sha1 079b3fa3، res/AtC.webp ← sha1 bc9d9efc؛ رشتهٔ «Prism» در resources.arsc)

## ۶. Stage B — حرکت: pager/grid/drag (release.17)
- موتور `e7634a1`: نود **pager** (snap صفحات، initialPage، onPageChange(index)، سقف ۶۴ صفحه)،
  نود **grid** (ستون ۱-۶، spacing، dragEnabled + onReorder({from,to})، draggable per-child)،
  **onLoadMore** روی ستون اسکرول‌شونده (~۸۰٪ تریگر، گارد فاصلهٔ ۱ثانیه)؛ سریال‌سازی روی فضای id مشترک؛
  ۱۱ تست سرفیس (سوئیت ۸۱۲ پاس)؛ Kotlin: RecyclerView + PagerSnapHelper (dispatch اندیس settled،
  page contentDescription)، GridLayoutManager + ItemTouchHelper (درگ با نگه‌داشتن، لیفت بصری، splice دقیق)،
  root pager تمام‌صفحه جایگزین scroller؛ types سمت SDK؛ وضعیت proposal → Stages A+B implemented
- فیکس کامپایل `e749a15`: onSwiped باید پیاده شود (بدون فلگ swipe، فقط درگ؛ بدنه Unit) و
  recyclerview باندل‌شده قدیمی‌تر از 1.2 است → adapterPosition به‌جای bindingAdapterPosition
- پورت‌های proof: **Video-Feed 1.0.0** (snap pager تمام‌صفحه + لاگ فعالیت رشونده) و
  **Kanban 1.0.0** (برد ۳×۳، ری‌اوردر نیتیو با درگ، persist) — کاتالوگ و راهنما آپدیت شد

## ۷. Stage C — xg.web (release.19، منتشر ۲۰۲۶-۱۲-۱۸ ۱۲:۴۴ UTC)
- موتور `624883a`: Rust `api/ui/web.rs` — `xg.web.open/registerTab/unregisterTab/tabs/openTab`
  با گرانت تابع‌به‌تابع (**web.open، web.tabs، web.bridge، web.script**)؛ کوتاها: ۱ ویو + ۲ تب،
  256KB پیام، 64KB اسکریپت/متادیتای تب (WEB_SLOT_MESSAGE=1)؛ هندل‌های وب از فضای id خودِ UI تخصیص
  می‌شوند (UiState.next_id مشترک با WebState) تا مسیریابی uiEvent/uiPageClosed با عضویت نقشه صریح بماند؛
  WebHost trait → JNI (webOpen/webClose/webRegisterTab/webUnregisterTab/webOpenTab/webPostMessage)؛
  ۲۰ تست rust (سوئیت ۸۳۲ پاس، ۳ خطای محیطی pre-existing: sqlite extended code، bundled globals oracle،
  text-entity tracker)
- هاست Kotlin: **PluginWebViewActivity فقط-https** (بدون file/content، بدون addJavascriptInterface،
  لینک‌های غیروب به سیستم واگذار می‌شوند)؛ بریج کانال-URL: `xgbridge://post` با توکن تصادفی per-page در
  closure + اسکریپت تزریقی ثابت که فقط `window.xgWeb.postMessage` اکسپوز می‌کند؛ پلاگین→صفحه با
  CustomEvent `xgWebMessage` از evaluateJavascript
- PluginWeb: رجیستری‌های ui-thread (openViews/openTabViews/tabs) + متادیتای تب دائمی write-through
  (filesDir/xgram_plugin_web/tabs_<id>.json — از ری‌استارت جان به‌در می‌برد؛ اسکریپت‌ها persist نمی‌شوند)؛
  webPostMessage با latch؛ detach همه‌چیز را می‌بندد؛ PluginManager.remove → PluginWeb.wipeTabs؛
  PluginUi listener ۶ متد جدید UiListener را delegate می‌کند
- grants.json +۴ گرانت (web.open/web.tabs/web.bridge خنثی، web.script با هشدار)، استرینگ گرانت ×۱۰ لوکیل،
  generate-grants دوباره GrantCatalog.kt + GrantPresentations.kt را ساخت؛ check-translations: ۰ مشکل؛
  types `xg.web` سمت SDK (WebView/WebTab/WebTabInfo تایپ‌شده) + بخش «Web views» در ui.md +
  وضعیت proposal → Stages A+B+C(v1) implemented
- فیکس کامپایل `c01e6dd` (ران اول run 50290652963 شکست Build plugins): PluginWeb از
  `ApplicationLoader.applicationContext` (AndroidUtilities ندارد)؛ PluginWebViewActivity با createFrame
  سه‌آرگومان + Gravity.TOP (اورلود Float دو-آرگومانه صدا می‌شد)؛ handleUrl خودِ WebView را می‌گیرد تا
  واگذاری لینک‌های غیروب context درست حل کند → run 50294616683 هر ۶ جاب سبز
- پلاگین proof: **Web Companion 1.0.0** — صفحهٔ دمو با دکمهٔ پل پیام، تب دائمی، لاگ پیام‌های بریج؛ ردیف راهنما (fa/en)
- انتشار زنده: کاتالوگ `plugins` همان‌جا آپدیت شد (جایگزینی دارایی catalog.json 899127990→900895977 +
  آپلود xg.js جدید؛ live-verify: ۴۸ پلاگین، sha d71465a9f0d100ca)
- APKها: xgram-arm64 66.7MB + xgram-plugins-arm64 70.3MB؛ CI پست @Xgram_hub را زد؛ تأیید باینری:
  کلاس‌های PluginWeb/PluginWebViewActivity در dex، هر ۴ استرینگ XgPluginGrantWeb* + «Open web pages» در resources.arsc
- تعویلات v1 ثبت‌شده: UI نوار تب هاست + اتصال scope بات/چت در **C.2** می‌آید؛ اسکریپت‌های تزریقی در
  کانتکست خودِ صفحه اجرا می‌شوند (هیچ آبجکت اپی از JS وب‌ویو قابل دسترسی نیست — مرز حفظ شده)

## ۸. کاتالوگ فعلی
**۴۸ ورودی** — افزوده‌های بعد از ۴۵ (بچ ۷): Music Uploader 1.1.0، AniList 1.1.0، Video-Feed 1.0.0،
Kanban 1.0.0، Web Companion 1.0.0 — همه با تأیید بایت‌به‌بایت sha256 روی ریلیز `plugins`

## ۹. چک‌لیست تست دستگاه (release.19 — کارِ کاربر)
**الف — سرفیس‌ها (Stage A):**
1. Music Uploader: منوی پیوست ← آیکون موسیقی → پیکر تمام‌صفحه با کاور، جستجو، شمارش انتخاب، چهار حالت ارسال
2. AniList: `.anime نام` → پاپ‌آپ ۶ نتیجه با پوستر و ارسال یک‌لمسی
**ب — حرکت (Stage B):**
3. Video-Feed: سوایپ صفحات با snap؛ رسیدن به انتها → رشد لیست با onLoadMore
4. Kanban: درگ با نگه‌داشتن و ری‌اوردر؛ ترتیب بعد از ری‌استارت حفظ می‌شود
**ج — وب (Stage C):**
5. Web Companion: باز کردن صفحه، دکمهٔ پل پیام (صفحه→پلاگین)، لاگ بریج؛ تب دائمی پس از ری‌استارت می‌ماند (اسکریپت‌ها نه)
6. لینک غیر-http از وب‌ویو به سیستم واگذار می‌شود؛ بارگذاری فقط https
7. حذف افزونه → تب دائمی‌اش پاک می‌شود
8. برگهٔ نصب: چهار گرانت web.* در هر ۱۰ لوکیل درست نمایش داده می‌شوند
**د — هوک‌ها (Stage D):**
9. Hooks Demo: روشن/خاموش کردن هر هوک؛ انتخاب چندتایی در یک چت → لاگ active/count؛ جستجوی گلوبال → لاگ query/results
10. لودر نئونی: با هوک لودر روشن، دانلود مدیا قوس رنگی + لیبل درصدی می‌گیرد
11. درخشش مکان‌نما: با glow روشن، خط درخشان در فیلد ورودی چت روی caret می‌نشیند (تختیم ۳۰/ثانیه)
12. برگهٔ نصب: پنج گرانت ui.hooks.* در هر ۱۰ لوکیل درست نمایش داده می‌شوند

## ۱۰. مانده‌ها و فالوآپ
- [x] **C.2** تحویل شد (۲۰۲۶-۱۲-۱۹): UI نوار تب هاست + اتصال scope بات/چت —
      `PluginWeb` دو API تازه گرفت (`liveTabs()` رجیستری زندهٔ همهٔ نشست‌ها + `openTabByKey()` مسیر باز کردن از سمت هاست با پل وصل)؛
      `WebTabStripHelper` ردیف چیپ زیر هدر چت (روی `topPanelLayout`) می‌سازد: scope بات/چت فقط در چت همان id، scope global/خالی همه‌جا؛
      rebuild روی attach و هر onResume؛ پچ `feature/plugin-web-tab-strip.patch` (۵ خط ChatActivity: فیلد + attach بعد از topPanelLayout + refresh در onResume + destroy در onFragmentDestroy) عضو انتهای `series` — git apply + lint-patches سبز، check-translations ۰ مشکل، استرینگ a11y در ۱۰ لوکیل؛
      بدون تغییر rust/SDK types (موتور scope را از قبل اعتبارسنجی و منتقل می‌کرد)؛ اسکریپت‌ها همان مرز v1 — هر آبجکت اپی از JS وب‌ویو دست‌نیافتنی
- [x] **انتشار: v13.4.6-release.20** (۲۰۲۶-۱۲-۱۹): ران اول (50478440083) با ۱۳ خطای کامپایل شکست — openTabByKey مرجع نشست بیرونی را گم کرده بود + در این کدبیس dp فقط float می‌گیرد (۱۰ فراخوانی) + پچ ChatActivity باید در فهرست استثناهای پلاگین‌لِس می‌بود؛ فیکس 3482f0d01 → ران دوم (50480353746) هر ۶ جاب سبز؛ هر دو APK (2026121900) + پست @Xgram_hub + بدنهٔ نوت از changelogs/20261219.md درست خوانده شد (اصلاح مکانیزم نوت‌ها کار می‌کند)؛ setup.ts حالا پلاگین‌فقط‌ها را در یک لیست نگه می‌دارد
- [x] **Stage D** تحویل شد (۲۰۲۶-۱۲-۱۹، رکورد کامل §۱۱) — گشایندهٔ ۶ مورد Tier B مسدود (UiTweaks، IOS-like
      selection، Better Search، ShareUI، Cursor Glide، Neon Loader)
- [x] ۴ مورد Tier B منتظر بررسی: bot_account_router، material-you، paranoia-security، M²Gram/ocean_tools
      (ممیزی شد — حکم‌ها: material-you/paranoia/M²Gram/ocean_tools ← N، bot_account_router ← منتظر سورس؛ ثبت در کامیت 41e7746 و mission-board)
- [x] بدنهٔ ریلیز ۱۹ فقط متن کامیت brand را داشت نه Stage C را — **دو ریشه و هر دو رفع شد**:
      (۱) `'release'` داخل `SERVICE_AREAS` در `assets/release/lib.ts` بود و کامیت‌های فیچرِ `[release]`
      را از فهرست نوت‌ها می‌انداخت (بدنهٔ release.14 هم به همین دلیل خالی بود) → حذف شد و prefix در
      نمایش استریپ می‌شود؛ تست محلی: هر ۳ کامیت بازهٔ release.19 حالا خط می‌گیرند.
      (۲) ترک `release` نوت را از `changelogs/<buildDate>.md` می‌خواند که از ۲۰۲۶-۱۲-۱۰ وجود نداشت
      → فایل‌های 20261217/20261218 نوشته شدند (buildDate = تاریخ سادهٔ YYYYMMDD طبق version.ts).
      بدنهٔ ریلیز ۱۹ هم با PATCH مستقیم API اصلاح شد (HTTP 200)
- [x] این چک‌پوینت به `mission-board.md` ادغام شد (بخش Stage B/C آنجا خلاصه شده؛ Stage D رکورد §۱۱ این فایل + ردیف برد)

## ۱۱. Stage D — xg.ui.hooks (هوک‌های view، ۲۰۲۶-۱۲-۱۹)
- موتور `hooks.rs` (۳۶۷ خط): پنج هوک `HOOK_SELECTION/SEARCH/SHARE/LOADER/CURSOR`؛ گرانت تابع‌به‌تابع
  (`ui.hooks.*` پنج‌گانه، tier neutral، scopes none)؛ **یک اسلات هندلر per هوک per پلاگین** —
  ثبت مجدد جایگزین می‌کند؛ object برگشتی `setSpec`/`remove` با خطای `handle-expired` بعد از remove؛
  اعتبارسنجی سخت‌گیرانهٔ spec اعلانی (کلید ناشناخته/استایل ناشناخته → TypeError، سقف ۳۲KB،
  style مجاز loader: default/percent/neon، کلیدهای share: suppressStock، cursor: glow/color)؛
  **تختیم ۳۰/ثانیهٔ مکان‌نما دوطرفه** (موتور CURSOR_MIN_INTERVAL_MS=33 + سمت هاست همان)؛
  `dispatch_event` با گارد unloading + لاگ هندلر مفقود؛ dispose همهٔ اسلات‌ها را خالی می‌کند؛
  ۱۸ تست (سوئیت کامل ۸۴۹ پاس / همان ۳ خطای محیطی pre-existing)؛ JNI: export جدید
  `nativeUiHookEvent` + bridge `on_ui_hooks_set` (uiHooksSet(I,String)String) + HooksHost برای JniBridge
- Kotlin `PluginHooks.kt` (۲۵۸ خط): رجیستری session→hook-kinds فقط main-thread؛ spec فعال per هوک
  (جدیدترین ثبت برنده)؛ رویدادسازها JSON دستی امن (selection: active/count/dialogId؛ search:
  query-quoted/scope global/results/done؛ share: kind/mime/hasText/fileCount/dialogId از اولین پیام؛
  cursor: selStart/selEnd/x/y از Layout)؛ `suppressShareSheet()` گیت‌های spec؛ کمکی‌های لودر
  (loaderColor/loaderPercentLabel/loaderNeon/loadingProgressPaint)؛ `drawCursorGlow` دو مستطیل
  آلفا-پله‌ای در onDraw؛ detach session → retire
- پنج پچ مینیمال عضو انتهای `series` (بخش xg.ui.hooks) — همه gated با `hasListeners` (سربار صفر
  وقتی هوکی ثبت نشده): `ui-hooks-selection.patch` (ChatActivity: dispatch در آپدیت/خروج action mode)،
  `ui-hooks-search.patch` (DialogsSearchAdapter: dispatch بعد از notifyDataSetChanged)،
  `ui-hooks-share.patch` (ShareAlert: override show() برای suppressStock + dispatch در سازنده)،
  `ui-hooks-loader.patch` (ChatMessageCell: تینت نئونی radialProgress + لیبل درصدی + paint تینت‌شده)،
  `ui-hooks-cursor.patch` (EditTextEffects: dispatch روی selection change + drawCursorGlow در onDraw)؛
  هر پنج‌تا در `pluginsOnlySeriesEntries` استثنا شدند (به PluginHooks وابسته‌اند)
- SDK: types `xg.ui.hooks` در common.d.ts (LoaderSpec/CursorSpec/Hook + پنج تابع با داک کامل)؛
  بخش «View hooks» در ui.md (جدول هوک/گرانت/پی‌لود/رسم + مثال)؛ grants.json +۵؛
  generate-grants دوباره GrantCatalog.kt + GrantPresentations.kt را ساخت؛ استرینگ گرانت ×۱۰ لوکیل؛
  check-translations ۰ مشکل؛ وضعیت proposal → **Stages A+B+C+D implemented**
- پلاگین proof: **Hooks Demo 1.0.0** — toggle هر پنج هوک از صفحهٔ افزونه، لاگ ۲۰تایی روی سرفیس
  Stage A، spec نئونی لودر + درخشش مکان‌نما؛ کاتالوگ ۴۸→**۴۹**؛ بیلد بایت‌به‌بایت با asset و
  sha256 کاتالوگ یکسان (`e753dfac…`، 10457 بایت)
- فیکس‌های تایپ pre-existing که `xg check` را سبز کردند (از کامیت قدیمی d80330f بی‌صدا بودند چون
  CI فقط `xg build` می‌زند نه `xg check`): `shared/util.ts` (`'title' in peer` برای narrowing
  یونیون tl) و `persian-typography` (transform جنریک با قید offset/length)؛
  lint-patches همان هشدارهای پایه؛ پس از این‌ها `xg check` کامل سبز (۳۸ پلاگین + typecheck)
- انتشار: push با `[release]` → dispatch خودکار release+tg؛ ران اول (50523358118) لگ Build plugins
  را با ۵ خطای کامپایل Kotlin در PluginHooks شکست (دقیقاً همان کلاس درس C.2: `parseColor` باید
  `String?` می‌گرفت — رنگ spec مکان‌نما اختیاری است — و top/bottom درخشش باید `.toFloat()` می‌شدند
  چون مختصات خط در این کدبیس Int است)؛ فیکس `0fc9929` → دیسپچ دستی (الگوی فیکس C.2) ران دوم
  (50524990336) — این بار Kotlin سبز و یک خطای جاوا از پشت خطاهای قبلی بیرون افتاد: ترنری
  StaticLayout در پچ لودر دو نوع ناسازگار داشت (`Paint` برگشتی helper در برابر `TextPaint`
  بودنِ `Theme.chat_infoPaint`) → helper حالا `TextPaint?` می‌سازد (کپی‌ساز TextPaint از
  chat_infoPaint) و محلی پچ `TextPaint` است — فیکس `dbbb277` → ران سوم (50526815220)
  **هر ۵ جاب سبز** → **v13.4.6-release.21** زنده (versionCode 2026121910، هر دو APK، نوت از
  changelogs/20261219.md، پست @Xgram_hub، متغیرها XG_DAY_STATE=20261219:2 و
  XG_TRACK_STATE=release:21 بامپ شدند)؛ تست دستگاهی §۹ پایین: ۵ مورد هوک اضافه شد
- نکتهٔ میانی در همین انتشار: بعد از پوش Stage D یک بازنویسی تاریخچه (حذف توکن سخت‌کدشدهٔ بات با
  filter-repo، کامیت 811c5a6) روی main انجام شد و کامیت‌های Stage D با هش تازه rebase شدند؛
  بیلدِ در جریان ران اول از sha قدیمی (020395a) ادامه یافت — محتوا یکسان بود و بی‌اثر ماند؛
  برنچ محلی با checkout -B به origin/main کوک و کامیت آدیت Tier B با cherry-pick برگشت (41e7746)

---
*ثبت‌شده ۲۰۲۶-۱۲-۱۸ — push مستقیم با PAT طبق قانون طلایی ۳ (بدون gh CLI، بدون پلاگین)؛ کامیت‌های doc-only بدون برچسب ریلیز — تریگر CI نیستند.*
*نکتهٔ فرایندی از همین چک‌پوینت: کامیت `3885321` که در متنش واژهٔ تریگر را نقل‌قول کرده بود بیلد release شلیک کرد (run 50347164770) — فوری کنسل شد؛ قانون طلایی ۲ در README با جزئیات این رخداد به‌روز شد.*
