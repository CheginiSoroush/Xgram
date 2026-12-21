import { makeT, type Strings } from '../shared/util'

const STRINGS: Strings = {
  settingsTitle: { en: 'Media Saver', fa: 'ذخیره‌ساز رسانه' },
  about: { en: 'How it works', fa: 'روش کار' },
  aboutInfo: {
    en: 'Open a chat, tap the chat menu and pick "Save media". Photos, videos, voice notes, music and files get forwarded to your Saved Messages, keeping their original sender labels.',
    fa: 'چت را باز کنید و از منوی چت گزینه «ذخیره رسانه‌ها» را بزنید. عکس‌ها، ویدیوها، ویس‌ها، موزیک‌ها و فایل‌ها به پیام‌های ذخیره‌شده فوروارد می‌شوند و برچسب فرستنده اصلی حفظ می‌شود.',
  },
  actionText: { en: 'Save media', fa: 'ذخیره رسانه‌ها' },
  typeTitle: { en: 'What to save', fa: 'چه چیزی ذخیره شود' },
  typePhoto: { en: 'Photos', fa: 'عکس‌ها' },
  typeVideo: { en: 'Videos', fa: 'ویدیوها' },
  typeAudio: { en: 'Voice and music', fa: 'ویس و موزیک' },
  typeFiles: { en: 'Documents', fa: 'فایل‌ها' },
  typeAll: { en: 'Everything', fa: 'همه رسانه‌ها' },
  rangeTitle: { en: 'How many', fa: 'چند مورد' },
  range50: { en: 'Up to 50 items', fa: 'تا ۵۰ مورد' },
  range200: { en: 'Up to 200 items', fa: 'تا ۲۰۰ مورد' },
  range500: { en: 'Up to 500 items', fa: 'تا ۵۰۰ مورد' },
  confirmTitle: { en: 'Save to Saved Messages', fa: 'ذخیره در پیام‌های ذخیره‌شده' },
  confirmMessage: { en: 'Forward %d items to your Saved Messages?', fa: '%d مورد به پیام‌های ذخیره‌شده فوروارد شود؟' },
  save: { en: 'Save', fa: 'ذخیره' },
  cancel: { en: 'Cancel', fa: 'لغو' },
  working: { en: 'Saving… %d done', fa: 'در حال ذخیره… %d انجام شد' },
  done: { en: 'Saved %d items to Saved Messages', fa: '%d مورد ذخیره شد' },
  noneFound: { en: 'No media of that kind found here', fa: 'در این چت رسانه‌ای از این نوع پیدا نشد' },
  cancelled: { en: 'Cancelled', fa: 'لغو شد' },
  failed: { en: 'Some items failed: %d', fa: 'برخی موارد ناموفق بود: %d' },
  scanFailed: { en: 'Could not read the chat history, try again', fa: 'خواندن تاریخچهٔ چت ممکن نشد، دوباره تلاش کنید' },
  savedTag: { en: 'Saved with Media Saver', fa: 'ذخیره‌شده با ذخیره‌ساز رسانه' },
}

const t = makeT(STRINGS)

type TypeSpec = {
  mediaTypes: string[]
}

const TYPE_SPECS: Record<string, TypeSpec> = {
  photo: { mediaTypes: ['photo'] },
  video: { mediaTypes: ['video', 'roundVideo', 'gif'] },
  audio: { mediaTypes: ['voice', 'music'] },
  files: { mediaTypes: ['document'] },
  all: { mediaTypes: ['photo', 'video', 'roundVideo', 'gif', 'voice', 'music', 'document'] },
}

const TYPES = ['photo', 'video', 'audio', 'files', 'all']
const RANGES = [50, 200, 500]

async function runSave(dialogId: number, typeIndex: number, rangeIndex: number): Promise<void> {
  const account = xg.account()
  const spec = TYPE_SPECS[TYPES[typeIndex]!]!
  const limit = RANGES[rangeIndex]!

  const ids: number[] = []
  try {
    for await (const message of account.iterHistory(dialogId, { limit: 10000 })) {
      if (message.isService) continue
      if (message.mediaType !== null && spec.mediaTypes.includes(message.mediaType)) {
        ids.push(message.id)
        if (ids.length >= limit) break
      }
    }
  } catch (error) {
    // fire-and-forget flow: an RPC error during the scan would otherwise die silently
    console.warn('media-saver scan failed', error)
    xg.ui.toast(t('scanFailed'))
    return
  }

  if (ids.length === 0) {
    xg.ui.toast(t('noneFound'))
    return
  }

  const answer = await xg.ui.dialog({
    title: t('confirmTitle'),
    message: t('confirmMessage').replace('%d', String(ids.length)),
    positive: t('save'),
    negative: t('cancel'),
  })
  if (answer !== 'positive') {
    xg.ui.toast(t('cancelled'))
    return
  }

  let saved = 0
  let failed = 0
  let batch: number[] = []
  for (const id of ids) {
    batch.push(id)
    if (batch.length >= 50) {
      try {
        await account.forwardMessages(dialogId, batch, 'me', { silent: true })
        saved += batch.length
      } catch (error) {
        console.warn('media-saver batch failed', error)
        failed += batch.length
      }
      batch = []
      xg.ui.toast(t('working').replace('%d', String(saved)))
    }
  }
  if (batch.length > 0) {
    try {
      await account.forwardMessages(dialogId, batch, 'me', { silent: true })
      saved += batch.length
    } catch (error) {
      console.warn('media-saver batch failed', error)
      failed += batch.length
    }
  }
  xg.ui.toast(t('done').replace('%d', String(saved)))
  if (failed > 0) xg.ui.toast(t('failed').replace('%d', String(failed)))
}

const TYPE_LABELS = ['typePhoto', 'typeVideo', 'typeAudio', 'typeFiles', 'typeAll']
const RANGE_LABELS = ['range50', 'range200', 'range500']

xg.registerChatAction({
  id: 'save-media-here',
  text: t('actionText'),
  icon: xg.icons.common('download'),
  callback: (ctx) => {
    void (async () => {
      const typePick = await xg.ui.chooser({
        title: t('typeTitle'),
        items: TYPE_LABELS.map(key => ({ text: t(key) })),
      })
      if (typePick === null) return
      const rangePick = await xg.ui.chooser({
        title: t('rangeTitle'),
        items: RANGE_LABELS.map(key => ({ text: t(key) })),
      })
      if (rangePick === null) return
      await runSave(ctx.dialogId, typePick, rangePick)
    })()
  },
})

const page = xg.ui.settingsPage({
  title: t('settingsTitle'),
  items: () => [
    xg.ui.header(t('about')),
    xg.ui.separator(t('aboutInfo')),
  ],
})

xg.registerSettings(page)
console.log('media-saver ready')
