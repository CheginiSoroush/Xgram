// ==XgPlugin==
// @name         Gift ID
// @id           xgram.gift-id
// @author       @PESSDES_Plugins (original), Xgram port
// @version      1.0.0
// @description  Adds a copyable ID row to gift info and the send-gift sheet
// @description:fa یک ردیف شناسهٔ قابل کپی به اطلاعات هدیه و صفحهٔ ارسال هدیه می‌افزاید
// @icon         xg://star
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @plugin-api   1
// @platform     android
// @xg-tags      tools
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

// src/gift-id/index.ts
var STRINGS = {
  idLabel: { en: "ID", ru: "ID", fa: "شناسه" },
  copy: { en: "Copy", ru: "Копировать", fa: "کپی" },
  copied: { en: "Gift ID copied", ru: "ID подарка скопирован", fa: "شناسهٔ هدیه کپی شد" }
};
var t = makeT(STRINGS);
var StarGiftSheet = xg.jvm.cls("org.telegram.ui.Stars.StarGiftSheet");
var SendGiftSheet = xg.jvm.cls("org.telegram.ui.Gifts.SendGiftSheet");
var SavedStarGift = xg.jvm.cls("org.telegram.tgnet.tl.TL_stars$SavedStarGift");
var UniqueGift = xg.jvm.cls("org.telegram.tgnet.tl.TL_stars$TL_starGiftUnique");
var TableView = xg.jvm.cls("org.telegram.ui.Components.TableView");
var UItem = xg.jvm.cls("org.telegram.ui.Components.UItem");
var AndroidUtilities = xg.jvm.cls("org.telegram.messenger.AndroidUtilities");
function addCopyRow(table, id) {
  const idText = String(id);
  const copy = xg.jvm.runnable(() => {
    try {
      AndroidUtilities.callStatic("addToClipboard", idText);
      void xg.ui.bulletin({ text: t("copied"), icon: xg.icons.common("copy") }).catch(() => {
      });
    } catch (error) {
      console.warn("gift-id: copy failed", error);
    }
  });
  table.call("addRow", t("idLabel"), idText, t("copy"), copy);
}
xg.xposed.hookAllOverloads(StarGiftSheet, "set", {
  after(ctx) {
    const arg = ctx.args[0];
    if (arg === null || arg === void 0) return;
    let gift = null;
    try {
      if (SavedStarGift.isInstance(arg)) {
        const inner = arg.getField("gift");
        if (inner === null || UniqueGift.isInstance(inner)) return;
        gift = inner;
      } else {
        gift = arg;
      }
    } catch {
      return;
    }
    if (gift === null) return;
    try {
      const table = ctx.thisObject !== null ? ctx.thisObject.getField("tableView") : null;
      if (table === null) return;
      addCopyRow(table, gift.getField("id"));
    } catch (error) {
      console.warn("gift-id: saved gift row failed", error);
    }
  }
});
xg.xposed.hookAllOverloads(SendGiftSheet, "fillItems", {
  before(ctx) {
    if (ctx.args.length !== 2) return;
    const self = ctx.thisObject;
    if (self === null) return;
    let gift = null;
    try {
      gift = self.getField("starGift");
    } catch {
    }
    if (gift === null) return;
    try {
      const fragment = xg.android.getCurrentFragment();
      if (fragment === null) return;
      const activity = fragment.call("getParentActivity");
      if (activity === null) return;
      const table = new TableView(activity, null);
      addCopyRow(table, gift.getField("id"));
      ctx.args[0].call("add", UItem.callStatic("asCustom", table));
    } catch (error) {
      console.warn("gift-id: send gift row failed", error);
    }
  }
});
var page = xg.ui.settingsPage({
  title: "Gift ID",
  items: () => [
    xg.ui.separator("Adds a copyable ID row to gift info and the send-gift sheet")
  ]
});
xg.registerSettings(page);
console.log("gift-id ready");
