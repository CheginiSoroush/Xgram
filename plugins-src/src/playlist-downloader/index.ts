// Playlist Downloader — port of the exteraGram plugin "Playlist Downloader" (playlist_downloader
// 1.0 by @ameerchik6). Downloads every music track in a chat, one by one, through the app's own
// downloader. The original drove FileLoader with notification observers and a progress dialog;
// this port scans with iterHistory and uses downloadMedia per track, showing a running progress
// bulletin instead of the custom dialog, and asks before starting. A cap of 2000 messages is
// scanned (the original reads the same window); the "clear cache" setting does not apply here.

import { makeT, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  menu: { en: 'Download playlist', ru: 'Скачать плейлист', fa: 'دانلود پلی‌لیست' },
  alreadyRunning: { en: 'A download is already running', ru: 'Загрузка уже идёт', fa: 'یک دانلود در حال اجراست' },
  scanning: { en: 'Scanning the chat…', ru: 'Проверка чата…', fa: 'بررسی چت…' },
  noTracks: { en: 'No tracks found in this chat', ru: 'В этом чате нет треков', fa: 'در این چت ترکی پیدا نشد' },
  foundTitle: { en: 'Download playlist', ru: 'Скачать плейлист', fa: 'دانلود پلی‌لیست' },
  found: { en: '{n} tracks found. Download them all?', ru: 'Найдено треков: {n}. Скачать все?', fa: '{n} ترک پیدا شد. همه دانلود شوند؟' },
  download: { en: 'Download', ru: 'Скачать', fa: 'دانلود' },
  cancel: { en: 'Cancel', ru: 'Отмена', fa: 'لغو' },
  progress: { en: 'Downloading {i} of {n}…', ru: 'Загрузка {i} из {n}…', fa: 'دانلود {i} از {n}…' },
  summary: { en: 'Downloaded {ok}, failed {bad}', ru: 'Скачано: {ok}, ошибок: {bad}', fa: 'دانلودشده: {ok}، ناموفق: {bad}' },
  help: { en: 'Runs from the chat menu: it lists every music message in the chat and saves each track with the built-in downloader. Files that are already on the device arrive instantly.', ru: 'Запускается из меню чата: собирает все музыкальные сообщения чата и сохраняет каждый трек встроенным загрузчиком. Уже скачанные файлы приходят мгновенно.', fa: 'از منوی چت اجرا می‌شود: همه پیام‌های موسیقی چت را جمع می‌کند و هر ترک را با دانلودر خود برنامه ذخیره می‌کند. فایل‌هایی که از قبل روی دستگاه هستند بی‌درنگ تمام می‌شوند.' },
}

const t = makeT(STRINGS)

const SCAN_LIMIT = 2000

let running = false

async function run(dialogId: number): Promise<void> {
  if (running) {
    void xg.ui.bulletin({ text: t('alreadyRunning'), icon: xg.icons.animation('error') })
    return
  }
  running = true
  try {
    void xg.ui.bulletin({ text: t('scanning'), icon: xg.icons.animation('loading') })
    const account = xg.account()
    const tracks: xg.Message[] = []
    for await (const message of account.iterHistory(dialogId, { limit: SCAN_LIMIT, batchSize: 100 })) {
      if (message.mediaType === 'music') tracks.push(message)
    }
    if (tracks.length === 0) {
      void xg.ui.bulletin({ text: t('noTracks'), icon: xg.icons.animation('info') })
      return
    }
    const answer = await xg.ui.dialog({
      title: t('foundTitle'),
      message: t('found').replace('{n}', String(tracks.length)),
      positive: t('download'),
      negative: t('cancel'),
    })
    if (answer !== 'positive') return

    let done = 0
    let failed = 0
    for (const track of tracks) {
      done++
      try {
        await account.downloadMedia(track)
      } catch (error) {
        failed++
        console.warn('playlist download failed', error)
      }
      if (done % 5 === 0 || done === tracks.length) {
        void xg.ui.bulletin({
          text: t('progress').replace('{i}', String(done)).replace('{n}', String(tracks.length)),
          icon: xg.icons.animation('loading'),
          duration: 1500,
        })
      }
    }
    void xg.ui.bulletin({
      text: t('summary').replace('{ok}', String(done - failed)).replace('{bad}', String(failed)),
      icon: xg.icons.animation('success'),
    })
  } finally {
    running = false
  }
}

xg.registerChatAction({
  id: 'download-playlist',
  text: t('menu'),
  icon: xg.icons.common('download'),
  callback: (ctx) => {
    void run(ctx.dialogId)
  },
})

const page = xg.ui.settingsPage({
  title: t('menu'),
  items: () => [
    xg.ui.separator(t('help')),
  ],
})

xg.registerSettings(page)
console.log('playlist-downloader ready')
