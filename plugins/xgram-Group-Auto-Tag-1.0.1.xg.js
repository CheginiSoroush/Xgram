// ==XgPlugin==
// @name         Group Auto Tag
// @id           xgram.group-auto-tag
// @author       @itNotMax/@MaxExteraPlugins (original), Xgram port
// @version      1.0.1
// @description  Sets your custom tag (rank) in groups: automatically after joining, or in bulk, with per-group tags and exclusions
// @description:fa برچسب (رتبه) شما را در گروه‌ها تنظیم می‌کند: خودکار پس از عضویت یا دسته‌ای، با برچسب هر گروه و مستثناها
// @icon         xg://group
// @grant        interceptRpc
// @grant        unsafe.jvm
// @grant        account.read(dialogs)
// @plugin-api   1
// @platform     android
// @xg-tags      chat tools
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

// src/group-auto-tag/index.ts
var STRINGS = {
  defaultTag: { en: "Your tag (rank)", ru: "Ваш тег (звание)", fa: "برچسب (رتبه) شما" },
  noTag: { en: "Not set", ru: "Не задан", fa: "تنظیم نشده" },
  tagHint: { en: "Up to 16 characters; empty clears it", ru: "До 16 символов; пусто — убрать", fa: "تا ۱۶ نویسه؛ خالی یعنی پاک کردن" },
  tagSaved: { en: "Tag saved", ru: "Тег сохранён", fa: "برچسب ذخیره شد" },
  tagTooLong: { en: "The tag is longer than 16 characters", ru: "Тег длиннее 16 символов", fa: "برچسب بیش از ۱۶ نویسه است" },
  autoSwitch: { en: "Apply automatically after joining", ru: "Применять автоматически после вступления", fa: "پس از عضویت خودکار اعمال شود" },
  applyAll: { en: "Apply to all groups", ru: "Применить ко всем группам", fa: "اعمال به همه گروه‌ها" },
  applyAllSub: {
    en: "Skips chats below and groups that do not allow it",
    ru: "Пропускает исключённые чаты и группы без права",
    fa: "چت‌های مستثنا و گروه‌های بدون اجازه را رد می‌کند"
  },
  manageGroups: { en: "Manage group tags", ru: "Управление тегами групп", fa: "مدیریت برچسب گروه‌ها" },
  manageGroupsSub: {
    en: "Tap a group to set its own tag, long-tap to exclude it from the auto apply",
    ru: "Нажмите на группу, чтобы задать тег; долгое нажатие — исключить",
    fa: "برای تنظیم برچسب گروه را بزنید؛ لمس طولانی یعنی مستثنا کردن"
  },
  exceptions: { en: "Excluded chats", ru: "Исключённые чаты", fa: "چت‌های مستثنا" },
  exceptionsValue: { en: "{n} chat(s)", ru: "{n} чат(ов)", fa: "{n} چت" },
  applying: { en: "Applying…", ru: "Применение…", fa: "در حال اعمال…" },
  appliedSummary: {
    en: 'Tag "{tag}" set in {ok} group(s), {noPerm} without permission, {fail} failed',
    ru: "Тег «{tag}» установлен в {ok} групп(ах), {noPerm} без права, {fail} не удалось",
    fa: "برچسب «{tag}» در {ok} گروه اعمال شد، {noPerm} بدون اجازه، {fail} ناموفق"
  },
  ok: { en: 'Tag "{tag}" set in "{chat}"', ru: "Тег «{tag}» установлен в «{chat}»", fa: "برچسب «{tag}» در «{chat}» تنظیم شد" },
  fail: { en: 'Could not set the tag in "{chat}": {e}', ru: "Не удалось установить тег в «{chat}»: {e}", fa: "تنظیم برچسب در «{chat}» ممکن نشد: {e}" },
  noChatTitle: { en: "chat", ru: "чат", fa: "گفتگو" },
  excludedOn: { en: "Excluded from auto apply", ru: "Исключено из авто-применения", fa: "از اعمال خودکار مستثنا شد" },
  excludedOff: { en: "Included in auto apply again", ru: "Снова участвует в авто-применении", fa: "دوباره در اعمال خودکار قرار گرفت" },
  cleared: { en: 'Tag cleared in "{chat}"', ru: "Тег убран в «{chat}»", fa: "برچسب در «{chat}» پاک شد" }
};
var t = makeT(STRINGS);
var MAX_TAG_LEN = 16;
var SET_TAG = "tag";
var SET_AUTO = "auto";
var SET_EXC = "exceptions";
var SET_APPLIED = "applied";
function accKey(key, account) {
  return `${key}_${account.id}`;
}
function getTag(account) {
  return (localStorage.getItem(accKey(SET_TAG, account)) ?? "").slice(0, MAX_TAG_LEN);
}
function autoOn(account) {
  return localStorage.getItem(accKey(SET_AUTO, account)) === "1";
}
function loadJsonMap(account, key) {
  try {
    const raw = localStorage.getItem(accKey(key, account));
    if (raw === null) return {};
    const parsed = JSON.parse(raw);
    const result = {};
    for (const [k, v] of Object.entries(parsed)) result[String(k)] = String(v);
    return result;
  } catch {
    return {};
  }
}
function saveJsonMap(account, key, value) {
  localStorage.setItem(accKey(key, account), JSON.stringify(value));
}
function exceptionsOf(account) {
  return new Set(Object.keys(loadJsonMap(account, SET_EXC)));
}
function appliedOf(account) {
  return loadJsonMap(account, SET_APPLIED);
}
function rememberApplied(account, dialogId, rank) {
  const map = appliedOf(account);
  map[String(dialogId)] = rank;
  saveJsonMap(account, SET_APPLIED, map);
}
function forgetApplied(account, dialogId) {
  const map = appliedOf(account);
  delete map[String(dialogId)];
  saveJsonMap(account, SET_APPLIED, map);
}
var MessagesController = xg.jvm.cls("org.telegram.messenger.MessagesController");
var UserConfig = xg.jvm.cls("org.telegram.messenger.UserConfig");
var ConnectionsManager = xg.jvm.cls("org.telegram.messenger.ConnectionsManager");
var ChatObject = xg.jvm.cls("org.telegram.messenger.ChatObject");
var RankRequest = xg.jvm.cls("org.telegram.tgnet.TLRPC$TL_messages_editChatParticipantRank");
var RequestDelegate = xg.jvm.cls("org.telegram.tgnet.RequestDelegate");
function hostAccount(account) {
  return Number(account.id);
}
function hostChat(account, chatId) {
  try {
    const mc = MessagesController.callStatic("getInstance", hostAccount(account));
    return mc.call("getChat", chatId);
  } catch {
    return null;
  }
}
function chatTitle(hostChat2, dialogId) {
  try {
    const title = hostChat2?.getField("title");
    if (typeof title === "string" && title !== "") return title;
  } catch {
  }
  void dialogId;
  return t("noChatTitle");
}
function isGroupChat(hostChat2) {
  if (hostChat2 === null) return false;
  try {
    if (hostChat2.getField("left") === true || hostChat2.getField("kicked") === true || hostChat2.getField("deactivated") === true) return false;
    if (ChatObject.callStatic("isChannel", hostChat2) === true) return hostChat2.getField("megagroup") === true;
    return true;
  } catch {
    return false;
  }
}
function canSetOwnTag(hostChat2) {
  if (hostChat2 === null) return false;
  try {
    if (ChatObject.callStatic("canManageMyTag", hostChat2) === true) return true;
  } catch {
  }
  try {
    const rights = hostChat2.getField("admin_rights");
    return rights !== null && rights !== void 0 && Number(rights.getField("flags")) !== 0;
  } catch {
    return false;
  }
}
var rankSlots = [];
var RankCallback = xg.jvm.defineClass({
  interfaces: [RequestDelegate],
  fields: { slotIndex: "int" },
  methods: {
    run(_self, response, error) {
      const slotIndex = Number(_self.getField("slotIndex"));
      const slot = rankSlots[slotIndex];
      rankSlots[slotIndex] = null;
      if (slot === void 0 || slot === null) return;
      try {
        const errorText = error === null || error === void 0 ? "" : String(error.getField("text"));
        if (errorText === "" && response !== null && response !== void 0) {
          try {
            const userId = Number(slot.me.getField("id"));
            slot.mc.call("updateRank", -slot.dialogId, userId, slot.rank);
          } catch {
          }
          slot.done({ ok: true, error: "" });
        } else {
          slot.done({ ok: false, error: errorText === "" ? "empty response" : errorText });
        }
      } catch (bridgeError) {
        slot.done({ ok: false, error: String(bridgeError) });
      }
    }
  }
});
function sendSetRank(account, dialogId, rank) {
  return new Promise((resolve) => {
    let settled = false;
    const done = (result) => {
      if (!settled) {
        settled = true;
        resolve(result);
      }
    };
    try {
      const acc = hostAccount(account);
      const mc = MessagesController.callStatic("getInstance", acc);
      const me = UserConfig.callStatic("getInstance", acc).call("getCurrentUser");
      if (me === null) {
        done({ ok: false, error: "no current user" });
        return;
      }
      const request = new RankRequest();
      request.setField("peer", mc.call("getInputPeer", dialogId));
      request.setField("participant", MessagesController.callStatic("getInputPeer", me));
      request.setField("rank", rank);
      const callback = new RankCallback();
      callback.setField("slotIndex", rankSlots.length);
      rankSlots.push({ me, mc, dialogId, rank, done });
      const cm = ConnectionsManager.callStatic("getInstance", acc);
      cm.call("sendRequest", request, callback);
    } catch (error) {
      done({ ok: false, error: String(error) });
    }
  });
}
async function listGroups(account) {
  const rows = [];
  try {
    for await (const dialog of account.iterDialogs({ limit: 300 })) {
      const peer = dialog.peer;
      if (peer === void 0 || peer === null) continue;
      if (peer._ !== "peerChannel" && peer._ !== "peerChat") continue;
      const chatId = peer._ === "peerChannel" ? Number(peer.channel_id) : Number(peer.chat_id);
      if (!Number.isFinite(chatId) || chatId === 0) continue;
      const dialogId = -chatId;
      const hostChat2 = hostChatById(account, chatId);
      if (!isGroupChat(hostChat2)) continue;
      rows.push({
        dialogId,
        chatId,
        title: chatTitle(hostChat2, dialogId),
        canTag: canSetOwnTag(hostChat2)
      });
      if (rows.length >= 60) break;
    }
  } catch {
  }
  return rows;
}
function hostChatById(account, chatId) {
  return hostChat(account, chatId);
}
var cachedGroups = /* @__PURE__ */ new Map();
function trimTag(tag) {
  return tag.trim().slice(0, MAX_TAG_LEN);
}
async function applyToChat(account, dialogId, chatId, tag, silent) {
  const hostChat2 = hostChatById(account, chatId);
  if (!isGroupChat(hostChat2)) return "fail";
  const title = chatTitle(hostChat2, dialogId);
  if (!canSetOwnTag(hostChat2)) {
    if (!silent) void xg.ui.bulletin({ text: t("fail").replace("{chat}", title).replace("{e}", "no permission"), icon: xg.icons.animation("error") });
    return "noPerm";
  }
  const result = await sendSetRank(account, dialogId, tag);
  if (result.ok) {
    rememberApplied(account, dialogId, tag);
    if (!silent) void xg.ui.bulletin({ text: t("ok").replace("{tag}", tag).replace("{chat}", title), icon: xg.icons.animation("success") });
    return "ok";
  }
  forgetApplied(account, dialogId);
  if (!silent) void xg.ui.bulletin({ text: t("fail").replace("{chat}", title).replace("{e}", result.error), icon: xg.icons.animation("error") });
  return "fail";
}
async function bulkApply(account) {
  const tag = trimTag(getTag(account));
  if (tag === "") return;
  void xg.ui.bulletin({ text: t("applying"), icon: xg.icons.animation("loading") });
  const exceptions = exceptionsOf(account);
  const groups = await listGroups(account);
  let ok = 0;
  let noPerm = 0;
  let fail = 0;
  for (const group of groups) {
    if (exceptions.has(String(group.dialogId))) continue;
    const applied = appliedOf(account)[String(group.dialogId)];
    if (applied === tag) continue;
    const outcome = await applyToChat(account, group.dialogId, group.chatId, tag, true);
    if (outcome === "ok") ok++;
    else if (outcome === "noPerm") noPerm++;
    else fail++;
    await new Promise((resolve) => setTimeout(() => resolve(), 350));
  }
  void xg.ui.bulletin({
    text: t("appliedSummary").replace("{tag}", tag).replace("{ok}", String(ok)).replace("{noPerm}", String(noPerm)).replace("{fail}", String(fail)),
    icon: xg.icons.animation("success")
  });
}
var pendingJoins = /* @__PURE__ */ new Set();
xg.interceptRpc(["channels.joinChannel", "messages.importChatInvite"], async (ctx, next) => {
  const result = await next();
  if (!autoOn(ctx.account)) return result;
  const tag = trimTag(getTag(ctx.account));
  if (tag === "") return result;
  try {
    const updates = result;
    const chats = updates?.chats;
    if (!Array.isArray(chats) || chats.length === 0) return result;
    const chatId = Number(chats[0].id);
    if (!Number.isFinite(chatId) || chatId === 0) return result;
    const dialogId = -chatId;
    if (pendingJoins.has(dialogId)) return result;
    pendingJoins.add(dialogId);
    setTimeout(() => {
      void (async () => {
        try {
          const exceptions = exceptionsOf(ctx.account);
          if (!exceptions.has(String(dialogId))) {
            await applyToChat(ctx.account, dialogId, chatId, tag, true);
          }
        } finally {
          pendingJoins.delete(dialogId);
        }
      })();
    }, 3e3);
  } catch {
  }
  return result;
});
function promptTag(title, current, hint) {
  return xg.ui.prompt({ title, hint, value: current });
}
var page = xg.ui.settingsPage({
  title: "Group Auto Tag",
  items: () => {
    const account = xg.accounts().find((a) => a.isCurrent()) ?? xg.accounts()[0];
    const tag = getTag(account);
    const exceptionCount = exceptionsOf(account).size;
    const items = [
      xg.ui.header(t("defaultTag")),
      xg.ui.button({
        id: "tag",
        text: t("defaultTag"),
        subtitle: tag === "" ? t("noTag") : tag,
        icon: xg.icons.common("edit"),
        onClick: () => {
          void (async () => {
            const value = await promptTag(t("defaultTag"), tag, t("tagHint"));
            if (value === null) return;
            if (value.trim().length > MAX_TAG_LEN) {
              void xg.ui.bulletin({ text: t("tagTooLong"), icon: xg.icons.animation("error") });
              return;
            }
            localStorage.setItem(accKey(SET_TAG, account), value.trim());
            void xg.ui.bulletin({ text: t("tagSaved"), icon: xg.icons.animation("success") });
            page.invalidate();
          })();
        }
      }),
      xg.ui.check({
        id: "auto",
        text: t("autoSwitch"),
        icon: xg.icons.common("refresh"),
        checked: autoOn(account),
        onChange: (checked) => {
          localStorage.setItem(accKey(SET_AUTO, account), checked ? "1" : "0");
        }
      }),
      xg.ui.button({
        id: "apply-all",
        text: t("applyAll"),
        subtitle: t("applyAllSub"),
        icon: xg.icons.common("forward"),
        onClick: () => {
          void bulkApply(account);
        }
      }),
      xg.ui.header(t("manageGroups")),
      xg.ui.button({
        id: "manage",
        text: t("manageGroups"),
        subtitle: t("manageGroupsSub"),
        icon: xg.icons.common("group"),
        onClick: () => {
          void openManager(account);
        }
      }),
      xg.ui.button({
        id: "exceptions",
        text: t("exceptions"),
        subtitle: t("exceptionsValue").replace("{n}", String(exceptionCount)),
        icon: xg.icons.common("more"),
        onClick: () => {
          void openManager(account);
        }
      })
    ];
    return items;
  }
});
void xg.registerSettings(page);
function openManager(account) {
  const manager = xg.ui.settingsPage({
    title: t("manageGroups"),
    transient: true,
    items: () => {
      const items = [
        xg.ui.separator(t("manageGroupsSub"))
      ];
      const groups = cachedGroups.get(account.id) ?? [];
      const exceptions = exceptionsOf(account);
      const applied = appliedOf(account);
      for (const group of groups) {
        const isExcluded = exceptions.has(String(group.dialogId));
        const appliedTag = applied[String(group.dialogId)];
        items.push(xg.ui.button({
          id: `g${group.dialogId}`,
          text: group.title,
          subtitle: isExcluded ? `⛔ ${t("exceptions")}` : appliedTag !== void 0 ? `✓ ${appliedTag}` : group.canTag ? void 0 : t("fail").replace("{chat}", "").replace("{e}", "no permission"),
          icon: xg.icons.common(group.canTag ? "group" : "mute"),
          onClick: () => {
            void (async () => {
              const value = await promptTag(group.title, appliedTag ?? "", t("tagHint"));
              if (value === null) return;
              const trimmed = trimTag(value);
              if (trimmed === "") {
                const outcome = await applyToChat(account, group.dialogId, group.chatId, "", false);
                if (outcome === "ok") void xg.ui.bulletin({ text: t("cleared").replace("{chat}", group.title), icon: xg.icons.animation("success") });
              } else {
                await applyToChat(account, group.dialogId, group.chatId, trimmed, false);
              }
              manager.invalidate();
            })();
          },
          onSecondaryClick: () => {
            const set = exceptionsOf(account);
            if (isExcluded) {
              set.delete(String(group.dialogId));
              void xg.ui.bulletin({ text: t("excludedOff"), icon: xg.icons.animation("info") });
            } else {
              set.add(String(group.dialogId));
              void xg.ui.bulletin({ text: t("excludedOn"), icon: xg.icons.animation("info") });
            }
            const map = {};
            for (const key of set) map[key] = "1";
            saveJsonMap(account, SET_EXC, map);
            manager.invalidate();
          }
        }));
      }
      if (groups.length === 0) items.push(xg.ui.separator(t("noTag")));
      return items;
    }
  });
  void (async () => {
    cachedGroups.set(account.id, await listGroups(account));
    xg.ui.openPage(manager);
  })();
}
