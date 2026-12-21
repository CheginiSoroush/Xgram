// ==XgPlugin==
// @name         Emoji Downloader
// @id           xgram.emoji-downloader
// @author       @PESSDES_Plugins (original), Xgram port
// @version      1.0.0
// @description  Adds Download and Copy ID to the emoji/sticker long-press menu, so a single emoji or sticker can be saved to the device
// @description:fa دو گزینهٔ دانلود و کپی شناسه به منوی لمس طولانی ایموجی/استیکر می‌افزاید تا یک ایموجی یا استیکر تکی روی دستگاه ذخیره شود
// @icon         xg://share
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @plugin-api   1
// @platform     android
// @xg-tags      media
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

// src/emoji-downloader/index.ts
var STRINGS = {
  download: { en: "Download", ru: "Скачать", fa: "دانلود" },
  copyId: { en: "Copy ID", ru: "Копировать ID", fa: "کپی شناسه" },
  idCopied: { en: "ID copied", ru: "ID скопирован", fa: "شناسه کپی شد" },
  savedDownloads: { en: "Saved to Downloads", ru: "Сохранено в загрузки", fa: "در Downloads ذخیره شد" },
  savedGallery: { en: "Saved to gallery", ru: "Сохранено в галерею", fa: "در گالری ذخیره شد" },
  pleaseDownload: { en: "Open the sticker in a chat first so it downloads, then try again", ru: "Сначала откройте стикер в чате, чтобы он скачался, и попробуйте снова", fa: "اول استیکر را در یک چت باز کنید تا دانلود شود، بعد دوباره امتحان کنید" },
  unknownError: { en: "Could not save the file", ru: "Не удалось сохранить файл", fa: "ذخیرهٔ فایل ممکن نشد" }
};
var t = makeT(STRINGS);
var PreviewRunnable = xg.jvm.cls("org.telegram.ui.ContentPreviewViewer$1");
var ActionBarMenuItem = xg.jvm.cls("org.telegram.ui.ActionBar.ActionBarMenuItem");
var MediaController = xg.jvm.cls("org.telegram.messenger.MediaController");
var MessageObject = xg.jvm.cls("org.telegram.messenger.MessageObject");
var FileLoader = xg.jvm.cls("org.telegram.messenger.FileLoader");
var AndroidUtilities = xg.jvm.cls("org.telegram.messenger.AndroidUtilities");
var UtilitiesCallback = xg.jvm.cls("org.telegram.messenger.Utilities$Callback");
var OnClickListener = xg.jvm.cls("android.view.View$OnClickListener");
var DIRECTORY_PICTURES = 0;
var DIRECTORY_VIDEO = 1;
var DIRECTORY_DOWNLOADS = 2;
var actions = [];
var ClickListener = xg.jvm.defineClass({
  interfaces: [OnClickListener],
  fields: { actionIndex: "int" },
  methods: {
    onClick: {
      params: ["android.view.View"],
      returns: "void",
      body(self) {
        const action = actions[Number(self.getField("actionIndex"))];
        if (action !== void 0) action();
      }
    }
  }
});
var SaveCallback = xg.jvm.defineClass({
  interfaces: [UtilitiesCallback],
  methods: {
    run: {
      params: ["java.lang.Object"],
      returns: "void",
      body() {
        void xg.ui.bulletin({ text: lastSavedText, icon: xg.icons.common("download") }).catch(() => {
        });
      }
    }
  }
});
var lastSavedText = "";
function bulletin(text, kind = "success") {
  void xg.ui.bulletin({ text, icon: xg.icons.animation(kind) }).catch(() => {
  });
}
function iconId(viewer, name) {
  try {
    const context = viewer.call("getContext");
    const resources = context.call("getResources");
    const pkg = context.call("getPackageName");
    return resources.call("getIdentifier", name, "drawable", pkg);
  } catch {
    return 0;
  }
}
function dismissPopup(viewer) {
  try {
    viewer.call("dismissPopupWindow");
  } catch {
  }
}
function download(viewer, document) {
  try {
    const loader = FileLoader.callStatic("getInstance");
    const path = loader.call("getPathToAttach", document, true);
    const isVideo = MessageObject.callStatic("isVideoSticker", document);
    const isPhoto = MessageObject.callStatic("isStaticStickerDocument", document);
    const isGif = MessageObject.callStatic("isGifDocument", document);
    const mime = document.getField("mime_type");
    const isTgs = mime === "application/x-tgsticker";
    const fileType = isTgs ? DIRECTORY_DOWNLOADS : isVideo || isGif ? DIRECTORY_VIDEO : isPhoto ? DIRECTORY_PICTURES : DIRECTORY_DOWNLOADS;
    const exists = path !== null && path.call("exists");
    if (exists) {
      const filePath = path.call("toString");
      const fileName = path.call("getName");
      const fragment = xg.android.getCurrentFragment();
      const context = fragment !== null ? fragment.call("getParentActivity") : viewer.call("getContext");
      lastSavedText = fileType === DIRECTORY_DOWNLOADS ? t("savedDownloads") : t("savedGallery");
      const callback = new SaveCallback();
      MediaController.callStatic("saveFile", filePath, context, fileType, fileName, mime, callback, false);
    } else {
      loader.call("loadFile", document, document, 1, 0);
      bulletin(t("pleaseDownload"), "error");
    }
  } catch (error) {
    console.warn("emoji-downloader: download failed", error);
    bulletin(t("unknownError"), "error");
  } finally {
    dismissPopup(viewer);
  }
}
function copyId(viewer, document) {
  try {
    AndroidUtilities.callStatic("addToClipboard", String(document.getField("id")));
    bulletin(t("idCopied"));
  } catch (error) {
    console.warn("emoji-downloader: copy failed", error);
  } finally {
    dismissPopup(viewer);
  }
}
function addMenuItem(menu, viewer, document, title, iconRes, action) {
  let provider = null;
  try {
    provider = viewer.getField("resourcesProvider");
  } catch {
  }
  actions.push(action);
  const listener = new ClickListener();
  listener.setField("actionIndex", actions.length - 1);
  const item = ActionBarMenuItem.callStatic("addItem", menu, iconId(viewer, iconRes), title, false, provider);
  item.call("setOnClickListener", listener);
}
xg.xposed.hookMethod(PreviewRunnable.getDeclaredMethod("run()V"), {
  after(ctx) {
    const viewer = ctx.thisObject !== null ? ctx.thisObject.getField("this$0") : null;
    if (viewer === null) return;
    let menu = null;
    try {
      const popupWindow = viewer.getField("popupWindow");
      if (popupWindow !== null) {
        menu = popupWindow.call("getContentView");
      } else {
        menu = viewer.getField("popupLayout");
      }
    } catch {
    }
    let document = null;
    try {
      document = viewer.getField("currentDocument");
    } catch {
    }
    if (menu === null || document === null) return;
    try {
      addMenuItem(menu, viewer, document, t("download"), "msg_download", () => download(viewer, document));
      addMenuItem(menu, viewer, document, t("copyId"), "msg_copy", () => copyId(viewer, document));
    } catch (error) {
      console.warn("emoji-downloader: menu add failed", error);
    }
  }
});
var page = xg.ui.settingsPage({
  title: "Emoji Downloader",
  items: () => [
    xg.ui.separator("Long-press an emoji or sticker to find Download and Copy ID in its menu"),
    xg.ui.separator("Videos and gifs go to the gallery, tgs files to Downloads")
  ]
});
xg.registerSettings(page);
console.log("emoji-downloader ready");
