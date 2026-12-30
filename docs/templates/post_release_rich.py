#!/usr/bin/env python3
"""Rich release announcement for @Xgram_hub - restores the old pretty template.

Durable copy stored in the repo (docs/templates/) so sandbox resets never lose
it. Live version: sandbox /home/z/my-project/scripts/post_release_rich.py
(secrets live only there). See channel-release-announce.md next to this file
for the message template and rules.

Tries, in order:
  1. sendMediaGroup with the release APKs as document URLs + formatted caption
     (the old look: files straight in the channel)
  2. formatted sendMessage with direct APK download links + GitHub links

Usage: post_release_rich.py <tag> [caption_file]
The bot token is read from xgram-restore.sh and never printed.
ADMIN_ID is never committed here either - it is read from xgram-restore.sh.
"""
import json
import re
import sys
import urllib.error
import urllib.request

RESTORE = "/home/z/my-project/xgram-restore.sh"
TOKENFILE = "/home/z/my-project/xgram-token-old.txt"
REPO = "CheginiSoroush/Xgram"
CHANNEL = "@Xgram_hub"
ADMIN = ""  # filled at runtime from xgram-restore.sh (ADMIN_ID=...) - never hardcode


def admin_id() -> str:
    with open(RESTORE, "r", encoding="utf-8") as f:
        for line in f:
            if line.strip().startswith("ADMIN_ID="):
                return line.strip().split("=", 1)[1].strip().strip('"')
    return ""


def bot_token() -> str:
    with open(RESTORE, "r", encoding="utf-8") as f:
        for line in f:
            if line.strip().startswith("BOT_TOKEN="):
                return line.strip().split("=", 1)[1].strip().strip('"')
    raise SystemExit("BOT_TOKEN not found")


B = bot_token()
T = open(TOKENFILE).read().strip()


def gh_get(url: str) -> dict:
    req = urllib.request.Request(
        url,
        headers={"Authorization": f"Bearer {T}", "Accept": "application/vnd.github+json"},
    )
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.loads(r.read().decode())


def tg(method: str, payload: dict) -> dict:
    data = json.dumps(payload, ensure_ascii=True).encode()
    req = urllib.request.Request(
        f"https://api.telegram.org/bot{B}/{method}",
        data=data,
        headers={"Content-Type": "application/json"},
    )
    try:
        with urllib.request.urlopen(req, timeout=180) as r:
            return json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        return {"ok": False, "error_code": e.code, "description": e.read().decode()[:300]}


def bold(s: str) -> str:
    return re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", s)


def auto_caption(rel: dict) -> str:
    tag = rel["tag_name"]
    lines = [f"\U0001F680 <b>Xgram {tag} is out</b>", "", "<b>What's new:</b>"]
    body = rel.get("body", "")
    bullets = [ln.strip()[2:].strip() for ln in body.splitlines() if ln.strip().startswith("- ")]
    for b in bullets[:5]:
        s = re.split(r"\s+\u2014\s+|\.\s+", b)[0]
        s = bold(s)
        if len(s) > 170:
            s = s[:167].rstrip() + "\u2026"
        lines.append("\u2022 " + s)
    lines.append("")
    lines.append(f"\U0001F517 <a href=\"{rel['html_url']}\">GitHub release {tag}</a>")
    m = re.search(r"https://github\.com/\S+/compare/\S+", body)
    if m:
        lines.append(f"\U0001F517 <a href=\"{m.group(0)}\">Full changelog</a>")
    lines += ["", "#Xgram #update"]
    return "\n".join(lines)


def apk_links_block(rel: dict) -> str:
    lines = ["", "<b>\U0001F4E5 Download (arm64):</b>"]
    for a in rel["assets"]:
        if a["name"].endswith(".apk"):
            label = "Plugins APK" if "plugins" in a["name"] else "App APK"
            mb = a["size"] / 1024 / 1024
            lines.append(f"\u2022 <a href=\"{a['browser_download_url']}\">{label}</a> ({mb:.1f} MB)")
    return "\n".join(lines)


def main() -> None:
    tag = sys.argv[1]
    cap_file = sys.argv[2] if len(sys.argv) > 2 else None
    rel = gh_get(f"https://api.github.com/repos/{REPO}/releases/tags/{tag}")
    if cap_file:
        core = open(cap_file, encoding="utf-8").read().strip()
    else:
        core = auto_caption(rel)
    if len(core) > 1024:
        raise SystemExit(f"caption core too long: {len(core)} chars")

    apk_urls = [a["browser_download_url"] for a in rel["assets"] if a["name"].endswith(".apk")]
    apk_urls.sort(key=lambda u: "plugins" in u)  # app first, plugins second

    if apk_urls:
        media = [
            {"type": "document", "media": apk_urls[0], "caption": core, "parse_mode": "HTML"},
            {"type": "document", "media": apk_urls[1]},
        ]
        r = tg("sendMediaGroup", {"chat_id": CHANNEL, "media": media})
        if r.get("ok"):
            ids = [m.get("message_id") for m in r["result"]]
            print(f"ALBUM OK - files + caption in channel, message_ids: {ids}")
            note = (
                "قالب اعلام کانال برگشت، مثل قبل: فایل‌های APK + کپشن قشنگ با بولت‌ها و لینک گیت‌هاب و هشتگ. "
                "از این به بعد همهٔ اعلام‌ها با همین قالب می‌رود."
            )
            tg("sendMessage", {"chat_id": admin_id(), "text": note})
            print("admin notified")
            return
        print(f"ALBUM failed: {r.get('error_code')} {r.get('description')}")

    text = core if "Download (arm64)" in core else core + apk_links_block(rel)
    r2 = tg(
        "sendMessage",
        {
            "chat_id": CHANNEL,
            "text": text,
            "parse_mode": "HTML",
            "disable_web_page_preview": True,
        },
    )
    if not r2.get("ok"):
        raise SystemExit(f"TEXT post failed: {r2.get('error_code')} {r2.get('description')}")
    mid = r2.get("result", {}).get("message_id")
    print(f"TEXT OK - formatted post with download links, message_id: {mid}")
    note = (
        "قالب اعلام کانال برگشت: پیام قشنگ با بولت‌ها + لینک گیت‌هاب + لینک مستقیم دانلود + هشتگ. "
        "فایل‌های APK این ریلیز از سقف ارسال بات تلگرام (۵۰ مگابایت) بزرگ‌ترند، "
        "پس خود فایل نرفت و لینک مستقیم دانلود داخل پیام گذاشته شد."
    )
    tg("sendMessage", {"chat_id": admin_id(), "text": note})
    print("admin notified")


if __name__ == "__main__":
    main()
