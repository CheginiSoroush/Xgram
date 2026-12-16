// ==XgPlugin==
// @name         Don't kill the download!
// @id           xgram.dkta
// @author       @shareui/@doctashare (original), Xgram port
// @version      1.0.0
// @description  Keeps file downloads running in the background after you leave the chat
// @description:fa دانلود فایل‌ها را پس از خروج از چت در پس‌زمینه ادامه می‌دهد
// @icon         xg://download
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @plugin-api   1
// @platform     android
// @xg-tags      media tools
// ==/XgPlugin==


// src/dkta/index.ts
var FileLoader = xg.jvm.cls("org.telegram.messenger.FileLoader");
var FileLoadOperation = xg.jvm.cls("org.telegram.messenger.FileLoadOperation");
var PRIORITY_LOW = 0;
xg.xposed.hookAllOverloads(FileLoader, "changePriority", {
  before(ctx) {
    if (ctx.args[0] === PRIORITY_LOW) ctx.setReturnValue(null);
  }
});
xg.xposed.hookAllOverloads(FileLoadOperation, "cancel", {
  before(ctx) {
    const self = ctx.thisObject;
    if (self === null) return;
    try {
      const parent = self.getField("parentObject");
      if (parent !== null && !parent.getField("loadingCancelled")) ctx.setReturnValue(null);
    } catch {
    }
  }
});
var page = xg.ui.settingsPage({
  title: "Don’t kill the download!",
  items: () => [
    xg.ui.separator("Downloads keep running in the background after you leave the chat"),
    xg.ui.separator("Works for every file type; cancel it explicitly to stop one")
  ]
});
xg.registerSettings(page);
console.log("dkta ready");
