// ==XgPlugin==
// @name         Video Feed
// @id           xgram.video-feed
// @author       Xgram
// @version      1.0.0
// @description  A swipe feed of demo posts on the stage-B UI API: a snap pager of post cards with likes, plus a load-more activity log — no grants, pure showcase
// @description:fa فیدی از پست‌های نمونه روی رابط مرحلهٔ B: پیچ‌خور نرم از کارت‌های پست با پسند، به‌همراه گزارش فعالیت با بارگذاری پیوسته — بدون هیچ دسترسی
// @icon         xg://play
// @plugin-api   1
// @platform     android
// @xg-tags      demo ui
// ==/XgPlugin==


// src/shared/util.ts
function appLang() {
  try {
    const short = xg.info().language.toLowerCase();
    if (short.startsWith("fa")) return "fa";
    if (short.startsWith("uk")) return "uk";
    if (short.startsWith("ru")) return "ru";
  } catch {
  }
  return "en";
}
function makeT(strings) {
  const lang = appLang();
  return (key) => strings[key]?.[lang] ?? strings[key]?.en ?? key;
}

// src/video-feed/index.ts
var STRINGS = {
  title: { en: "Video Feed", fa: "ویدیو فید" },
  openFeed: { en: "Open the feed", fa: "باز کردن فید" },
  openFeedSub: { en: "A swipe pager of demo posts — tap the heart to like", fa: "پیچ‌خور افتی از پست‌های نمونه — قلب را برای پسند بزنید" },
  openLog: { en: "Open the activity log", fa: "باز کردن گزارش فعالیت" },
  openLogSub: { en: "A scrollable list that grows as you reach its end (onLoadMore)", fa: "فهرست قابل اسکرول که با رسیدن به ته‌اش بلندتر می‌شود (onLoadMore)" },
  help: { en: "Both screens run on the plugin UI API stage B (pager, grid, onLoadMore) — this plugin is the ship-proof demo for it.", fa: "هر دو صفحه روی رابط پلاگین مرحلهٔ B اجرا می‌شوند (pager، grid، onLoadMore) — این پلاگین نمونهٔ آزمایشی همان است." },
  needsNewer: { en: "This build of Xgram predates the stage-B UI API (pager). Update the app.", fa: "این نسخهٔ Xgram قدیمی‌تر از رابط پلاگین مرحلهٔ B است (pager). برنامه را به‌روز کنید." },
  welcome: { en: "Xgram Feed", fa: "فید Xgram" },
  welcomeSub: { en: "Swipe left for demo posts", fa: "برای پست‌های نمونه به چپ بکشید" },
  welcomeHint: { en: "Tap ♥ on a post to like it", fa: "روی ♥ پست بزنید تا پسند شود" },
  pageOf: { en: "page {i} of {n}", fa: "صفحهٔ {i} از {n}" },
  footerHint: { en: "swipe to the last page — the feed grows", fa: "به صفحهٔ آخر بروید — فید بلندتر می‌شود" },
  liked: { en: "liked", fa: "پسندیده شد" },
  logTitle: { en: "Activity log", fa: "گزارش فعالیت" },
  logHint: { en: "Scroll down — more loads when you near the end", fa: "اسکرول کنید — نزدیک ته، ادامه بارگذاری می‌شود" },
  logEnd: { en: "end of the log", fa: "ته گزارش" },
  p1t: { en: "Prism build diary", fa: "دفتر ساخت Prism" },
  p1d: { en: "How the new aurora logo came together, ribbon by ribbon.", fa: "لوگوی جدید اورورا چطور روبان‌به‌روبان کنار هم آمد." },
  p2t: { en: "Plugin UI API, stage B", fa: "رابط پلاگین، مرحلهٔ B" },
  p2d: { en: "Pagers, grids and drag reorder land on the declarative surface API.", fa: "پیچ‌خورها، شبکه‌ها و جابه‌جایی کشیدنی روی API سطح اعلامی می‌آیند." },
  p3t: { en: "Batch 8 recaps", fa: "بازبینی دستهٔ ۸" },
  p3d: { en: "What the latest catalog batch of ports changed under the hood.", fa: "آخرین دستهٔ پلاگین‌های پورت‌شده چه چیزهایی را زیر کاپوت عوض کرد." },
  p4t: { en: "Motion inside surfaces", fa: "حرکت داخل سطوح" },
  p4d: { en: "Snap paging is host-side: zero per-frame JS crosses the bridge.", fa: "پیچ‌خوردن نرم سمت میزبان است: هیچ فریم‌به‌فریم JS از پل رد نمی‌شود." },
  p5t: { en: "Demo post five", fa: "پست نمونهٔ پنج" },
  p5d: { en: "Static content on purpose — this plugin asks for no grants at all.", fa: "محتوا عمداً ثابت است — این پلاگین هیچ دسترسی‌ای نمی‌خواهد." },
  p6t: { en: "Demo post six", fa: "پست نمونهٔ شش" },
  p6d: { en: "Hearts bump in-plugin; the pager stays on your page after re-renders.", fa: "قلب‌ها داخل پلاگین زیاد می‌شوند؛ پیچ‌خور بعد از بازترسیم روی صفحهٔ شما می‌ماند." },
  p7t: { en: "Demo post seven", fa: "پست نمونهٔ هفت" },
  p7d: { en: "You reached the end of the seed posts — more just loaded.", fa: "به انتهای پست‌های اولیه رسیدید — پست‌های تازه همین حالا بارگذاری شد." },
  p8t: { en: "Demo post eight", fa: "پست نمونهٔ هشت" },
  p8d: { en: "Grown on demand from the last settled page.", fa: "درخواستی از آخرین صفحهٔ فرودآمده رشد کرد." },
  p9t: { en: "Demo post nine", fa: "پست نمونهٔ نه" },
  p9d: { en: "Each page is just a column in a pager node.", fa: "هر صفحه فقط یک ستون در نود پیچ‌خور است." }
};
var t = makeT(STRINGS);
var UI = xg.ui;
var SURFACE_API = typeof UI.surface === "function";
var PAGER_API = typeof UI.pager === "function";
var SEED_POSTS = [
  { icon: "xg://star", title: "p1t", desc: "p1d" },
  { icon: "xg://settings", title: "p2t", desc: "p2d" },
  { icon: "xg://archive", title: "p3t", desc: "p3d" },
  { icon: "xg://forward", title: "p4t", desc: "p4d" },
  { icon: "xg://info", title: "p5t", desc: "p5d" },
  { icon: "xg://edit", title: "p6t", desc: "p6d" },
  { icon: "xg://link", title: "p7t", desc: "p7d" }
];
var GROWN_POSTS = [
  { icon: "xg://download", title: "p8t", desc: "p8d" },
  { icon: "xg://music", title: "p9t", desc: "p9d" },
  { icon: "xg://camera", title: "p5t", desc: "p5d" }
];
var MAX_POSTS = 20;
var LOG_CHUNK = 20;
var LOG_CAP = 300;
function openFeed() {
  if (!SURFACE_API || !PAGER_API) {
    void xg.ui.bulletin({ text: t("needsNewer"), icon: xg.icons.animation("error") }).catch(() => {
    });
    return;
  }
  const posts = [...SEED_POSTS];
  const likes = posts.map(() => 0);
  let page = 0;
  const postNode = (post, index) => xg.ui.column({
    id: `post-${index}`,
    spacing: 10,
    children: [
      xg.ui.image({ id: `cover-${index}`, source: post.icon, height: 120, aspect: 1.6, corner: 14 }),
      xg.ui.text({ text: t(post.title), style: "title" }),
      xg.ui.text({ text: t(post.desc), style: "caption" }),
      xg.ui.row({
        id: `like-${index}`,
        align: "center",
        onClick: () => {
          likes[index] += 1;
          surface.invalidate();
          void xg.ui.bulletin({ text: t("liked"), icon: xg.icons.animation("success") }).catch(() => {
          });
        },
        children: [
          xg.ui.text({ text: "♥ ", style: "body", weight: 600 }),
          xg.ui.text({ text: String(likes[index]), style: "body" })
        ]
      }),
      xg.ui.spacer({ height: 24 }),
      xg.ui.text({ text: t("pageOf").replace("{i}", String(index + 1)).replace("{n}", String(posts.length + 1)), style: "caption", align: "center" })
    ]
  });
  const surface = xg.ui.surface({
    title: t("title"),
    transient: true,
    content: () => {
      const pages = [
        // the title page
        xg.ui.column({
          id: "title-page",
          spacing: 12,
          children: [
            xg.ui.spacer({ height: 90 }),
            xg.ui.image({ id: "feed-logo", source: "xg://play", height: 110, aspect: 1, corner: 26 }),
            xg.ui.text({ text: t("welcome"), style: "title", align: "center", weight: 700 }),
            xg.ui.text({ text: t("welcomeSub"), style: "body", align: "center" }),
            xg.ui.text({ text: t("welcomeHint"), style: "caption", align: "center" }),
            xg.ui.spacer({ height: 60 }),
            xg.ui.text({ text: t("footerHint"), style: "caption", align: "center" })
          ]
        }),
        ...posts.map(postNode)
      ];
      return xg.ui.pager({
        id: "feed",
        pages,
        initialPage: Math.min(page, pages.length - 1),
        onPageChange: (index) => {
          page = index;
          if (index >= posts.length && posts.length < MAX_POSTS) {
            const additions = GROWN_POSTS.slice(0, Math.min(GROWN_POSTS.length, MAX_POSTS - posts.length));
            for (const post of additions) {
              posts.push(post);
              likes.push(0);
            }
          }
          surface.invalidate();
        }
      });
    },
    onClose: () => {
      page = 0;
    }
  });
  surface.open();
}
function openLog() {
  if (!SURFACE_API) {
    void xg.ui.bulletin({ text: t("needsNewer"), icon: xg.icons.animation("error") }).catch(() => {
    });
    return;
  }
  let count = 0;
  let loading = false;
  let logClosed = false;
  const surface = xg.ui.surface({
    title: t("logTitle"),
    transient: true,
    content: () => {
      const children = [
        xg.ui.header(t("logHint"))
      ];
      for (let i = 0; i < count; i++) {
        children.push(xg.ui.text({ id: `log-${i}`, text: `${i + 1}. feed event logged at tick ${i * 7 + 3}` }));
        if (i % 10 === 9) children.push(xg.ui.divider());
      }
      if (count >= LOG_CAP) children.push(xg.ui.separator(t("logEnd")));
      return xg.ui.column({
        id: "root",
        scroll: true,
        spacing: 6,
        onLoadMore: () => {
          if (loading || count >= LOG_CAP) return;
          loading = true;
          setTimeout(() => {
            if (logClosed) return;
            count = Math.min(count + LOG_CHUNK, LOG_CAP);
            loading = false;
            surface.invalidate();
          }, 250);
        },
        children
      });
    },
    onClose: () => {
      logClosed = true;
    }
  });
  surface.open();
}
var settingsPage = xg.ui.settingsPage({
  title: t("title"),
  items: () => [
    xg.ui.button({
      id: "open-feed",
      text: t("openFeed"),
      subtitle: t("openFeedSub"),
      icon: xg.icons.common("bookmark"),
      onClick: openFeed
    }),
    xg.ui.button({
      id: "open-log",
      text: t("openLog"),
      subtitle: t("openLogSub"),
      icon: xg.icons.common("archive"),
      onClick: openLog
    }),
    xg.ui.separator(t("help"))
  ]
});
xg.registerSettings(settingsPage);
console.log("video-feed ready");
