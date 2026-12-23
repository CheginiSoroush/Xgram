// MK Weather — port of the exteraGram plugin "MKWeather" (0.1.0 by @ffs_tmp_info).
// `.weather <city>` fetches current weather from OpenWeatherMap and sends a card into
// the chat; without a city it resolves one by IP; `.weatherkey <key>` stores the user's
// free OpenWeatherMap key. The original also accepted `.погода`; both spellings work.
//
// Port changes per the audit (§1.2):
// - The GeoIP fallback used http://ip-api.com (cleartext). Replaced with https://ipwho.is
//   (same "city by IP" behaviour, TLS-protected).
// - The language selector and the author donate/GitHub promo rows are dropped; the UI
//   language follows the app language (en/fa/ru), and the weather `lang` parameter is
//   derived from it as well.
// - The blocking spinner dialog is replaced by a bulletin; the reply is sent through the
//   account API.

import { makeT, type Strings } from '../shared/util.js'
const STRINGS: Strings = {
  title: { en: 'MK Weather', ru: 'MK Weather', fa: 'MK Weather' },
  units: { en: 'Units', ru: 'Единицы измерения', fa: 'واحد دما' },
  unitC: { en: 'Celsius', ru: 'Цельсий', fa: 'سلسیوس' },
  unitF: { en: 'Fahrenheit', ru: 'Фаренгейт', fa: 'فارنهایت' },
  apiKey: { en: 'OpenWeatherMap API key', ru: 'API-ключ OpenWeatherMap', fa: 'کلید API در OpenWeatherMap' },
  apiKeyInfo: {
    en: 'Get a free key at openweathermap.org and save it here or with .weatherkey <key>',
    ru: 'Получите бесплатный ключ на openweathermap.org и сохраните здесь или через .weatherkey <ключ>',
    fa: 'یک کلید رایگان از openweathermap.org بگیرید و اینجا یا با weatherkey. ذخیره کنید',
  },
  keySaved: { en: 'API key saved', ru: 'API-ключ сохранён', fa: 'کلید API ذخیره شد' },
  keyEmpty: { en: 'The key cannot be empty', ru: 'Ключ не может быть пустым', fa: 'کلید نمی‌تواند خالی باشد' },
  noKey: { en: 'No API key set — see the plugin settings', ru: 'API-ключ не задан — см. настройки плагина', fa: 'کلید API تنظیم نشده — تنظیمات افزونه را ببینید' },
  geoipFailed: { en: 'Could not determine the city by IP', ru: 'Не удалось определить город по IP', fa: 'تعیین شهر با IP ممکن نشد' },
  noCity: { en: 'Please specify a city, e.g. .weather London', ru: 'Укажите город, например: .weather Москва', fa: 'لطفاً یک شهر بنویسید، مثلاً weather. تهران' },
  cityNotFound: { en: "City '{city}' not found", ru: "Город «{city}» не найден", fa: "شهر «{city}» پیدا نشد" },
  apiInvalid: { en: 'Invalid or inactive API key', ru: 'Неверный или неактивный API-ключ', fa: 'کلید API نامعتبر یا غیرفعال است' },
  apiError: { en: 'API error: {code}', ru: 'Ошибка API: {code}', fa: 'خطای API: {code}' },
  weatherIn: { en: 'Weather in', ru: 'Погода в', fa: 'آب و هوا در' },
  feels: { en: 'feels like', ru: 'ощущается как', fa: 'به نظر می‌رسد' },
  humidity: { en: 'Humidity', ru: 'Влажность', fa: 'رطوبت' },
  wind: { en: 'Wind', ru: 'Ветер', fa: 'باد' },
  mps: { en: 'm/s', ru: 'м/с', fa: 'م/ث' },
  mph: { en: 'mph', ru: 'миль/ч', fa: 'مایل/ساعت' },
}

const t = makeT(STRINGS)

const SET_UNITS = 'units'
const SET_API_KEY = 'api_key'
const OWM_BASE = 'https://api.openweathermap.org/data/2.5/weather'
const GEOIP_URL = 'https://ipwho.is/'

function units(): number {
  return localStorage.getItem(SET_UNITS) === '1' ? 1 : 0
}

function apiKey(): string {
  return (localStorage.getItem(SET_API_KEY) ?? '').trim()
}

// app language -> OpenWeatherMap lang codes we keep
function owmLang(): string {
  const lang = appLangSafe()
  if (lang === 'fa') return 'fa'
  if (lang === 'ru') return 'ru'
  return 'en'
}

function appLangSafe(): string {
  try {
    return xg.info().language.toLowerCase().slice(0, 2)
  } catch {
    return 'en'
  }
}

const WIND_DIRS = ['N', 'NNE', 'NE', 'ENE', 'E', 'ESE', 'SE', 'SSE', 'S', 'SSW', 'SW', 'WSW', 'W', 'WNW', 'NW', 'NNW']

function windDirection(deg: unknown): string {
  if (typeof deg !== 'number' || !Number.isFinite(deg)) return ''
  const index = Math.round(deg / (360 / WIND_DIRS.length))
  return WIND_DIRS[index % WIND_DIRS.length]
}

function weatherIcon(code: unknown): string {
  if (typeof code !== 'number') return '❓'
  if (code >= 200 && code <= 232) return '⛈️'
  if ((code >= 300 && code <= 321) || (code >= 500 && code <= 531)) return '🌧️'
  if (code >= 600 && code <= 622) return '❄️'
  if (code >= 701 && code <= 781) return '🌫️'
  if (code === 800) return '☀️'
  if (code === 801) return '🌤️'
  if (code === 802) return '⛅'
  if (code === 803) return '🌥️'
  if (code === 804) return '☁️'
  return '❓'
}

interface WeatherData {
  name?: unknown
  sys?: { country?: unknown }
  weather?: Array<{ id?: unknown; description?: unknown }>
  main?: { temp?: unknown; feels_like?: unknown; humidity?: unknown }
  wind?: { speed?: unknown; deg?: unknown }
}

function formatWeather(data: WeatherData): string {
  const unitSymbol = units() === 0 ? '°C' : '°F'
  const windUnit = units() === 0 ? t('mps') : t('mph')
  const city = String(data.name ?? 'N/A')
  const country = String(data.sys?.country ?? '')
  const description = String(data.weather?.[0]?.description ?? 'N/A')
  const icon = weatherIcon(data.weather?.[0]?.id)
  const temp = String(data.main?.temp ?? 'N/A')
  const feels = String(data.main?.feels_like ?? 'N/A')
  const humidity = String(data.main?.humidity ?? 'N/A')
  const speed = String(data.wind?.speed ?? 'N/A')
  const dir = windDirection(data.wind?.deg)
  const dirPart = dir === '' ? '' : ` (${dir})`
  return `${icon} *${t('weatherIn')} ${city}${country === '' ? '' : ', ' + country}:*\n• ${description}\n• ${temp}${unitSymbol} (${t('feels')}: ${feels}${unitSymbol})\n• *${t('humidity')}:* ${humidity}%\n• *${t('wind')}:* ${speed} ${windUnit}${dirPart}`
}

async function fetchCityByIp(): Promise<string | null> {
  try {
    const response = await fetch(GEOIP_URL)
    const data = (await response.json()) as Record<string, unknown>
    if (data.city !== undefined && data.city !== null && String(data.city) !== '') return String(data.city)
    return null
  } catch {
    return null
  }
}

async function fetchWeatherCard(city: string, key: string): Promise<string> {
  const unitParam = units() === 0 ? 'metric' : 'imperial'
  const url = `${OWM_BASE}?q=${encodeURIComponent(city)}&appid=${encodeURIComponent(key)}&units=${unitParam}&lang=${owmLang()}`
  const response = await fetch(url)
  if (response.status === 404) throw new Error('not-found')
  if (response.status === 401) throw new Error('bad-key')
  if (!response.ok) throw new Error(`api-${response.status}`)
  const data = (await response.json()) as WeatherData
  return formatWeather(data)
}

xg.interceptSendMessage({}, ctx => {
  const text = ctx.message.text.text.trim()
  const lower = text.toLowerCase()
  // .weatherkey must be matched before the .weather prefix, otherwise the key command
  // (with or without a trailing space) is swallowed by the weather lookup
  const isKey = lower.startsWith('.weatherkey') && (lower.length === 11 || /\s/.test(lower.slice(11)))
  const isWeather = lower.startsWith('.weather') || lower.startsWith('.погода')
  if (!isKey && !isWeather) return 'send'
  const replyTo = ctx.message.reply?.messageId

  if (isKey) {
    const key = lower.length === 11 ? '' : text.slice('.weatherkey'.length).trim()
    if (key === '') {
      void xg.ui.bulletin({ text: t('keyEmpty'), icon: xg.icons.animation('error') })
    } else {
      localStorage.setItem(SET_API_KEY, key)
      void xg.ui.bulletin({ text: t('keySaved'), icon: xg.icons.animation('success') })
    }
    return 'drop'
  }

  const parts = text.split(' ')
  const city = parts.length > 1 ? parts.slice(1).join(' ').trim() : ''

  void (async () => {
    try {
      const key = apiKey()
      if (key === '') {
        void xg.ui.bulletin({ text: t('noKey'), icon: xg.icons.animation('error') })
        return
      }
      let target = city
      if (target === '') {
        const ipCity = await fetchCityByIp()
        if (ipCity === null) {
          void xg.ui.bulletin({ text: t('geoipFailed'), icon: xg.icons.animation('error') })
          return
        }
        target = ipCity
      }
      let card: string
      try {
        card = await fetchWeatherCard(target, key)
      } catch (error) {
        const messageText = error instanceof Error ? error.message : String(error)
        if (messageText === 'not-found') {
          void xg.ui.bulletin({ text: t('cityNotFound').replace('{city}', target), icon: xg.icons.animation('error') })
        } else if (messageText === 'bad-key') {
          void xg.ui.bulletin({ text: t('apiInvalid'), icon: xg.icons.animation('error') })
        } else {
          void xg.ui.bulletin({ text: t('apiError').replace('{code}', messageText.replace('api-', '')), icon: xg.icons.animation('error') })
        }
        return
      }
      // the card carries *bold* markers: send it through the markdown parser (a plain string is
      // delivered verbatim, so every reply showed literal asterisks)
      await ctx.account.sendMessage(ctx.message.peer, xg.utils.md(card), {
        replyToMessageId: replyTo,
        topicId: ctx.message.topicId ?? undefined,
      })
    } catch {
      void xg.ui.bulletin({ text: t('apiError').replace('{code}', 'network'), icon: xg.icons.animation('error') })
    }
  })()
  return 'drop'
})

const page = xg.ui.settingsPage({
  title: 'MK Weather',
  items: () => {
    const items: xg.UIElement[] = [
      xg.ui.header(t('units')),
      xg.ui.select({
        id: 'units',
        text: t('units'),
        icon: xg.icons.common('info'),
        items: [t('unitC'), t('unitF')],
        selected: units(),
        onChange: index => {
          localStorage.setItem(SET_UNITS, String(index))
          page.invalidate()
        },
      }),
      xg.ui.header(t('apiKey')),
      xg.ui.button({
        id: 'api-key',
        text: t('apiKey'),
        subtitle: apiKey() === '' ? '—' : '•'.repeat(8),
        icon: xg.icons.common('lock'),
        onClick: () => {
          void (async () => {
            const value = await xg.ui.prompt({ title: t('apiKey'), hint: t('apiKeyInfo'), value: apiKey() })
            if (value === null) return
            const trimmed = value.trim()
            if (trimmed === '') {
              void xg.ui.bulletin({ text: t('keyEmpty'), icon: xg.icons.animation('error') })
              return
            }
            localStorage.setItem(SET_API_KEY, trimmed)
            void xg.ui.bulletin({ text: t('keySaved'), icon: xg.icons.animation('success') })
            page.invalidate()
          })()
        },
      }),
      xg.ui.separator(t('apiKeyInfo')),
    ]
    return items
  },
})

void xg.registerSettings(page)
