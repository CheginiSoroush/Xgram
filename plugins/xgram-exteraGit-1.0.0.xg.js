// ==XgPlugin==
// @name         exteraGit
// @id           xgram.extera-git
// @author       @shareui/@doctashare (original), Xgram port
// @version      1.0.0
// @description  Searches GitHub and GitLab right from the chat: repos, users, orgs and projects with stars, forks and licenses
// @description:fa گیت‌هاب و گیت‌لب را مستقیم از گفتگو جستجو می‌کند: مخزن، کاربر، سازمان و پروژه با ستاره، فورک و لایسنس
// @icon         xg://archive
// @grant        interceptSendMessage
// @grant        fetch(api.github.com)
// @grant        fetch(gitlab.com)
// @plugin-api   1
// @platform     android
// @xg-tags      tools
// ==/XgPlugin==


// src/shared/util.ts
function appLang() {
  try {
    const short = xg.info().language.toLowerCase();
    if (short.startsWith("fa")) return "fa";
    if (short.startsWith("uk")) return "uk";
    if (short.startsWith("ru")) return "ru";
  } catch {
  }
  return "en";
}
function makeT(strings) {
  const lang = appLang();
  return (key) => strings[key]?.[lang] ?? strings[key]?.en ?? key;
}

// src/extera-git/index.ts
var STRINGS = {
  commandsHeader: { en: "Commands", ru: "Команды", fa: "دستورها" },
  prefix: { en: "Command prefix", ru: "Префикс команд", fa: "پیشوند دستورها" },
  githubRepoCmd: { en: "GitHub repo", ru: "Репозиторий GitHub", fa: "مخزن گیت‌هاب" },
  githubUserCmd: { en: "GitHub user", ru: "کاربر GitHub", fa: "کاربر گیت‌هاب" },
  githubOrgCmd: { en: "GitHub org", ru: "سازمان GitHub", fa: "سازمان گیت‌هاب" },
  gitlabProjectCmd: { en: "GitLab project", ru: "پروژه GitLab", fa: "پروژه گیت‌لب" },
  gitlabUserCmd: { en: "GitLab user", ru: "کاربر GitLab", fa: "کاربر گیت‌لب" },
  gitlabGroupCmd: { en: "GitLab group", ru: "گروه GitLab", fa: "گروه گیت‌لب" },
  commandsInfo: {
    en: "Example: exg gitsrc telegram — the prefix joins each command word.",
    ru: "Пример: exg gitsrc telegram — префикс присоединяется к каждому слову.",
    fa: "مثال: exg gitsrc telegram — پیشوند به هر دستور می‌چسبد."
  },
  githubHeader: { en: "GitHub", ru: "GitHub", fa: "گیت‌هاب" },
  gitlabHeader: { en: "GitLab", ru: "GitLab", fa: "گیت‌لب" },
  showOrgs: { en: "Show organizations", ru: "Показывать организации", fa: "نمایش سازمان‌ها" },
  showGroups: { en: "Show groups", ru: "Показывать группы", fa: "نمایش گروه‌ها" },
  repoSort: { en: "Sort repositories", ru: "Сортировка репозиториев", fa: "ترتیب مخزن‌ها" },
  projectSort: { en: "Sort projects", ru: "Сортировка проектов", fa: "ترتیب پروژه‌ها" },
  sortDate: { en: "By date", ru: "По дате", fa: "بر اساس تاریخ" },
  sortStars: { en: "By stars", ru: "По звёздам", fa: "بر اساس ستاره‌ها" },
  showLicense: { en: "Show license", ru: "Показывать лицензию", fa: "نمایش لایسنس" },
  notFound: { en: "Nothing found :(", ru: "Ничего не найдено :(", fa: "چیزی پیدا نشد :(" },
  searching: { en: "Searching…", ru: "Идёт поиск…", fa: "در حال جستجو…" },
  error: { en: "Search error: {e}", ru: "Ошибка при поиске: {e}", fa: "خطای جستجو: {e}" },
  author: { en: "Author", ru: "Автор", fa: "نویسنده" },
  organization: { en: "Organization", ru: "Организация", fa: "سازمان" },
  lastUpdate: { en: "Last update", ru: "Обновлён", fa: "آخرین به‌روزرسانی" },
  stars: { en: "Stars", ru: "Звёзды", fa: "ستاره‌ها" },
  forks: { en: "Forks", ru: "Форки", fa: "فورک‌ها" },
  issues: { en: "Issues", ru: "Issues", fa: "مسئله‌ها" },
  license: { en: "License", ru: "Лицензия", fa: "لایسنس" },
  orgsList: { en: "Organizations", ru: "Организации", fa: "سازمان‌ها" },
  reposList: { en: "Repositories", ru: "Репозитории", fa: "مخزن‌ها" },
  groupsList: { en: "Groups", ru: "Группы", fa: "گروه‌ها" },
  projectsList: { en: "Projects", ru: "Проекты", fa: "پروژه‌ها" },
  publicRepos: { en: "Public repos", ru: "Публичные репозитории", fa: "مخزن‌های عمومی" },
  location: { en: "Location", ru: "Расположение", fa: "موقعیت" },
  followers: { en: "Followers", ru: "Подписчики", fa: "دنبال‌کننده‌ها" },
  mail: { en: "Mail", ru: "Почта", fa: "ایمیل" },
  blog: { en: "Blog", ru: "Блог", fa: "وبلاگ" },
  lastActivity: { en: "Last activity", ru: "Активность", fa: "آخرین فعالیت" },
  description: { en: "Description", ru: "Описание", fa: "توضیحات" },
  topRepos: { en: "Top repositories", ru: "Лучшие репозитории", fa: "مخزن‌های برتر" }
};
var t = makeT(STRINGS);
var GITHUB_API = "https://api.github.com";
var GITLAB_API = "https://gitlab.com/api/v4";
var GH_HEADERS = { Accept: "application/vnd.github.v3+json" };
var GL_HEADERS = { "User-Agent": "xgram-extera-git/1.0" };
var SET_PREFIX = "prefix";
var SET_GH_REPO = "gh_repo_cmd";
var SET_GH_USER = "gh_user_cmd";
var SET_GH_ORG = "gh_org_cmd";
var SET_GL_PROJECT = "gl_project_cmd";
var SET_GL_USER = "gl_user_cmd";
var SET_GL_GROUP = "gl_group_cmd";
var SET_GH_ORGS = "gh_show_orgs";
var SET_GH_SORT = "gh_repo_sort";
var SET_GH_LICENSE = "gh_show_license";
var SET_GL_GROUPS = "gl_show_groups";
var SET_GL_SORT = "gl_project_sort";
var SET_GL_LICENSE = "gl_show_license";
function cfg(key, fallback) {
  const value = localStorage.getItem(key);
  return value === null || value.trim() === "" ? fallback : value.trim();
}
function words() {
  return {
    prefix: cfg(SET_PREFIX, "exg"),
    ghRepo: cfg(SET_GH_REPO, "gitsrc"),
    ghUser: cfg(SET_GH_USER, "gituser"),
    ghOrg: cfg(SET_GH_ORG, "gitorg"),
    glProject: cfg(SET_GL_PROJECT, "glsrc"),
    glUser: cfg(SET_GL_USER, "gluser"),
    glGroup: cfg(SET_GL_GROUP, "glgroup")
  };
}
function bool(key, fallback) {
  const raw = localStorage.getItem(key);
  return raw === null ? fallback : raw === "1";
}
function sortIndex(key) {
  return localStorage.getItem(key) === "1" ? 1 : 0;
}
function fmtDate(value) {
  const raw = value === void 0 || value === null ? "" : String(value);
  if (raw === "") return "N/A";
  const date = new Date(raw);
  if (Number.isNaN(date.getTime())) return raw.slice(0, 10);
  const day = String(date.getUTCDate()).padStart(2, "0");
  const month = String(date.getUTCMonth() + 1).padStart(2, "0");
  return `${day}.${month}.${date.getUTCFullYear()}`;
}
function asArray(json) {
  return Array.isArray(json) ? json : [];
}
function str(value) {
  return value === void 0 || value === null ? "" : String(value);
}
function num(value) {
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : 0;
}
async function getJson(url, headers) {
  const response = await fetch(url, { headers });
  let json = null;
  try {
    json = await response.json();
  } catch {
    json = null;
  }
  return { status: response.status, json };
}
function repoBlock(repo) {
  const name = str(repo.name ?? repo.full_name);
  const url = str(repo.html_url ?? repo.web_url);
  return [
    { label: name, url },
    `[${num(repo.stargazers_count ?? repo.star_count)}★] ${fmtDate(repo.updated_at ?? repo.last_activity_at)}
`
  ];
}
async function githubRepoCard(query) {
  const { status, json } = await getJson(`${GITHUB_API}/search/repositories?q=${encodeURIComponent(query)}&per_page=1`, GH_HEADERS);
  const items = asArray(json?.items);
  if (status !== 200 || items.length === 0) return [t("notFound")];
  const repo = items[0];
  const owner = repo.owner ?? {};
  const license = repo.license ?? null;
  const licenseName = license ? str(license.spdx_id ?? license.name ?? "None") : "None";
  const segments = [
    { label: str(repo.full_name), url: str(repo.html_url) },
    "\n",
    `${owner.type === "Organization" ? t("organization") : t("author")}: `,
    { label: str(owner.login), url: str(owner.html_url) },
    `
*${t("lastUpdate")}:* ${fmtDate(repo.updated_at)}
*${t("stars")}:* ${num(repo.stargazers_count)}★
*${t("forks")}:* ${num(repo.forks_count)}
*${t("issues")}:* ${num(repo.open_issues_count)}`
  ];
  if (bool(SET_GH_LICENSE, true)) segments.push(`
*${t("license")}:* ${licenseName}`);
  return segments;
}
async function githubUserCard(query) {
  const { status, json } = await getJson(`${GITHUB_API}/search/users?q=${encodeURIComponent(query)}&per_page=1`, GH_HEADERS);
  const items = asArray(json?.items);
  if (status !== 200 || items.length === 0) return [t("notFound")];
  const login = str(items[0].login);
  const profile = await getJson(`${GITHUB_API}/users/${encodeURIComponent(login)}`, GH_HEADERS);
  if (profile.status !== 200) return [t("notFound")];
  const user = profile.json;
  const segments = [
    { label: str(user.login), url: str(user.html_url) },
    "\n"
  ];
  const bio = str(user.bio);
  if (bio !== "") segments.push(`> ${bio}

`);
  if (bool(SET_GH_ORGS, true)) {
    const orgs = await getJson(`${GITHUB_API}/users/${encodeURIComponent(login)}/orgs`, GH_HEADERS);
    const orgList = asArray(orgs.json);
    if (orgs.status === 200 && orgList.length > 0) {
      segments.push(`*${t("orgsList")}:*
`);
      for (const org of orgList) {
        const orgName = str(org.login);
        if (orgName === "") continue;
        segments.push({ label: orgName, url: `https://github.com/${orgName}` }, "\n");
      }
      segments.push("\n");
    }
  }
  segments.push(`*${t("reposList")}:*
`);
  const sortStars = sortIndex(SET_GH_SORT) === 1;
  const repos = sortStars ? await getJson(`${GITHUB_API}/search/repositories?q=${encodeURIComponent("user:" + login)}&sort=stars&order=desc&per_page=5`, GH_HEADERS) : await getJson(`${GITHUB_API}/users/${encodeURIComponent(login)}/repos?per_page=5&sort=updated`, GH_HEADERS);
  const repoList = sortStars ? asArray(repos.json?.items) : asArray(repos.json);
  if (repos.status === 200 && repoList.length > 0) {
    for (const repo of repoList) segments.push(...repoBlock(repo));
  } else {
    segments.push(`${t("notFound")}
`);
  }
  return segments;
}
async function githubOrgCard(query) {
  const org = await getJson(`${GITHUB_API}/orgs/${encodeURIComponent(query)}`, GH_HEADERS);
  if (org.status !== 200) return [t("notFound")];
  const data = org.json;
  const segments = [
    { label: str(data.login), url: str(data.html_url) },
    "\n"
  ];
  const desc = str(data.description);
  if (desc !== "") segments.push(`> ${desc}

`);
  segments.push(`*${t("publicRepos")}:* ${num(data.public_repos)}
`);
  const location = str(data.location);
  if (location !== "") segments.push(`*${t("location")}:* ${location}
`);
  if (data.followers !== void 0 && data.followers !== null) segments.push(`*${t("followers")}:* ${num(data.followers)}
`);
  const email = str(data.email);
  if (email !== "") segments.push(`*${t("mail")}:* ${email}
`);
  const blog = str(data.blog);
  if (blog !== "") {
    const url = blog.startsWith("http") ? blog : `http://${blog}`;
    segments.push(`*${t("blog")}:* `, { label: "link", url }, "\n");
  }
  const sortStars = sortIndex(SET_GH_SORT) === 1;
  const repos = sortStars ? await getJson(`${GITHUB_API}/search/repositories?q=${encodeURIComponent("org:" + query)}&sort=stars&order=desc&per_page=5`, GH_HEADERS) : await getJson(`${GITHUB_API}/orgs/${encodeURIComponent(query)}/repos?per_page=5&sort=updated`, GH_HEADERS);
  const repoList = sortStars ? asArray(repos.json?.items) : asArray(repos.json);
  if (repos.status === 200 && repoList.length > 0) {
    segments.push(`
*${t("topRepos")}:*
`);
    for (const repo of repoList) segments.push(...repoBlock(repo));
  }
  return segments;
}
async function gitlabProjectCard(query) {
  const sortStars = sortIndex(SET_GL_SORT) === 1;
  const url = `${GITLAB_API}/projects?search=${encodeURIComponent(query)}&order_by=${sortStars ? "star_count" : "updated_at"}&sort=desc&per_page=1`;
  const { status, json } = await getJson(url, GL_HEADERS);
  const list = asArray(json);
  if (status !== 200 || list.length === 0) return [t("notFound")];
  const project = list[0];
  const segments = [
    { label: str(project.name_with_namespace), url: str(project.web_url) },
    `
*${t("stars")}:* ${num(project.star_count)}★
*${t("forks")}:* ${num(project.forks_count)}
*${t("lastActivity")}:* ${fmtDate(project.last_activity_at)}`
  ];
  const desc = str(project.description);
  if (desc !== "") segments.push(`
*${t("description")}:* ${desc.trim()}`);
  const license = project.license ?? null;
  if (bool(SET_GL_LICENSE, true) && license && str(license.name) !== "") {
    segments.push(`
*${t("license")}:* ${str(license.name)}`);
  }
  return segments;
}
async function gitlabUserCard(query) {
  const { status, json } = await getJson(`${GITLAB_API}/users?username=${encodeURIComponent(query)}&per_page=1`, GL_HEADERS);
  const list = asArray(json);
  if (status !== 200 || list.length === 0) return [t("notFound")];
  const user = list[0];
  const userId = num(user.id);
  const segments = [
    { label: str(user.username), url: str(user.web_url) },
    "\n"
  ];
  const bio = str(user.bio);
  if (bio !== "") segments.push(`> ${bio.trim()}

`);
  if (bool(SET_GL_GROUPS, true) && userId > 0) {
    const groups = await getJson(`${GITLAB_API}/users/${userId}/groups?per_page=5`, GL_HEADERS);
    const groupList = asArray(groups.json);
    if (groups.status === 200 && groupList.length > 0) {
      segments.push(`*${t("groupsList")}:*
`);
      for (const group of groupList) {
        const name = str(group.name);
        if (name === "") continue;
        const url = str(group.web_url) || `https://gitlab.com/${str(group.full_path)}`;
        segments.push({ label: name, url }, "\n");
      }
      segments.push("\n");
    }
  }
  segments.push(`*${t("projectsList")}:*
`);
  const sortStars = sortIndex(SET_GL_SORT) === 1;
  const projects = await getJson(
    `${GITLAB_API}/users/${userId}/projects?per_page=5&order_by=${sortStars ? "star_count" : "updated_at"}&sort=desc`,
    GL_HEADERS
  );
  const projectList = asArray(projects.json);
  if (projects.status === 200 && projectList.length > 0) {
    for (const project of projectList) {
      segments.push(
        { label: str(project.name), url: str(project.web_url) },
        `[${num(project.star_count)}★] ${fmtDate(project.last_activity_at)}
`
      );
    }
  } else {
    segments.push(`${t("notFound")}
`);
  }
  return segments;
}
async function gitlabGroupCard(query) {
  const { status, json } = await getJson(`${GITLAB_API}/groups?search=${encodeURIComponent(query)}&per_page=1`, GL_HEADERS);
  const list = asArray(json);
  if (status !== 200 || list.length === 0) return [t("notFound")];
  const group = list[0];
  const segments = [
    { label: str(group.name), url: str(group.web_url) },
    "\n"
  ];
  const desc = str(group.description);
  if (desc !== "") segments.push(`> ${desc.trim()}

`);
  segments.push(`*${t("projectsList")}:*
`);
  const projects = await getJson(`${GITLAB_API}/groups/${num(group.id)}/projects?per_page=5&sort=desc`, GL_HEADERS);
  const projectList = asArray(projects.json);
  if (projects.status === 200 && projectList.length > 0) {
    for (const project of projectList) {
      segments.push(
        { label: str(project.name), url: str(project.web_url) },
        `[${num(project.star_count)}★] ${fmtDate(project.last_activity_at)}
`
      );
    }
  } else {
    segments.push(`${t("notFound")}
`);
  }
  return segments;
}
function mdText(segments) {
  const parts = [];
  for (const segment of segments) {
    if (typeof segment === "string") {
      if (segment === "") continue;
      parts.push(xg.utils.md`${segment}`);
    } else {
      parts.push(xg.utils.md`[${segment.label}](${segment.url})`);
    }
  }
  return xg.utils.joinTextWithEntities(parts, "").text;
}
async function searchCard(kind, query) {
  switch (kind) {
    case "gh_repo":
      return githubRepoCard(query);
    case "gh_user":
      return githubUserCard(query);
    case "gh_org":
      return githubOrgCard(query);
    case "gl_project":
      return gitlabProjectCard(query);
    case "gl_user":
      return gitlabUserCard(query);
    case "gl_group":
      return gitlabGroupCard(query);
    default:
      return [t("notFound")];
  }
}
xg.interceptSendMessage({}, (ctx) => {
  const message = ctx.message.text.text.trim();
  const { prefix, ghRepo, ghUser, ghOrg, glProject, glUser, glGroup } = words();
  const commandMap = [
    [`${prefix} ${ghRepo}`, "gh_repo"],
    [`${prefix} ${ghUser}`, "gh_user"],
    [`${prefix} ${ghOrg}`, "gh_org"],
    [`${prefix} ${glProject}`, "gl_project"],
    [`${prefix} ${glUser}`, "gl_user"],
    [`${prefix} ${glGroup}`, "gl_group"]
  ];
  const lower = message.toLowerCase();
  let matched = null;
  for (const [command, kind] of commandMap) {
    if (lower.startsWith(command.toLowerCase())) {
      const query = message.slice(command.length).trim();
      if (query !== "") matched = { kind, query };
      break;
    }
  }
  if (matched === null) return "send";
  void (async () => {
    void xg.ui.bulletin({ text: t("searching"), icon: xg.icons.animation("loading") });
    try {
      const segments = await searchCard(matched.kind, matched.query);
      const replyTo = ctx.message.reply?.messageId;
      await ctx.account.sendMessage(ctx.message.peer, mdText(segments), {
        replyToMessageId: replyTo,
        topicId: ctx.message.topicId ?? void 0
      });
    } catch (error) {
      const detail = error instanceof Error ? error.message : String(error);
      void xg.ui.bulletin({ text: t("error").replace("{e}", detail), icon: xg.icons.animation("error") });
    }
  })();
  return "drop";
});
var page = xg.ui.settingsPage({
  title: "exteraGit",
  items: () => {
    const w = words();
    const commandRow = (id, label, key, fallback, icon) => xg.ui.button({
      id,
      text: label,
      subtitle: cfg(key, fallback),
      icon: xg.icons.common(icon),
      onClick: () => {
        void (async () => {
          const value = await xg.ui.prompt({ title: label, value: cfg(key, fallback) });
          if (value === null) return;
          localStorage.setItem(key, value.trim());
          page.invalidate();
        })();
      }
    });
    const items = [
      xg.ui.header(t("commandsHeader")),
      commandRow("prefix", t("prefix"), SET_PREFIX, "exg", "edit"),
      commandRow("gh-repo", t("githubRepoCmd"), SET_GH_REPO, "gitsrc", "search"),
      commandRow("gh-user", t("githubUserCmd"), SET_GH_USER, "gituser", "user"),
      commandRow("gh-org", t("githubOrgCmd"), SET_GH_ORG, "gitorg", "group"),
      commandRow("gl-project", t("gitlabProjectCmd"), SET_GL_PROJECT, "glsrc", "search"),
      commandRow("gl-user", t("gitlabUserCmd"), SET_GL_USER, "gluser", "user"),
      commandRow("gl-group", t("gitlabGroupCmd"), SET_GL_GROUP, "glgroup", "group"),
      xg.ui.separator(t("commandsInfo")),
      xg.ui.header(t("githubHeader")),
      xg.ui.check({
        id: "gh-orgs",
        text: t("showOrgs"),
        icon: xg.icons.common("group"),
        checked: bool(SET_GH_ORGS, true),
        onChange: (checked) => {
          localStorage.setItem(SET_GH_ORGS, checked ? "1" : "0");
        }
      }),
      xg.ui.select({
        id: "gh-sort",
        text: t("repoSort"),
        icon: xg.icons.common("archive"),
        items: [t("sortDate"), t("sortStars")],
        selected: sortIndex(SET_GH_SORT),
        onChange: (index) => {
          localStorage.setItem(SET_GH_SORT, String(index));
          page.invalidate();
        }
      }),
      xg.ui.check({
        id: "gh-license",
        text: t("showLicense"),
        icon: xg.icons.common("info"),
        checked: bool(SET_GH_LICENSE, true),
        onChange: (checked) => {
          localStorage.setItem(SET_GH_LICENSE, checked ? "1" : "0");
        }
      }),
      xg.ui.header(t("gitlabHeader")),
      xg.ui.check({
        id: "gl-groups",
        text: t("showGroups"),
        icon: xg.icons.common("group"),
        checked: bool(SET_GL_GROUPS, true),
        onChange: (checked) => {
          localStorage.setItem(SET_GL_GROUPS, checked ? "1" : "0");
        }
      }),
      xg.ui.select({
        id: "gl-sort",
        text: t("projectSort"),
        icon: xg.icons.common("archive"),
        items: [t("sortDate"), t("sortStars")],
        selected: sortIndex(SET_GL_SORT),
        onChange: (index) => {
          localStorage.setItem(SET_GL_SORT, String(index));
          page.invalidate();
        }
      }),
      xg.ui.check({
        id: "gl-license",
        text: t("showLicense"),
        icon: xg.icons.common("info"),
        checked: bool(SET_GL_LICENSE, true),
        onChange: (checked) => {
          localStorage.setItem(SET_GL_LICENSE, checked ? "1" : "0");
        }
      })
    ];
    return items;
  }
});
void xg.registerSettings(page);
