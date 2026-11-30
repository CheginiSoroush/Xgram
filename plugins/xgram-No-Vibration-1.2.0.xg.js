// ==XgPlugin==
// @name         No Vibration
// @id           xgram.no-vibration
// @author       Xgram
// @version      1.2.0
// @description  Deprecated. Turns off haptics, vibration and notification vibration, each on its own switch
// @description:uk Застарілий. Вимикає тактильний відгук, вібрацію та вібрацію сповіщень, кожне окремим перемикачем
// @description:ru Устарел. Отключает тактильный отклик, вибрацию и вибрацию уведомлений, каждое отдельным переключателем
// @icon         xg://settings
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @plugin-api   1
// @platform     android
// @xg-tags  tools
// ==/XgPlugin==


// src/i18n.ts
function appLang() {
  try {
    const LocaleController = xg.jvm.cls("org.telegram.messenger.LocaleController");
    const short = String(LocaleController.callStatic("getInstance").call("getCurrentLocaleInfo").getField("shortName")).toLowerCase();
    if (short.startsWith("uk")) return "uk";
    if (short.startsWith("ru")) return "ru";
  } catch {
  }
  return "en";
}
var STRINGS = {
  haptics: {
    en: "Block haptic feedback",
    uk: "Вимкнути тактильний відгук",
    ru: "Отключить тактильный отклик"
  },
  hapticsInfo: {
    en: "Taps, long presses and keyboard feedback.",
    uk: "Дотики, довгі натискання та відгук клавіатури.",
    ru: "Касания, долгие нажатия и отклик клавиатуры."
  },
  vibrator: {
    en: "Block vibration",
    uk: "Вимкнути вібрацію",
    ru: "Отключить вибрацию"
  },
  vibratorInfo: {
    en: "Calls and everything else that asks the vibrator directly.",
    uk: "Дзвінки та все інше, що напряму звертається до вібромотора.",
    ru: "Звонки и всё остальное, что напрямую обращается к вибромотору."
  },
  notifications: {
    en: "Block notification vibration",
    uk: "Вимкнути вібрацію сповіщень",
    ru: "Отключить вибрацию уведомлений"
  },
  notificationsInfo: {
    en: "Vibration set on notifications and their channels.",
    uk: "Вібрація, яку задають сповіщенням та їхнім каналам.",
    ru: "Вибрация, которую задают уведомлениям и их каналам."
  }
};
function t(key) {
  return STRINGS[key][appLang()];
}

// src/index.ts
var KINDS = ["haptics", "vibrator", "notifications"];
var blocked = (kind) => localStorage.getItem(`block.${kind}`) !== "false";
var hooked = 0;
var failed = [];
function hook(kind, className, method, action) {
  try {
    xg.xposed.hookAllOverloads(xg.jvm.cls(className), method, {
      before: (ctx) => {
        if (blocked(kind)) action(ctx);
      }
    });
    hooked++;
  } catch (e) {
    failed.push(`${className}#${method}: ${e.message}`);
  }
}
var skipVoid = (ctx) => ctx.setReturnValue(null);
var skipBool = (ctx) => ctx.setReturnValue(false);
var nullArg0 = (ctx) => {
  ctx.args[0] = null;
};
var falseArg0 = (ctx) => {
  ctx.args[0] = false;
};
var stripVibrateDefault = (ctx) => {
  ctx.args[0] = ctx.args[0] & ~2;
};
for (const cls of [
  "android.os.Vibrator",
  "android.os.SystemVibrator",
  "android.os.SystemVibrator$MultiVibrator",
  "android.os.SystemVibratorManager",
  "android.os.SystemVibratorManager$SingleVibrator",
  "android.os.IVibratorService$Stub$Proxy",
  "android.os.IVibratorManagerService$Stub$Proxy"
]) {
  hook("vibrator", cls, "vibrate", skipVoid);
}
hook("haptics", "android.view.View", "performHapticFeedback", skipBool);
hook("haptics", "android.view.ViewRootImpl", "performHapticFeedback", skipBool);
hook("notifications", "android.app.Notification$Builder", "setVibrate", nullArg0);
hook("notifications", "android.app.Notification$Builder", "setDefaults", stripVibrateDefault);
hook("notifications", "android.app.NotificationChannel", "enableVibration", falseArg0);
hook("notifications", "android.app.NotificationChannel", "setVibrationPattern", nullArg0);
console.log(`no-vibration: hooked ${hooked}, skipped ${failed.length}`);
for (const f of failed) console.log(`  skipped ${f}`);
xg.registerSettings(xg.ui.settingsPage({
  title: "No Vibration",
  items: () => KINDS.map((kind) => xg.ui.check({
    id: kind,
    text: t(kind),
    subtitle: t(`${kind}Info`),
    checked: blocked(kind),
    onChange: (checked) => {
      localStorage.setItem(`block.${kind}`, String(checked));
    }
  }))
}));
