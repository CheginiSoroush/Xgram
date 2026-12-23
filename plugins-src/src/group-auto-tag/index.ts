// Group Auto Tag — port of the exteraGram plugin "GroupAutoTag" (1.0.29 by
// @itNotMax/@MaxExteraPlugins). Sets your custom tag (rank) in groups: automatically
// right after you join one, or in bulk across your groups, with per-group overrides
// and exceptions. The rank goes out through the host's edit-participant-rank request.
//
// Port changes per the audit (§1.2):
// - The bundled "AuthorChannelHelper" (remote links.json fetch + mandatory channel
//   subscription gate) is NOT ported — same decision as the delete-from-gallery port.
//   The donate/report settings rows are dropped with it.
// - The rank request and permission checks go through xg.jvm reflection (the host TL
//   constructor `TL_messages_editChatParticipantRank` is not in the plugin layer), the
//   group list comes from the account API. Java handles need testing on a device.
// - The ranks-cache scan that read the host database directly is simplified: the plugin
//   remembers only what it applied itself, plus whatever the server returns per request.
// - The custom list fragment/avatar drawing is replaced by declarative settings pages.
// - A tag is capped at 16 characters like the host's TagEditCell.

import { makeT, type Strings } from '../shared/util.js'
const STRINGS: Strings = {
  defaultTag: { en: 'Your tag (rank)', ru: 'Ваш тег (звание)', fa: 'برچسب (رتبه) شما' },
  noTag: { en: 'Not set', ru: 'Не задан', fa: 'تنظیم نشده' },
  tagHint: { en: 'Up to 16 characters; empty clears it', ru: 'До 16 символов; пусто — убрать', fa: 'تا ۱۶ نویسه؛ خالی یعنی پاک کردن' },
  tagSaved: { en: 'Tag saved', ru: 'Тег сохранён', fa: 'برچسب ذخیره شد' },
  tagTooLong: { en: 'The tag is longer than 16 characters', ru: 'Тег длиннее 16 символов', fa: 'برچسب بیش از ۱۶ نویسه است' },
  autoSwitch: { en: 'Apply automatically after joining', ru: 'Применять автоматически после вступления', fa: 'پس از عضویت خودکار اعمال شود' },
  applyAll: { en: 'Apply to all groups', ru: 'Применить ко всем группам', fa: 'اعمال به همه گروه‌ها' },
  applyAllSub: {
    en: 'Skips chats below and groups that do not allow it',
    ru: 'Пропускает исключённые чаты и группы без права',
    fa: 'چت‌های مستثنا و گروه‌های بدون اجازه را رد می‌کند',
  },
  manageGroups: { en: 'Manage group tags', ru: 'Управление тегами групп', fa: 'مدیریت برچسب گروه‌ها' },
  manageGroupsSub: {
    en: 'Tap a group to set its own tag, long-tap to exclude it from the auto apply',
    ru: 'Нажмите на группу, чтобы задать тег; долгое нажатие — исключить',
    fa: 'برای تنظیم برچسب گروه را بزنید؛ لمس طولانی یعنی مستثنا کردن',
  },
  exceptions: { en: 'Excluded chats', ru: 'Исключённые чаты', fa: 'چت‌های مستثنا' },
  exceptionsValue: { en: '{n} chat(s)', ru: '{n} чат(ов)', fa: '{n} چت' },
  applying: { en: 'Applying…', ru: 'Применение…', fa: 'در حال اعمال…' },
  appliedSummary: {
    en: 'Tag "{tag}" set in {ok} group(s), {noPerm} without permission, {fail} failed',
    ru: 'Тег «{tag}» установлен в {ok} групп(ах), {noPerm} без права, {fail} не удалось',
    fa: 'برچسب «{tag}» در {ok} گروه اعمال شد، {noPerm} بدون اجازه، {fail} ناموفق',
  },
  ok: { en: 'Tag "{tag}" set in "{chat}"', ru: 'Тег «{tag}» установлен в «{chat}»', fa: 'برچسب «{tag}» در «{chat}» تنظیم شد' },
  fail: { en: 'Could not set the tag in "{chat}": {e}', ru: 'Не удалось установить тег в «{chat}»: {e}', fa: 'تنظیم برچسب در «{chat}» ممکن نشد: {e}' },
  noChatTitle: { en: 'chat', ru: 'чат', fa: 'گفتگو' },
  excludedOn: { en: 'Excluded from auto apply', ru: 'Исключено из авто-применения', fa: 'از اعمال خودکار مستثنا شد' },
  excludedOff: { en: 'Included in auto apply again', ru: 'Снова участвует в авто-применении', fa: 'دوباره در اعمال خودکار قرار گرفت' },
  cleared: { en: 'Tag cleared in "{chat}"', ru: 'Тег убран в «{chat}»', fa: 'برچسب در «{chat}» پاک شد' },
}

const t = makeT(STRINGS)

const MAX_TAG_LEN = 16
const SET_TAG = 'tag'
const SET_AUTO = 'auto'
const SET_EXC = 'exceptions'
const SET_APPLIED = 'applied'

function accKey(key: string, account: xg.Account): string {
  return `${key}_${account.id}`
}

function getTag(account: xg.Account): string {
  return (localStorage.getItem(accKey(SET_TAG, account)) ?? '').slice(0, MAX_TAG_LEN)
}

function autoOn(account: xg.Account): boolean {
  return localStorage.getItem(accKey(SET_AUTO, account)) === '1'
}

function loadJsonMap(account: xg.Account, key: string): Record<string, string> {
  try {
    const raw = localStorage.getItem(accKey(key, account))
    if (raw === null) return {}
    const parsed = JSON.parse(raw) as Record<string, unknown>
    const result: Record<string, string> = {}
    for (const [k, v] of Object.entries(parsed)) result[String(k)] = String(v)
    return result
  } catch {
    return {}
  }
}

function saveJsonMap(account: xg.Account, key: string, value: Record<string, string>): void {
  localStorage.setItem(accKey(key, account), JSON.stringify(value))
}

function exceptionsOf(account: xg.Account): Set<string> {
  return new Set(Object.keys(loadJsonMap(account, SET_EXC)))
}

function appliedOf(account: xg.Account): Record<string, string> {
  return loadJsonMap(account, SET_APPLIED)
}

function rememberApplied(account: xg.Account, dialogId: number, rank: string): void {
  const map = appliedOf(account)
  map[String(dialogId)] = rank
  saveJsonMap(account, SET_APPLIED, map)
}

function forgetApplied(account: xg.Account, dialogId: number): void {
  const map = appliedOf(account)
  delete map[String(dialogId)]
  saveJsonMap(account, SET_APPLIED, map)
}

// ── host access ─────────────────────────────────────────────────────────────

const MessagesController = xg.jvm.cls('org.telegram.messenger.MessagesController')
const UserConfig = xg.jvm.cls('org.telegram.messenger.UserConfig')
const ConnectionsManager = xg.jvm.cls('org.telegram.messenger.ConnectionsManager')
const ChatObject = xg.jvm.cls('org.telegram.messenger.ChatObject')
const RankRequest = xg.jvm.cls('org.telegram.tgnet.TLRPC$TL_messages_editChatParticipantRank')
const RequestDelegate = xg.jvm.cls('org.telegram.tgnet.RequestDelegate')

function hostAccount(account: xg.Account): number {
  return Number(account.id)
}

function hostChat(account: xg.Account, chatId: number): JavaObject | null {
  try {
    const mc = MessagesController.callStatic('getInstance', hostAccount(account))
    return mc.call('getChat', chatId)
  } catch {
    return null
  }
}

function chatTitle(hostChat: JavaObject | null, dialogId: number): string {
  try {
    const title = hostChat?.getField('title')
    if (typeof title === 'string' && title !== '') return title
  } catch {
  }
  void dialogId
  return t('noChatTitle')
}

function isGroupChat(hostChat: JavaObject | null): boolean {
  if (hostChat === null) return false
  try {
    if (hostChat.getField('left') === true || hostChat.getField('kicked') === true || hostChat.getField('deactivated') === true) return false
    if (ChatObject.callStatic('isChannel', hostChat) === true) return hostChat.getField('megagroup') === true
    return true
  } catch {
    return false
  }
}

function canSetOwnTag(hostChat: JavaObject | null): boolean {
  if (hostChat === null) return false
  try {
    if (ChatObject.callStatic('canManageMyTag', hostChat) === true) return true
  } catch {
  }
  try {
    const rights = hostChat.getField('admin_rights')
    return rights !== null && rights !== undefined && Number(rights.getField('flags')) !== 0
  } catch {
    return false
  }
}

type SendResult = { ok: boolean; error: string }

// defineClass builds and loads a fresh DEX classloader on every call, and "Apply to all groups"
// sends up to 60 rank requests at 350ms spacing - so the callback class is defined once at module
// scope and per-request state travels through a slot (the emoji-downloader pattern)
const rankSlots: Array<{
  me: JavaObject
  mc: JavaObject
  dialogId: number
  rank: string
  done: (result: SendResult) => void
} | null> = []

const RankCallback = xg.jvm.defineClass({
  interfaces: [RequestDelegate],
  fields: { slotIndex: 'int' },
  methods: {
    run(_self: JavaObject, response: unknown, error: unknown) {
      const slotIndex = Number(_self.getField('slotIndex'))
      const slot = rankSlots[slotIndex]
      rankSlots[slotIndex] = null
      if (slot === undefined || slot === null) return
      try {
        const errorText = error === null || error === undefined ? '' : String((error as JavaObject).getField('text'))
        if (errorText === '' && response !== null && response !== undefined) {
          try {
            const userId = Number(slot.me.getField('id'))
            slot.mc.call('updateRank', -slot.dialogId, userId, slot.rank)
          } catch {
          }
          slot.done({ ok: true, error: '' })
        } else {
          slot.done({ ok: false, error: errorText === '' ? 'empty response' : errorText })
        }
      } catch (bridgeError) {
        slot.done({ ok: false, error: String(bridgeError) })
      }
    },
  },
})

function sendSetRank(account: xg.Account, dialogId: number, rank: string): Promise<SendResult> {
  return new Promise(resolve => {
    let settled = false
    const done = (result: SendResult) => {
      if (!settled) {
        settled = true
        resolve(result)
      }
    }
    try {
      const acc = hostAccount(account)
      const mc = MessagesController.callStatic('getInstance', acc)
      const me = UserConfig.callStatic('getInstance', acc).call('getCurrentUser')
      if (me === null) {
        done({ ok: false, error: 'no current user' })
        return
      }
      const request = new RankRequest()
      request.setField('peer', mc.call('getInputPeer', dialogId))
      request.setField('participant', MessagesController.callStatic('getInputPeer', me))
      request.setField('rank', rank)
      const callback = new RankCallback()
      callback.setField('slotIndex', rankSlots.length)
      rankSlots.push({ me, mc, dialogId, rank, done })
      const cm = ConnectionsManager.callStatic('getInstance', acc)
      cm.call('sendRequest', request, callback)
    } catch (error) {
      done({ ok: false, error: String(error) })
    }
  })
}

// ── chat enumeration ────────────────────────────────────────────────────────

type GroupRow = { dialogId: number; chatId: number; title: string; canTag: boolean }

async function listGroups(account: xg.Account): Promise<GroupRow[]> {
  const rows: GroupRow[] = []
  try {
    for await (const dialog of account.iterDialogs({ limit: 300 })) {
      const peer = (dialog as { peer?: { _?: string; channel_id?: number; chat_id?: number } }).peer
      if (peer === undefined || peer === null) continue
      if (peer._ !== 'peerChannel' && peer._ !== 'peerChat') continue
      const chatId = peer._ === 'peerChannel' ? Number(peer.channel_id) : Number(peer.chat_id)
      if (!Number.isFinite(chatId) || chatId === 0) continue
      const dialogId = -chatId
      const hostChat = hostChatById(account, chatId)
      if (!isGroupChat(hostChat)) continue
      rows.push({
        dialogId,
        chatId,
        title: chatTitle(hostChat, dialogId),
        canTag: canSetOwnTag(hostChat),
      })
      if (rows.length >= 60) break
    }
  } catch {
  }
  return rows
}

function hostChatById(account: xg.Account, chatId: number): JavaObject | null {
  return hostChat(account, chatId)
}

const cachedGroups = new Map<number, GroupRow[]>()

// ── apply logic ─────────────────────────────────────────────────────────────

function trimTag(tag: string): string {
  return tag.trim().slice(0, MAX_TAG_LEN)
}

async function applyToChat(account: xg.Account, dialogId: number, chatId: number, tag: string, silent: boolean): Promise<'ok' | 'noPerm' | 'fail'> {
  const hostChat = hostChatById(account, chatId)
  if (!isGroupChat(hostChat)) return 'fail'
  const title = chatTitle(hostChat, dialogId)
  if (!canSetOwnTag(hostChat)) {
    if (!silent) void xg.ui.bulletin({ text: t('fail').replace('{chat}', title).replace('{e}', 'no permission'), icon: xg.icons.animation('error') })
    return 'noPerm'
  }
  const result = await sendSetRank(account, dialogId, tag)
  if (result.ok) {
    rememberApplied(account, dialogId, tag)
    if (!silent) void xg.ui.bulletin({ text: t('ok').replace('{tag}', tag).replace('{chat}', title), icon: xg.icons.animation('success') })
    return 'ok'
  }
  forgetApplied(account, dialogId)
  if (!silent) void xg.ui.bulletin({ text: t('fail').replace('{chat}', title).replace('{e}', result.error), icon: xg.icons.animation('error') })
  return 'fail'
}

async function bulkApply(account: xg.Account): Promise<void> {
  const tag = trimTag(getTag(account))
  if (tag === '') return
  void xg.ui.bulletin({ text: t('applying'), icon: xg.icons.animation('loading') })
  const exceptions = exceptionsOf(account)
  const groups = await listGroups(account)
  let ok = 0
  let noPerm = 0
  let fail = 0
  for (const group of groups) {
    if (exceptions.has(String(group.dialogId))) continue
    const applied = appliedOf(account)[String(group.dialogId)]
    if (applied === tag) continue
    const outcome = await applyToChat(account, group.dialogId, group.chatId, tag, true)
    if (outcome === 'ok') ok++
    else if (outcome === 'noPerm') noPerm++
    else fail++
    await new Promise<void>(resolve => setTimeout(() => resolve(), 350))
  }
  void xg.ui.bulletin({
    text: t('appliedSummary').replace('{tag}', tag).replace('{ok}', String(ok)).replace('{noPerm}', String(noPerm)).replace('{fail}', String(fail)),
    icon: xg.icons.animation('success'),
  })
}

// ── auto apply on join ──────────────────────────────────────────────────────

const pendingJoins = new Set<number>()

xg.interceptRpc(['channels.joinChannel', 'messages.importChatInvite'], async (ctx, next) => {
  const result = await next()
  if (!autoOn(ctx.account)) return result
  const tag = trimTag(getTag(ctx.account))
  if (tag === '') return result
  try {
    const updates = result as { chats?: Array<{ id?: number }> } | null
    const chats = updates?.chats
    if (!Array.isArray(chats) || chats.length === 0) return result
    const chatId = Number(chats[0].id)
    if (!Number.isFinite(chatId) || chatId === 0) return result
    const dialogId = -chatId
    if (pendingJoins.has(dialogId)) return result
    pendingJoins.add(dialogId)
    setTimeout(() => {
      void (async () => {
        try {
          const exceptions = exceptionsOf(ctx.account)
          if (!exceptions.has(String(dialogId))) {
            await applyToChat(ctx.account, dialogId, chatId, tag, true)
          }
        } finally {
          pendingJoins.delete(dialogId)
        }
      })()
    }, 3000)
  } catch {
  }
  return result
})

// ── settings ────────────────────────────────────────────────────────────────

function promptTag(title: string, current: string, hint: string): Promise<string | null> {
  return xg.ui.prompt({ title, hint, value: current })
}

const page = xg.ui.settingsPage({
  title: 'Group Auto Tag',
  items: () => {
    const account = xg.accounts().find(a => a.isCurrent()) ?? xg.accounts()[0]
    const tag = getTag(account)
    const exceptionCount = exceptionsOf(account).size
    const items: xg.UIElement[] = [
      xg.ui.header(t('defaultTag')),
      xg.ui.button({
        id: 'tag',
        text: t('defaultTag'),
        subtitle: tag === '' ? t('noTag') : tag,
        icon: xg.icons.common('edit'),
        onClick: () => {
          void (async () => {
            const value = await promptTag(t('defaultTag'), tag, t('tagHint'))
            if (value === null) return
            if (value.trim().length > MAX_TAG_LEN) {
              void xg.ui.bulletin({ text: t('tagTooLong'), icon: xg.icons.animation('error') })
              return
            }
            localStorage.setItem(accKey(SET_TAG, account), value.trim())
            void xg.ui.bulletin({ text: t('tagSaved'), icon: xg.icons.animation('success') })
            page.invalidate()
          })()
        },
      }),
      xg.ui.check({
        id: 'auto',
        text: t('autoSwitch'),
        icon: xg.icons.common('refresh'),
        checked: autoOn(account),
        onChange: checked => {
          localStorage.setItem(accKey(SET_AUTO, account), checked ? '1' : '0')
        },
      }),
      xg.ui.button({
        id: 'apply-all',
        text: t('applyAll'),
        subtitle: t('applyAllSub'),
        icon: xg.icons.common('forward'),
        onClick: () => {
          void bulkApply(account)
        },
      }),
      xg.ui.header(t('manageGroups')),
      xg.ui.button({
        id: 'manage',
        text: t('manageGroups'),
        subtitle: t('manageGroupsSub'),
        icon: xg.icons.common('group'),
        onClick: () => {
          void openManager(account)
        },
      }),
      xg.ui.button({
        id: 'exceptions',
        text: t('exceptions'),
        subtitle: t('exceptionsValue').replace('{n}', String(exceptionCount)),
        icon: xg.icons.common('more'),
        onClick: () => {
          void openManager(account)
        },
      }),
    ]
    return items
  },
})

void xg.registerSettings(page)

function openManager(account: xg.Account): void {
  const manager = xg.ui.settingsPage({
    title: t('manageGroups'),
    transient: true,
    items: () => {
      const items: xg.UIElement[] = [
        xg.ui.separator(t('manageGroupsSub')),
      ]
      const groups = cachedGroups.get(account.id) ?? []
      const exceptions = exceptionsOf(account)
      const applied = appliedOf(account)
      for (const group of groups) {
        const isExcluded = exceptions.has(String(group.dialogId))
        const appliedTag = applied[String(group.dialogId)]
        items.push(xg.ui.button({
          id: `g${group.dialogId}`,
          text: group.title,
          subtitle: isExcluded
            ? `⛔ ${t('exceptions')}`
            : appliedTag !== undefined
              ? `✓ ${appliedTag}`
              : group.canTag ? undefined : t('fail').replace('{chat}', '').replace('{e}', 'no permission'),
          icon: xg.icons.common(group.canTag ? 'group' : 'mute'),
          onClick: () => {
            void (async () => {
              const value = await promptTag(group.title, appliedTag ?? '', t('tagHint'))
              if (value === null) return
              const trimmed = trimTag(value)
              if (trimmed === '') {
                const outcome = await applyToChat(account, group.dialogId, group.chatId, '', false)
                if (outcome === 'ok') void xg.ui.bulletin({ text: t('cleared').replace('{chat}', group.title), icon: xg.icons.animation('success') })
              } else {
                await applyToChat(account, group.dialogId, group.chatId, trimmed, false)
              }
              manager.invalidate()
            })()
          },
          onSecondaryClick: () => {
            const set = exceptionsOf(account)
            if (isExcluded) {
              set.delete(String(group.dialogId))
              void xg.ui.bulletin({ text: t('excludedOff'), icon: xg.icons.animation('info') })
            } else {
              set.add(String(group.dialogId))
              void xg.ui.bulletin({ text: t('excludedOn'), icon: xg.icons.animation('info') })
            }
            const map: Record<string, string> = {}
            for (const key of set) map[key] = '1'
            saveJsonMap(account, SET_EXC, map)
            manager.invalidate()
          },
        }))
      }
      if (groups.length === 0) items.push(xg.ui.separator(t('noTag')))
      return items
    },
  })
  void (async () => {
    cachedGroups.set(account.id, await listGroups(account))
    xg.ui.openPage(manager)
  })()
}
