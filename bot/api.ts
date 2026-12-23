const API = () => `https://api.telegram.org/bot${process.env.BOT_TOKEN}`

export class TgError extends Error {
  code: number
  constructor(code: number, message: string) {
    super(message)
    this.code = code
  }
}

export const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms))

async function call(method: string, init: RequestInit): Promise<any> {
  let lastErr: unknown
  let rateLimited = 0
  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      const res = await fetch(`${API()}/${method}`, init)
      const data: any = await res.json()
      if (data.ok) return data.result
      if (data.error_code === 429) {
        rateLimited = data.parameters?.retry_after ?? 3
        await sleep(rateLimited * 1000)
        continue
      }
      throw new TgError(data.error_code ?? 500, data.description ?? 'unknown error')
    } catch (e) {
      if (e instanceof TgError) throw e
      lastErr = e
      await sleep(1500 * (attempt + 1))
    }
  }
  // xgram: exhausting the attempts on 429s used to fall through to a generic
  // 'network failure', so callers branching on TgError codes (broadcast backoff,
  // 403 handling) lost the real reason — surface a 429 TgError instead
  if (rateLimited > 0) throw new TgError(429, `rate limited (retry after ${rateLimited}s)`)
  throw lastErr ?? new Error('network failure')
}

export function tg(method: string, params: Record<string, unknown> = {}) {
  return call(method, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify(params),
  })
}

export function kb(rows: Array<Array<{ text: string; callback_data?: string; url?: string }>>) {
  return { inline_keyboard: rows }
}

export async function sendMessage(chat: string | number, text: string, keyboard?: unknown, preview = false) {
  return tg('sendMessage', {
    chat_id: chat,
    text,
    parse_mode: 'HTML',
    link_preview_options: { is_disabled: !preview },
    ...(keyboard ? { reply_markup: keyboard } : {}),
  })
}

export function answerCallback(id: string, text?: string) {
  return tg('answerCallbackQuery', { callback_query_id: id, ...(text ? { text, show_alert: false } : {}) })
}

export function esc(s: string) {
  // the double quote too: md2html builds href="..." attributes from escaped text, and a raw
  // quote breaks out of the attribute so Telegram rejects the whole message
  return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
}
