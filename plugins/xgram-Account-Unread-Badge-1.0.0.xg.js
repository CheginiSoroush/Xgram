// ==XgPlugin==
// @name         Account Unread Badge
// @id           xgram.account-unread-badge
// @author       @shareui/@doctashare (original), Xgram port
// @version      1.0.0
// @description  Shows each account’s unread count as a pill badge in the account switcher
// @description:fa تعداد خوانده‌نشدهٔ هر اکانت را به‌شکل بج در سوییچر اکانت‌ها نشان می‌دهد
// @icon         xg://user
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @plugin-api   1
// @platform     android
// @xg-tags      ui
// ==/XgPlugin==


// src/account-unread-badge/index.ts
var MainTabs = xg.jvm.cls("org.telegram.ui.MainTabsActivity");
var MessagesStorage = xg.jvm.cls("org.telegram.messenger.MessagesStorage");
var Theme = xg.jvm.cls("org.telegram.ui.ActionBar.Theme");
var AndroidUtilities = xg.jvm.cls("org.telegram.messenger.AndroidUtilities");
var TextView = xg.jvm.cls("android.widget.TextView");
var LayoutParams = xg.jvm.cls("android.widget.LinearLayout$LayoutParams");
var Typeface = xg.jvm.cls("android.graphics.Typeface");
var GradientDrawable = xg.jvm.cls("android.graphics.drawable.GradientDrawable");
var Gravity = xg.jvm.cls("android.view.Gravity");
function dp(value) {
  return AndroidUtilities.callStatic("dp", value);
}
function getUnreadCount(account) {
  try {
    const storage = MessagesStorage.callStatic("getInstance", account);
    return storage.call("getMainUnreadCount");
  } catch (error) {
    console.warn("account-unread-badge: getUnreadCount failed", error);
    return 0;
  }
}
function addBadge(row, count) {
  try {
    const context = row.call("getContext");
    const textColor = Theme.callStatic("getColor", Theme.getStaticField("key_dialogInputField"));
    const fillColor = Theme.callStatic("getColor", Theme.getStaticField("key_dialogLinkSelection"));
    const badge = new TextView(context);
    badge.call("setText", count < 1e3 ? String(count) : "999+");
    badge.call("setTextSize", 1, 11);
    badge.call("setTextColor", textColor);
    badge.call("setTypeface", Typeface.getStaticField("DEFAULT_BOLD"));
    badge.call("setGravity", Gravity.getStaticField("CENTER"));
    badge.call("setMinWidth", dp(18));
    badge.call("setMinHeight", dp(18));
    badge.call("setPadding", dp(4), 0, dp(4), 0);
    badge.call("setBackground", null);
    const background = new GradientDrawable();
    background.call("setShape", GradientDrawable.getStaticField("RECTANGLE"));
    background.call("setCornerRadius", dp(9));
    background.call("setColor", fillColor);
    badge.call("setBackground", background);
    const params = new LayoutParams(-2, -2);
    params.setField("gravity", Gravity.getStaticField("CENTER_VERTICAL"));
    params.setField("rightMargin", dp(12));
    row.call("addView", badge, params);
  } catch (error) {
    console.warn("account-unread-badge: failed to add badge view", error);
  }
}
xg.xposed.hookAllOverloads(MainTabs, "accountView", {
  after(ctx) {
    const account = ctx.args[0];
    const row = ctx.returnValue;
    if (typeof account !== "number" || row === null) return;
    const count = getUnreadCount(account);
    if (count <= 0) return;
    try {
      row.call("post", xg.jvm.runnable(() => addBadge(row, count)));
    } catch (error) {
      console.warn("account-unread-badge: failed to schedule badge", error);
    }
  }
});
var page = xg.ui.settingsPage({
  title: "Account Unread Badge",
  items: () => [
    xg.ui.separator("Shows each account’s unread count as a pill in the account switcher"),
    xg.ui.separator("Muted chats are not counted; counts of 1000 and more show as 999+")
  ]
});
xg.registerSettings(page);
console.log("account-unread-badge ready");
