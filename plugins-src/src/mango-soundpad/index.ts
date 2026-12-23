// Mango SoundPad — port of the exteraGram plugin "soundpad_reloaded"
// (@Mango_mango_mango_mango & ChatGPT v0.5.1). A 32-slot soundboard that plays sounds
// into the microphone stream, so they are heard inside voice notes, video notes and calls.
// Audit (porting guide §1.2): the original is pure local audio work — no network, no exec,
// no self-update. It decodes with MediaCodec and mixes PCM into the mic paths.
// Port scope (deviations, all verified against the original's behaviour):
// - Mic injection paths kept: MediaController.writeFrame (voice/video notes, 16 kHz) and
//   WebRTC nativeDataIsRecorded (calls, 48 kHz), plus the AudioRecord.read fallback for
//   ByteBuffer overloads only — byte[]/short[] destinations cannot be written back through
//   the JS bridge (byte arrays cross as copies), so those overloads are skipped.
// - Decode runs per rate on first play and is cached as raw PCM under the app cache dir
//   (the original caches in memory at import time); the pipeline is the original's:
//   MediaCodec -> mono downmix -> linear resample to 16 kHz and 48 kHz.
// - Imported audio lives under the app audios media dir; plugin storage quota (50 MB)
//   does not apply to app directories.
// - The floating overlay panel is kept (WindowManager TYPE_APPLICATION_OVERLAY with the
//   "draw over other apps" permission gate, auto-show on record start / call established,
//   auto-hide on stop). Slot dragging is omitted and the panel stays in the bottom-end
//   corner; slots are assigned from the file picker (the Downloads/exterasounds folder
//   sync and the per-slot enable flags are omitted).
// Class/field/method names are verified against stock Telegram + WebRTC sources
// (MediaController.writeFrame(ByteBuffer,int)/startRecord/stopRecord,
// WebRtcAudioRecord.nativeDataIsRecorded(int,long), VoIPService.dispatchStateChanged(int));
// they still need an on-device check.

import { loadJson, makeT, saveJson, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  title: { en: 'Mango SoundPad', ru: 'Mango SoundPad', fa: 'مانگو ساند‌پد' },
  enabled: { en: 'Enable the soundboard', ru: 'Включить саундборд', fa: 'فعال‌سازی ساند‌بورد' },
  enabledSub: { en: 'Mixes slot sounds into the microphone while recording or in calls', ru: 'Смешивает звуки слотов в микрофон при записи или в звонках', fa: 'صدای اسلات‌ها را هنگام ضبط یا تماس داخل میکروفون می‌سازد' },
  panelMode: { en: 'Floating panel: show during recording', ru: 'Плавающая панель: показывать при записи', fa: 'پنل شناور: نمایش هنگام ضبط' },
  panelAlways: { en: 'Floating panel: always show', ru: 'Плавающая панель: показывать всегда', fa: 'پنل شناور: همیشه نمایش' },
  panelHidden: { en: 'No floating panel', ru: 'Без плавающей панели', fa: 'بدون پنل شناور' },
  permission: { en: 'Grant the \u201cdraw over other apps\u201d permission', ru: 'Выдать разрешение «поверх других приложений»', fa: 'دادن دسترسی «نمایش روی برنامه‌های دیگر»' },
  permissionHint: { en: 'The floating panel needs an Android permission to appear over Telegram', ru: 'Плавающей панели нужно разрешение Android, чтобы появляться поверх Telegram', fa: 'پنل شناور برای نمایش روی تلگرام به یک دسترسی اندروید نیاز دارد' },
  slots: { en: 'Slots', ru: 'Слоты', fa: 'اسلات‌ها' },
  slotHint: { en: 'Tap a slot to assign an audio file; tap the slot in the floating panel while recording or in a call to play it into the mic', ru: 'Нажмите на слот, чтобы выбрать аудиофайл; нажмите на слот в плавающей панели во время записи или звонка, чтобы проиграть его в микрофон', fa: 'برای انتخاب فایل صوتی روی اسلات بزنید؛ هنگام ضبط یا تماس، اسلات را در پنل شناور بزنید تا صدا داخل میکروفون برود' },
  pick: { en: 'Assign audio\u2026', ru: 'Выбрать аудио\u2026', fa: 'انتخاب فایل صوتی…' },
  clear: { en: 'Clear', ru: 'Очистить', fa: 'پاک کردن' },
  noFile: { en: 'Pick an audio file for this slot first', ru: 'Сначала выберите аудиофайл для этого слота', fa: 'اول برای این اسلات فایل صوتی انتخاب کنید' },
  imported: { en: 'Audio assigned: {n}', ru: 'Аудио назначено: {n}', fa: 'فایل صوتی انتخاب شد: {n}' },
  importFailed: { en: 'Could not read the audio file', ru: 'Не удалось прочитать аудиофайл', fa: 'خواندن فایل صوتی ممکن نشد' },
  decodeFailed: { en: 'No audio track found in the file', ru: 'Аудиодорожка в файле не найдена', fa: 'در فایل تراک صوتی پیدا نشد' },
  page: { en: '{n}/4', ru: '{n}/4', fa: '{n}/۴' },
  stop: { en: 'Stop', ru: 'Стоп', fa: 'توقف' },
  close: { en: 'Close', ru: 'Закрыть', fa: 'بستن' },
  open: { en: 'SoundPad', ru: 'SoundPad', fa: 'ساند‌پد' },
}

const t = makeT(STRINGS)

// --- config ---
type SlotCfg = { file: string; label: string }
type PadCfg = { enabled: boolean; panelMode: number; slots: SlotCfg[] }

const SLOTS = 32
const PAGES = 4
const PAGE_SIZE = 8

let cfg: PadCfg = normalize(loadJson<Partial<PadCfg>>('xg-soundpad', {}))

function normalize(raw: Partial<PadCfg>): PadCfg {
  const slots: SlotCfg[] = []
  for (let i = 0; i < SLOTS; i++) {
    const s = raw.slots?.[i]
    slots.push({ file: typeof s?.file === 'string' ? s.file : '', label: typeof s?.label === 'string' ? s.label : '' })
  }
  return {
    enabled: raw.enabled !== false,
    panelMode: raw.panelMode === 1 ? 1 : raw.panelMode === 2 ? 2 : 0,
    slots,
  }
}

function saveCfg(): void {
  saveJson('xg-soundpad', cfg)
}

// --- plugin storage ---
// Imported audio: app audios dir (persists, no plugin-storage quota).
// PCM caches: app cache dir (disposable by design).
const BASE_DIR = xg.android.getMediaDir('audios') + '/soundpad_sounds'
const CACHE_DIR = xg.android.getCacheDir() + '/soundpad_pcm'
try {
  xg.fs.mkdir(BASE_DIR)
} catch {
}
try {
  xg.fs.mkdir(CACHE_DIR)
} catch {
}

function slotAudioPath(i: number): string {
  return `${CACHE_DIR}/slot_${i + 1}`
}

// --- the mixer: streams keyed by sample rate, independent cursors per path ---
type Voice = { data: Int16Array; pos: number; gain: number }

const streams = new Map<string, Voice[]>([
  ['8000', []],
  ['16000', []],
  ['32000', []],
  ['44100', []],
  ['48000', []],
])

let recordFrameSeen = false
let webrtcSeen = false

function mixInto(bytes: Uint8Array, stream: string): boolean {
  const voices = streams.get(stream)
  if (voices === undefined || voices.length === 0) return false
  const n = bytes.length - (bytes.length % 2)
  if (n <= 0) return false
  // little-endian int16 samples, mixed in place with clamping
  const view = new DataView(bytes.buffer, bytes.byteOffset, n)
  for (let v = voices.length - 1; v >= 0; v--) {
    const voice = voices[v]
    const count = Math.min(n >> 1, voice.data.length - voice.pos)
    for (let i = 0; i < count; i++) {
      const mixed = Math.max(-32768, Math.min(32767, Math.round(view.getInt16(i * 2, true) + voice.data[voice.pos + i] * voice.gain)))
      view.setInt16(i * 2, mixed, true)
    }
    voice.pos += count
    if (voice.pos >= voice.data.length) voices.splice(v, 1)
  }
  return true
}

// --- ByteBuffer byte access: byte[] crosses the bridge as a copy, so pull the buffer
// content out through a fresh Java byte[] handle (reflectively allocated) whose clone()
// comes back as a Uint8Array. ---
const Reflect = xg.jvm.cls('java.lang.reflect.Array')
const ByteCls = xg.jvm.cls('java.lang.Byte')
let byteType: JavaObject | null = null
function getByteType(): JavaObject {
  if (byteType === null) byteType = ByteCls.getStaticField('TYPE') as JavaObject
  return byteType
}

function newJavaByteArray(length: number): JavaObject | null {
  try {
    return Reflect.callStatic('newInstance', getByteType(), length) as JavaObject
  } catch {
    return null
  }
}

function readBufferRange(buf: JavaObject, length: number): Uint8Array | null {
  try {
    const arr = newJavaByteArray(length)
    if (arr === null) return null
    buf.call('position', 0)
    buf.call('limit', length)
    buf.call('get', arr, 0, length)
    return arr.call('clone') as Uint8Array
  } catch (error) {
    console.warn('mango-soundpad: buffer read failed', error)
    return null
  }
}

function writeBufferBytes(buf: JavaObject, bytes: Uint8Array): boolean {
  try {
    if (bytes.length > 1048576) return false // bridge limit
    buf.call('position', 0)
    buf.call('put', bytes, 0, bytes.length)
    return true
  } catch (error) {
    console.warn('mango-soundpad: buffer write failed', error)
    return false
  }
}

// --- JVM surface ---
const MediaController = xg.jvm.cls('org.telegram.messenger.MediaController')
const ApplicationLoader = xg.jvm.cls('org.telegram.messenger.ApplicationLoader')
const AndroidUtilities = xg.jvm.cls('org.telegram.messenger.AndroidUtilities')
const SettingsCls = xg.jvm.cls('android.provider.Settings')
const IntentCls = xg.jvm.cls('android.content.Intent')
const UriCls = xg.jvm.cls('android.net.Uri')
const BuildVersion = xg.jvm.cls('android.os.Build$VERSION')
const TextViewCls = xg.jvm.cls('android.widget.TextView')
const LinearLayoutCls = xg.jvm.cls('android.widget.LinearLayout')
const WindowParamsCls = xg.jvm.cls('android.view.WindowManager$LayoutParams')
const GradientDrawableCls = xg.jvm.cls('android.graphics.drawable.GradientDrawable')
const GravityCls = xg.jvm.cls('android.view.Gravity')
const OnClickListenerCls = xg.jvm.cls('android.view.View$OnClickListener')
const MediaExtractorCls = xg.jvm.cls('android.media.MediaExtractor')
const MediaCodecCls = xg.jvm.cls('android.media.MediaCodec')
const MediaFormatCls = xg.jvm.cls('android.media.MediaFormat')
const BufferInfoCls = xg.jvm.cls('android.media.MediaCodec$BufferInfo')

function findFirstClass(names: string[]): JavaClass | null {
  for (const name of names) {
    try {
      return xg.jvm.cls(name)
    } catch {
    }
  }
  return null
}

function dp(value: number): number {
  return AndroidUtilities.callStatic('dp', value) as number
}

function runOnUi(fn: () => void): void {
  try {
    AndroidUtilities.callStatic('runOnUIThread', xg.jvm.runnable(fn))
  } catch {
    fn()
  }
}

// --- click dispatch for the overlay panel ---
// kind: 0 play slot, 1 stop, 2 page back, 3 page forward, 4 collapse, 5 close, 6 expand, 7 none
const ClickAction = xg.jvm.defineClass({
  interfaces: [OnClickListenerCls],
  fields: { kind: 'int', slot: 'int' },
  methods: {
    onClick: {
      params: ['android.view.View'],
      returns: 'void',
      body(self) {
        const kind = Number(self.getField('kind'))
        const slot = Number(self.getField('slot'))
        if (kind === 0) playSlot(slot)
        else if (kind === 1) stopAll()
        else if (kind === 2) runOnUi(() => panel.flip(-1))
        else if (kind === 3) runOnUi(() => panel.flip(1))
        else if (kind === 4) runOnUi(() => panel.collapse())
        else if (kind === 5) runOnUi(() => panel.hide())
        else if (kind === 6) runOnUi(() => panel.expand())
      },
    },
  },
})

function makeButton(context: JavaObject, text: string, kind: number, slot: number): JavaObject {
  const btn = new TextViewCls(context)
  btn.call('setText', text)
  btn.call('setTextSize', 1, 14.0)
  btn.call('setPadding', dp(14), dp(10), dp(14), dp(10))
  const shape = new GradientDrawableCls()
  shape.call('setColor', 0xF0263238)
  shape.call('setCornerRadius', dp(10))
  btn.call('setBackground', shape)
  btn.call('setTextColor', 0xFFFFFFFF)
  const action = new ClickAction()
  action.setField('kind', kind)
  action.setField('slot', slot)
  btn.call('setOnClickListener', action)
  return btn
}

function truncate(text: string, max: number): string {
  return text.length > max ? text.slice(0, max - 1) + '\u2026' : text
}

// --- floating panel (overlay window) ---
const OVERLAY_TYPE_SDK = 26
const TYPE_APPLICATION_OVERLAY = 2038
const TYPE_PHONE = 2002
const FLAG_NOT_FOCUSABLE = 8
const FLAG_NOT_TOUCH_MODAL = 32
const PIXEL_FORMAT_TRANSLUCENT = -3
const WRAP_CONTENT = -2

function windowParams(): JavaObject {
  const sdk = Number(BuildVersion.getStaticField('SDK_INT'))
  const type = sdk >= OVERLAY_TYPE_SDK ? TYPE_APPLICATION_OVERLAY : TYPE_PHONE
  const params = new WindowParamsCls(WRAP_CONTENT, WRAP_CONTENT, type, FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL, PIXEL_FORMAT_TRANSLUCENT)
  params.setField('gravity', ((GravityCls.getStaticField('END') as number) | 80)) // END | BOTTOM
  params.setField('x', dp(12))
  params.setField('y', dp(120))
  return params
}

const panel = {
  root: null as JavaObject | null,
  visible: false,
  page: 0,

  allowed(): boolean {
    try {
      return SettingsCls.callStatic('canDrawOverlays', ApplicationLoader.getStaticField('applicationContext')) as boolean
    } catch {
      return false
    }
  },

  makeGrid(): JavaObject | null {
    try {
      const context = ApplicationLoader.getStaticField('applicationContext')
      const root = new LinearLayoutCls(context)
      root.call('setOrientation', 1) // VERTICAL
      const bg = new GradientDrawableCls()
      bg.call('setColor', 0xE0111B22)
      bg.call('setCornerRadius', dp(14))
      root.call('setBackground', bg)
      root.call('setPadding', dp(10), dp(10), dp(10), dp(10))

      const header = new LinearLayoutCls(context)
      header.call('setOrientation', 0) // HORIZONTAL
      header.call('addView', makeButton(context, '\u25C0', 2, -1))
      header.call('addView', makeButton(context, `${t('page').replace('{n}', String(this.page + 1))}`, 7, -1))
      header.call('addView', makeButton(context, '\u25B6', 3, -1))
      header.call('addView', makeButton(context, '\u2013', 4, -1))
      root.call('addView', header)

      const grid = new LinearLayoutCls(context)
      grid.call('setOrientation', 1)
      for (let row = 0; row < PAGE_SIZE / 2; row++) {
        const line = new LinearLayoutCls(context)
        line.call('setOrientation', 0)
        for (let col = 0; col < 2; col++) {
          const index = this.page * PAGE_SIZE + row * 2 + col
          const slot = cfg.slots[index]
          const label = slot.label !== '' ? slot.label : slot.file !== '' ? slot.file.replace(/\.[a-z0-9]+$/i, '') : `${index + 1}`
          line.call('addView', makeButton(context, `${index + 1}. ${truncate(label, 12)}`, 0, index))
        }
        grid.call('addView', line)
      }
      root.call('addView', grid)

      const footer = new LinearLayoutCls(context)
      footer.call('setOrientation', 0)
      footer.call('addView', makeButton(context, `\u25A0 ${t('stop')}`, 1, -1))
      footer.call('addView', makeButton(context, `\u2715 ${t('close')}`, 5, -1))
      root.call('addView', footer)
      return root
    } catch (error) {
      console.warn('mango-soundpad: panel build failed', error)
      return null
    }
  },

  makeBar(): JavaObject | null {
    try {
      const context = ApplicationLoader.getStaticField('applicationContext')
      const root = new LinearLayoutCls(context)
      const bg = new GradientDrawableCls()
      bg.call('setColor', 0xE0111B22)
      bg.call('setCornerRadius', dp(12))
      root.call('setBackground', bg)
      root.call('setPadding', dp(8), dp(8), dp(8), dp(8))
      root.call('addView', makeButton(context, `\uD83D\uDD0A ${t('open')}`, 6, -1))
      return root
    } catch (error) {
      console.warn('mango-soundpad: bar build failed', error)
      return null
    }
  },

  addWindow(view: JavaObject): boolean {
    try {
      const context = ApplicationLoader.getStaticField('applicationContext')
      const wm = context.call('getSystemService', 'window')
      wm.call('addView', view, windowParams())
      this.root = view
      this.visible = true
      return true
    } catch (error) {
      console.warn('mango-soundpad: addView failed', error)
      return false
    }
  },

  show(): void {
    if (this.visible || !this.allowed()) return
    const root = this.makeGrid()
    if (root === null) return
    this.addWindow(root)
  },

  hide(): void {
    if (!this.visible || this.root === null) return
    try {
      const context = ApplicationLoader.getStaticField('applicationContext')
      const wm = context.call('getSystemService', 'window')
      wm.call('removeView', this.root)
    } catch {
    }
    this.root = null
    this.visible = false
  },

  flip(dir: number): void {
    this.page = (this.page + dir + PAGES) % PAGES
    if (this.visible) {
      this.hide()
      this.show()
    }
  },

  collapse(): void {
    if (!this.visible) return
    this.hide()
    const bar = this.makeBar()
    if (bar === null) return
    this.addWindow(bar)
  },

  expand(): void {
    if (!this.visible) return
    this.hide()
    this.show()
  },
}

// --- play / stop ---
function playSlot(slotIndex: number): void {
  if (!cfg.enabled) return
  const slot = cfg.slots[slotIndex]
  const srcPath = `${BASE_DIR}/${slot.file}`
  if (slot.file === '' || !xg.fs.exists(srcPath)) {
    void xg.ui.bulletin({ text: t('noFile'), icon: xg.icons.common('info') }).catch(() => {})
    return
  }
  void (async () => {
    try {
      const missing = [16000, 48000].filter(rate => !xg.fs.exists(`${slotAudioPath(slotIndex)}.${rate}.pcm`))
      if (missing.length > 0) {
        const raw = decodeFile(srcPath)
        for (const rate of missing) {
          const target = raw.rate === rate ? raw.data : resample(raw.data, raw.rate, rate)
          const bytes = new Uint8Array(target.length * 2)
          const view = new DataView(bytes.buffer)
          for (let i = 0; i < target.length; i++) view.setInt16(i * 2, target[i], true)
          xg.fs.write(`${slotAudioPath(slotIndex)}.${rate}.pcm`, bytes)
        }
      }
      for (const rate of [16000, 48000]) {
        const bytes = xg.fs.read(`${slotAudioPath(slotIndex)}.${rate}.pcm`)
        const usable = bytes.length - (bytes.length % 2)
        if (usable <= 0) continue
        const data = new Int16Array(usable >> 1)
        const view = new DataView(bytes.buffer, bytes.byteOffset, usable)
        for (let i = 0; i < data.length; i++) data[i] = view.getInt16(i * 2, true)
        const voices = streams.get(String(rate))
        if (voices !== undefined) voices.push({ data, pos: 0, gain: 1.0 })
      }
    } catch (error) {
      console.warn('mango-soundpad: play failed', error)
      void xg.ui.bulletin({ text: t('decodeFailed'), icon: xg.icons.animation('error') }).catch(() => {})
    }
  })()
}

function stopAll(): void {
  for (const voices of streams.values()) voices.length = 0
}

// --- audio decode: MediaCodec -> mono int16 -> (resample happens per target rate) ---
function decodeFile(path: string): { data: Int16Array; rate: number } {
  const extractor = new MediaExtractorCls()
  let codec: JavaObject | null = null
  try {
    extractor.call('setDataSource', path)
    let track = -1
    let format: JavaObject | null = null
    const count = extractor.call('getTrackCount') as number
    for (let i = 0; i < count; i++) {
      const f = extractor.call('getTrackFormat', i)
      const mime = f.call('getString', MediaFormatCls.getStaticField('KEY_MIME'))
      if (typeof mime === 'string' && mime.startsWith('audio/')) {
        track = i
        format = f
        break
      }
    }
    if (track < 0 || format === null) throw new Error('no audio track')
    let rate = Number(format.call('getInteger', MediaFormatCls.getStaticField('KEY_SAMPLE_RATE')))
    let channels = Number(format.call('getInteger', MediaFormatCls.getStaticField('KEY_CHANNEL_COUNT')))
    extractor.call('selectTrack', track)
    const mime = format.call('getString', MediaFormatCls.getStaticField('KEY_MIME')) as string
    const decoder = MediaCodecCls.callStatic('createDecoderByType', mime) as JavaObject
    codec = decoder
    decoder.call('configure', format, null, null, 0)
    decoder.call('start')
    const info = new BufferInfoCls()
    const EOS = MediaCodecCls.getStaticField('BUFFER_FLAG_END_OF_STREAM') as number
    const INFO_FORMAT_CHANGED = MediaCodecCls.getStaticField('INFO_OUTPUT_FORMAT_CHANGED') as number
    const chunks: Uint8Array[] = []
    let encoding = 2
    let inputDone = false
    let outputDone = false
    while (!outputDone) {
      if (!inputDone) {
        const ix = decoder.call('dequeueInputBuffer', 10000) as number
        if (ix >= 0) {
          const ib = decoder.call('getInputBuffer', ix)
          ib.call('clear')
          const n = extractor.call('readSampleData', ib, 0) as number
          if (n < 0) {
            decoder.call('queueInputBuffer', ix, 0, 0, 0, EOS)
            inputDone = true
          } else {
            decoder.call('queueInputBuffer', ix, 0, n, extractor.call('getSampleTime'), 0)
            extractor.call('advance')
          }
        }
      }
      const ox = decoder.call('dequeueOutputBuffer', info, 10000) as number
      if (ox >= 0) {
        const size = Number(info.getField('size'))
        if (size > 0) {
          const ob = decoder.call('getOutputBuffer', ox)
          const bytes = readBufferRange(ob, size)
          if (bytes !== null) chunks.push(bytes)
        }
        if ((Number(info.getField('flags')) & EOS) !== 0) outputDone = true
        decoder.call('releaseOutputBuffer', ox, false)
      } else if (ox === INFO_FORMAT_CHANGED) {
        const of = decoder.call('getOutputFormat')
        rate = Number(of.call('getInteger', MediaFormatCls.getStaticField('KEY_SAMPLE_RATE')))
        channels = Number(of.call('getInteger', MediaFormatCls.getStaticField('KEY_CHANNEL_COUNT')))
        try {
          encoding = Number(of.call('getInteger', MediaFormatCls.getStaticField('KEY_PCM_ENCODING')))
        } catch {
          encoding = 2
        }
      }
    }
    let total = 0
    for (const c of chunks) total += c.length
    if (total === 0) throw new Error('empty decode')

    // merge chunks, convert to int16 samples (float32 when the decoder outputs floats)
    const merged = new Uint8Array(total)
    let off = 0
    for (const c of chunks) {
      merged.set(c, off)
      off += c.length
    }
    let samples: Int16Array
    if (encoding === 4) {
      const floats = new Float32Array(merged.buffer, 0, merged.length - (merged.length % 4))
      const frameCount = Math.floor(floats.length / channels)
      samples = new Int16Array(frameCount)
      for (let i = 0; i < frameCount; i++) {
        let sum = 0
        for (let c = 0; c < channels; c++) sum += floats[i * channels + c]
        samples[i] = Math.max(-32768, Math.min(32767, Math.round(sum / channels)))
      }
    } else {
      const usable = merged.length - (merged.length % (2 * channels))
      const view = new DataView(merged.buffer, 0, usable)
      const frameCount = Math.floor(usable / (2 * channels))
      samples = new Int16Array(frameCount)
      for (let i = 0; i < frameCount; i++) {
        let sum = 0
        for (let c = 0; c < channels; c++) sum += view.getInt16((i * channels + c) * 2, true)
        samples[i] = Math.max(-32768, Math.min(32767, Math.round(sum / channels)))
      }
    }
    return { data: samples, rate }
  } finally {
    try {
      if (codec !== null) {
        codec.call('stop')
        codec.call('release')
      }
    } catch {
    }
    try {
      extractor.call('release')
    } catch {
    }
  }
}

function resample(data: Int16Array, from: number, to: number): Int16Array {
  if (from === to || data.length === 0) return data
  const ratio = from / to
  const count = Math.max(1, Math.floor(data.length / ratio))
  const out = new Int16Array(count)
  for (let i = 0; i < count; i++) {
    const p = i * ratio
    const a = Math.min(Math.floor(p), data.length - 1)
    const b = Math.min(a + 1, data.length - 1)
    out[i] = Math.round(data[a] + (data[b] - data[a]) * (p - a))
  }
  return out
}

// --- mic-injection hooks ---
// voice notes / video notes: the 16 kHz frame stream
try {
  const WriteFrame = MediaController.getDeclaredMethod('writeFrame(Ljava/nio/ByteBuffer;I)V')
  xg.xposed.hookMethod(WriteFrame, {
    before(ctx) {
      if (!cfg.enabled) return
      const buf = ctx.args[0]
      if (buf === null || buf === undefined || buf instanceof Uint8Array) return
      try {
        recordFrameSeen = true
        const requested = Number(ctx.args[1])
        const capacity = Number(buf.call('capacity'))
        const rawLen = Math.min(requested, capacity)
        const length = rawLen - (rawLen % 2)
        if (length <= 0) return
        const oldPos = Number(buf.call('position'))
        const oldLimit = Number(buf.call('limit'))
        try {
          const bytes = readBufferRange(buf, length)
          if (bytes !== null && mixInto(bytes, '16000')) writeBufferBytes(buf, bytes)
        } finally {
          try {
            buf.call('limit', oldLimit)
            buf.call('position', oldPos)
          } catch {
          }
        }
      } catch (error) {
        console.warn('mango-soundpad: writeFrame hook error', error)
      }
    },
  })
} catch (error) {
  console.warn('mango-soundpad: writeFrame hook unavailable', error)
}

// panel auto show/hide around recordings
try {
  xg.xposed.hookAllOverloads(MediaController, 'startRecord', {
    after() {
      // mode 1 ("always show") keeps the panel up regardless; only hidden (2) stays closed
      if (cfg.enabled && cfg.panelMode !== 2) runOnUi(() => panel.show())
    },
  })
  xg.xposed.hookAllOverloads(MediaController, 'stopRecord', {
    before() {
      stopAll()
      runOnUi(() => {
        if (cfg.panelMode === 0) panel.hide()
      })
    },
  })
} catch (error) {
  console.warn('mango-soundpad: record lifecycle hooks unavailable', error)
}

// "always show" comes up proactively on load: until now the panel only ever appeared around a
// call or a recording, so the mode's label promised more than the plugin delivered
if (cfg.enabled && cfg.panelMode === 1) {
  runOnUi(() => panel.show())
}

// calls: the WebRTC capture path, 48 kHz
const WebRtcAudioRecord = findFirstClass([
  'org.webrtc.voiceengine.WebRtcAudioRecord',
  'org.webrtc.audio.WebRtcAudioRecord',
  'org.webrtc.audio.JavaAudioDeviceModule$WebRtcAudioRecord',
])
if (WebRtcAudioRecord !== null) {
  let NativeDataIsRecorded: JavaMethod | null = null
  for (const desc of ['nativeDataIsRecorded(IJ)Z', 'nativeDataIsRecorded(IJ)V']) {
    try {
      NativeDataIsRecorded = WebRtcAudioRecord.getDeclaredMethod(desc)
      break
    } catch {
    }
  }
  if (NativeDataIsRecorded !== null) {
    xg.xposed.hookMethod(NativeDataIsRecorded, {
      before(ctx) {
        if (!cfg.enabled) return
        try {
          webrtcSeen = true
          const size = Number(ctx.args[0])
          if (size <= 0) return
          const self = ctx.thisObject
          if (self === null) return
          const buf = self.getField('byteBuffer')
          if (buf === null) return
          const capacity = Number(buf.call('capacity'))
          const rawLen = Math.min(size, capacity)
          const length = rawLen - (rawLen % 2)
          if (length <= 0) return
          const oldPos = Number(buf.call('position'))
          const oldLimit = Number(buf.call('limit'))
          try {
            const bytes = readBufferRange(buf, length)
            if (bytes !== null && mixInto(bytes, '48000')) writeBufferBytes(buf, bytes)
          } finally {
            try {
              buf.call('limit', oldLimit)
              buf.call('position', oldPos)
            } catch {
            }
          }
        } catch (error) {
          console.warn('mango-soundpad: webrtc hook error', error)
        }
      },
    })
  }
}

// fallback: the raw AudioRecord path, nearest-rate stream; ByteBuffer overloads only
// (a duplicated view shares the content, so mixing through the duplicate reaches the caller)
const AudioRecord = findFirstClass(['android.media.AudioRecord'])
if (AudioRecord !== null) {
  try {
    xg.xposed.hookAllOverloads(AudioRecord, 'read', {
      after(ctx) {
        if (!cfg.enabled) return
        if (recordFrameSeen || webrtcSeen) return
        const read = Number(ctx.returnValue)
        if (!(read > 0)) return
        const self = ctx.thisObject
        if (self === null) return
        const target = ctx.args[0]
        if (target === null || target === undefined || target instanceof Uint8Array) return
        try {
          let rate = 48000
          try {
            rate = Number(self.call('getSampleRate'))
          } catch {
          }
          let stream = '48000'
          let bestDiff = Number.MAX_VALUE
          for (const key of streams.keys()) {
            const diff = Math.abs(Number(key) - rate)
            if (diff < bestDiff) {
              bestDiff = diff
              stream = key
            }
          }
          const capacity = Number(target.call('capacity'))
          const rawLen = Math.min(read, capacity)
          const length = rawLen - (rawLen % 2)
          if (length <= 0) return
          const dup = target.call('duplicate')
          const bytes = readBufferRange(dup, length)
          if (bytes !== null && mixInto(bytes, stream)) writeBufferBytes(dup, bytes)
        } catch (error) {
          console.warn('mango-soundpad: AudioRecord hook error', error)
        }
      },
    })
  } catch (error) {
    console.warn('mango-soundpad: AudioRecord hook unavailable', error)
  }
}

// call state: show the panel while a call is live
const VoIPService = findFirstClass(['org.telegram.messenger.voip.VoIPService'])
if (VoIPService !== null) {
  try {
    const STATE_ESTABLISHED = Number(VoIPService.getStaticField('STATE_ESTABLISHED')) || 3
    const endStates = new Set<number>()
    for (const [name, fallback] of [['STATE_ENDED', 11], ['STATE_FAILED', 4], ['STATE_BUSY', 17], ['STATE_HANGING_UP', 10]] as const) {
      try {
        endStates.add(Number(VoIPService.getStaticField(name)))
      } catch {
        endStates.add(fallback)
      }
    }
    const DispatchStateChanged = VoIPService.getDeclaredMethod('dispatchStateChanged(I)V')
    xg.xposed.hookMethod(DispatchStateChanged, {
      after(ctx) {
        const state = ctx.args[0]
        if (typeof state !== 'number') return
        if (state === STATE_ESTABLISHED) {
          if (cfg.enabled && cfg.panelMode !== 2) runOnUi(() => panel.show())
        } else if (endStates.has(state)) {
          stopAll()
          runOnUi(() => {
            if (cfg.panelMode === 0) panel.hide()
          })
        }
      },
    })
  } catch (error) {
    console.warn('mango-soundpad: VoIP state hook unavailable', error)
  }
}

// --- import via the system file picker ---
async function assignSlot(slotIndex: number): Promise<void> {
  try {
    const file = await xg.ui.pickFile({ accept: ['audio/*'] })
    if (file === null) return
    const name = typeof file.name === 'string' && file.name !== '' ? file.name : `slot_${slotIndex + 1}.audio`
    const safe = name.replace(/[^A-Za-z0-9._-]/g, '_')
    const bytes = new Uint8Array(await file.arrayBuffer())
    const dest = `${BASE_DIR}/${safe}`
    xg.fs.write(dest, bytes)
    // stale PCM caches for this slot are invalid now
    for (const rate of [16000, 48000]) {
      try {
        if (xg.fs.exists(`${slotAudioPath(slotIndex)}.${rate}.pcm`)) xg.fs.rm(`${slotAudioPath(slotIndex)}.${rate}.pcm`)
      } catch {
      }
    }
    cfg.slots[slotIndex] = { file: safe, label: safe.replace(/\.[a-z0-9]+$/i, '').slice(0, 24) }
    saveCfg()
    page.invalidate()
    void xg.ui.bulletin({ text: t('imported').replace('{n}', safe), icon: xg.icons.common('download') }).catch(() => {})
  } catch (error) {
    console.warn('mango-soundpad: import failed', error)
    void xg.ui.bulletin({ text: t('importFailed'), icon: xg.icons.animation('error') }).catch(() => {})
  }
}

function openOverlayPermissionSettings(): void {
  try {
    const context = ApplicationLoader.getStaticField('applicationContext')
    const intent = new IntentCls(SettingsCls.getStaticField('ACTION_MANAGE_OVERLAY_PERMISSION'), UriCls.callStatic('parse', `package:${context.call('getPackageName')}`))
    intent.call('addFlags', 0x10000000) // FLAG_ACTIVITY_NEW_TASK
    context.call('startActivity', intent)
  } catch (error) {
    console.warn('mango-soundpad: permission screen failed', error)
  }
}

// --- settings page ---

const page = xg.ui.settingsPage({
  title: t('title'),
  items: () => {
    const items: xg.UIElement[] = [
      xg.ui.check({
        text: t('enabled'),
        subtitle: t('enabledSub'),
        icon: xg.icons.common('star'),
        checked: cfg.enabled,
        onChange: () => {
          cfg.enabled = !cfg.enabled
          if (!cfg.enabled) stopAll()
          saveCfg()
          page.invalidate()
        },
      }),
    ]
    if (cfg.panelMode === 1 && !panel.allowed()) {
      items.push(xg.ui.button({ text: t('permission'), icon: xg.icons.common('lock'), onClick: () => openOverlayPermissionSettings() }))
    }
    items.push(
      xg.ui.select({
        text: cfg.panelMode === 0 ? t('panelMode') : cfg.panelMode === 1 ? t('panelAlways') : t('panelHidden'),
        items: [t('panelMode'), t('panelAlways'), t('panelHidden')],
        selected: cfg.panelMode,
        icon: xg.icons.common('eye'),
        onChange: (index: number) => {
          cfg.panelMode = index
          if (index === 1 && !panel.allowed()) {
            // persist first: a bare return leaves the in-memory change to revert on reload, and
            // the panel never showed proactively in mode 1 either
            saveCfg()
            void xg.ui.bulletin({ text: t('permissionHint'), icon: xg.icons.common('lock') }).catch(() => {})
            openOverlayPermissionSettings()
            return
          }
          saveCfg()
          runOnUi(() => {
            if (cfg.panelMode === 1) panel.show()
            else panel.hide()
          })
          page.invalidate()
        },
      }),
      xg.ui.header(t('slots')),
      xg.ui.separator(t('slotHint')),
    )
    for (let i = 0; i < SLOTS; i++) {
      const index = i
      const slot = cfg.slots[index]
      items.push(xg.ui.button({
        text: `${index + 1}. ${slot.file === '' ? '\u2014' : slot.label}`,
        subtitle: slot.file === '' ? undefined : slot.file,
        icon: xg.icons.common(index % 2 === 0 ? 'bookmark' : 'star'),
        onClick: (anchor) => {
          anchor.openMenu([
            { text: t('pick'), onClick: () => void assignSlot(index) },
            {
              text: t('clear'),
              danger: true,
              onClick: () => {
                cfg.slots[index] = { file: '', label: '' }
                saveCfg()
                page.invalidate()
              },
            },
          ])
        },
      }))
    }
    return items
  },
})

xg.registerSettings(page)

// the overlay panel is added through raw WindowManager calls the engine cannot clean up:
// hide it explicitly, or it stays on screen after the plugin is disabled/uninstalled
xg.onUnload(() => {
  panel.hide()
})

console.log('mango-soundpad ready')
