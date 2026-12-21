// Delete From Gallery — port of the exteraGram plugin "delete_from_gallery" (@itNotMax/@MaxExteraPlugins).
// Adds "Delete from device" and "Send and delete" to the attachment picker's selected-items menu,
// so the photos/videos you picked can be removed from the device gallery.
// The original's "AuthorChannelHelper" — the subscribe-to-channel nag with its remote links.json
// fetch and is_subscribed checks — was removed per the porting audit: it is unrelated to the
// feature. The deletion path is the original's: MediaStore.createDeleteRequest on Android 11+,
// direct ContentResolver.delete with a file fallback below that, plus the onActivityResult hook
// to confirm and clean the app's album cache.
// Class/field/method names are verified against the stock Telegram sources
// (ChatAttachAlert, ChatAttachAlertPhotoLayout, ActionBarMenuItem, MediaController.PhotoEntry);
// they still need an on-device check against the Xgram build.

import { makeT, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  title: { en: 'Delete From Gallery', ru: 'Удалить из галереи', fa: 'حذف از گالری' },
  deleteFromDevice: { en: 'Delete from device', ru: 'Удалить с устройства', fa: 'حذف از دستگاه' },
  sendAndDelete: { en: 'Send and delete', ru: 'Отправить и удалить', fa: 'ارسال و حذف' },
  noMedia: { en: 'No media selected', ru: 'Медиа не выбраны', fa: 'مدیایی انتخاب نشده' },
  noValid: { en: 'No media can be deleted', ru: 'Нет подходящих медиа для удаления', fa: 'مدیایی برای حذف پیدا نشد' },
  confirm: { en: 'Confirm the deletion in the system dialog', ru: 'Подтвердите удаление в системном окне', fa: 'حذف را در پنجرهٔ سیستمی تأیید کنید' },
  deleted: { en: 'Deleted from device: {n}', ru: 'Удалено с устройства: {n}', fa: 'از دستگاه حذف شد: {n}' },
  failed: { en: 'Could not delete the files', ru: 'Не удалось удалить файлы', fa: 'حذف فایل‌ها ممکن نشد' },
  failedSend: { en: 'Could not send the media', ru: 'Не удалось отправить медиа', fa: 'ارسال مدیا ممکن نشد' },
  noActivity: { en: 'Could not open the system dialog', ru: 'Не удалось открыть системное окно', fa: 'باز کردن پنجرهٔ سیستمی ممکن نشد' },
}

const t = makeT(STRINGS)

const DELETE_ID = 101 // the stock picker menu uses ids 3..9; 101/102 stay clear of it
const SEND_ID = 102
const REQUEST_CODE = 9310

const PhotoLayout = xg.jvm.cls('org.telegram.ui.Components.ChatAttachAlertPhotoLayout')
const SendMessagesHelper = xg.jvm.cls('org.telegram.messenger.SendMessagesHelper')
const RDrawable = xg.jvm.cls('org.telegram.messenger.R$drawable')
const Images = xg.jvm.cls('android.provider.MediaStore$Images$Media')
const Video = xg.jvm.cls('android.provider.MediaStore$Video$Media')
const MediaStore = xg.jvm.cls('android.provider.MediaStore')
const ContentUris = xg.jvm.cls('android.content.ContentUris')
const JArrayList = xg.jvm.cls('java.util.ArrayList')
const JFile = xg.jvm.cls('java.io.File')
const BuildVersion = xg.jvm.cls('android.os.Build$VERSION')
const ApplicationLoader = xg.jvm.cls('org.telegram.messenger.ApplicationLoader')
const LaunchActivity = xg.jvm.cls('org.telegram.ui.LaunchActivity')
const Activity = xg.jvm.cls('android.app.Activity')
const ContentResolver = xg.jvm.cls('android.content.ContentResolver')

const MSG_DELETE_ICON = RDrawable.getStaticField('msg_delete') as number
const START_ISR = Activity.getDeclaredMethod('startIntentSenderForResult(Landroid/content/IntentSender;ILandroid/content/Intent;III)V')
const RESOLVER_DELETE = ContentResolver.getDeclaredMethod('delete(Landroid/net/Uri;Ljava/lang/String;[Ljava/lang/String;)I')

let lastAction = 0

function bulletin(text: string, kind: 'success' | 'error' | 'info' = 'info'): void {
  void xg.ui.bulletin({ text, icon: xg.icons.animation(kind) }).catch(() => {})
}

function findActivity(alert: JavaObject | null): JavaObject | null {
  try {
    if (alert !== null) {
      const fragment = alert.getField('baseFragment')
      if (fragment !== null) {
        const activity = fragment.call('getParentActivity')
        if (activity !== null) return activity
      }
    }
  } catch {
  }
  try {
    const current = xg.android.getCurrentActivity()
    if (current !== null) return current
  } catch {
  }
  return null
}

// Remove the just-deleted entries from the app's in-memory gallery album cache (guarded:
// the field exists on some forks only).
function cleanAlbumCache(entries: JavaObject[]): void {
  try {
    const albums = xg.jvm.cls('org.telegram.messenger.MediaController').getStaticField('allMediaAlbums')
    if (albums === null) return
    const ids = new Set<number>()
    for (const entry of entries) {
      const id = entry.getField('imageId')
      if (typeof id === 'number') ids.add(id)
    }
    const size = albums.call('size') as number
    for (let i = size - 1; i >= 0; i--) {
      const album = albums.call('get', i)
      const photos = album?.getField('photos')
      if (photos === null || photos === undefined) continue
      const count = photos.call('size') as number
      for (let j = count - 1; j >= 0; j--) {
        const photo = photos.call('get', j)
        const id = photo?.getField('imageId')
        if (typeof id === 'number' && ids.has(id)) photos.call('remove', j)
      }
    }
  } catch {
  }
}

interface Pending {
  entries: JavaObject[]
}

let pending: Pending | null = null

// The actual deletion; runs on the plugin thread via setTimeout, or inline on Android 11+.
function deleteMedia(activity: JavaObject | null, uris: JavaObject, entries: JavaObject[]): void {
  const sdk = BuildVersion.getStaticField('SDK_INT') as number
  try {
    const resolver = ApplicationLoader.getStaticField('applicationContext').call('getContentResolver')
    if (sdk >= 30) {
      const pi = MediaStore.callStatic('createDeleteRequest', resolver, uris)
      const sender = pi.call('getIntentSender')
      if (activity === null) {
        bulletin(t('noActivity'), 'error')
        return
      }
      pending = { entries }
      START_ISR.invoke(activity, sender, REQUEST_CODE, null, 0, 0, 0)
      bulletin(t('confirm'))
    } else {
      let deleted = 0
      const count = uris.call('size') as number
      for (let i = 0; i < count; i++) {
        const uri = uris.call('get', i)
        try {
          if ((RESOLVER_DELETE.invoke(resolver, uri, null, null) as number) > 0) {
            deleted++
            continue
          }
        } catch {
        }
        // ContentResolver failed: try the file path directly.
        const entry = entries[i]
        if (entry !== undefined) {
          const path = entry.getField('path')
          if (typeof path === 'string' && path !== '') {
            const file = new JFile(path)
            if (file.call('exists') && file.call('delete')) deleted++
          }
        }
      }
      if (deleted > 0) {
        cleanAlbumCache(entries)
        bulletin(t('deleted').replace('{n}', String(deleted)), 'success')
      } else {
        bulletin(t('failed'), 'error')
      }
    }
  } catch (error) {
    console.warn('delete-from-gallery: delete failed', error)
    bulletin(t('failed'), 'error')
  }
}

// "send and delete" used to delete after a fixed timer, which races the upload — a large
// video on a slow network lost its source file mid-send. Poll the stock per-dialog
// upload/send state (SendMessagesHelper.isUploadingMessageIdDialog / isSendingMessageIdDialog,
// both public in the pinned upstream) via the picker's ChatActivity, and delete only once the
// dialog has nothing in flight. If the state cannot be read, fall back to the old timer.
const DELETE_AFTER_SEND_MAX_POLLS = 30

function scheduleDeleteAfterSend(activity: JavaObject | null, uris: JavaObject, valid: JavaObject[], initialDelay: number): void {
  const pollState = (): boolean | null => {
    try {
      const dialogId = activity?.call('getDialogId')
      if (typeof dialogId !== 'number') return null
      const helper = SendMessagesHelper.callStatic('getInstance')
      const uploading = Number(helper.call('isUploadingMessageIdDialog', dialogId)) > 0
      const sending = Number(helper.call('isSendingMessageIdDialog', dialogId)) > 0
      return uploading || sending
    } catch {
      return null
    }
  }
  let polls = 0
  const tick = (delay: number): void => {
    setTimeout(() => {
      const busy = pollState()
      if (busy === true && polls < DELETE_AFTER_SEND_MAX_POLLS) {
        polls++
        tick(2000)
        return
      }
      try {
        deleteMedia(activity, uris, valid)
      } catch (error) {
        console.warn('delete-from-gallery: delayed delete failed', error)
      }
    }, delay)
  }
  tick(initialDelay)
}

function performAction(layout: JavaObject, alert: JavaObject, sendFirst: boolean): void {
  const now = Date.now()
  if (now - lastAction < 800) return
  lastAction = now

  let entries: JavaObject[] = []
  try {
    const selected = PhotoLayout.getStaticField('selectedPhotos')
    const iterator = selected.call('values').call('iterator')
    while (iterator.call('hasNext')) {
      entries.push(iterator.call('next'))
    }
  } catch (error) {
    console.warn('delete-from-gallery: read selection failed', error)
  }
  if (entries.length === 0) {
    bulletin(t('noMedia'), 'error')
    return
  }

  const uris = new JArrayList()
  const valid: JavaObject[] = []
  for (const entry of entries) {
    const imageId = entry.getField('imageId')
    const isVideo = entry.getField('isVideo')
    if (typeof imageId !== 'number' || imageId <= 0) continue
    const base = isVideo ? Video.getStaticField('EXTERNAL_CONTENT_URI') : Images.getStaticField('EXTERNAL_CONTENT_URI')
    uris.call('add', ContentUris.callStatic('withAppendedId', base, imageId))
    valid.push(entry)
  }
  if (valid.length === 0) {
    bulletin(t('noValid'), 'error')
    return
  }

  const activity = findActivity(alert)

  if (sendFirst) {
    let sent = false
    try {
      const writeButton = alert.getField('writeButton')
      if (writeButton !== null) {
        writeButton.call('performClick')
        sent = true
      }
    } catch {
    }
    if (!sent) {
      try {
        alert.call('onWriteButtonPressed')
        sent = true
      } catch {
      }
    }
    if (!sent) {
      bulletin(t('failedSend'), 'error')
      return
    }
    const hasVideo = valid.some(entry => entry.getField('isVideo'))
    const delay = hasVideo ? 4500 : 2500
    scheduleDeleteAfterSend(activity, uris, valid, delay)
  } else {
    try {
      layout.call('clearSelectedPhotos')
      alert.call('updateCountButton', 0)
    } catch {
    }
    setTimeout(() => {
      try {
        deleteMedia(activity, uris, valid)
      } catch (error) {
        console.warn('delete-from-gallery: delete failed', error)
      }
    }, 0)
  }
}

// --- hooks ---

// Once the user selects at least one item, add our two rows to the "..." menu.
xg.xposed.hookMethod(PhotoLayout.getDeclaredMethod('onSelectedItemsCountChanged(I)V'), {
  after(ctx) {
    const count = ctx.args[0]
    if (typeof count !== 'number' || count <= 0) return
    const layout = ctx.thisObject
    if (layout === null) return
    const alert = layout.getField('parentAlert')
    if (alert === null) return
    const menu = alert.getField('selectedMenuItem')
    if (menu === null) return
    try {
      if (menu.call('hasSubItem', DELETE_ID) || menu.call('hasSubItem', SEND_ID)) return
      menu.call('addSubItem', DELETE_ID, MSG_DELETE_ICON, t('deleteFromDevice'))
      menu.call('addSubItem', SEND_ID, MSG_DELETE_ICON, t('sendAndDelete'))
    } catch (error) {
      console.warn('delete-from-gallery: menu add failed', error)
    }
  },
})

// Route the two new ids to our action.
xg.xposed.hookMethod(PhotoLayout.getDeclaredMethod('onMenuItemClick(I)V'), {
  before(ctx) {
    const id = ctx.args[0]
    if (id !== DELETE_ID && id !== SEND_ID) return
    const layout = ctx.thisObject
    if (layout === null) return
    const alert = layout.getField('parentAlert')
    ctx.setReturnValue(null)
    performAction(layout, alert, id === SEND_ID)
  },
})

// After the system confirm dialog is accepted: clean the album cache and report.
xg.xposed.hookAllOverloads(LaunchActivity, 'onActivityResult', {
  after(ctx) {
    const requestCode = ctx.args[0]
    const resultCode = ctx.args[1]
    if (requestCode !== REQUEST_CODE || resultCode !== -1) return
    const done = pending
    pending = null
    if (done !== null) cleanAlbumCache(done.entries)
    bulletin(t('deleted').replace('{n}', String(done?.entries.length ?? 0)), 'success')
  },
})

// --- settings: a short explanation page; no configuration needed ---

const page = xg.ui.settingsPage({
  title: t('title'),
  items: () => [
    xg.ui.separator(t('deleteFromDevice')),
    xg.ui.separator(t('sendAndDelete')),
  ],
})

xg.registerSettings(page)

console.log('delete-from-gallery ready')
