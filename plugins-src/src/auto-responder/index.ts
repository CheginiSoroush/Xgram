import { loadJson, makeT, saveJson, type Strings } from '../shared/util'

const STRINGS: Strings = {
  settingsTitle: { en: 'Auto Responder', fa: 'پاسخ‌گوی خودکار' },
  general: { en: 'General', fa: 'عمومی' },
  enabled: { en: 'Auto reply enabled', fa: 'پاسخ خودکار فعال' },
  enabledInfo: {
    en: 'Works only while the app runs. Telegram service messages and bots never get replies.',
    fa: 'فقط زمانی که اپ اجراست کار می‌کند. پیام‌های سرویس تلگرام و ربات‌ها هرگز پاسخ نمی‌گیرند.',
  },
  rules: { en: 'Rules', fa: 'قوانین' },
  addRule: { en: 'Add rule', fa: 'افزودن قانون' },
  noRules: { en: 'No rules yet. Add one to start.', fa: 'هنوز قانونی ندارید. یکی بسازید.' },
  ruleName: { en: 'Rule name', fa: 'نام قانون' },
  ruleNameHint: { en: 'Away mode', fa: 'حالت دور هستم' },
  keywords: { en: 'Keywords (comma separated)', fa: 'کلیدواژه‌ها (با کاما)' },
  keywordsHint: { en: 'Leave empty to reply to every message', fa: 'برای پاسخ به همه پیام‌ها خالی بگذارید' },
  reply: { en: 'Reply text', fa: 'متن پاسخ' },
  replyHint: { en: 'Hi! I am busy right now, I will get back soon.', fa: 'سلام! الان سرم شلوغ است، بعداً جواب می‌دهم.' },
  cooldown: { en: 'Cooldown per chat (minutes)', fa: 'فاصله زمانی هر چت (دقیقه)' },
  cooldownHint: { en: '10', fa: '۱۰' },
  scope: { en: 'Applies to', fa: 'شامل' },
  scopeAll: { en: 'All chats', fa: 'همه چت‌ها' },
  scopePrivate: { en: 'Private chats only', fa: 'فقط چت‌های خصوصی' },
  scopeGroups: { en: 'Groups only', fa: 'فقط گروه‌ها' },
  scopeChannels: { en: 'Channels only', fa: 'فقط کانال‌ها' },
  ruleMenuEdit: { en: 'Edit reply text', fa: 'ویرایش متن پاسخ' },
  ruleMenuToggle: { en: 'Enable / disable', fa: 'فعال/غیرفعال' },
  ruleMenuDelete: { en: 'Delete rule', fa: 'حذف قانون' },
  deleteConfirm: { en: 'Delete this rule?', fa: 'این قانون حذف شود؟' },
  deleted: { en: 'Rule deleted', fa: 'قانون حذف شد' },
  cancel: { en: 'Cancel', fa: 'لغو' },
  offTag: { en: 'off', fa: 'خاموش' },
  onTag: { en: 'on', fa: 'روشن' },
  anyKeyword: { en: 'any message', fa: 'هر پیامی' },
  cooldownSet: { en: 'cooldown %d min', fa: 'فاصله %d دقیقه' },
  invalidInput: { en: 'The reply text cannot be empty', fa: 'متن پاسخ نمی‌تواند خالی باشد' },
}

const t = makeT(STRINGS)

interface Rule {
  id: string
  enabled: boolean
  name: string
  keywords: string
  reply: string
  cooldownMin: number
  scope: number // 0 all, 1 private, 2 groups, 3 channels-i-admin
}

interface Cooldowns {
  [dialogId: string]: number
}

const SET_ENABLED = 'enabled'
const SET_RULES = 'rules'
const SET_COOLDOWNS = 'cooldowns'

function rules(): Rule[] {
  return loadJson<Rule[]>(SET_RULES, [])
}

function saveRules(list: Rule[]): void {
  saveJson(SET_RULES, list)
}

function isOn(): boolean {
  return localStorage.getItem(SET_ENABLED) !== '0'
}

const CHANNEL_MARK = 1000000000000

type ChatKind = 'user' | 'group' | 'channel' | 'unknown'

function chatKind(account: xg.Account, dialogId: number): ChatKind {
  try {
    const peer = account.getPeer(dialogId)
    if (peer !== null) {
      if (peer._ === 'user') return 'user'
      if (peer._ === 'channel') return peer.broadcast === true ? 'channel' : 'group'
      if (peer._ === 'chat') return 'group'
    }
  } catch {
  }
  // fall back to the marked id shape when the peer is not cached yet
  if (dialogId > 0) return 'user'
  if (dialogId <= -CHANNEL_MARK) return 'channel'
  if (dialogId < 0) return 'group'
  return 'unknown'
}

function scopeMatches(rule: Rule, account: xg.Account, dialogId: number): boolean {
  if (rule.scope === 0) return true
  const kind = chatKind(account, dialogId)
  if (rule.scope === 1) return kind === 'user'
  if (rule.scope === 2) return kind === 'group'
  if (rule.scope === 3) return kind === 'channel'
  return false
}

function keywordMatches(rule: Rule, text: string): boolean {
  const keywords = rule.keywords.split(',').map(word => word.trim().toLowerCase()).filter(word => word !== '')
  if (keywords.length === 0) return true
  const lower = text.toLowerCase()
  return keywords.some(word => lower.includes(word))
}

xg.onNewMessage(async (message, account) => {
  if (!isOn()) return
  if (message.out || message.isService) return
  const dialogId = message.dialogId
  if (dialogId === null) return
  if (dialogId === 777000) return

  const sender = message.senderId !== null ? account.getPeer(message.senderId) : null
  if (sender !== null && sender._ === 'user' && sender.bot === true) return

  const cooldowns = loadJson<Cooldowns>(SET_COOLDOWNS, {})
  const now = Date.now()

  for (const rule of rules()) {
    if (!rule.enabled) continue
    if (!scopeMatches(rule, account, dialogId)) continue
    if (!keywordMatches(rule, message.text)) continue
    const last = cooldowns[String(dialogId)] ?? 0
    if (now - last < rule.cooldownMin * 60 * 1000) continue
    try {
      await account.sendMessage(dialogId, rule.reply, { replyToMessageId: message.id, silent: true })
      cooldowns[String(dialogId)] = now
      saveJson(SET_COOLDOWNS, cooldowns)
      console.log('auto-responder replied in', dialogId, 'rule', rule.id)
    } catch (error) {
      console.warn('auto-responder send failed', error)
    }
    break // at most one reply per incoming message
  }
})

async function promptRule(): Promise<Rule | null> {
  const name = await xg.ui.prompt({ title: t('ruleName'), hint: t('ruleNameHint'), value: '' })
  if (name === null) return null
  const keywords = await xg.ui.prompt({ title: t('keywords'), hint: t('keywordsHint'), value: '' })
  if (keywords === null) return null
  const reply = await xg.ui.prompt({ title: t('reply'), hint: t('replyHint'), value: '' })
  if (reply === null || reply.trim() === '') {
    xg.ui.toast(t('invalidInput'))
    return null
  }
  const cooldownRaw = await xg.ui.prompt({ title: t('cooldown'), hint: t('cooldownHint'), value: '10' })
  if (cooldownRaw === null) return null
  const cooldownMin = Math.max(0, Math.min(1440, Number(cooldownRaw) || 0))
  const scope = await xg.ui.chooser({
    title: t('scope'),
    items: [t('scopeAll'), t('scopePrivate'), t('scopeGroups'), t('scopeChannels')],
  })
  if (scope === null) return null
  return {
    id: `rule-${Date.now()}`,
    enabled: true,
    name: name.trim() === '' ? t('reply') : name.trim(),
    keywords: keywords.trim(),
    reply: reply.trim(),
    cooldownMin,
    scope,
  }
}

function ruleSubtitle(rule: Rule): string {
  const keywordLabel = rule.keywords.trim() === '' ? t('anyKeyword') : rule.keywords.trim()
  const scopeLabel = [t('scopeAll'), t('scopePrivate'), t('scopeGroups'), t('scopeChannels')][rule.scope] ?? t('scopeAll')
  return `${rule.enabled ? t('onTag') : t('offTag')} · ${keywordLabel} · ${scopeLabel} · ${t('cooldownSet').replace('%d', String(rule.cooldownMin))}`
}

const page = xg.ui.settingsPage({
  title: t('settingsTitle'),
  items: () => {
    const items: xg.UIElement[] = [
      xg.ui.header(t('general')),
      xg.ui.check({
        id: 'enabled',
        text: t('enabled'),
        icon: xg.icons.common('reply'),
        checked: isOn(),
        onChange: (checked) => {
          localStorage.setItem(SET_ENABLED, checked ? '1' : '0')
        },
      }),
      xg.ui.separator(t('enabledInfo')),
      xg.ui.header(t('rules')),
    ]
    const list = rules()
    if (list.length === 0) {
      items.push(xg.ui.separator(t('noRules')))
    }
    for (const rule of list) {
      items.push(xg.ui.button({
        id: rule.id,
        text: rule.name,
        subtitle: ruleSubtitle(rule),
        icon: xg.icons.common(rule.enabled ? 'check' : 'mute'),
        onClick: async (anchor) => {
          anchor.openMenu([
            { text: t('ruleMenuEdit'), onClick: () => {
              void (async () => {
                const reply = await xg.ui.prompt({ title: t('reply'), value: rule.reply })
                if (reply === null || reply.trim() === '') return
                const next = rules().map(item => item.id === rule.id ? { ...item, reply: reply.trim() } : item)
                saveRules(next)
                page.invalidate()
              })()
            } },
            { text: t('ruleMenuToggle'), onClick: () => {
              const next = rules().map(item => item.id === rule.id ? { ...item, enabled: !item.enabled } : item)
              saveRules(next)
              page.invalidate()
            } },
            'separator',
            { text: t('ruleMenuDelete'), danger: true, onClick: () => {
              void (async () => {
                const answer = await xg.ui.dialog({
                  title: t('ruleMenuDelete'),
                  message: t('deleteConfirm'),
                  positive: t('ruleMenuDelete'),
                  negative: t('cancel'),
                })
                if (answer !== 'positive') return
                saveRules(rules().filter(item => item.id !== rule.id))
                xg.ui.toast(t('deleted'))
                page.invalidate()
              })()
            } },
          ])
        },
      }))
    }
    items.push(xg.ui.button({
      id: 'add',
      text: t('addRule'),
      icon: xg.icons.common('plus'),
      onClick: () => {
        void (async () => {
          const rule = await promptRule()
          if (rule === null) return
          saveRules([...rules(), rule])
          page.invalidate()
        })()
      },
    }))
    items.push(xg.ui.separator())
    return items
  },
})

xg.registerSettings(page)
console.log('auto-responder ready')
