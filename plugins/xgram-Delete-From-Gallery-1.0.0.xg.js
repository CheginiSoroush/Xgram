// ==XgPlugin==
// @name         Delete From Gallery
// @id           xgram.delete-from-gallery
// @author       @itNotMax/@MaxExteraPlugins (original), Xgram port
// @version      1.0.0
// @description  Adds "Delete from device" and "Send and delete" to the attachment picker, so picked photos and videos leave the device gallery
// @description:fa دو گزینهٔ «حذف از دستگاه» و «ارسال و حذف» به پنل انتخاب پیوست می‌افزاید تا عکس و ویدیوی انتخاب‌شده از گالری دستگاه پاک شود
// @icon         xg://delete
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

// src/delete-from-gallery/index.ts
var STRINGS = {
  title: { en: "Delete From Gallery", ru: "Удалить из галереи", fa: "حذف از گالری" },
  deleteFromDevice: { en: "Delete from device", ru: "Удалить с устройства", fa: "حذف از دستگاه" },
  sendAndDelete: { en: "Send and delete", ru: "Отправить и удалить", fa: "ارسال و حذف" },
  noMedia: { en: "No media selected", ru: "Медиа не выбраны", fa: "مدیایی انتخاب نشده" },
  noValid: { en: "No media can be deleted", ru: "Нет подходящих медиа для удаления", fa: "مدیایی برای حذف پیدا نشد" },
  confirm: { en: "Confirm the deletion in the system dialog", ru: "Подтвердите удаление в системном окне", fa: "حذف را در پنجرهٔ سیستمی تأیید کنید" },
  deleted: { en: "Deleted from device: {n}", ru: "Удалено с устройства: {n}", fa: "از دستگاه حذف شد: {n}" },
  failed: { en: "Could not delete the files", ru: "Не удалось удалить файлы", fa: "حذف فایل‌ها ممکن نشد" },
  failedSend: { en: "Could not send the media", ru: "Не удалось отправить медиа", fa: "ارسال مدیا ممکن نشد" },
  noActivity: { en: "Could not open the system dialog", ru: "Не удалось открыть системное окно", fa: "باز کردن پنجرهٔ سیستمی ممکن نشد" }
};
var t = makeT(STRINGS);
var DELETE_ID = 101;
var SEND_ID = 102;
var REQUEST_CODE = 9310;
var PhotoLayout = xg.jvm.cls("org.telegram.ui.Components.ChatAttachAlertPhotoLayout");
var SendMessagesHelper = xg.jvm.cls("org.telegram.messenger.SendMessagesHelper");
var RDrawable = xg.jvm.cls("org.telegram.messenger.R$drawable");
var Images = xg.jvm.cls("android.provider.MediaStore$Images$Media");
var Video = xg.jvm.cls("android.provider.MediaStore$Video$Media");
var MediaStore = xg.jvm.cls("android.provider.MediaStore");
var ContentUris = xg.jvm.cls("android.content.ContentUris");
var JArrayList = xg.jvm.cls("java.util.ArrayList");
var JFile = xg.jvm.cls("java.io.File");
var BuildVersion = xg.jvm.cls("android.os.Build$VERSION");
var ApplicationLoader = xg.jvm.cls("org.telegram.messenger.ApplicationLoader");
var LaunchActivity = xg.jvm.cls("org.telegram.ui.LaunchActivity");
var Activity = xg.jvm.cls("android.app.Activity");
var ContentResolver = xg.jvm.cls("android.content.ContentResolver");
var MSG_DELETE_ICON = RDrawable.getStaticField("msg_delete");
var START_ISR = Activity.getDeclaredMethod("startIntentSenderForResult(Landroid/content/IntentSender;ILandroid/content/Intent;III)V");
var RESOLVER_DELETE = ContentResolver.getDeclaredMethod("delete(Landroid/net/Uri;Ljava/lang/String;[Ljava/lang/String;)I");
var lastAction = 0;
function bulletin(text, kind = "info") {
  void xg.ui.bulletin({ text, icon: xg.icons.animation(kind) }).catch(() => {
  });
}
function findActivity(alert) {
  try {
    if (alert !== null) {
      const fragment = alert.getField("baseFragment");
      if (fragment !== null) {
        const activity = fragment.call("getParentActivity");
        if (activity !== null) return activity;
      }
    }
  } catch {
  }
  try {
    const current = xg.android.getCurrentActivity();
    if (current !== null) return current;
  } catch {
  }
  return null;
}
function cleanAlbumCache(entries) {
  try {
    const albums = xg.jvm.cls("org.telegram.messenger.MediaController").getStaticField("allMediaAlbums");
    if (albums === null) return;
    const ids = /* @__PURE__ */ new Set();
    for (const entry of entries) {
      const id = entry.getField("imageId");
      if (typeof id === "number") ids.add(id);
    }
    const size = albums.call("size");
    for (let i = size - 1; i >= 0; i--) {
      const album = albums.call("get", i);
      const photos = album?.getField("photos");
      if (photos === null || photos === void 0) continue;
      const count = photos.call("size");
      for (let j = count - 1; j >= 0; j--) {
        const photo = photos.call("get", j);
        const id = photo?.getField("imageId");
        if (typeof id === "number" && ids.has(id)) photos.call("remove", j);
      }
    }
  } catch {
  }
}
var pending = null;
function deleteMedia(activity, uris, entries) {
  const sdk = BuildVersion.getStaticField("SDK_INT");
  try {
    const resolver = ApplicationLoader.getStaticField("applicationContext").call("getContentResolver");
    if (sdk >= 30) {
      const pi = MediaStore.callStatic("createDeleteRequest", resolver, uris);
      const sender = pi.call("getIntentSender");
      if (activity === null) {
        bulletin(t("noActivity"), "error");
        return;
      }
      pending = { entries };
      START_ISR.invoke(activity, sender, REQUEST_CODE, null, 0, 0, 0);
      bulletin(t("confirm"));
    } else {
      let deleted = 0;
      const count = uris.call("size");
      for (let i = 0; i < count; i++) {
        const uri = uris.call("get", i);
        try {
          if (RESOLVER_DELETE.invoke(resolver, uri, null, null) > 0) {
            deleted++;
            continue;
          }
        } catch {
        }
        const entry = entries[i];
        if (entry !== void 0) {
          const path = entry.getField("path");
          if (typeof path === "string" && path !== "") {
            const file = new JFile(path);
            if (file.call("exists") && file.call("delete")) deleted++;
          }
        }
      }
      if (deleted > 0) {
        cleanAlbumCache(entries);
        bulletin(t("deleted").replace("{n}", String(deleted)), "success");
      } else {
        bulletin(t("failed"), "error");
      }
    }
  } catch (error) {
    console.warn("delete-from-gallery: delete failed", error);
    bulletin(t("failed"), "error");
  }
}
var DELETE_AFTER_SEND_MAX_POLLS = 30;
function scheduleDeleteAfterSend(activity, uris, valid, initialDelay) {
  const pollState = () => {
    try {
      const dialogId = activity?.call("getDialogId");
      if (typeof dialogId !== "number") return null;
      const helper = SendMessagesHelper.callStatic("getInstance");
      const uploading = Number(helper.call("isUploadingMessageIdDialog", dialogId)) > 0;
      const sending = Number(helper.call("isSendingMessageIdDialog", dialogId)) > 0;
      return uploading || sending;
    } catch {
      return null;
    }
  };
  let polls = 0;
  const tick = (delay) => {
    setTimeout(() => {
      const busy = pollState();
      if (busy === true && polls < DELETE_AFTER_SEND_MAX_POLLS) {
        polls++;
        tick(2e3);
        return;
      }
      try {
        deleteMedia(activity, uris, valid);
      } catch (error) {
        console.warn("delete-from-gallery: delayed delete failed", error);
      }
    }, delay);
  };
  tick(initialDelay);
}
function performAction(layout, alert, sendFirst) {
  const now = Date.now();
  if (now - lastAction < 800) return;
  lastAction = now;
  let entries = [];
  try {
    const selected = PhotoLayout.getStaticField("selectedPhotos");
    const iterator = selected.call("values").call("iterator");
    while (iterator.call("hasNext")) {
      entries.push(iterator.call("next"));
    }
  } catch (error) {
    console.warn("delete-from-gallery: read selection failed", error);
  }
  if (entries.length === 0) {
    bulletin(t("noMedia"), "error");
    return;
  }
  const uris = new JArrayList();
  const valid = [];
  for (const entry of entries) {
    const imageId = entry.getField("imageId");
    const isVideo = entry.getField("isVideo");
    if (typeof imageId !== "number" || imageId <= 0) continue;
    const base = isVideo ? Video.getStaticField("EXTERNAL_CONTENT_URI") : Images.getStaticField("EXTERNAL_CONTENT_URI");
    uris.call("add", ContentUris.callStatic("withAppendedId", base, imageId));
    valid.push(entry);
  }
  if (valid.length === 0) {
    bulletin(t("noValid"), "error");
    return;
  }
  const activity = findActivity(alert);
  if (sendFirst) {
    let sent = false;
    try {
      const writeButton = alert.getField("writeButton");
      if (writeButton !== null) {
        writeButton.call("performClick");
        sent = true;
      }
    } catch {
    }
    if (!sent) {
      try {
        alert.call("onWriteButtonPressed");
        sent = true;
      } catch {
      }
    }
    if (!sent) {
      bulletin(t("failedSend"), "error");
      return;
    }
    const hasVideo = valid.some((entry) => entry.getField("isVideo"));
    const delay = hasVideo ? 4500 : 2500;
    scheduleDeleteAfterSend(activity, uris, valid, delay);
  } else {
    try {
      layout.call("clearSelectedPhotos");
      alert.call("updateCountButton", 0);
    } catch {
    }
    setTimeout(() => {
      try {
        deleteMedia(activity, uris, valid);
      } catch (error) {
        console.warn("delete-from-gallery: delete failed", error);
      }
    }, 0);
  }
}
xg.xposed.hookMethod(PhotoLayout.getDeclaredMethod("onSelectedItemsCountChanged(I)V"), {
  after(ctx) {
    const count = ctx.args[0];
    if (typeof count !== "number" || count <= 0) return;
    const layout = ctx.thisObject;
    if (layout === null) return;
    const alert = layout.getField("parentAlert");
    if (alert === null) return;
    const menu = alert.getField("selectedMenuItem");
    if (menu === null) return;
    try {
      if (menu.call("hasSubItem", DELETE_ID) || menu.call("hasSubItem", SEND_ID)) return;
      menu.call("addSubItem", DELETE_ID, MSG_DELETE_ICON, t("deleteFromDevice"));
      menu.call("addSubItem", SEND_ID, MSG_DELETE_ICON, t("sendAndDelete"));
    } catch (error) {
      console.warn("delete-from-gallery: menu add failed", error);
    }
  }
});
xg.xposed.hookMethod(PhotoLayout.getDeclaredMethod("onMenuItemClick(I)V"), {
  before(ctx) {
    const id = ctx.args[0];
    if (id !== DELETE_ID && id !== SEND_ID) return;
    const layout = ctx.thisObject;
    if (layout === null) return;
    const alert = layout.getField("parentAlert");
    ctx.setReturnValue(null);
    performAction(layout, alert, id === SEND_ID);
  }
});
xg.xposed.hookAllOverloads(LaunchActivity, "onActivityResult", {
  after(ctx) {
    const requestCode = ctx.args[0];
    const resultCode = ctx.args[1];
    if (requestCode !== REQUEST_CODE || resultCode !== -1) return;
    const done = pending;
    pending = null;
    if (done !== null) cleanAlbumCache(done.entries);
    bulletin(t("deleted").replace("{n}", String(done?.entries.length ?? 0)), "success");
  }
});
var page = xg.ui.settingsPage({
  title: t("title"),
  items: () => [
    xg.ui.separator(t("deleteFromDevice")),
    xg.ui.separator(t("sendAndDelete"))
  ]
});
xg.registerSettings(page);
console.log("delete-from-gallery ready");
