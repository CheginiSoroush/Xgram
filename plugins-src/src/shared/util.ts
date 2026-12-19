export type Lang = 'fa' | 'en' | 'uk' | 'ru'

/** The app language, mapped onto the languages the bundled plugins translate for. */
export function appLang(): Lang {
  try {
    const short = xg.info().language.toLowerCase()
    if (short.startsWith('fa')) return 'fa'
    if (short.startsWith('uk')) return 'uk'
    if (short.startsWith('ru')) return 'ru'
  } catch {
  }
  return 'en'
}

export type Strings = Record<string, Partial<Record<Lang, string>>>

/** Build a lookup that falls back `lang` -> `en` -> the key itself. */
export function makeT(strings: Strings): (key: string) => string {
  const lang = appLang()
  return (key: string) => strings[key]?.[lang] ?? strings[key]?.en ?? key
}

export function pick(map: Record<Lang, string>): string {
  const lang = appLang()
  return map[lang] ?? map.en
}

/** A human name for a dialog, or the raw id when the peer is unknown. */
export function dialogName(account: xg.Account, dialogId: number): string {
  try {
    const peer = account.getPeer(dialogId)
    if (peer !== null) {
      if (peer._ === 'user') {
        const name = [peer.first_name, peer.last_name].filter(Boolean).join(' ').trim()
        if (name !== '') return name
      }
      else if ('title' in peer && typeof peer.title === 'string' && peer.title !== '') {
        return peer.title
      }
    }
  } catch {
  }
  return String(dialogId)
}

/** Read a JSON value from localStorage, or the fallback when missing or broken. */
export function loadJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key)
    if (raw === null) return fallback
    return JSON.parse(raw) as T
  } catch {
    return fallback
  }
}

export function saveJson(key: string, value: unknown): void {
  try {
    localStorage.setItem(key, JSON.stringify(value))
  } catch (error) {
    console.warn('saveJson failed', key, error)
  }
}
