// Round Enhancer — port of the exteraGram plugin "Roundenchanted" v2.0
// (kifil228/VideoMassageenchanted, original author @R1AACO).
// Audit (porting guide §1.2): the original is pure local camera work — no network,
// no exec, no self-update, no telemetry. Everything it does is Camera2 plumbing.
// Port scope (deviations, all verified against the original's behaviour):
// - Retargeted from exteraGram 13.2.2's old camera stack (CameraController/Camera2Session/
//   InstantCameraView/MediaRecorder) to Xgram 13.4.6's new round-video stack: the hooks sit
//   at the android.hardware.camera2 level (CameraManager.getCameraCharacteristics/openCamera,
//   CaptureRequest$Builder.set/build) that every pipeline funnels through, the live lens bar
//   rides InstantCameraView2's constructor, and HEVC rides MediaFormat/MediaCodec hooks.
// - Quality presets / custom resolution / video and audio bitrate are dropped: native in
//   Xgram (RoundVideoSettingsActivity — SharedSettings.roundVideoOutputResolution /
//   roundVideoVideoBitrate, plus ROUND_AUDIO_BITRATE).
// - The original's chooseOptimalSize hook and CameraController thread-priority boost are
//   dropped: they target the old attach-camera stack, not the round recorder.
// - The live lens target is sticky (kept until changed) instead of being reset when the
//   camera closes; the "force rear once" flag expires after 3 s so a failed camera switch
//   can never hijack a later deliberate front-camera open.
// - OIS fallback keeps the original's logic (if only mode 1 exists it is forced on).
// - Lens-mode labels stay in technical English, as in the original.
// - The original's threading.local reentrancy guards are covered by the engine's hook
//   recursion rule plus an inProbe flag around the settings camera probe.
// Class/method names verified against the patch stack (InstantCameraView2 constructor,
// RoundVideoSession applyZoom using CaptureRequest.Builder + CONTROL_ZOOM_RATIO,
// CameraCharacteristics keys); they still need an on-device check.

import { loadJson, makeT, saveJson, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  title: { en: 'Round Enhancer', ru: 'Round Enhancer', fa: 'بهبوددهندهٔ ویدیو پیام گرد' },
  switcher: { en: 'Live lens switcher', ru: 'Переключатель линз', fa: 'سوییچر زندهٔ لنز' },
  switcherSub: { en: 'Lens pills at the top during a round video: switch physical cameras while recording', ru: 'Пилюли линз сверху при записи круглого видео: переключение физических камер прямо во время записи', fa: 'دکمه‌های لنز در بالای ضبط ویدیو گرد: تعویض دوربین فیزیکی حین ضبط' },
  liveIds: { en: 'Live switcher cameras', ru: 'Камеры переключателя', fa: 'دوربین‌های سوییچر' },
  liveIdsHint: { en: 'Comma-separated "ID:label" pairs, max 5. Example: 4:0.68x, 2:1x, 3:3.76x', ru: 'Пары «ID:метка» через запятую, максимум 5. Пример: 4:0.68x, 2:1x, 3:3.76x', fa: 'جفت‌های «شناسه:برچسب» با کاما، حداکثر ۵. مثال: 4:0.68x, 2:1x, 3:3.76x' },
  lensMode: { en: 'Default rear lens', ru: 'Основная задняя линза', fa: 'لنز پیش‌فرض پشت' },
  customZoom: { en: 'Custom zoom ratio', ru: 'Своё отношение зума', fa: 'نسبت زوم دلخواه' },
  customZoomHint: { en: 'Used only by the custom zoom mode', ru: 'Используется только режимом своего зума', fa: 'فقط در حالت زوم دلخواه استفاده می‌شود' },
  manualIds: { en: 'Manual camera IDs (reference)', ru: 'ID камер вручную (справка)', fa: 'شناسه دوربین‌ها (مرجع)' },
  manualId: { en: 'Active manual camera ID', ru: 'Активный ID камеры', fa: 'شناسه فعال دوربین' },
  manualIdHint: { en: 'One ID only, for the manual lens mode', ru: 'Только один ID, для ручного режима', fa: 'فقط یک شناسه، برای حالت دستی' },
  convertCrop: { en: 'Convert crop to zoom ratio on ID 0', ru: 'Превращать кроп в zoom ratio на ID 0', fa: 'تبدیل برش به نسبت زوم روی شناسهٔ ۰' },
  convertCropSub: { en: 'Forces CONTROL_ZOOM_RATIO instead of digital crop on the logical camera', ru: 'Использует CONTROL_ZOOM_RATIO вместо цифрового кропа на логической камере', fa: 'به‌جای برش دیجیتال روی دوربین منطقی از CONTROL_ZOOM_RATIO استفاده می‌کند' },
  rearOnly: { en: 'Rear camera only', ru: 'Только задняя камера', fa: 'فقط دوربین پشت' },
  rearOnlySub: { en: 'Keeps the front camera untouched', ru: 'Не трогает фронтальную камеру', fa: 'دوربین جلو دست نمی‌خورد' },
  ois: { en: 'OIS — optical stabilization', ru: 'OIS — оптическая стабилизация', fa: 'OIS — لرزش‌گیر نوری' },
  oisSub: { en: 'Applied when the lens supports it', ru: 'Применяется, если линза это поддерживает', fa: 'در صورت پشتیبانی لنز اعمال می‌شود' },
  eis: { en: 'EIS — electronic stabilization', ru: 'EIS — электронная стабилизация', fa: 'EIS — لرزش‌گیر الکترونیکی' },
  eisMode: { en: 'EIS stabilization mode', ru: 'Режим EIS', fa: 'حالت EIS' },
  hevc: { en: 'HEVC (H.265) for round videos', ru: 'HEVC (H.265) для круглых видео', fa: 'HEVC (H.265) برای ویدیوهای گرد' },
  hevcWarn: { en: 'Warning: HEVC may not work reliably on some devices!', ru: 'Внимание: HEVC может нестабильно работать на некоторых устройствах!', fa: 'هشدار: HEVC ممکن است روی بعضی دستگاه‌ها درست کار نکند!' },
  nativeQuality: { en: 'Resolution and bitrate for round videos are already built in: Settings → Xgram → Round video', ru: 'Разрешение и битрейт круглых видео уже встроены: Настройки → Xgram → Round video', fa: 'رزولوشن و بیت‌ریت ویدیو گرد از قبل داخلی است: تنظیمات → Xgram → ویدیو گرد' },
  device: { en: 'Device', ru: 'Устройство', fa: 'دستگاه' },
  cameras: { en: 'Cameras', ru: 'Камеры', fa: 'دوربین‌ها' },
  probeFail: { en: 'Probe unavailable', ru: 'Недоступно', fa: 'در دسترس نیست' },
  applied: { en: 'Lens set: {n}', ru: 'Линза установлена: {n}', fa: 'لنز تنظیم شد: {n}' },
}

const t = makeT(STRINGS)

// --- config ---

type Cfg = {
  lensMode: number
  manualIds: string
  manualActiveId: string
  liveIds: string
  liveSwitcher: boolean
  convertCrop: boolean
  rearOnly: boolean
  ois: boolean
  eis: boolean
  eisMode: number
  hevc: boolean
  customZoom: number
}

let cfg: Cfg = normalize(loadJson<Partial<Cfg>>('xg-round-enhancer', {}))

function normalize(raw: Partial<Cfg>): Cfg {
  return {
    lensMode: clampInt(raw.lensMode, 0, 7, 0),
    manualIds: typeof raw.manualIds === 'string' ? raw.manualIds : '',
    manualActiveId: typeof raw.manualActiveId === 'string' ? raw.manualActiveId : '',
    liveIds: typeof raw.liveIds === 'string' && raw.liveIds.trim() !== '' ? raw.liveIds : '4:0.68x, 2:1x, 3:3.76x',
    liveSwitcher: raw.liveSwitcher !== false,
    convertCrop: raw.convertCrop !== false,
    rearOnly: raw.rearOnly !== false,
    ois: raw.ois !== false,
    eis: raw.eis !== false,
    eisMode: clampInt(raw.eisMode, 0, 2, 0),
    hevc: raw.hevc === true,
    customZoom: clampFloat(raw.customZoom, 0.1, 100, 3.76),
  }
}

function clampInt(v: unknown, lo: number, hi: number, dflt: number): number {
  const n = Math.round(Number(v))
  if (Number.isNaN(n)) return dflt
  return Math.min(hi, Math.max(lo, n))
}

function clampFloat(v: unknown, lo: number, hi: number, dflt: number): number {
  const n = Number(v)
  if (Number.isNaN(n)) return dflt
  return Math.min(hi, Math.max(lo, n))
}

function saveCfg(): void {
  saveJson('xg-round-enhancer', cfg)
}

// --- classes ---

const CameraManagerCls = xg.jvm.cls('android.hardware.camera2.CameraManager')
const CameraCharacteristics = xg.jvm.cls('android.hardware.camera2.CameraCharacteristics')
const CaptureRequest = xg.jvm.cls('android.hardware.camera2.CaptureRequest')
const CaptureRequestBuilder = xg.jvm.cls('android.hardware.camera2.CaptureRequest$Builder')
const InstantCameraView2 = xg.jvm.cls('org.telegram.ui.Components.InstantCameraView2')
const SharedConfig = xg.jvm.cls('org.telegram.messenger.SharedConfig')
const ApplicationLoader = xg.jvm.cls('org.telegram.messenger.ApplicationLoader')
const AndroidUtilities = xg.jvm.cls('org.telegram.messenger.AndroidUtilities')
const BuildCls = xg.jvm.cls('android.os.Build')
const MediaFormatCls = xg.jvm.cls('android.media.MediaFormat')
const MediaCodecCls = xg.jvm.cls('android.media.MediaCodec')
const ReflectArray = xg.jvm.cls('java.lang.reflect.Array')
const IntegerCls = xg.jvm.cls('java.lang.Integer')
const FloatCls = xg.jvm.cls('java.lang.Float')
const LinearLayoutCls = xg.jvm.cls('android.widget.LinearLayout')
const TextViewCls = xg.jvm.cls('android.widget.TextView')
const FrameLayoutLpCls = xg.jvm.cls('android.widget.FrameLayout$LayoutParams')
const LinearLayoutLpCls = xg.jvm.cls('android.widget.LinearLayout$LayoutParams')
const GravityCls = xg.jvm.cls('android.view.Gravity')
const GradientDrawableCls = xg.jvm.cls('android.graphics.drawable.GradientDrawable')
const OnClickListenerCls = xg.jvm.cls('android.view.View$OnClickListener')

// --- state ---

const MIME_AVC = 'video/avc'
const MIME_HEVC = 'video/hevc'

let minZoom = 0.68
let maxZoom = 10.0
let activeCameraId: string | null = null
let activeIsBack = true
let activeOisModes: JavaObject | null = null
let activeEisModes: JavaObject | null = null
let activeArrayRect: JavaObject | null = null
let activeFpsRanges: JavaObject | null = null
let convertedZoomRatio: number | null = null
let livePhysicalId: string | null = null
let forceBackAt = 0
let roundTriggerAt = 0
let inProbe = false
let currentView: JavaObject | null = null
let barButtons: { btn: JavaObject; id: string }[] = []

// --- small helpers ---

function jstr(v: unknown): string {
  return v === null || v === undefined ? '' : String(v)
}

function boxInt(v: number): JavaObject {
  return IntegerCls.callStatic('valueOf', v) as JavaObject
}

function boxFloat(v: number): JavaObject {
  return FloatCls.callStatic('valueOf', v) as JavaObject
}

function arrLen(a: JavaObject): number {
  return Number(ReflectArray.callStatic('getLength', a))
}

function arrGet(a: JavaObject, i: number): unknown {
  return ReflectArray.callStatic('get', a, i)
}

function arrGetInt(a: JavaObject, i: number): number {
  return Number(ReflectArray.callStatic('getInt', a, i))
}

function intArrHas(a: JavaObject | null, target: number): boolean {
  if (a === null) return false
  try {
    const n = arrLen(a)
    for (let i = 0; i < n; i++) {
      if (arrGetInt(a, i) === target) return true
    }
  } catch {
  }
  return false
}

function runOnUi(fn: () => void): void {
  try {
    AndroidUtilities.callStatic('runOnUIThread', xg.jvm.runnable(fn))
  } catch {
    try {
      fn()
    } catch {
    }
  }
}

function lensMode(): number {
  return cfg.lensMode
}

function featureActive(): boolean {
  // same gate the original used for the perf-class spoof
  return lensMode() !== 0 || cfg.liveSwitcher
}

function targetPhysicalId(): string | null {
  if (livePhysicalId !== null) return livePhysicalId
  const m = lensMode()
  if (m === 1) return '4'
  if (m === 2) return '3'
  if (m === 7) return '2'
  if (m === 3) {
    for (const val of [cfg.manualActiveId, cfg.manualIds]) {
      const first = jstr(val).split(',')[0].trim()
      if (first !== '') return first
    }
  }
  return null
}

function zoomOverrideActive(): boolean {
  const target = targetPhysicalId()
  if (target !== null) return false
  const m = lensMode()
  if (m === 4 || m === 5 || m === 6) {
    if (cfg.rearOnly && !activeIsBack) return false
    return true
  }
  return false
}

function targetZoom(): number | null {
  const m = lensMode()
  let target: number | null = null
  if (m === 4) target = 0.68
  else if (m === 5) target = 3.76
  else if (m === 6) target = cfg.customZoom
  if (target === null) return null
  const lo = minZoom > 0 ? minZoom : 0.1
  const hi = maxZoom >= lo ? maxZoom : 100
  return Math.min(hi, Math.max(lo, target))
}

// --- characteristics cache ---

function updateCharsCache(cameraId: string | null, chars: JavaObject | null): void {
  if (chars === null || chars === undefined) return
  try {
    if (cameraId !== null) activeCameraId = String(cameraId)
    try {
      const facing = chars.call('get', CameraCharacteristics.getStaticField('LENS_FACING'))
      if (facing !== null && facing !== undefined) activeIsBack = Number(facing) === 1
    } catch {
    }
    try {
      const zr = chars.call('get', CameraCharacteristics.getStaticField('CONTROL_ZOOM_RATIO_RANGE'))
      if (zr !== null && zr !== undefined) {
        minZoom = Number((zr as JavaObject).call('getLower'))
        maxZoom = Number((zr as JavaObject).call('getUpper'))
      }
    } catch {
    }
    try {
      activeOisModes = (chars.call('get', CameraCharacteristics.getStaticField('LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION')) as JavaObject | null) ?? null
    } catch {
      activeOisModes = null
    }
    try {
      activeEisModes = (chars.call('get', CameraCharacteristics.getStaticField('CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES')) as JavaObject | null) ?? null
    } catch {
      activeEisModes = null
    }
    try {
      activeArrayRect = (chars.call('get', CameraCharacteristics.getStaticField('SENSOR_INFO_ACTIVE_ARRAY_SIZE')) as JavaObject | null) ?? null
    } catch {
      activeArrayRect = null
    }
    try {
      activeFpsRanges = (chars.call('get', CameraCharacteristics.getStaticField('CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES')) as JavaObject | null) ?? null
    } catch {
      activeFpsRanges = null
    }
  } catch {
  }
}

// --- camera probe for the settings page ---

function probeCameras(): string {
  inProbe = true
  try {
    const ctx = ApplicationLoader.getStaticField('applicationContext') as JavaObject | null
    if (ctx === null) return t('probeFail')
    const mgr = ctx.call('getSystemService', 'camera') as JavaObject | null
    if (mgr === null || mgr === undefined) return t('probeFail')
    const ids = mgr.call('getCameraIdList') as JavaObject
    const parts: string[] = []
    const n = arrLen(ids)
    for (let i = 0; i < n; i++) {
      const id = String(arrGet(ids, i))
      try {
        const chars = mgr.call('getCameraCharacteristics', id) as JavaObject
        const facing = Number(chars.call('get', CameraCharacteristics.getStaticField('LENS_FACING')))
        const fStr = facing === 1 ? 'BACK' : facing === 0 ? 'FRONT' : 'EXT'
        let desc = `ID ${id} (${fStr}`
        try {
          const fls = chars.call('get', CameraCharacteristics.getStaticField('LENS_INFO_AVAILABLE_FOCAL_LENGTHS')) as JavaObject
          const fl = Number(arrGet(fls, 0))
          if (!Number.isNaN(fl)) desc += `, ${fl.toFixed(2)}mm`
        } catch {
        }
        try {
          const zr = chars.call('get', CameraCharacteristics.getStaticField('CONTROL_ZOOM_RATIO_RANGE')) as JavaObject
          const lo = Number(zr.call('getLower'))
          const hi = Number(zr.call('getUpper'))
          if (!Number.isNaN(lo)) desc += `, ${lo.toFixed(2)}-${hi.toFixed(1)}x`
        } catch {
        }
        try {
          const pids = chars.call('getPhysicalCameraIds') as JavaObject
          const arr = pids.call('toArray') as JavaObject
          const pn = arrLen(arr)
          if (pn > 0) {
            const list: string[] = []
            for (let j = 0; j < pn; j++) list.push(String(arrGet(arr, j)))
            desc += `, phys:[${list.join(',')}]`
          }
        } catch {
        }
        parts.push(`${desc})`)
      } catch {
        parts.push(`ID ${id}`)
      }
    }
    return parts.length > 0 ? parts.join(' | ') : t('probeFail')
  } catch {
    return t('probeFail')
  } finally {
    inProbe = false
  }
}

// --- OIS / EIS pickers (the original's fallback logic kept) ---

function pickOis(): number | null {
  if (activeOisModes === null) return null
  const wantOn = cfg.ois
  if (wantOn && intArrHas(activeOisModes, 1)) return 1
  if (!wantOn && intArrHas(activeOisModes, 0)) return 0
  if (intArrHas(activeOisModes, 1)) return 1
  if (intArrHas(activeOisModes, 0)) return 0
  return null
}

function pickEis(): number | null {
  const idx = cfg.eisMode
  if ((idx === 0 || idx === 2) && intArrHas(activeEisModes, 2)) return 2
  if (intArrHas(activeEisModes, 1)) return 1
  return null
}

function clampFpsRange(range: JavaObject | null): JavaObject | null {
  if (range === null || range === undefined || activeFpsRanges === null) return null
  try {
    const upper = Number(range.call('getUpper'))
    let maxUpper = 0
    let best: JavaObject | null = null
    const n = arrLen(activeFpsRanges)
    for (let i = 0; i < n; i++) {
      const r = arrGet(activeFpsRanges, i) as JavaObject
      const ru = Number(r.call('getUpper'))
      const rl = Number(r.call('getLower'))
      if (ru > maxUpper || (ru === maxUpper && best !== null && rl > Number(best.call('getLower')))) {
        maxUpper = ru
        best = r
      }
    }
    if (maxUpper > 0 && upper > maxUpper && best !== null) return best
  } catch {
  }
  return null
}

// --- hook 1: perf-class spoof (unlocks higher camera paths) ---

try {
  xg.xposed.hookAllOverloads(SharedConfig, 'getDevicePerformanceClass', {
    before(ctx) {
      try {
        if (featureActive()) ctx.setReturnValue(2)
      } catch {
      }
    },
  })
} catch (error) {
  console.warn('round-enhancer: perf class hook unavailable', error)
}

// --- hook 2: camera id remap on characteristics requests ---

try {
  xg.xposed.hookAllOverloads(CameraManagerCls, 'getCameraCharacteristics', {
    before(ctx) {
      if (inProbe) return
      try {
        const id = jstr(ctx.args[0])
        if (id === '') return
        const target = targetPhysicalId()
        if (target === null || target === id) return
        if (id === '0' || !cfg.rearOnly) ctx.args[0] = target
      } catch {
      }
    },
  })
} catch (error) {
  console.warn('round-enhancer: characteristics hook unavailable', error)
}

// --- hook 3: camera id remap on open (the effective lens selection) ---

try {
  xg.xposed.hookAllOverloads(CameraManagerCls, 'openCamera', {
    before(ctx) {
      try {
        const req = jstr(ctx.args[0])
        if (req === '') return
        const mgr = ctx.thisObject as JavaObject | null
        if (mgr === null) return
        // cache the requested camera first; the nested characteristics hook phase is
        // skipped by the engine recursion rule, so this read is never remapped itself
        updateCharsCache(req, mgr.call('getCameraCharacteristics', req) as JavaObject | null)
        let actual = req
        if (forceBackAt > 0 && Date.now() - forceBackAt <= 3000 && req === '1') {
          ctx.args[0] = '0'
          actual = '0'
          forceBackAt = 0
        }
        const target = targetPhysicalId()
        if (target !== null && target !== actual) {
          if (!cfg.rearOnly || activeIsBack) {
            try {
              const mChars = mgr.call('getCameraCharacteristics', target) as JavaObject | null
              ctx.args[0] = target
              actual = target
              updateCharsCache(actual, mChars)
            } catch {
            }
          }
        }
        runOnUi(() => updateBarHighlight())
      } catch {
      }
    },
  })
} catch (error) {
  console.warn('round-enhancer: openCamera hook unavailable', error)
}

// --- hook 4: CaptureRequest.Builder.set — zoom, OIS, EIS, crop conversion ---

function applyBuilderSet(ctx: xg.xposed.MethodHookContext): void {
  try {
    const key = ctx.args[0] as JavaObject | null
    if (key === null || key === undefined) return
    const name = jstr(key.call('getName'))
    if (name === '') return

    if (name.includes('scaler.cropRegion')) {
      if (zoomOverrideActive()) {
        if (activeArrayRect !== null) ctx.args[1] = activeArrayRect
        else ctx.setReturnValue(null)
        return
      }
      if (
        activeCameraId === '0'
        && cfg.convertCrop
        && ctx.args[1] !== null && ctx.args[1] !== undefined
        && activeArrayRect !== null
      ) {
        try {
          const aw = Number(activeArrayRect.call('width'))
          const cw = Number((ctx.args[1] as JavaObject).call('width'))
          if (cw > 0 && aw > 0) {
            const ratio = aw / cw
            const lo = Math.max(0.1, minZoom || 1)
            const hi = Math.max(lo, maxZoom || 10)
            convertedZoomRatio = Math.min(hi, Math.max(lo, ratio))
            ctx.args[1] = activeArrayRect
          }
        } catch {
        }
      }
    } else if (name.includes('control.zoomRatio')) {
      if (zoomOverrideActive()) {
        const tz = targetZoom()
        if (tz !== null) ctx.args[1] = boxFloat(tz)
      } else if (ctx.args[1] !== null && ctx.args[1] !== undefined) {
        const v = Number(ctx.args[1])
        if (!Number.isNaN(v)) {
          const lo = Math.max(0.1, minZoom || 1)
          const hi = Math.max(lo, maxZoom || 10)
          ctx.args[1] = boxFloat(Math.min(hi, Math.max(lo, v)))
          convertedZoomRatio = null
        }
      }
    } else if (name.includes('control.aeTargetFpsRange')) {
      const clamped = clampFpsRange(ctx.args[1] as JavaObject | null)
      if (clamped !== null) ctx.args[1] = clamped
    } else if (name.includes('lens.opticalStabilizationMode')) {
      const mode = pickOis()
      if (mode !== null) ctx.args[1] = boxInt(mode)
    } else if (name.includes('control.videoStabilizationMode')) {
      if (cfg.eis) {
        const mode = pickEis()
        if (mode !== null) ctx.args[1] = boxInt(mode)
      }
    }
  } catch {
  }
}

try {
  const setDesc = 'set(Landroid/hardware/camera2/CaptureRequest$Key;Ljava/lang/Object;)V'
  try {
    const SetMethod = CaptureRequestBuilder.getDeclaredMethod(setDesc)
    xg.xposed.hookMethod(SetMethod, {
      before(ctx) {
        applyBuilderSet(ctx)
      },
    })
  } catch {
    xg.xposed.hookAllOverloads(CaptureRequestBuilder, 'set', {
      before(ctx) {
        if (ctx.args.length === 2) applyBuilderSet(ctx)
      },
    })
  }
} catch (error) {
  console.warn('round-enhancer: builder set hook unavailable', error)
}

// --- hook 5: CaptureRequest.Builder.build — final zoom/OIS/EIS enforcement ---

try {
  xg.xposed.hookAllOverloads(CaptureRequestBuilder, 'build', {
    before(ctx) {
      const builder = ctx.thisObject as JavaObject | null
      if (builder === null) return
      try {
        const zoomKey = CaptureRequest.getStaticField('CONTROL_ZOOM_RATIO') as JavaObject | null
        if (zoomOverrideActive()) {
          const tz = targetZoom()
          if (tz !== null && zoomKey !== null) builder.call('set', zoomKey, boxFloat(tz))
        } else if (activeCameraId === '0' && convertedZoomRatio !== null && zoomKey !== null) {
          builder.call('set', zoomKey, boxFloat(convertedZoomRatio))
        }
        const ois = pickOis()
        if (ois !== null) {
          builder.call('set', CaptureRequest.getStaticField('LENS_OPTICAL_STABILIZATION_MODE'), boxInt(ois))
        }
        if (cfg.eis) {
          const eis = pickEis()
          if (eis !== null) {
            builder.call('set', CaptureRequest.getStaticField('CONTROL_VIDEO_STABILIZATION_MODE'), boxInt(eis))
          }
        }
      } catch {
      }
    },
  })
} catch (error) {
  console.warn('round-enhancer: builder build hook unavailable', error)
}

// --- hook 6: the live lens bar on the round camera view ---

function parseLiveIds(): { id: string; label: string }[] {
  const defaults: Record<string, string> = { '0': 'Auto', '2': '1x', '3': '3.76x', '4': '0.68x', '5': 'Aux' }
  const items: { id: string; label: string }[] = []
  for (const part of cfg.liveIds.split(',')) {
    const p = part.trim()
    if (p === '') continue
    let id = p
    let label = ''
    if (p.includes(':')) {
      const idx = p.indexOf(':')
      id = p.slice(0, idx).trim()
      label = p.slice(idx + 1).trim()
    }
    if (id !== '') items.push({ id, label: label !== '' ? label : (defaults[id] ?? `ID ${id}`) })
  }
  if (items.length === 0) items.push({ id: '4', label: '0.68x' }, { id: '2', label: '1x' }, { id: '3', label: '3.76x' })
  return items.slice(0, 5)
}

const LensClick = xg.jvm.defineClass({
  interfaces: [OnClickListenerCls],
  fields: { target: 'int' },
  methods: {
    onClick: {
      params: ['android.view.View'],
      returns: 'void',
      body(self) {
        onLensTap(Number(self.getField('target')))
      },
    },
  },
})

function onLensTap(slot: number): void {
  const items = parseLiveIds()
  const item = items[slot]
  if (item === undefined) return
  livePhysicalId = item.id === '0' ? null : item.id
  forceBackAt = livePhysicalId === null ? 0 : Date.now()
  // best-effort camera re-creation; if the view has no such method, the lens
  // simply applies on the next camera open
  if (currentView !== null) {
    try {
      currentView.call('switchCamera')
    } catch {
    }
  }
  runOnUi(() => updateBarHighlight())
  try {
    void xg.ui.bulletin({ text: t('applied').replace('{n}', item.label), icon: xg.icons.common('check') }).catch(() => {})
  } catch {
  }
}

function densityOf(context: JavaObject): number {
  try {
    const metrics = context.call('getResources').call('getDisplayMetrics') as JavaObject
    return Number(metrics.getField('density')) || 3.0
  } catch {
    return 3.0
  }
}

function updateBarHighlight(): void {
  if (barButtons.length === 0) return
  try {
    const activeId = targetPhysicalId() ?? activeCameraId
    for (const { btn, id } of barButtons) {
      try {
        const bg = new GradientDrawableCls()
        bg.call('setCornerRadius', 22.0)
        bg.call('setColor', activeId !== null && String(activeId) === id ? (0xFF3390EC | 0) : (0xCC111111 | 0))
        btn.call('setBackground', bg)
      } catch {
      }
    }
  } catch {
  }
}

function buildBar(view: JavaObject): void {
  try {
    const tag = 'rvce_live_lens_bar'
    const existing = view.call('findViewWithTag', tag) as JavaObject | null
    if (existing !== null && existing !== undefined) {
      existing.call('setVisibility', 0)
      existing.call('bringToFront')
      updateBarHighlight()
      return
    }
    const context = view.call('getContext') as JavaObject
    const density = densityOf(context)
    const dp = (v: number): number => Math.round(v * density)

    const bar = new LinearLayoutCls(context)
    bar.call('setTag', tag)
    bar.call('setOrientation', 0)
    bar.call('setGravity', GravityCls.getStaticField('CENTER'))
    try {
      bar.call('setElevation', 32.0 * density)
    } catch {
    }

    const items = parseLiveIds()
    barButtons = []
    items.forEach((item, index) => {
      const btn = new TextViewCls(context)
      btn.call('setText', item.label)
      btn.call('setTextColor', -1)
      btn.call('setTextSize', 1, 13.0)
      btn.call('setPadding', dp(14), dp(8), dp(14), dp(8))
      btn.call('setClickable', true)
      const bg = new GradientDrawableCls()
      bg.call('setCornerRadius', 22.0 * density)
      bg.call('setColor', 0xCC111111 | 0)
      btn.call('setBackground', bg)
      const lp = new LinearLayoutLpCls(-2, -2)
      lp.call('setMargins', dp(5), 0, dp(5), 0)
      btn.call('setLayoutParams', lp)
      const listener = new LensClick()
      listener.setField('target', index)
      btn.call('setOnClickListener', listener)
      bar.call('addView', btn)
      barButtons.push({ btn, id: item.id })
    })

    const lpBar = new FrameLayoutLpCls(-2, -2)
    // TOP | CENTER_HORIZONTAL
    lpBar.setField('gravity', Number(GravityCls.getStaticField('TOP')) | Number(GravityCls.getStaticField('CENTER_HORIZONTAL')))
    lpBar.setField('topMargin', dp(84))
    view.call('addView', bar, lpBar)
    bar.call('bringToFront')
    updateBarHighlight()
  } catch (error) {
    console.warn('round-enhancer: lens bar build failed', error)
  }
}

try {
  xg.xposed.hookAllConstructors(InstantCameraView2, {
    after(ctx) {
      const view = ctx.thisObject as JavaObject | null
      if (view === null) return
      // drop the previous recorder's view tree before holding a new one, and sweep on unload
      if (currentView !== view) {
        currentView = null
        barButtons = []
      }
      currentView = view
      if (!cfg.liveSwitcher) return
      runOnUi(() => buildBar(view))
    },
  })
} catch (error) {
  console.warn('round-enhancer: camera view hook unavailable', error)
}

xg.onUnload(() => {
  currentView = null
  barButtons = []
})

// --- hook 7: HEVC for round videos ---

try {
  const CreateVideoFormat = MediaFormatCls.getDeclaredMethod('createVideoFormat(Ljava/lang/String;II)Landroid/media/MediaFormat;')
  xg.xposed.hookMethod(CreateVideoFormat, {
    before(ctx) {
      try {
        const w = Number(ctx.args[1])
        const h = Number(ctx.args[2])
        if (w > 0 && w === h) roundTriggerAt = Date.now()
        if (cfg.hevc && jstr(ctx.args[0]) === MIME_AVC && w > 0 && w === h) {
          ctx.args[0] = MIME_HEVC
        }
      } catch {
      }
    },
  })
} catch (error) {
  console.warn('round-enhancer: createVideoFormat hook unavailable', error)
}

try {
  const CreateEncoder = MediaCodecCls.getDeclaredMethod('createEncoderByType(Ljava/lang/String;)Landroid/media/MediaCodec;')
  xg.xposed.hookMethod(CreateEncoder, {
    before(ctx) {
      if (!cfg.hevc) return
      try {
        if (jstr(ctx.args[0]) !== MIME_AVC) return
        if (Date.now() - roundTriggerAt < 300) ctx.args[0] = MIME_HEVC
      } catch {
      }
    },
  })
} catch (error) {
  console.warn('round-enhancer: createEncoderByType hook unavailable', error)
}

try {
  xg.xposed.hookAllOverloads(MediaCodecCls, 'configure', {
    before(ctx) {
      if (!cfg.hevc) return
      try {
        const fmt = ctx.args[0] as JavaObject | null
        if (fmt === null || fmt === undefined) return
        const fresh = Date.now() - roundTriggerAt < 300
        let active = fresh
        if (!active) {
          try {
            const w = Number(fmt.call('getInteger', 'width'))
            const h = Number(fmt.call('getInteger', 'height'))
            if (w > 0 && w === h) {
              roundTriggerAt = Date.now()
              active = true
            }
          } catch {
          }
        }
        if (!active) return
        if (jstr(fmt.call('getString', 'mime')) === MIME_AVC) {
          fmt.call('setString', 'mime', MIME_HEVC)
        }
      } catch {
      }
    },
  })
} catch (error) {
  console.warn('round-enhancer: configure hook unavailable', error)
}

// --- settings page ---

const LENS_MODES = [
  'Default (logical ID 0 / Auto)',
  'Ultrawide direct (physical ID 4)',
  'Telephoto direct (physical ID 3)',
  'Manual camera ID',
  'Ultrawide (0.68x zoom ratio)',
  'Telephoto (3.76x zoom ratio)',
  'Custom zoom ratio',
  'Main direct (physical ID 2)',
]

const EIS_MODES = [
  { en: 'Auto (preview + video if supported)', ru: 'Авто (превью + видео, если поддерживается)', fa: 'خودکار (پیش‌نمایش + ویدیو در صورت پشتیبانی)' },
  { en: 'Video stabilization ON', ru: 'Стабилизация видео вкл.', fa: 'لرزش‌گیر ویدیو روشن' },
  { en: 'Preview stabilization (Android 13+)', ru: 'Стабилизация превью (Android 13+)', fa: 'لرزش‌گیر پیش‌نمایش (اندروید ۱۳+)' },
]

function eisModeLabel(i: number): string {
  const m = EIS_MODES[i]
  const lang = ((): 'en' | 'ru' | 'fa' => {
    try {
      const s = xg.info().language.toLowerCase()
      if (s.startsWith('fa')) return 'fa'
      if (s.startsWith('ru')) return 'ru'
    } catch {
    }
    return 'en'
  })()
  return m[lang] ?? m.en
}

function deviceName(): string {
  try {
    const model = jstr(BuildCls.getStaticField('MODEL'))
    const device = jstr(BuildCls.getStaticField('DEVICE'))
    if (model !== '') return device !== '' ? `${model} (${device})` : model
  } catch {
  }
  return '—'
}

function promptNumber(title: string, hint: string, value: string, apply: (v: string) => void): void {
  void (async () => {
    const answer = await xg.ui.prompt({ title, hint, value })
    if (answer === null) return
    apply(answer)
    saveCfg()
    page.invalidate()
  })()
}

const page = xg.ui.settingsPage({
  title: t('title'),
  items: () => {
    const m = lensMode()
    const items: xg.UIElement[] = [
      xg.ui.separator(`${t('device')}: ${deviceName()}`),
      xg.ui.separator(`${t('cameras')}: ${probeCameras()}`),
      xg.ui.check({
        text: t('switcher'),
        subtitle: t('switcherSub'),
        icon: xg.icons.common('eye'),
        checked: cfg.liveSwitcher,
        onChange: () => {
          cfg.liveSwitcher = !cfg.liveSwitcher
          saveCfg()
          page.invalidate()
        },
      }),
      xg.ui.button({
        text: t('liveIds'),
        subtitle: cfg.liveIds,
        icon: xg.icons.common('group'),
        onClick: () => promptNumber(t('liveIds'), t('liveIdsHint'), cfg.liveIds, v => { cfg.liveIds = v.trim() === '' ? '4:0.68x, 2:1x, 3:3.76x' : v }),
      }),
      xg.ui.select({
        text: t('lensMode'),
        items: LENS_MODES,
        selected: m,
        icon: xg.icons.common('settings'),
        onChange: (index: number) => {
          cfg.lensMode = index
          livePhysicalId = null
          forceBackAt = 0
          saveCfg()
          page.invalidate()
        },
      }),
    ]
    if (m === 6) {
      items.push(
        xg.ui.button({
          text: t('customZoom'),
          subtitle: String(cfg.customZoom),
          icon: xg.icons.common('refresh'),
          onClick: () => promptNumber(t('customZoom'), t('customZoomHint'), String(cfg.customZoom), v => { cfg.customZoom = clampFloat(v.replace(',', '.'), 0.1, 100, 3.76) }),
        }),
      )
    } else if (m === 3) {
      items.push(
        xg.ui.button({
          text: t('manualIds'),
          subtitle: cfg.manualIds === '' ? '0, 1, 2, 3, 4, 5' : cfg.manualIds,
          icon: xg.icons.common('info'),
          onClick: () => promptNumber(t('manualIds'), t('liveIdsHint'), cfg.manualIds, v => { cfg.manualIds = v }),
        }),
        xg.ui.button({
          text: t('manualId'),
          subtitle: cfg.manualActiveId === '' ? '2' : cfg.manualActiveId,
          icon: xg.icons.common('pin'),
          onClick: () => promptNumber(t('manualId'), t('manualIdHint'), cfg.manualActiveId, v => { cfg.manualActiveId = v.trim().split(',')[0].trim() }),
        }),
      )
    }
    items.push(
      xg.ui.check({
        text: t('convertCrop'),
        subtitle: t('convertCropSub'),
        icon: xg.icons.common('refresh'),
        checked: cfg.convertCrop,
        onChange: () => {
          cfg.convertCrop = !cfg.convertCrop
          saveCfg()
          page.invalidate()
        },
      }),
      xg.ui.check({
        text: t('rearOnly'),
        subtitle: t('rearOnlySub'),
        icon: xg.icons.common('eyeOff'),
        checked: cfg.rearOnly,
        onChange: () => {
          cfg.rearOnly = !cfg.rearOnly
          saveCfg()
          page.invalidate()
        },
      }),
      xg.ui.check({
        text: t('ois'),
        subtitle: t('oisSub'),
        icon: xg.icons.common('check'),
        checked: cfg.ois,
        onChange: () => {
          cfg.ois = !cfg.ois
          saveCfg()
          page.invalidate()
        },
      }),
      xg.ui.check({
        text: t('eis'),
        icon: xg.icons.common('star'),
        checked: cfg.eis,
        onChange: () => {
          cfg.eis = !cfg.eis
          saveCfg()
          page.invalidate()
        },
      }),
      xg.ui.select({
        text: t('eisMode'),
        items: EIS_MODES.map((_, i) => eisModeLabel(i)),
        selected: cfg.eisMode,
        icon: xg.icons.common('settings'),
        onChange: (index: number) => {
          cfg.eisMode = index
          saveCfg()
          page.invalidate()
        },
      }),
      xg.ui.check({
        text: t('hevc'),
        icon: xg.icons.common('forward'),
        checked: cfg.hevc,
        onChange: () => {
          cfg.hevc = !cfg.hevc
          saveCfg()
          page.invalidate()
        },
      }),
      xg.ui.separator(t('hevcWarn')),
      xg.ui.separator(t('nativeQuality')),
    )
    return items
  },
})

xg.registerSettings(page)

console.log('round-enhancer ready')
