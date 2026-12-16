// Gift ID — port of the exteraGram plugin "gift_id" (@PESSDES_Plugins v1.1).
// Adds an "ID" row with a copy action to the gift info tables: the saved-gift sheet
// (StarGiftSheet.set) and the send-gift sheet (SendGiftSheet.fillItems).
// Audit (porting guide §1.2): the original is pure JVM hooking — no network, no exec,
// no self-update. The packit index flags it "closed_source" but the .plugin file ships
// full readable Python source; the flag is a false positive. The original's Russian-only
// "копировать" label is replaced by the port's en/ru/fa strings.
// Class/field names are verified against stock Telegram sources (StarGiftSheet.set,
// SendGiftSheet.fillItems, TableView, UItem.asCustom); they still need an on-device check.

import { makeT, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  idLabel: { en: 'ID', ru: 'ID', fa: 'شناسه' },
  copy: { en: 'Copy', ru: 'Копировать', fa: 'کپی' },
  copied: { en: 'Gift ID copied', ru: 'ID подарка скопирован', fa: 'شناسهٔ هدیه کپی شد' },
}

const t = makeT(STRINGS)

const StarGiftSheet = xg.jvm.cls('org.telegram.ui.Stars.StarGiftSheet')
const SendGiftSheet = xg.jvm.cls('org.telegram.ui.Gifts.SendGiftSheet')
const SavedStarGift = xg.jvm.cls('org.telegram.tgnet.tl.TL_stars$SavedStarGift')
const UniqueGift = xg.jvm.cls('org.telegram.tgnet.tl.TL_stars$TL_starGiftUnique')
const TableView = xg.jvm.cls('org.telegram.ui.Components.TableView')
const UItem = xg.jvm.cls('org.telegram.ui.Components.UItem')
const AndroidUtilities = xg.jvm.cls('org.telegram.messenger.AndroidUtilities')

function addCopyRow(table: JavaObject, id: unknown): void {
  const idText = String(id)
  const copy = xg.jvm.runnable(() => {
    try {
      AndroidUtilities.callStatic('addToClipboard', idText)
      void xg.ui.bulletin({ text: t('copied'), icon: xg.icons.common('copy') }).catch(() => {})
    } catch (error) {
      console.warn('gift-id: copy failed', error)
    }
  })
  table.call('addRow', t('idLabel'), idText, t('copy'), copy)
}

// Saved gift sheet: after set() filled the sheet, append a row to its TableView.
// Covers both set(SavedStarGift, IGiftsList) and the TL_starGiftUnique overloads
// (the original hooks both signatures with one handler).
xg.xposed.hookAllOverloads(StarGiftSheet, 'set', {
  after(ctx) {
    const arg = ctx.args[0]
    if (arg === null || arg === undefined) return
    let gift: JavaObject | null = null
    try {
      if (SavedStarGift.isInstance(arg)) {
        const inner = arg.getField('gift')
        if (inner === null || UniqueGift.isInstance(inner)) return
        gift = inner
      } else {
        gift = arg
      }
    } catch {
      return
    }
    if (gift === null) return
    try {
      const table = ctx.thisObject !== null ? ctx.thisObject.getField('tableView') : null
      if (table === null) return
      addCopyRow(table, gift.getField('id'))
    } catch (error) {
      console.warn('gift-id: saved gift row failed', error)
    }
  },
})

// Send gift sheet: prepend a TableView with the ID row to the items list before fillItems runs.
xg.xposed.hookAllOverloads(SendGiftSheet, 'fillItems', {
  before(ctx) {
    if (ctx.args.length !== 2) return
    const self = ctx.thisObject
    if (self === null) return
    let gift: JavaObject | null = null
    try {
      gift = self.getField('starGift')
    } catch {
    }
    if (gift === null) return
    try {
      const fragment = xg.android.getCurrentFragment()
      if (fragment === null) return
      const activity = fragment.call('getParentActivity')
      if (activity === null) return
      const table = new TableView(activity, null)
      addCopyRow(table, gift.getField('id'))
      ctx.args[0].call('add', UItem.callStatic('asCustom', table))
    } catch (error) {
      console.warn('gift-id: send gift row failed', error)
    }
  },
})

// --- settings: a short explanation page; nothing to configure ---

const page = xg.ui.settingsPage({
  title: 'Gift ID',
  items: () => [
    xg.ui.separator('Adds a copyable ID row to gift info and the send-gift sheet'),
  ],
})

xg.registerSettings(page)

console.log('gift-id ready')
