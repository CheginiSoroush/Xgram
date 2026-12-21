// Emoji Downloader — port of the exteraGram plugin "emoji_downloader" (@PESSDES_Plugins v1.1).
// Adds "Download" and "Copy ID" to the emoji/sticker preview menu (long-press menu in the
// emoji panel), so a single emoji or sticker can be saved to the device or its ID copied.
// Audit (porting guide §1.2): the original is pure JVM hooking — no network, no exec, no
// self-update. The packit index flags it "closed_source" but the .plugin file ships full
// readable Python source; the flag is a false positive.
// Port notes: the download path is the original's — FileLoader.getPathToAttach first, then
// MediaController.saveFile into the right gallery folder (video/static sticker/gif/tgs
// routing preserved), with a FileLoader.loadFile fallback + bulletin when the file is not
// on the device yet. Java dynamic proxies become xg.jvm.defineClass listeners; the
// original's stock-locale bulletins become the port's en/ru/fa strings.
// Class/field names are verified against stock Telegram sources (ContentPreviewViewer$1,
// popupWindow/popupLayout/currentDocument/resourcesProvider, dismissPopupWindow);
// they still need an on-device check.

import { makeT, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  download: { en: 'Download', ru: 'Скачать', fa: 'دانلود' },
  copyId: { en: 'Copy ID', ru: 'Копировать ID', fa: 'کپی شناسه' },
  idCopied: { en: 'ID copied', ru: 'ID скопирован', fa: 'شناسه کپی شد' },
  savedDownloads: { en: 'Saved to Downloads', ru: 'Сохранено в загрузки', fa: 'در Downloads ذخیره شد' },
  savedGallery: { en: 'Saved to gallery', ru: 'Сохранено в галерею', fa: 'در گالری ذخیره شد' },
  pleaseDownload: { en: 'Open the sticker in a chat first so it downloads, then try again', ru: 'Сначала откройте стикер в чате, чтобы он скачался, и попробуйте снова', fa: 'اول استیکر را در یک چت باز کنید تا دانلود شود، بعد دوباره امتحان کنید' },
  unknownError: { en: 'Could not save the file', ru: 'Не удалось сохранить файл', fa: 'ذخیرهٔ فایل ممکن نشد' },
}

const t = makeT(STRINGS)

const PreviewRunnable = xg.jvm.cls('org.telegram.ui.ContentPreviewViewer$1')
const ActionBarMenuItem = xg.jvm.cls('org.telegram.ui.ActionBar.ActionBarMenuItem')
const MediaController = xg.jvm.cls('org.telegram.messenger.MediaController')
const MessageObject = xg.jvm.cls('org.telegram.messenger.MessageObject')
const FileLoader = xg.jvm.cls('org.telegram.messenger.FileLoader')
const AndroidUtilities = xg.jvm.cls('org.telegram.messenger.AndroidUtilities')
const UtilitiesCallback = xg.jvm.cls('org.telegram.messenger.Utilities$Callback')
const OnClickListener = xg.jvm.cls('android.view.View$OnClickListener')

const DIRECTORY_PICTURES = 0
const DIRECTORY_VIDEO = 1
const DIRECTORY_DOWNLOADS = 2

// One listener class; the action it runs is captured per instance through an int index into
// `actions` (a shared module variable here would be overwritten by the second menu item and
// both rows would run the copy-id action).
const actions: Array<() => void> = []

const ClickListener = xg.jvm.defineClass({
  interfaces: [OnClickListener],
  fields: { actionIndex: 'int' },
  methods: {
    onClick: {
      params: ['android.view.View'],
      returns: 'void',
      body(self) {
        const action = actions[Number(self.getField('actionIndex'))]
        if (action !== undefined) action()
      },
    },
  },
})

const SaveCallback = xg.jvm.defineClass({
  interfaces: [UtilitiesCallback],
  methods: {
    run: {
      params: ['java.lang.Object'],
      returns: 'void',
      body() {
        void xg.ui.bulletin({ text: lastSavedText, icon: xg.icons.common('download') }).catch(() => {})
      },
    },
  },
})

let lastSavedText = ''

function bulletin(text: string, kind: 'success' | 'error' = 'success'): void {
  void xg.ui.bulletin({ text, icon: xg.icons.animation(kind) }).catch(() => {})
}

function iconId(viewer: JavaObject, name: string): number {
  try {
    const context = viewer.call('getContext')
    const resources = context.call('getResources')
    const pkg = context.call('getPackageName')
    return resources.call('getIdentifier', name, 'drawable', pkg) as number
  } catch {
    return 0
  }
}

function dismissPopup(viewer: JavaObject): void {
  try {
    viewer.call('dismissPopupWindow')
  } catch {
  }
}

function download(viewer: JavaObject, document: JavaObject): void {
  try {
    const loader = FileLoader.callStatic('getInstance')
    const path = loader.call('getPathToAttach', document, true)
    const isVideo = MessageObject.callStatic('isVideoSticker', document) as boolean
    const isPhoto = MessageObject.callStatic('isStaticStickerDocument', document) as boolean
    const isGif = MessageObject.callStatic('isGifDocument', document) as boolean
    const mime = document.getField('mime_type')
    const isTgs = mime === 'application/x-tgsticker'

    const fileType = isTgs ? DIRECTORY_DOWNLOADS
      : isVideo || isGif ? DIRECTORY_VIDEO
      : isPhoto ? DIRECTORY_PICTURES
      : DIRECTORY_DOWNLOADS

    const exists = path !== null && path.call('exists')
    if (exists) {
      const filePath = path.call('toString') as string
      const fileName = path.call('getName') as string
      const fragment = xg.android.getCurrentFragment()
      const context = fragment !== null ? fragment.call('getParentActivity') : viewer.call('getContext')
      lastSavedText = fileType === DIRECTORY_DOWNLOADS ? t('savedDownloads') : t('savedGallery')
      const callback = new SaveCallback()
      MediaController.callStatic('saveFile', filePath, context, fileType, fileName, mime, callback, false)
    } else {
      loader.call('loadFile', document, document, 1, 0)
      bulletin(t('pleaseDownload'), 'error')
    }
  } catch (error) {
    console.warn('emoji-downloader: download failed', error)
    bulletin(t('unknownError'), 'error')
  } finally {
    dismissPopup(viewer)
  }
}

function copyId(viewer: JavaObject, document: JavaObject): void {
  try {
    AndroidUtilities.callStatic('addToClipboard', String(document.getField('id')))
    bulletin(t('idCopied'))
  } catch (error) {
    console.warn('emoji-downloader: copy failed', error)
  } finally {
    dismissPopup(viewer)
  }
}

function addMenuItem(menu: JavaObject, viewer: JavaObject, document: JavaObject, title: string, iconRes: string, action: () => void): void {
  let provider: JavaObject | null = null
  try {
    provider = viewer.getField('resourcesProvider')
  } catch {
  }
  actions.push(action)
  const listener = new ClickListener()
  listener.setField('actionIndex', actions.length - 1)
  const item = ActionBarMenuItem.callStatic('addItem', menu, iconId(viewer, iconRes), title, false, provider)
  item.call('setOnClickListener', listener)
}

// The anonymous Runnable ContentPreviewViewer posts to show the long-press menu; running
// after it means the menu layout exists and can take two more rows.
xg.xposed.hookMethod(PreviewRunnable.getDeclaredMethod('run()V'), {
  after(ctx) {
    const viewer = ctx.thisObject !== null ? ctx.thisObject.getField('this$0') : null
    if (viewer === null) return

    let menu: JavaObject | null = null
    try {
      const popupWindow = viewer.getField('popupWindow')
      if (popupWindow !== null) {
        menu = popupWindow.call('getContentView')
      } else {
        menu = viewer.getField('popupLayout')
      }
    } catch {
    }
    let document: JavaObject | null = null
    try {
      document = viewer.getField('currentDocument')
    } catch {
    }
    if (menu === null || document === null) return

    try {
      addMenuItem(menu, viewer, document, t('download'), 'msg_download', () => download(viewer, document))
      addMenuItem(menu, viewer, document, t('copyId'), 'msg_copy', () => copyId(viewer, document))
    } catch (error) {
      console.warn('emoji-downloader: menu add failed', error)
    }
  },
})

// --- settings: a short explanation page; nothing to configure ---

const page = xg.ui.settingsPage({
  title: 'Emoji Downloader',
  items: () => [
    xg.ui.separator('Long-press an emoji or sticker to find Download and Copy ID in its menu'),
    xg.ui.separator('Videos and gifs go to the gallery, tgs files to Downloads'),
  ],
})

xg.registerSettings(page)

console.log('emoji-downloader ready')
