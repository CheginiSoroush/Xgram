import asyncio
import os
import sys

from telethon import TelegramClient


async def main() -> None:
    chat, path, caption = sys.argv[1], sys.argv[2], sys.argv[3]
    client = TelegramClient(
        os.path.join(os.path.dirname(__file__), "data", "mtproto"),
        int(os.environ["TG_API_ID"]),
        os.environ["TG_API_HASH"],
    )
    await client.start(bot_token=os.environ["BOT_TOKEN"])
    await client.send_file(chat, path, caption=caption, parse_mode="html", force_document=True)
    await client.disconnect()


if __name__ == "__main__":
    asyncio.run(main())
