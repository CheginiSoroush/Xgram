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
    'randomizer': {
      entry: 'src/randomizer/index.ts',
      manifest: {
        name: 'Randomizer',
        id: 'xgram.randomizer',
        author: '@Kaktusik_A & AI (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://refresh',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Random numbers and choices from the .rand command: ranges, decimals, picks from a list',
          fa: 'عدد و انتخاب تصادفی با دستور .rand: بازه‌ها، اعشار و انتخاب از لیست',
        },
        grants: ['interceptSendMessage'],
      },
    },
    'advcalc': {
      entry: 'src/advcalc/index.ts',
      manifest: {
        name: 'Advanced Calculator',
        id: 'xgram.advcalc',
        author: '@shareui (@doctashare) (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://settings',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Math from the .calc command with functions and constants, BMI, and currency conversion',
          fa: 'محاسبه ریاضی با دستور .calc و توابع و ثابت‌ها، BMI و تبدیل ارز',
        },
        grants: ['interceptSendMessage', 'fetch(api.exchangerate-api.com)', 'clipboard.write'],
      },
    },
    'timers': {
      entry: 'src/timers/index.ts',
      manifest: {
        name: 'Timers & Stopwatches',
        id: 'xgram.timers',
        author: '@Kaktusik_A & AI (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://bookmark',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Timers and stopwatches from the chat menu or the .tm command, with optional chat notifications',
          fa: 'تایمر و کرنومتر از منوی چت یا دستور .tm، با اعلام اختیاری در چت',
        },
        grants: ['interceptSendMessage', 'account.write(send)'],
      },
    },
    'playlist-downloader': {
      entry: 'src/playlist-downloader/index.ts',
      manifest: {
        name: 'Playlist Downloader',
        id: 'xgram.playlist-downloader',
        author: '@ameerchik6 (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://download',
        extra: { 'xg-tags': 'media' },
        description: {
          en: 'Downloads every music track in a chat in one tap, through the built-in downloader',
          fa: 'همه ترک‌های موسیقی یک چت را با یک لمس و از طریق دانلودر خود برنامه دانلود می‌کند',
        },
        grants: ['account.read(history, dialogs, peers, messages)'],
      },
    },
    'templates': {
      entry: 'src/templates/index.ts',
      manifest: {
        name: 'Templates',
        id: 'xgram.templates',
        author: '@mr_Vestr (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://copy',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Reusable message templates: save any text you send often and send it to the current chat or any chats',
          fa: 'قالب پیام قابل‌استفاده مجدد: هر متنی را که زیاد می‌فرستید ذخیره کنید و به چت فعلی یا هر چت دیگری بفرستید',
        },
        grants: ['account.write(send)'],
      },
    },
    'keyword-ping': {
      entry: 'src/keyword-ping/index.ts',
      manifest: {
        name: 'Keyword Ping',
        id: 'xgram.keyword-ping',
        author: '@piganet (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://pin',
        extra: { 'xg-tags': 'chat tools' },
        description: {
          en: 'Pops a bulletin the moment an incoming message contains one of your keywords, with a button to open the chat',
          fa: 'به‌محض اینکه پیامی یکی از کلیدواژه‌های شما را داشته باشد هشدار می‌دهد، با دکمهٔ باز کردن چت',
        },
        grants: ['onUpdate(new_message)', 'account.read(dialogs)'],
      },
    },
    'auto-replace': {
      entry: 'src/auto-replace/index.ts',
      manifest: {
        name: 'Auto Replace',
        id: 'xgram.auto-replace',
        author: '@piganet (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://edit',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Rewrites your outgoing text before it is sent, rule by rule: fix typos or expand abbreviations automatically',
          fa: 'متن خروجی شما را پیش از ارسال قاعده‌به‌قاعده بازنویسی می‌کند: اصلاح غلط تایپی یا بازکردن مخفف‌ها به‌صورت خودکار',
        },
        grants: ['interceptSendMessage'],
      },
    },
    'text-styler': {
      entry: 'src/text-styler/index.ts',
      manifest: {
        name: 'Text Styler',
        id: 'xgram.text-styler',
        author: '@sadatirnen (Prefixfy, original), Xgram port',
        version: '1.0.0',
        icon: 'xg://edit',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Sends any text in one of 30 Unicode styles through the .st command: bold, italic, monospace, gothic, circled, upside down and more',
          fa: 'هر متنی را با دستور st. در یکی از ۳۰ استایل یونیکد می‌فرستد: بولد، ایتالیک، مونواسپیس، گوتیک، حلقوی، وارونه و بیشتر',
        },
        grants: ['interceptSendMessage'],
      },
    },
    'notes-vault': {
      entry: 'src/notes-vault/index.ts',
      manifest: {
        name: 'Notes Vault',
        id: 'xgram.notes-vault',
        author: '@koresent (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://bookmark',
        extra: { 'xg-tags': 'tools productivity' },
        description: {
          en: 'Markdown notes that live in your own GitHub repository: save any message into the vault and browse, copy or delete notes',
          fa: 'یادداشت‌های مارک‌داوان که در مخزن گیت‌هاب خودتان زندگی می‌کنند: هر پیامی را در گنجینه ذخیره کنید و یادداشت‌ها را ببینید، کپی یا حذف کنید',
        },
        grants: ['fetch(api.github.com)', 'clipboard.write'],
      },
    },
    'delete-from-gallery': {
      entry: 'src/delete-from-gallery/index.ts',
      manifest: {
        name: 'Delete From Gallery',
        id: 'xgram.delete-from-gallery',
        author: '@itNotMax/@MaxExteraPlugins (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://delete',
        extra: { 'xg-tags': 'media' },
        description: {
          en: 'Adds "Delete from device" and "Send and delete" to the attachment picker, so picked photos and videos leave the device gallery',
          fa: 'دو گزینهٔ «حذف از دستگاه» و «ارسال و حذف» به پنل انتخاب پیوست می‌افزاید تا عکس و ویدیوی انتخاب‌شده از گالری دستگاه پاک شود',
        },
        grants: ['unsafe.jvm', 'unsafe.xposed'],
      },
    },
    'google-that': {
      entry: 'src/google-that/index.ts',
      manifest: {
        name: 'GoogleThat+',
        id: 'xgram.google-that',
        author: '@shareui/@doctashare & @zwylair (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://search',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Turns any query into a search-engine link with the .search command: Google, Bing, DuckDuckGo, Yandex and more',
          fa: 'هر عبارتی را با دستور search. به لینک موتور جستجو تبدیل می‌کند: گوگل، بینگ، داک‌داک‌گو، یاندکس و بیشتر',
        },
        grants: ['interceptSendMessage'],
      },
    },
    'extera-git': {
      entry: 'src/extera-git/index.ts',
      manifest: {
        name: 'exteraGit',
        id: 'xgram.extera-git',
        author: '@shareui/@doctashare (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://archive',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Searches GitHub and GitLab right from the chat: repos, users, orgs and projects with stars, forks and licenses',
          fa: 'گیت‌هاب و گیت‌لب را مستقیم از گفتگو جستجو می‌کند: مخزن، کاربر، سازمان و پروژه با ستاره، فورک و لایسنس',
        },
        grants: ['interceptSendMessage', 'fetch(api.github.com)', 'fetch(gitlab.com)'],
      },
    },
    'mk-weather': {
      entry: 'src/mk-weather/index.ts',
      manifest: {
        name: 'MK Weather',
        id: 'xgram.mk-weather',
        author: '@ffs_tmp_info (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://star',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Current weather from OpenWeatherMap with the .weather command, city by IP when omitted; needs a free API key',
          fa: 'آب و هوای فعلی از OpenWeatherMap با دستور weather. و بدون شهر، شهر را با IP پیدا می‌کند؛ به یک کلید API رایگان نیاز دارد',
        },
        grants: ['interceptSendMessage', 'fetch(api.openweathermap.org)', 'fetch(ipwho.is)'],
      },
    },
    'extera-fetch': {
      entry: 'src/extera-fetch/index.ts',
      manifest: {
        name: 'exteraFetch',
        id: 'xgram.extera-fetch',
        author: '@shareui/@doctashare (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://info',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Sends a system info card with the .efch command: memory, CPU, battery, network, storage and device details',
          fa: 'با دستور ef. کارت اطلاعات سیستم می‌فرستد: حافظه، پردازنده، باتری، شبکه، حافظه ذخیره و مشخصات دستگاه',
        },
        grants: ['interceptSendMessage', 'unsafe.jvm'],
      },
    },
    'group-auto-tag': {
      entry: 'src/group-auto-tag/index.ts',
      manifest: {
        name: 'Group Auto Tag',
        id: 'xgram.group-auto-tag',
        author: '@itNotMax/@MaxExteraPlugins (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://group',
        extra: { 'xg-tags': 'chat tools' },
        description: {
          en: 'Sets your custom tag (rank) in groups: automatically after joining, or in bulk, with per-group tags and exclusions',
          fa: 'برچسب (رتبه) شما را در گروه‌ها تنظیم می‌کند: خودکار پس از عضویت یا دسته‌ای، با برچسب هر گروه و مستثناها',
        },
        grants: ['interceptRpc', 'unsafe.jvm', 'account.read(dialogs, peers)'],
      },
    },
    'dkta': {
      entry: 'src/dkta/index.ts',
      manifest: {
        name: "Don't kill the download!",
        id: 'xgram.dkta',
        author: '@shareui/@doctashare (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://download',
        extra: { 'xg-tags': 'media tools' },
        description: {
          en: 'Keeps file downloads running in the background after you leave the chat',
          fa: 'دانلود فایل‌ها را پس از خروج از چت در پس‌زمینه ادامه می‌دهد',
        },
        grants: ['unsafe.jvm', 'unsafe.xposed'],
      },
    },
    'account-unread-badge': {
      entry: 'src/account-unread-badge/index.ts',
      manifest: {
        name: 'Account Unread Badge',
        id: 'xgram.account-unread-badge',
        author: '@shareui/@doctashare (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://user',
        extra: { 'xg-tags': 'ui' },
        description: {
          en: 'Shows each account\u2019s unread count as a pill badge in the account switcher',
          fa: 'تعداد خوانده‌نشدهٔ هر اکانت را به‌شکل بج در سوییچر اکانت‌ها نشان می‌دهد',
        },
        grants: ['unsafe.jvm', 'unsafe.xposed'],
      },
    },
    'gift-id': {
      entry: 'src/gift-id/index.ts',
      manifest: {
        name: 'Gift ID',
        id: 'xgram.gift-id',
        author: '@PESSDES_Plugins (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://star',
        extra: { 'xg-tags': 'tools' },
        description: {
          en: 'Adds a copyable ID row to gift info and the send-gift sheet',
          fa: 'یک ردیف شناسهٔ قابل کپی به اطلاعات هدیه و صفحهٔ ارسال هدیه می‌افزاید',
        },
        grants: ['unsafe.jvm', 'unsafe.xposed'],
      },
    },
    'emoji-downloader': {
      entry: 'src/emoji-downloader/index.ts',
      manifest: {
        name: 'Emoji Downloader',
        id: 'xgram.emoji-downloader',
        author: '@PESSDES_Plugins (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://share',
        extra: { 'xg-tags': 'media' },
        description: {
          en: 'Adds Download and Copy ID to the emoji/sticker long-press menu, so a single emoji or sticker can be saved to the device',
          fa: 'دو گزینهٔ دانلود و کپی شناسه به منوی لمس طولانی ایموجی/استیکر می‌افزاید تا یک ایموجی یا استیکر تکی روی دستگاه ذخیره شود',
        },
        grants: ['unsafe.jvm', 'unsafe.xposed'],
      },
    },
    'hold-2x': {
      entry: 'src/hold-2x/index.ts',
      manifest: {
        name: 'Hold 2x Anywhere',
        id: 'xgram.hold-2x',
        author: 'Muse (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://forward',
        extra: { 'xg-tags': 'media' },
        description: {
          en: 'Long-pressing anywhere on a video plays it forward at 2x; release restores normal speed, and long videos use the same speed control',
          fa: 'لمس طولانی هر جای ویدیو آن را با سرعت ۲x به جلو پخش می‌کند؛ رها کردن سرعت عادی را برمی‌گرداند و ویدیوهای بلند هم همان کنترل سرعت را دارند',
        },
        grants: ['unsafe.jvm', 'unsafe.xposed'],
      },
    },
    'download-eta': {
      entry: 'src/download-eta/index.ts',
      manifest: {
        name: 'Download Speed & ETA',
        id: 'xgram.download-eta',
        author: '@Nedomyzekant (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://refresh',
        extra: { 'xg-tags': 'media tools' },
        description: {
          en: 'Replaces the download subtitle under file names with percentage, smoothed speed and estimated time remaining',
          fa: 'زیرنویس دانلود زیر نام فایل‌ها را با درصد، سرعت هموارشده و زمان باقی‌ماندهٔ تخمینی عوض می‌کند',
        },
        grants: ['unsafe.jvm', 'unsafe.xposed'],
      },
    },
    'mango-soundpad': {
      entry: 'src/mango-soundpad/index.ts',
      manifest: {
        name: 'Mango SoundPad',
        id: 'xgram.mango-soundpad',
        author: '@Mango_mango_mango_mango (original), Xgram port',
        version: '1.0.0',
        icon: 'xg://star',
        extra: { 'xg-tags': 'media tools' },
        description: {
          en: 'A 32-slot soundboard with a floating panel: sounds are mixed into the microphone so they are heard in voice notes, video notes and calls',
          fa: 'ساند‌بورد ۳۲ اسلاتی با پنل شناور: صداها داخل میکروفون می‌ریزند تا در ویس، ویدیو‌نوت و تماس شنیده شوند',
        },
        grants: ['unsafe.jvm', 'unsafe.xposed', 'unsafe.fs'],
      },
    },
  },
})
