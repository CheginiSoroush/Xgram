// Account Unread Badge — port of the exteraGram plugin "shareui_accountunread"
// (@shareui/@doctashare v1.0.1). Shows each account's unread (non-muted) notifications
// count as a small pill badge inside the account-switcher row.
// Audit (porting guide §1.2): the original is pure JVM hooking + local view building —
// no network, no exec, no self-update. Ported 1:1: same unread source
// (MessagesStorage.getMainUnreadCount — includes only non-muted chats), same badge style
// (bold 11sp pill, 999+ cap, accent fill), same hook point (MainTabsActivity.accountView).
// Class/field names are verified against stock Telegram sources; they still need an
// on-device check against the Xgram build.

const MainTabs = xg.jvm.cls('org.telegram.ui.MainTabsActivity')
const MessagesStorage = xg.jvm.cls('org.telegram.messenger.MessagesStorage')
const Theme = xg.jvm.cls('org.telegram.ui.ActionBar.Theme')
const AndroidUtilities = xg.jvm.cls('org.telegram.messenger.AndroidUtilities')
const TextView = xg.jvm.cls('android.widget.TextView')
const LayoutParams = xg.jvm.cls('android.widget.LinearLayout$LayoutParams')
const Typeface = xg.jvm.cls('android.graphics.Typeface')
const GradientDrawable = xg.jvm.cls('android.graphics.drawable.GradientDrawable')
const Gravity = xg.jvm.cls('android.view.Gravity')

function dp(value: number): number {
  return AndroidUtilities.callStatic('dp', value) as number
}

function getUnreadCount(account: number): number {
  try {
    const storage = MessagesStorage.callStatic('getInstance', account)
    return storage.call('getMainUnreadCount') as number
  } catch (error) {
    console.warn('account-unread-badge: getUnreadCount failed', error)
    return 0
  }
}

function addBadge(row: JavaObject, count: number): void {
  try {
    const context = row.call('getContext')
    const textColor = Theme.callStatic('getColor', Theme.getStaticField('key_dialogInputField')) as number
    const fillColor = Theme.callStatic('getColor', Theme.getStaticField('key_dialogLinkSelection')) as number

    const badge = new TextView(context)
    badge.call('setText', count < 1000 ? String(count) : '999+')
    badge.call('setTextSize', 1, 11.0)
    badge.call('setTextColor', textColor)
    badge.call('setTypeface', Typeface.getStaticField('DEFAULT_BOLD'))
    badge.call('setGravity', Gravity.getStaticField('CENTER'))
    badge.call('setMinWidth', dp(18))
    badge.call('setMinHeight', dp(18))
    badge.call('setPadding', dp(4), 0, dp(4), 0)
    badge.call('setBackground', null)

    const background = new GradientDrawable()
    background.call('setShape', GradientDrawable.getStaticField('RECTANGLE'))
    background.call('setCornerRadius', dp(9))
    background.call('setColor', fillColor)
    badge.call('setBackground', background)

    const params = new LayoutParams(-2, -2) // WRAP_CONTENT, WRAP_CONTENT
    params.setField('gravity', Gravity.getStaticField('CENTER_VERTICAL'))
    params.setField('rightMargin', dp(12))
    row.call('addView', badge, params)
  } catch (error) {
    console.warn('account-unread-badge: failed to add badge view', error)
  }
}

xg.xposed.hookAllOverloads(MainTabs, 'accountView', {
  after(ctx) {
    const account = ctx.args[0]
    const row = ctx.returnValue
    if (typeof account !== 'number' || row === null) return
    const count = getUnreadCount(account)
    if (count <= 0) return
    try {
      // post() puts the view building on the UI thread.
      row.call('post', xg.jvm.runnable(() => addBadge(row, count)))
    } catch (error) {
      console.warn('account-unread-badge: failed to schedule badge', error)
    }
  },
})

// --- settings: a short explanation page; nothing to configure ---

const page = xg.ui.settingsPage({
  title: 'Account Unread Badge',
  items: () => [
    xg.ui.separator('Shows each account\u2019s unread count as a pill in the account switcher'),
    xg.ui.separator('Muted chats are not counted; counts of 1000 and more show as 999+'),
  ],
})

xg.registerSettings(page)

console.log('account-unread-badge ready')

// (module marker: keeps this file’s scope isolated from other plugins)
export {}
