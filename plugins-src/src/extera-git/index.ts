// exteraGit — port of the exteraGram plugin "exteraGit" (shareui_exteragit 1.0.0 by
// @shareui/@doctashare, MIT). Searches GitHub and GitLab from the chat with dot commands:
// `<prefix> gitsrc <q>` (GitHub repo), `gituser` (user profile + orgs + repos), `gitorg`
// (org + top repos), `glsrc` (GitLab project), `gluser` (user + groups + projects),
// `glgroup` (group). The prefix and every command word stay configurable, so the send
// interceptor runs unfiltered and matches the configured words itself.
//
// Port changes: the original built TLRPC TextUrl entities by hand with UTF-16 offset
// math; this port expresses the same links through the engine's markdown (TextUrl ≡
// [text](url)). Result cards are localized (en/fa/ru by app language) instead of the
// plugin-language switch. As in the original, exactly the top result of each search is
// sent. Networks are api.github.com and gitlab.com — the feature itself.

import { makeT, type Strings } from '../shared/util.js'
const STRINGS: Strings = {
  commandsHeader: { en: 'Commands', ru: 'Команды', fa: 'دستورها' },
  prefix: { en: 'Command prefix', ru: 'Префикс команд', fa: 'پیشوند دستورها' },
  githubRepoCmd: { en: 'GitHub repo', ru: 'Репозиторий GitHub', fa: 'مخزن گیت‌هاب' },
  githubUserCmd: { en: 'GitHub user', ru: 'کاربر GitHub', fa: 'کاربر گیت‌هاب' },
  githubOrgCmd: { en: 'GitHub org', ru: 'سازمان GitHub', fa: 'سازمان گیت‌هاب' },
  gitlabProjectCmd: { en: 'GitLab project', ru: 'پروژه GitLab', fa: 'پروژه گیت‌لب' },
  gitlabUserCmd: { en: 'GitLab user', ru: 'کاربر GitLab', fa: 'کاربر گیت‌لب' },
  gitlabGroupCmd: { en: 'GitLab group', ru: 'گروه GitLab', fa: 'گروه گیت‌لب' },
  commandsInfo: {
    en: 'Example: exg gitsrc telegram — the prefix joins each command word.',
    ru: 'Пример: exg gitsrc telegram — префикс присоединяется к каждому слову.',
    fa: 'مثال: exg gitsrc telegram — پیشوند به هر دستور می‌چسبد.',
  },
  githubHeader: { en: 'GitHub', ru: 'GitHub', fa: 'گیت‌هاب' },
  gitlabHeader: { en: 'GitLab', ru: 'GitLab', fa: 'گیت‌لب' },
  showOrgs: { en: 'Show organizations', ru: 'Показывать организации', fa: 'نمایش سازمان‌ها' },
  showGroups: { en: 'Show groups', ru: 'Показывать группы', fa: 'نمایش گروه‌ها' },
  repoSort: { en: 'Sort repositories', ru: 'Сортировка репозиториев', fa: 'ترتیب مخزن‌ها' },
  projectSort: { en: 'Sort projects', ru: 'Сортировка проектов', fa: 'ترتیب پروژه‌ها' },
  sortDate: { en: 'By date', ru: 'По дате', fa: 'بر اساس تاریخ' },
  sortStars: { en: 'By stars', ru: 'По звёздам', fa: 'بر اساس ستاره‌ها' },
  showLicense: { en: 'Show license', ru: 'Показывать лицензию', fa: 'نمایش لایسنس' },
  notFound: { en: 'Nothing found :(', ru: 'Ничего не найдено :(', fa: 'چیزی پیدا نشد :(' },
  searching: { en: 'Searching…', ru: 'Идёт поиск…', fa: 'در حال جستجو…' },
  error: { en: 'Search error: {e}', ru: 'Ошибка при поиске: {e}', fa: 'خطای جستجو: {e}' },
  author: { en: 'Author', ru: 'Автор', fa: 'نویسنده' },
  organization: { en: 'Organization', ru: 'Организация', fa: 'سازمان' },
  lastUpdate: { en: 'Last update', ru: 'Обновлён', fa: 'آخرین به‌روزرسانی' },
  stars: { en: 'Stars', ru: 'Звёзды', fa: 'ستاره‌ها' },
  forks: { en: 'Forks', ru: 'Форки', fa: 'فورک‌ها' },
  issues: { en: 'Issues', ru: 'Issues', fa: 'مسئله‌ها' },
  license: { en: 'License', ru: 'Лицензия', fa: 'لایسنس' },
  orgsList: { en: 'Organizations', ru: 'Организации', fa: 'سازمان‌ها' },
  reposList: { en: 'Repositories', ru: 'Репозитории', fa: 'مخزن‌ها' },
  groupsList: { en: 'Groups', ru: 'Группы', fa: 'گروه‌ها' },
  projectsList: { en: 'Projects', ru: 'Проекты', fa: 'پروژه‌ها' },
  publicRepos: { en: 'Public repos', ru: 'Публичные репозитории', fa: 'مخزن‌های عمومی' },
  location: { en: 'Location', ru: 'Расположение', fa: 'موقعیت' },
  followers: { en: 'Followers', ru: 'Подписчики', fa: 'دنبال‌کننده‌ها' },
  mail: { en: 'Mail', ru: 'Почта', fa: 'ایمیل' },
  blog: { en: 'Blog', ru: 'Блог', fa: 'وبلاگ' },
  lastActivity: { en: 'Last activity', ru: 'Активность', fa: 'آخرین فعالیت' },
  description: { en: 'Description', ru: 'Описание', fa: 'توضیحات' },
  topRepos: { en: 'Top repositories', ru: 'Лучшие репозитории', fa: 'مخزن‌های برتر' },
}

const t = makeT(STRINGS)

const GITHUB_API = 'https://api.github.com'
const GITLAB_API = 'https://gitlab.com/api/v4'
const GH_HEADERS = { Accept: 'application/vnd.github.v3+json' }
const GL_HEADERS = { 'User-Agent': 'xgram-extera-git/1.0' }

// ── settings ────────────────────────────────────────────────────────────────

const SET_PREFIX = 'prefix'
const SET_GH_REPO = 'gh_repo_cmd'
const SET_GH_USER = 'gh_user_cmd'
const SET_GH_ORG = 'gh_org_cmd'
const SET_GL_PROJECT = 'gl_project_cmd'
const SET_GL_USER = 'gl_user_cmd'
const SET_GL_GROUP = 'gl_group_cmd'
const SET_GH_ORGS = 'gh_show_orgs'
const SET_GH_SORT = 'gh_repo_sort'
const SET_GH_LICENSE = 'gh_show_license'
const SET_GL_GROUPS = 'gl_show_groups'
const SET_GL_SORT = 'gl_project_sort'
const SET_GL_LICENSE = 'gl_show_license'

function cfg(key: string, fallback: string): string {
  const value = localStorage.getItem(key)
  return value === null || value.trim() === '' ? fallback : value.trim()
}

function words() {
  return {
    prefix: cfg(SET_PREFIX, 'exg'),
    ghRepo: cfg(SET_GH_REPO, 'gitsrc'),
    ghUser: cfg(SET_GH_USER, 'gituser'),
    ghOrg: cfg(SET_GH_ORG, 'gitorg'),
    glProject: cfg(SET_GL_PROJECT, 'glsrc'),
    glUser: cfg(SET_GL_USER, 'gluser'),
    glGroup: cfg(SET_GL_GROUP, 'glgroup'),
  }
}

function bool(key: string, fallback: boolean): boolean {
  const raw = localStorage.getItem(key)
  return raw === null ? fallback : raw === '1'
}

function sortIndex(key: string): number {
  return localStorage.getItem(key) === '1' ? 1 : 0
}

function fmtDate(value: unknown): string {
  const raw = value === undefined || value === null ? '' : String(value)
  if (raw === '') return 'N/A'
  const date = new Date(raw)
  if (Number.isNaN(date.getTime())) return raw.slice(0, 10)
  const day = String(date.getUTCDate()).padStart(2, '0')
  const month = String(date.getUTCMonth() + 1).padStart(2, '0')
  return `${day}.${month}.${date.getUTCFullYear()}`
}

// ── fetch helpers ───────────────────────────────────────────────────────────

// A card is an ordered list of segments: plain text or a TextUrl-style link.
type Segment = string | { label: string; url: string }

type Repo = Record<string, unknown>

function asArray(json: unknown): unknown[] {
  return Array.isArray(json) ? json : []
}

function str(value: unknown): string {
  return value === undefined || value === null ? '' : String(value)
}

function num(value: unknown): number {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : 0
}

async function getJson(url: string, headers: Record<string, string>): Promise<{ status: number; json: unknown }> {
  const response = await fetch(url, { headers })
  let json: unknown = null
  try {
    json = await response.json()
  } catch {
    json = null
  }
  return { status: response.status, json }
}

function repoBlock(repo: Repo): Segment[] {
  const name = str(repo.name ?? repo.full_name)
  const url = str(repo.html_url ?? repo.web_url)
  return [
    { label: name, url },
    `[${num(repo.stargazers_count ?? repo.star_count)}★] ${fmtDate(repo.updated_at ?? repo.last_activity_at)}\n`,
  ]
}

// ── GitHub searches ─────────────────────────────────────────────────────────

async function githubRepoCard(query: string): Promise<Segment[]> {
  const { status, json } = await getJson(`${GITHUB_API}/search/repositories?q=${encodeURIComponent(query)}&per_page=1`, GH_HEADERS)
  const items = asArray((json as { items?: unknown[] } | null)?.items)
  if (status !== 200 || items.length === 0) return [t('notFound')]
  const repo = items[0] as Record<string, unknown>
  const owner = (repo.owner ?? {}) as Record<string, unknown>
  const license = (repo.license ?? null) as Record<string, unknown> | null
  const licenseName = license ? str(license.spdx_id ?? license.name ?? 'None') : 'None'
  const segments: Segment[] = [
    { label: str(repo.full_name), url: str(repo.html_url) },
    '\n',
    `${owner.type === 'Organization' ? t('organization') : t('author')}: `,
    { label: str(owner.login), url: str(owner.html_url) },
    `\n${t('lastUpdate')}: ${fmtDate(repo.updated_at)}\n${t('stars')}: ${num(repo.stargazers_count)}★\n${t('forks')}: ${num(repo.forks_count)}\n${t('issues')}: ${num(repo.open_issues_count)}`,
  ]
  if (bool(SET_GH_LICENSE, true)) segments.push(`\n${t('license')}: ${licenseName}`)
  return segments
}

async function githubUserCard(query: string): Promise<Segment[]> {
  const { status, json } = await getJson(`${GITHUB_API}/search/users?q=${encodeURIComponent(query)}&per_page=1`, GH_HEADERS)
  const items = asArray((json as { items?: unknown[] } | null)?.items)
  if (status !== 200 || items.length === 0) return [t('notFound')]
  const login = str((items[0] as Record<string, unknown>).login)
  const profile = await getJson(`${GITHUB_API}/users/${encodeURIComponent(login)}`, GH_HEADERS)
  if (profile.status !== 200) return [t('notFound')]
  const user = profile.json as Record<string, unknown>
  const segments: Segment[] = [
    { label: str(user.login), url: str(user.html_url) },
    '\n',
  ]
  const bio = str(user.bio)
  if (bio !== '') segments.push(`> ${bio}\n\n`)
  if (bool(SET_GH_ORGS, true)) {
    const orgs = await getJson(`${GITHUB_API}/users/${encodeURIComponent(login)}/orgs`, GH_HEADERS)
    const orgList = asArray(orgs.json) as Record<string, unknown>[]
    if (orgs.status === 200 && orgList.length > 0) {
      segments.push(`${t('orgsList')}:\n`)
      for (const org of orgList) {
        const orgName = str(org.login)
        if (orgName === '') continue
        segments.push({ label: orgName, url: `https://github.com/${orgName}` }, '\n')
      }
      segments.push('\n')
    }
  }
  segments.push(`${t('reposList')}:\n`)
  const sortStars = sortIndex(SET_GH_SORT) === 1
  const repos = sortStars
    ? await getJson(`${GITHUB_API}/search/repositories?q=${encodeURIComponent('user:' + login)}&sort=stars&order=desc&per_page=5`, GH_HEADERS)
    : await getJson(`${GITHUB_API}/users/${encodeURIComponent(login)}/repos?per_page=5&sort=updated`, GH_HEADERS)
  const repoList = sortStars
    ? asArray((repos.json as { items?: unknown[] } | null)?.items) as Record<string, unknown>[]
    : asArray(repos.json) as Record<string, unknown>[]
  if (repos.status === 200 && repoList.length > 0) {
    for (const repo of repoList) segments.push(...repoBlock(repo))
  } else {
    segments.push(`${t('notFound')}\n`)
  }
  return segments
}

async function githubOrgCard(query: string): Promise<Segment[]> {
  const org = await getJson(`${GITHUB_API}/orgs/${encodeURIComponent(query)}`, GH_HEADERS)
  if (org.status !== 200) return [t('notFound')]
  const data = org.json as Record<string, unknown>
  const segments: Segment[] = [
    { label: str(data.login), url: str(data.html_url) },
    '\n',
  ]
  const desc = str(data.description)
  if (desc !== '') segments.push(`> ${desc}\n\n`)
  segments.push(`${t('publicRepos')}: ${num(data.public_repos)}\n`)
  const location = str(data.location)
  if (location !== '') segments.push(`${t('location')}: ${location}\n`)
  if (data.followers !== undefined && data.followers !== null) segments.push(`${t('followers')}: ${num(data.followers)}\n`)
  const email = str(data.email)
  if (email !== '') segments.push(`${t('mail')}: ${email}\n`)
  const blog = str(data.blog)
  if (blog !== '') {
    const url = blog.startsWith('http') ? blog : `http://${blog}`
    segments.push(`${t('blog')}: `, { label: 'link', url }, '\n')
  }
  const sortStars = sortIndex(SET_GH_SORT) === 1
  const repos = sortStars
    ? await getJson(`${GITHUB_API}/search/repositories?q=${encodeURIComponent('org:' + query)}&sort=stars&order=desc&per_page=5`, GH_HEADERS)
    : await getJson(`${GITHUB_API}/orgs/${encodeURIComponent(query)}/repos?per_page=5&sort=updated`, GH_HEADERS)
  const repoList = sortStars
    ? asArray((repos.json as { items?: unknown[] } | null)?.items) as Record<string, unknown>[]
    : asArray(repos.json) as Record<string, unknown>[]
  if (repos.status === 200 && repoList.length > 0) {
    segments.push(`\n${t('topRepos')}:\n`)
    for (const repo of repoList) segments.push(...repoBlock(repo))
  }
  return segments
}

// ── GitLab searches ─────────────────────────────────────────────────────────

async function gitlabProjectCard(query: string): Promise<Segment[]> {
  const sortStars = sortIndex(SET_GL_SORT) === 1
  const url = `${GITLAB_API}/projects?search=${encodeURIComponent(query)}&order_by=${sortStars ? 'star_count' : 'updated_at'}&sort=desc&per_page=1`
  const { status, json } = await getJson(url, GL_HEADERS)
  const list = asArray(json) as Record<string, unknown>[]
  if (status !== 200 || list.length === 0) return [t('notFound')]
  const project = list[0]
  const segments: Segment[] = [
    { label: str(project.name_with_namespace), url: str(project.web_url) },
    `\n${t('stars')}: ${num(project.star_count)}★\n${t('forks')}: ${num(project.forks_count)}\n${t('lastActivity')}: ${fmtDate(project.last_activity_at)}`,
  ]
  const desc = str(project.description)
  if (desc !== '') segments.push(`\n${t('description')}: ${desc.trim()}`)
  const license = (project.license ?? null) as Record<string, unknown> | null
  if (bool(SET_GL_LICENSE, true) && license && str(license.name) !== '') {
    segments.push(`\n${t('license')}: ${str(license.name)}`)
  }
  return segments
}

async function gitlabUserCard(query: string): Promise<Segment[]> {
  const { status, json } = await getJson(`${GITLAB_API}/users?username=${encodeURIComponent(query)}&per_page=1`, GL_HEADERS)
  const list = asArray(json) as Record<string, unknown>[]
  if (status !== 200 || list.length === 0) return [t('notFound')]
  const user = list[0]
  const userId = num(user.id)
  const segments: Segment[] = [
    { label: str(user.username), url: str(user.web_url) },
    '\n',
  ]
  const bio = str(user.bio)
  if (bio !== '') segments.push(`> ${bio.trim()}\n\n`)
  if (bool(SET_GL_GROUPS, true) && userId > 0) {
    const groups = await getJson(`${GITLAB_API}/users/${userId}/groups?per_page=5`, GL_HEADERS)
    const groupList = asArray(groups.json) as Record<string, unknown>[]
    if (groups.status === 200 && groupList.length > 0) {
      segments.push(`${t('groupsList')}:\n`)
      for (const group of groupList) {
        const name = str(group.name)
        if (name === '') continue
        const url = str(group.web_url) || `https://gitlab.com/${str(group.full_path)}`
        segments.push({ label: name, url }, '\n')
      }
      segments.push('\n')
    }
  }
  segments.push(`${t('projectsList')}:\n`)
  const sortStars = sortIndex(SET_GL_SORT) === 1
  const projects = await getJson(
    `${GITLAB_API}/users/${userId}/projects?per_page=5&order_by=${sortStars ? 'star_count' : 'updated_at'}&sort=desc`,
    GL_HEADERS,
  )
  const projectList = asArray(projects.json) as Record<string, unknown>[]
  if (projects.status === 200 && projectList.length > 0) {
    for (const project of projectList) {
      segments.push(
        { label: str(project.name), url: str(project.web_url) },
        `[${num(project.star_count)}★] ${fmtDate(project.last_activity_at)}\n`,
      )
    }
  } else {
    segments.push(`${t('notFound')}\n`)
  }
  return segments
}

async function gitlabGroupCard(query: string): Promise<Segment[]> {
  const { status, json } = await getJson(`${GITLAB_API}/groups?search=${encodeURIComponent(query)}&per_page=1`, GL_HEADERS)
  const list = asArray(json) as Record<string, unknown>[]
  if (status !== 200 || list.length === 0) return [t('notFound')]
  const group = list[0]
  const segments: Segment[] = [
    { label: str(group.name), url: str(group.web_url) },
    '\n',
  ]
  const desc = str(group.description)
  if (desc !== '') segments.push(`> ${desc.trim()}\n\n`)
  segments.push(`${t('projectsList')}:\n`)
  const projects = await getJson(`${GITLAB_API}/groups/${num(group.id)}/projects?per_page=5&sort=desc`, GL_HEADERS)
  const projectList = asArray(projects.json) as Record<string, unknown>[]
  if (projects.status === 200 && projectList.length > 0) {
    for (const project of projectList) {
      segments.push(
        { label: str(project.name), url: str(project.web_url) },
        `[${num(project.star_count)}★] ${fmtDate(project.last_activity_at)}\n`,
      )
    }
  } else {
    segments.push(`${t('notFound')}\n`)
  }
  return segments
}

// ── command dispatch ────────────────────────────────────────────────────────

function mdText(segments: Segment[]): TextWithEntities {
  const parts: InputText[] = []
  for (const segment of segments) {
    if (typeof segment === 'string') {
      if (segment === '') continue
      parts.push(xg.utils.md`${segment}`)
    } else {
      parts.push(xg.utils.md`[${segment.label}](${segment.url})`)
    }
  }
  // keep the entities: returning `.text` here discarded every link built above
  return xg.utils.joinTextWithEntities(parts, '')
}

async function searchCard(kind: string, query: string): Promise<Segment[]> {
  switch (kind) {
    case 'gh_repo': return githubRepoCard(query)
    case 'gh_user': return githubUserCard(query)
    case 'gh_org': return githubOrgCard(query)
    case 'gl_project': return gitlabProjectCard(query)
    case 'gl_user': return gitlabUserCard(query)
    case 'gl_group': return gitlabGroupCard(query)
    default: return [t('notFound')]
  }
}

xg.interceptSendMessage({}, ctx => {
  const message = ctx.message.text.text.trim()
  const { prefix, ghRepo, ghUser, ghOrg, glProject, glUser, glGroup } = words()
  const commandMap: Array<[string, string]> = [
    [`${prefix} ${ghRepo}`, 'gh_repo'],
    [`${prefix} ${ghUser}`, 'gh_user'],
    [`${prefix} ${ghOrg}`, 'gh_org'],
    [`${prefix} ${glProject}`, 'gl_project'],
    [`${prefix} ${glUser}`, 'gl_user'],
    [`${prefix} ${glGroup}`, 'gl_group'],
  ]
  const lower = message.toLowerCase()
  let matched: { kind: string; query: string } | null = null
  for (const [command, kind] of commandMap) {
    if (lower.startsWith(command.toLowerCase())) {
      const query = message.slice(command.length).trim()
      if (query !== '') matched = { kind, query }
      break
    }
  }
  if (matched === null) return 'send'

  void (async () => {
    void xg.ui.bulletin({ text: t('searching'), icon: xg.icons.animation('loading') })
    try {
      const segments = await searchCard(matched.kind, matched.query)
      const replyTo = ctx.message.reply?.messageId
      await ctx.account.sendMessage(ctx.message.peer, mdText(segments), {
        replyToMessageId: replyTo,
        topicId: ctx.message.topicId ?? undefined,
      })
    } catch (error) {
      const detail = error instanceof Error ? error.message : String(error)
      void xg.ui.bulletin({ text: t('error').replace('{e}', detail), icon: xg.icons.animation('error') })
    }
  })()
  return 'drop'
})

// ── settings page ───────────────────────────────────────────────────────────

const page = xg.ui.settingsPage({
  title: 'exteraGit',
  items: () => {
    const w = words()
    const commandRow = (id: string, label: string, key: string, fallback: string, icon: Parameters<typeof xg.icons.common>[0]): xg.UIElement =>
      xg.ui.button({
        id,
        text: label,
        subtitle: cfg(key, fallback),
        icon: xg.icons.common(icon),
        onClick: () => {
          void (async () => {
            const value = await xg.ui.prompt({ title: label, value: cfg(key, fallback) })
            if (value === null) return
            localStorage.setItem(key, value.trim())
            page.invalidate()
          })()
        },
      })
    const items: xg.UIElement[] = [
      xg.ui.header(t('commandsHeader')),
      commandRow('prefix', t('prefix'), SET_PREFIX, 'exg', 'edit'),
      commandRow('gh-repo', t('githubRepoCmd'), SET_GH_REPO, 'gitsrc', 'search'),
      commandRow('gh-user', t('githubUserCmd'), SET_GH_USER, 'gituser', 'user'),
      commandRow('gh-org', t('githubOrgCmd'), SET_GH_ORG, 'gitorg', 'group'),
      commandRow('gl-project', t('gitlabProjectCmd'), SET_GL_PROJECT, 'glsrc', 'search'),
      commandRow('gl-user', t('gitlabUserCmd'), SET_GL_USER, 'gluser', 'user'),
      commandRow('gl-group', t('gitlabGroupCmd'), SET_GL_GROUP, 'glgroup', 'group'),
      xg.ui.separator(t('commandsInfo')),
      xg.ui.header(t('githubHeader')),
      xg.ui.check({
        id: 'gh-orgs',
        text: t('showOrgs'),
        icon: xg.icons.common('group'),
        checked: bool(SET_GH_ORGS, true),
        onChange: checked => {
          localStorage.setItem(SET_GH_ORGS, checked ? '1' : '0')
        },
      }),
      xg.ui.select({
        id: 'gh-sort',
        text: t('repoSort'),
        icon: xg.icons.common('archive'),
        items: [t('sortDate'), t('sortStars')],
        selected: sortIndex(SET_GH_SORT),
        onChange: index => {
          localStorage.setItem(SET_GH_SORT, String(index))
          page.invalidate()
        },
      }),
      xg.ui.check({
        id: 'gh-license',
        text: t('showLicense'),
        icon: xg.icons.common('info'),
        checked: bool(SET_GH_LICENSE, true),
        onChange: checked => {
          localStorage.setItem(SET_GH_LICENSE, checked ? '1' : '0')
        },
      }),
      xg.ui.header(t('gitlabHeader')),
      xg.ui.check({
        id: 'gl-groups',
        text: t('showGroups'),
        icon: xg.icons.common('group'),
        checked: bool(SET_GL_GROUPS, true),
        onChange: checked => {
          localStorage.setItem(SET_GL_GROUPS, checked ? '1' : '0')
        },
      }),
      xg.ui.select({
        id: 'gl-sort',
        text: t('projectSort'),
        icon: xg.icons.common('archive'),
        items: [t('sortDate'), t('sortStars')],
        selected: sortIndex(SET_GL_SORT),
        onChange: index => {
          localStorage.setItem(SET_GL_SORT, String(index))
          page.invalidate()
        },
      }),
      xg.ui.check({
        id: 'gl-license',
        text: t('showLicense'),
        icon: xg.icons.common('info'),
        checked: bool(SET_GL_LICENSE, true),
        onChange: checked => {
          localStorage.setItem(SET_GL_LICENSE, checked ? '1' : '0')
        },
      }),
    ]
    return items
  },
})

void xg.registerSettings(page)
