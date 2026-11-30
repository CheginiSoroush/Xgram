# UI elements

A visual reference of the elements described in [ui.md](ui.md). Snippets omit the surrounding
`xg.ui.settingsPage({ items: () => [...] })`; `noop` is `() => {}`.

## Header and separator

```ts
xg.ui.header('Header'),
xg.ui.button({ text: 'Button', onClick: noop }),
xg.ui.separator(),
xg.ui.header('Another section'),
xg.ui.button({ text: 'Button', onClick: noop }),
xg.ui.separator('Separator with a footer text, which can span several lines when it is long enough'),
```

![Header and separators](elements/basics.webp)

A `separator()` without text is just a gap between sections.

## Button

```ts
xg.ui.button({ text: 'Plain button', onClick: noop }),
xg.ui.button({ text: 'With an icon', icon: xg.icons.common('star'), onClick: noop }),
xg.ui.button({ text: 'With a subtitle', subtitle: 'Some extra details', icon: xg.icons.common('info'), onClick: noop }),
xg.ui.button({ text: 'With a value', value: '42', icon: xg.icons.common('settings'), onClick: noop }),
xg.ui.button({ text: 'Dangerous', icon: xg.icons.common('delete'), danger: true, onClick: noop }),
xg.ui.button({
  text: 'Multiline button with a long label that does not fit',
  subtitle: 'And a long subtitle that keeps going and wraps to the next line instead of being cut',
  multiline: true,
  icon: xg.icons.common('edit'),
  onClick: noop,
}),
```

![Buttons](elements/buttons.webp)

## Check

```ts
xg.ui.check({ text: 'Enabled', checked: true, onChange: noop }),
xg.ui.check({ text: 'Disabled', checked: false, onChange: noop }),
xg.ui.check({ text: 'With an icon', subtitle: 'And a subtitle', icon: xg.icons.common('eye'), checked: true, onChange: noop }),
// with `onClick`, the row is split: the body calls `onClick`, the switch calls `onChange`
xg.ui.check({
  text: 'Split row',
  subtitle: 'Body tap opens something else',
  icon: xg.icons.common('lock'),
  checked: true,
  onChange: noop,
  onClick: noop,
}),
```

![Checks](elements/checks.webp)

## Select

The selected item is shown as the row's value:

```ts
xg.ui.select({
  text: 'Mode',
  icon: xg.icons.common('settings'),
  items: ['Small', 'Medium', 'Large'],
  selected: 1,
  onChange: noop,
}),
xg.ui.select({
  text: 'Theme',
  icon: xg.icons.common('eye'),
  items: [
    { text: 'System', subtitle: 'Follow the system setting' },
    { text: 'Light', subtitle: 'Always light' },
    { text: 'Dark', subtitle: 'Always dark' },
  ],
  selected: 0,
  onChange: noop,
}),
```

![Selects](elements/selects.webp)

Plain items open a popup menu next to the row:

![Select popup](elements/select_popup.webp)

Items with subtitles (or `dialog: true`) open a dialog instead:

![Select dialog](elements/select_dialog.webp)

## Slider

```ts
xg.ui.slider({ text: 'Text size', min: 10, max: 30, step: 1, value: 14, default: 16, onChange: noop }),
xg.ui.separator(),
xg.ui.slider({ min: 0, max: 100, step: 5, value: 60, label: v => `${v}%`, onChange: noop }),
```

![Sliders](elements/sliders.webp)

## Bottom button

```ts
xg.ui.settingsPage({
  title: 'Bottom button',
  items: () => [
    xg.ui.header('Account'),
    xg.ui.button({ text: 'Signed in as dog', icon: xg.icons.common('user'), onClick: noop }),
    xg.ui.separator(),
  ],
  bottomButton: { text: 'Save', onClick: noop },
})
```

![Bottom button](elements/bottom_button.webp)

## Menu

```ts
xg.ui.button({
  text: 'Tap me',
  icon: xg.icons.common('more'),
  onClick: anchor => anchor.openMenu([
    { text: 'Pinned', checked: true, onClick: noop },
    { text: 'Muted', checked: false, onClick: noop },
    { text: 'Delete', danger: true, onClick: noop },
  ]),
}),
```

![Menu](elements/menu.webp)

If any item has `checked` (even `false`), every row gets a checkmark column.

## Icons

```ts
xg.ui.button({ text: "common('bookmark')", icon: xg.icons.common('bookmark'), onClick: noop }),
xg.ui.button({ text: "animation('success')", icon: xg.icons.animation('success'), onClick: noop }),
xg.ui.button({ text: 'svg(...)', icon: xg.icons.svg(dogSvg), onClick: noop }),
xg.ui.button({ text: "resourceIcon('msg_message')", icon: xg.android.resourceIcon('msg_message'), onClick: noop }),
```

![Icons](elements/icons.webp)

## Dialog

```ts
xg.ui.dialog({
  title: 'Delete everything?',
  message: 'This cannot be undone.',
  positive: 'Delete',
  negative: 'Cancel',
  neutral: 'Later',
})
```

![Dialog](elements/dialog.webp)

## Chooser

```ts
xg.ui.chooser({
  title: 'Pick a size',
  items: ['Small', 'Medium', { text: 'Large', subtitle: 'Takes more space' }, { text: 'None', danger: true }],
  selected: 1,
})
```

![Chooser](elements/chooser.webp)

```ts
xg.ui.chooser({ title: 'Pick sizes', items: ['Small', 'Medium', 'Large'], selected: [0, 2], multiple: true })
```

![Multiple chooser](elements/chooser_multi.webp)

## Prompt

```ts
xg.ui.prompt({ title: 'Rename', hint: 'Name', value: 'dog' })
```

![Prompt](elements/prompt.webp)

## Bulletin

```ts
xg.ui.bulletin({
  text: 'Saved',
  subtitle: 'Your changes are applied',
  icon: xg.icons.animation('success'),
  button: 'Undo',
})
```

![Bulletin](elements/bulletin.webp)

```ts
xg.ui.bulletin({ text: 'Copied to clipboard', icon: xg.icons.common('copy'), position: 'top' })
```

![Top bulletin](elements/bulletin_top.webp)
