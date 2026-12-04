import { defineConfig } from '@xgram/cli'

export default defineConfig({
  manifest: {
    author: 'Xgram',
    platform: 'android',
  },
  plugins: {
    'anti-revoke': {
      entry: 'src/anti-revoke/index.ts',
      manifest: {
        name: 'Anti Revoke',
        id: 'xgram.anti-revoke',
        version: '1.0.0',
        icon: 'xg://eyeOff',
        extra: { 'xg-tags': 'chat' },
        description: {
          en: 'Keeps a local copy of messages so deleted ones stay readable, with a history on the plugin page',
          fa: 'از پیام‌ها نسخه محلی نگه می‌دارد تا پیام‌های حذف‌شده خوانا بمانند، با تاریخچه در صفحه پلاگین',
        },
        grants: [
          'onUpdate(new_message, delete_message)',
          'account.read(peers, dialogs, messages)',
          'account.write(send)',
          'sqlite',
          'clipboard.write',
        ],
      },
    },
    'persian-typography': {
      entry: 'src/persian-typography/index.ts',
      manifest: {
        name: 'Persian Typography',
        id: 'xgram.persian-typography',
        version: '1.0.0',
        icon: 'xg://edit',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Fixes outgoing Persian text: half-spaces, Arabic to Persian letters, punctuation spacing and optional Persian digits',
          fa: 'متن فارسی خروجی را اصلاح می‌کند: نیم‌فاصله، حروف عربی به فارسی، فاصله علائم نگارشی و ارقام فارسی اختیاری',
        },
        grants: ['interceptSendMessage'],
      },
    },
    'message-cleaner': {
      entry: 'src/message-cleaner/index.ts',
      manifest: {
        name: 'Message Cleaner',
        id: 'xgram.message-cleaner',
        version: '1.0.0',
        icon: 'xg://delete',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Bulk delete your own messages in any chat by amount or age, from the chat menu',
          fa: 'حذف گروهی پیام‌های خودتان در هر چت بر اساس تعداد یا بازه زمانی، از منوی چت',
        },
        grants: ['account.read(history, dialogs, peers)', 'account.write(delete, read)'],
      },
    },
    'media-saver': {
      entry: 'src/media-saver/index.ts',
      manifest: {
        name: 'Media Saver',
        id: 'xgram.media-saver',
        version: '1.0.0',
        icon: 'xg://download',
        extra: { 'xg-tags': 'media' },
        description: {
          en: 'Collects photos, videos, voice notes and documents from a chat to your Saved Messages in batches',
          fa: 'عکس‌ها، ویدیوها، ویس‌ها و فایل‌های یک چت را به‌صورت دسته‌ای به پیام‌های ذخیره‌شده می‌فرستد',
        },
        grants: ['account.read(history, dialogs, peers, messages)', 'account.write(forward)'],
      },
    },
    'auto-responder': {
      entry: 'src/auto-responder/index.ts',
      manifest: {
        name: 'Auto Responder',
        id: 'xgram.auto-responder',
        version: '1.0.0',
        icon: 'xg://reply',
        extra: { 'xg-tags': 'chat' },
        description: {
          en: 'Replies to incoming messages automatically, with keywords, per-chat cooldown and custom rules',
          fa: 'به پیام‌های دریافتی به‌صورت خودکار پاسخ می‌دهد، با کلیدواژه، فاصله زمانی هر چت و قوانین سفارشی',
        },
        grants: ['onUpdate(new_message)', 'account.read(peers, dialogs)', 'account.write(send)'],
      },
    },
    'chat-analytics': {
      entry: 'src/chat-analytics/index.ts',
      manifest: {
        name: 'Chat Analytics',
        id: 'xgram.chat-analytics',
        version: '1.0.0',
        icon: 'xg://star',
        extra: { 'xg-tags': 'chat' },
        description: {
          en: 'Per-chat message statistics: totals, top senders, activity by hour and day, with optional history backfill',
          fa: 'آمار پیام هر چت: مجموع‌ها، فعال‌ترین افراد، فعالیت ساعتی و روزانه، با امکان تحلیل تاریخچه',
        },
        grants: [
          'onUpdate(new_message)',
          'account.read(history, dialogs, peers, messages)',
          'sqlite',
        ],
      },
    },
    'sticker-maker': {
      entry: 'src/sticker-maker/index.ts',
      manifest: {
        name: 'Sticker Maker',
        id: 'xgram.sticker-maker',
        version: '1.0.0',
        icon: 'xg://share',
        extra: { 'xg-tags': 'media' },
        description: {
          en: 'Turns any photo into a ready-to-send 512px sticker file from the message menu',
          fa: 'هر عکسی را از منوی پیام به فایل استیکر آماده ارسال با اندازه ۵۱۲ پیکسل تبدیل می‌کند',
        },
        grants: ['account.read(messages, peers)', 'account.write(send)'],
      },
    },
  },
})
