// Hold 2x Anywhere — port of the exteraGram plugin "hold_2x_anywhere" (Muse v1.1.0).
// Long-pressing anywhere on a video plays it forward at 2x instead of rewinding on the
// left side; release restores normal speed. Long videos use the same 2x speed control
// instead of the stock seek-by-seconds fast-forward.
// Audit (porting guide §1.2): the original is pure JVM hooking — no network, no exec,
// no self-update. Ported 1:1, including the scale>1.35 guard (zoomed media keeps pinch
// behaviour) and the <8 s guard (tiny clips keep stock behaviour).
// Behaviour notes verified against stock Telegram sources (VideoPlayerRewinder,
// OldVideoPlayerRewinder, PhotoViewer); field names need an on-device check — every
// failure path falls back to the stock method untouched.

const Rewinder = xg.jvm.cls('org.telegram.messenger.video.VideoPlayerRewinder')
const OldRewinder = xg.jvm.cls('org.telegram.messenger.video.OldVideoPlayerRewinder')
const PhotoViewer = xg.jvm.cls('org.telegram.ui.PhotoViewer')

// androidx.media3.common.C.TIME_UNSET
const TIME_UNSET = -9223372036854775807

// VideoPlayerRewinder sets its initial speed from the `forward` flag alone
// (forward -> +2.0x, backward -> -2.0x), so forcing it makes a left-side long press
// identical to a right-side one. This covers callers other than PhotoViewer
// (e.g. web-view videos).
function forceForward(ctx: xg.xposed.MethodHookContext): void {
  if (ctx.args.length > 1) ctx.args[1] = true
}

xg.xposed.hookAllOverloads(Rewinder, 'startRewind', { before: forceForward })
// Legacy seek rewind; only reached if the PhotoViewer hook below fails, where forcing
// forward keeps the v1 behaviour.
xg.xposed.hookAllOverloads(OldRewinder, 'startRewind', { before: forceForward })

// Replace PhotoViewer.onLongPress() (the no-arg overload). Stock behaviour splits by
// duration: videos up to 3 minutes use VideoPlayerRewinder (temporary 2x), longer videos
// use OldVideoPlayerRewinder (seek-by-seconds, middle third inactive). Routing every long
// press through VideoPlayerRewinder with forward=true gives hold-anywhere 2x at any
// duration. The touch handler already cancels videoPlayerRewinder on release and forwards
// move events to it, so slide-to-adjust keeps working.
xg.xposed.hookAllOverloads(PhotoViewer, 'onLongPress', {
  before(ctx) {
    if (ctx.args.length > 0) return // onLongPress(MotionEvent) is an empty override; ignore
    const viewer = ctx.thisObject
    if (viewer === null) return

    let videoPlayer: JavaObject | null = null
    try {
      videoPlayer = viewer.getField('videoPlayer')
    } catch {
      return
    }
    if (videoPlayer === null) return

    try {
      const scale = viewer.getField('scale')
      if (typeof scale === 'number' && scale > 1.35) return
    } catch {
    }

    let current = 0
    let total = 0
    try {
      current = Number(videoPlayer.call('getCurrentPosition'))
      total = Number(videoPlayer.call('getDuration'))
    } catch {
      return
    }
    if (current <= TIME_UNSET / 2 || total < 8 * 1000) {
      ctx.setReturnValue(null)
      return
    }

    let rewinder: JavaObject | null = null
    try {
      rewinder = viewer.getField('videoPlayerRewinder')
    } catch {
      return
    }
    if (rewinder === null) return

    let longPressX = 0.0
    let currentSpeed = 1.0
    let seekSpeedDrawable: JavaObject | null = null
    try {
      const v = viewer.getField('longPressX')
      if (typeof v === 'number') longPressX = v
    } catch {
    }
    try {
      const v = viewer.getField('currentVideoSpeed')
      if (typeof v === 'number' && v > 0) currentSpeed = v
    } catch {
    }
    try {
      seekSpeedDrawable = viewer.getField('seekSpeedDrawable')
    } catch {
    }

    try {
      rewinder.call('startRewind', videoPlayer, true, longPressX, currentSpeed, seekSpeedDrawable)
      ctx.setReturnValue(null)
    } catch (error) {
      console.warn('hold-2x: startRewind failed', error)
    }
  },
})

// --- settings: a short explanation page; nothing to configure ---

const page = xg.ui.settingsPage({
  title: 'Hold 2x Anywhere',
  items: () => [
    xg.ui.separator('Long-press anywhere on a video to play it at 2x; release to stop'),
    xg.ui.separator('Zoomed-in media and clips under 8 seconds keep the stock behaviour'),
  ],
})

xg.registerSettings(page)

console.log('hold-2x ready')

// (module marker: keeps this file’s scope isolated from other plugins)
export {}
