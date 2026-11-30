import { readFlag, writeFlag } from '../shared/storage.js'

export const manifest = {
  id: '__ID__',
  name: 'Hello',
  version: '1.0.0',
  description: 'a starting point',
  icon: 'xg://bot',
} satisfies xg.Manifest

const GREET_KEY = 'greet'

xg.registerSettings(xg.ui.settingsPage({
  title: 'Hello',
  items: () => [
    xg.ui.header('Hello'),
    xg.ui.check({
      text: 'Say hello on load',
      checked: readFlag(GREET_KEY, true),
      onChange: (checked) => {
        writeFlag(GREET_KEY, checked)
      },
    }),
  ],
}))

if (readFlag(GREET_KEY, true)) {
  console.log('hello from xgram', xg.info().appVersion)
}
