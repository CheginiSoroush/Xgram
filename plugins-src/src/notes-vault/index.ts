// Notes Vault — port of the exteraGram plugin "notes_vault" (@koresent).
// Markdown notes that live in your own GitHub repository (GitHub Contents API).
// The original injected a composer button via ChatActivity hooks and drew a custom
// BottomSheet editor with Android span highlighting; both need deep view work, so this port
// uses the declarative seams instead: a chat action opens the vault page, and a message menu
// action saves the picked message text as a note. The settings page lists the notes with
// copy/delete/rename. Full in-app editing of multiline note bodies is not possible with the
// current declarative API and was left out (flagged in the port report).
// The original's debug-log file and its default "koresent/notes" repo are dropped — the repo
// must be the user's own, configured on the plugin page before first use.

import { loadJson, makeT, saveJson, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  title: { en: 'Notes Vault', ru: 'Хранилище заметок', fa: 'گنجینهٔ یادداشت‌ها' },
  openVault: { en: 'Open Notes Vault', ru: 'Открыть хранилище заметок', fa: 'باز کردن گنجینهٔ یادداشت‌ها' },
  saveNote: { en: 'Save to Notes Vault', ru: 'Сохранить в хранилище заметок', fa: 'ذخیره در گنجینهٔ یادداشت‌ها' },
  settings: { en: 'Repository', ru: 'Репозиторий', fa: 'مخزن' },
  token: { en: 'GitHub token', ru: 'Токен GitHub', fa: 'توکن گیت‌هاب' },
  tokenHint: { en: 'ghp_… (repo scope, from github.com/settings/tokens)', ru: 'ghp_… (область repo, с github.com/settings/tokens)', fa: 'ghp_… (دسترسی repo، از github.com/settings/tokens)' },
  tokenSub: { en: 'Stored only on this device', ru: 'Хранится только на этом устройстве', fa: 'فقط روی همین دستگاه ذخیره می‌شود' },
  repo: { en: 'Repository', ru: 'Репозиторий', fa: 'نام مخزن' },
  repoHint: { en: 'username/notes', ru: 'username/notes', fa: 'username/notes' },
  branch: { en: 'Branch', ru: 'Ветка', fa: 'شاخه' },
  vaultPath: { en: 'Folder in the repository', ru: 'Папка в репозитории', fa: 'پوشه در مخزن' },
  vaultPathHint: { en: 'vault', ru: 'vault', fa: 'vault' },
  notes: { en: 'Notes', ru: 'Заметки', fa: 'یادداشت‌ها' },
  newNote: { en: 'New note', ru: 'Новая заметка', fa: 'یادداشت جدید' },
  noteName: { en: 'Note name', ru: 'Имя заметки', fa: 'نام یادداشت' },
  noteNameHint: { en: 'ideas', ru: 'ideas', fa: 'idea' },
  noteText: { en: 'Note text', ru: 'Текст заметки', fa: 'متن یادداشت' },
  refresh: { en: 'Refresh', ru: 'Обновить', fa: 'به‌روزرسانی' },
  copy: { en: 'Copy content', ru: 'Копировать содержимое', fa: 'کپی محتوا' },
  rename: { en: 'Rename', ru: 'Переименовать', fa: 'تغییر نام' },
  delete: { en: 'Delete', ru: 'Удалить', fa: 'حذف' },
  deleteConfirm: { en: 'Delete "{n}" from the repository? This cannot be undone.', ru: 'Удалить «{n}» из репозитория? Это нельзя отменить.', fa: '«{n}» از مخزن حذف شود؟ این کار بازگشت‌پذیر نیست.' },
  empty: { en: 'No notes yet. Save a message into the vault or create one here.', ru: 'Заметок пока нет. Сохраните сообщение в хранилище или создайте заметку здесь.', fa: 'هنوز یادداشتی نیست. پیامی را ذخیره کنید یا همین‌جا یکی بسازید.' },
  emptyRepo: { en: 'Set your GitHub token and repository first', ru: 'Сначала укажите токен GitHub и репозиторий', fa: 'اول توکن گیت‌هاب و مخزن را تنظیم کنید' },
  loading: { en: 'Loading…', ru: 'Загрузка…', fa: 'در حال بارگذاری…' },
  saved: { en: 'Saved to GitHub', ru: 'Сохранено в GitHub', fa: 'در گیت‌هاب ذخیره شد' },
  copied: { en: 'Copied to clipboard', ru: 'Скопировано в буфер обмена', fa: 'در کلیپ‌بورد کپی شد' },
  deleted: { en: 'Deleted', ru: 'Удалено', fa: 'حذف شد' },
  renamed: { en: 'Renamed', ru: 'Переименовано', fa: 'نام عوض شد' },
  listFailed: { en: 'Could not list notes: {e}', ru: 'Не удалось получить список: {e}', fa: 'دریافت فهرست نشد: {e}' },
  tooLarge: { en: 'This note is larger than 1 MB — GitHub only returns big files through git, not the web API', ru: 'Заметка больше 1 МБ — GitHub отдаёт большие файлы только через git, не через веб-API', fa: 'این یادداشت بزرگ‌تر از ۱ مگابایت است — گیت‌هاب فایل‌های بزرگ را فقط از طریق گیت برمی‌گرداند، نه وب‌API' },
  saveFailed: { en: 'Could not save: {e}', ru: 'Не удалось сохранить: {e}', fa: 'ذخیره نشد: {e}' },
  deleteFailed: { en: 'Could not delete: {e}', ru: 'Не удалось удалить: {e}', fa: 'حذف نشد: {e}' },
  noText: { en: 'The selected messages have no text to save', ru: 'В выбранных сообщениях нет текста', fa: 'پیام‌های انتخاب‌شده متنی برای ذخیره ندارند' },
  cancel: { en: 'Cancel', ru: 'Отмена', fa: 'لغو' },
  ok: { en: 'OK', ru: 'ОК', fa: 'تأیید' },
  err401: { en: 'Invalid GitHub token (401)', ru: 'Неверный токен GitHub (401)', fa: 'توکن گیت‌هاب نامعتبر است (۴۰۱)' },
  err404: { en: 'Repository or folder not found (404)', ru: 'Репозиторий или папка не найдены (404)', fa: 'مخزن یا پوشه پیدا نشد (۴۰۴)' },
}

const t = makeT(STRINGS)

const SET_TOKEN = 'notes-vault:token'
const SET_REPO = 'notes-vault:repo'
const SET_BRANCH = 'notes-vault:branch'
const SET_PATH = 'notes-vault:path'

const API = 'https://api.github.com'

interface Note {
  name: string
  path: string
  sha: string
  size: number
}

function config(): { token: string, repo: string, branch: string, path: string } {
  return {
    token: loadJson<string>(SET_TOKEN, ''),
    repo: loadJson<string>(SET_REPO, '').replace(/^\/+|\/+$/g, ''),
    branch: loadJson<string>(SET_BRANCH, 'main').trim() || 'main',
    path: (loadJson<string>(SET_PATH, 'vault').trim() || 'vault').replace(/^\/+|\/+$/g, ''),
  }
}

function configured(): boolean {
  const { token, repo } = config()
  return token !== '' && repo !== ''
}

function headers(token: string): Record<string, string> {
  return {
    Accept: 'application/vnd.github.v3+json',
    'User-Agent': 'Xgram-NotesVault/1.0',
    Authorization: `Bearer ${token}`,
  }
}

function errorText(status: number, fallback: string): string {
  if (status === 401) return t('err401')
  if (status === 404) return t('err404')
  return fallback.replace('{e}', String(status))
}

async function listNotes(): Promise<Note[]> {
  const { token, repo, branch, path } = config()
  const response = await fetch(`${API}/repos/${repo}/contents/${path}?ref=${branch}`, {
    headers: headers(token),
    timeout: 12000,
  })
  if (!response.ok) throw new Error(errorText(response.status, t('listFailed')))
  const items = await response.json() as { type: string, name: string, path: string, sha: string, size: number }[]
  return items
    .filter(item => item.type === 'file' && (item.name.endsWith('.md') || item.name.endsWith('.txt')))
    .map(item => ({ name: item.name, path: item.path, sha: item.sha, size: item.size }))
    .sort((a, b) => a.name.localeCompare(b.name))
}

async function getNote(path: string): Promise<{ content: string, sha: string }> {
  const { token, repo, branch } = config()
  const response = await fetch(`${API}/repos/${repo}/contents/${path}?ref=${branch}`, {
    headers: headers(token),
    timeout: 12000,
  })
  if (!response.ok) throw new Error(errorText(response.status, t('listFailed')))
  const data = await response.json() as { content: string, encoding: string, sha: string }
  // the GitHub Contents API returns content:"" with encoding:"none" for files over 1 MB;
  // treating that as an empty note would let rename/copy overwrite a real note with ""
  if (data.encoding !== 'base64' || data.content === '') {
    throw new Error(errorText(0, t('tooLarge')))
  }
  const content = new TextDecoder().decode(xg.utils.fromBase64(data.content.replace(/\s/g, '')))
  return { content, sha: data.sha }
}

async function putNote(name: string, content: string, sha?: string): Promise<void> {
  const { token, repo, branch, path } = config()
  const clean = name.trim().replace(/^\/+|\/+$/g, '')
  const file = clean.endsWith('.md') || clean.endsWith('.txt') ? clean : `${clean}.md`
  const body: Record<string, unknown> = {
    message: `sync: ${file}`,
    content: xg.utils.toBase64(new TextEncoder().encode(content)),
    branch,
  }
  if (sha !== undefined && sha !== '') body.sha = sha
  const response = await fetch(`${API}/repos/${repo}/contents/${path}/${file}`, {
    method: 'PUT',
    headers: { ...headers(token), 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
    timeout: 15000,
  })
  if (!response.ok) throw new Error(errorText(response.status, t('saveFailed')))
}

async function deleteNote(note: Note): Promise<void> {
  const { token, repo, branch } = config()
  const response = await fetch(`${API}/repos/${repo}/contents/${note.path}`, {
    method: 'DELETE',
    headers: { ...headers(token), 'Content-Type': 'application/json' },
    body: JSON.stringify({ message: `sync: delete ${note.name}`, sha: note.sha, branch }),
    timeout: 15000,
  })
  if (!response.ok) throw new Error(errorText(response.status, t('deleteFailed')))
}

function bulletin(text: string, kind: 'success' | 'error' | 'info' = 'info'): void {
  void xg.ui.bulletin({ text, icon: xg.icons.animation(kind) }).catch(() => {})
}

const page = xg.ui.settingsPage({
  title: t('title'),
  items: () => {
    refreshIfStale()
    const items: xg.UIElement[] = [
      xg.ui.header(t('settings')),
      xg.ui.button({
        id: 'token',
        text: t('token'),
        subtitle: config().token === '' ? '—' : '•'.repeat(8),
        icon: xg.icons.common('lock'),
        onClick: () => {
          void (async () => {
            const value = await xg.ui.prompt({ title: t('token'), hint: t('tokenHint'), value: config().token })
            if (value === null) return
            saveJson(SET_TOKEN, value.trim())
            page.invalidate()
          })()
        },
      }),
      xg.ui.separator(t('tokenSub')),
      xg.ui.button({
        id: 'repo',
        text: t('repo'),
        subtitle: config().repo === '' ? '—' : config().repo,
        icon: xg.icons.common('group'),
        onClick: () => {
          void (async () => {
            const value = await xg.ui.prompt({ title: t('repo'), hint: t('repoHint'), value: config().repo })
            if (value === null) return
            saveJson(SET_REPO, value.trim())
            page.invalidate()
          })()
        },
      }),
      xg.ui.button({
        id: 'branch',
        text: t('branch'),
        subtitle: config().branch,
        icon: xg.icons.common('forward'),
        onClick: () => {
          void (async () => {
            const value = await xg.ui.prompt({ title: t('branch'), value: config().branch })
            if (value === null || value.trim() === '') return
            saveJson(SET_BRANCH, value.trim())
            page.invalidate()
          })()
        },
      }),
      xg.ui.button({
        id: 'path',
        text: t('vaultPath'),
        subtitle: config().path,
        icon: xg.icons.common('archive'),
        onClick: () => {
          void (async () => {
            const value = await xg.ui.prompt({ title: t('vaultPath'), hint: t('vaultPathHint'), value: config().path })
            if (value === null || value.trim() === '') return
            saveJson(SET_PATH, value.trim())
            page.invalidate()
          })()
        },
      }),
      xg.ui.header(t('notes')),
      xg.ui.button({
        id: 'new',
        text: t('newNote'),
        icon: xg.icons.common('plus'),
        onClick: () => {
          void (async () => {
            if (!configured()) {
              bulletin(t('emptyRepo'), 'error')
              return
            }
            const name = await xg.ui.prompt({ title: t('noteName'), hint: t('noteNameHint') })
            if (name === null || name.trim() === '') return
            const text = await xg.ui.prompt({ title: t('noteText') })
            if (text === null) return
            try {
              await putNote(name, text)
              bulletin(t('saved'), 'success')
            } catch (error) {
              bulletin(String(error).slice(0, 120), 'error')
            }
            page.invalidate()
          })()
        },
      }),
      xg.ui.button({
        id: 'refresh',
        text: t('refresh'),
        icon: xg.icons.common('refresh'),
        onClick: () => {
          refreshIfStale(true)
          page.invalidate()
        },
      }),
    ]
    if (!configured()) {
      items.push(xg.ui.separator(t('emptyRepo')))
      return items
    }
    if (rowsFailure !== null) items.push(xg.ui.separator(rowsFailure))
    for (const note of rows) {
      items.push(xg.ui.button({
        id: `note-${note.name}`,
        text: note.name,
        subtitle: `${note.size} B`,
        icon: xg.icons.common('bookmark'),
        onClick: (anchor) => {
          anchor.openMenu([
            {
              text: t('copy'),
              onClick: () => {
                void (async () => {
                  try {
                    const { content } = await getNote(note.path)
                    await xg.clipboard.write(content)
                    bulletin(t('copied'), 'success')
                  } catch (error) {
                    bulletin(String(error).slice(0, 120), 'error')
                  }
                })()
              },
            },
            {
              text: t('rename'),
              onClick: () => {
                void (async () => {
                  const value = await xg.ui.prompt({ title: t('rename'), value: note.name })
                  if (value === null || value.trim() === '' || value.trim() === note.name) return
                  try {
                    const { content, sha } = await getNote(note.path)
                    await putNote(value.trim(), content, sha)
                    await deleteNote(note)
                    bulletin(t('renamed'), 'success')
                  } catch (error) {
                    bulletin(String(error).slice(0, 120), 'error')
                  }
                  page.invalidate()
                })()
              },
            },
            'separator',
            {
              text: t('delete'),
              danger: true,
              onClick: () => {
                void (async () => {
                  const answer = await xg.ui.dialog({
                    title: t('delete'),
                    message: t('deleteConfirm').replace('{n}', note.name),
                    positive: t('delete'),
                    negative: t('cancel'),
                  })
                  if (answer !== 'positive') return
                  try {
                    await deleteNote(note)
                    bulletin(t('deleted'), 'success')
                  } catch (error) {
                    bulletin(String(error).slice(0, 120), 'error')
                  }
                  page.invalidate()
                })()
              },
            },
          ])
        },
      }))
    }
    if (rowsFailure === null && rows.length === 0) items.push(xg.ui.separator(t('empty')))
    return items
  },
})

let rows: Note[] = []
let rowsFailure: string | null = null
let rowsAt = 0
let refreshing = false

// Kick off one background refresh when the cached list is stale; the page re-renders when it lands.
function refreshIfStale(force = false): void {
  if (!configured() || refreshing) return
  if (!force && Date.now() - rowsAt < 30_000) return
  refreshing = true
  void (async () => {
    try {
      rows = await listNotes()
      rowsFailure = null
    } catch (error) {
      rowsFailure = String(error).slice(0, 120)
    }
    rowsAt = Date.now()
    refreshing = false
    page.invalidate()
  })()
}
xg.registerSettings(page)

xg.registerChatAction({
  id: 'open',
  text: t('openVault'),
  icon: xg.icons.common('bookmark'),
  callback: () => {
    xg.ui.openPage(page)
  },
})

xg.registerMessageAction({
  id: 'save',
  text: t('saveNote'),
  icon: xg.icons.common('bookmark'),
  placements: ['bubble', 'selection'],
  callback: (ctx) => {
    void (async () => {
      if (!configured()) {
        bulletin(t('emptyRepo'), 'error')
        xg.ui.openPage(page)
        return
      }
      const text = ctx.messages
        .map(message => (typeof message.text === 'string' ? message.text : ''))
        .filter(part => part !== '')
        .join('\n\n')
      if (text === '') {
        bulletin(t('noText'), 'error')
        return
      }
      const name = await xg.ui.prompt({ title: t('noteName'), hint: t('noteNameHint'), value: `note-${new Date().toISOString().slice(0, 10)}` })
      if (name === null || name.trim() === '') return
      try {
        await putNote(name.trim(), text)
        bulletin(t('saved'), 'success')
      } catch (error) {
        bulletin(String(error).slice(0, 120), 'error')
      }
    })()
  },
})

console.log('notes-vault ready')
