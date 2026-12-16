// ==XgPlugin==
// @name         Hold 2x Anywhere
// @id           xgram.hold-2x
// @author       Muse (original), Xgram port
// @version      1.0.0
// @description  Long-pressing anywhere on a video plays it forward at 2x; release restores normal speed, and long videos use the same speed control
// @description:fa لمس طولانی هر جای ویدیو آن را با سرعت ۲x به جلو پخش می‌کند؛ رها کردن سرعت عادی را برمی‌گرداند و ویدیوهای بلند هم همان کنترل سرعت را دارند
// @icon         xg://forward
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @plugin-api   1
// @platform     android
// @xg-tags      media
// ==/XgPlugin==


// src/hold-2x/index.ts
var Rewinder = xg.jvm.cls("org.telegram.messenger.video.VideoPlayerRewinder");
var OldRewinder = xg.jvm.cls("org.telegram.messenger.video.OldVideoPlayerRewinder");
var PhotoViewer = xg.jvm.cls("org.telegram.ui.PhotoViewer");
var TIME_UNSET = -9223372036854776e3;
function forceForward(ctx) {
  if (ctx.args.length > 1) ctx.args[1] = true;
}
xg.xposed.hookAllOverloads(Rewinder, "startRewind", { before: forceForward });
xg.xposed.hookAllOverloads(OldRewinder, "startRewind", { before: forceForward });
xg.xposed.hookAllOverloads(PhotoViewer, "onLongPress", {
  before(ctx) {
    if (ctx.args.length > 0) return;
    const viewer = ctx.thisObject;
    if (viewer === null) return;
    let videoPlayer = null;
    try {
      videoPlayer = viewer.getField("videoPlayer");
    } catch {
      return;
    }
    if (videoPlayer === null) return;
    try {
      const scale = viewer.getField("scale");
      if (typeof scale === "number" && scale > 1.35) return;
    } catch {
    }
    let current = 0;
    let total = 0;
    try {
      current = Number(videoPlayer.call("getCurrentPosition"));
      total = Number(videoPlayer.call("getDuration"));
    } catch {
      return;
    }
    if (current <= TIME_UNSET / 2 || total < 8 * 1e3) {
      ctx.setReturnValue(null);
      return;
    }
    let rewinder = null;
    try {
      rewinder = viewer.getField("videoPlayerRewinder");
    } catch {
      return;
    }
    if (rewinder === null) return;
    let longPressX = 0;
    let currentSpeed = 1;
    let seekSpeedDrawable = null;
    try {
      const v = viewer.getField("longPressX");
      if (typeof v === "number") longPressX = v;
    } catch {
    }
    try {
      const v = viewer.getField("currentVideoSpeed");
      if (typeof v === "number" && v > 0) currentSpeed = v;
    } catch {
    }
    try {
      seekSpeedDrawable = viewer.getField("seekSpeedDrawable");
    } catch {
    }
    try {
      rewinder.call("startRewind", videoPlayer, true, longPressX, currentSpeed, seekSpeedDrawable);
      ctx.setReturnValue(null);
    } catch (error) {
      console.warn("hold-2x: startRewind failed", error);
    }
  }
});
var page = xg.ui.settingsPage({
  title: "Hold 2x Anywhere",
  items: () => [
    xg.ui.separator("Long-press anywhere on a video to play it at 2x; release to stop"),
    xg.ui.separator("Zoomed-in media and clips under 8 seconds keep the stock behaviour")
  ]
});
xg.registerSettings(page);
console.log("hold-2x ready");
