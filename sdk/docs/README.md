# Xgram plugin docs

Xgram supports plugins. A plugin is a JavaScript file that extends the app's functionality in some way. Under the hood, plugins run under QuickJS runtime.

To make plugins a bit safer to use, plugins are required to request for permissions ("grants") explicitly
before they can use most of the APIs.

These docs explain the concepts, the reasons behind them and the quirks.
For exact signatures, read the typings in `@xgram/plugin-types`.

## Stability

Plugins in Xgram are **experimental** as a whole,
and can be considered as a *developer preview* more than
anything else. Bugs, crashes, and potentially even exploits are all to be expected.

**Do not** rely on them for mission-critical tasks,
and prefer the pluginless build if you aren't using them

### API stability

APIs marked `@experimental` in the typings may change signatures or documented behavior, or be removed, between releases.
Breaking changes will be called out in release notes, and plugins using these APIs may need updates.

It doesn't mean you shouldn't use them (in fact, we
actively encourage you to do so!), just beware that your
plugin may break with future updates.

Xgram API stability does not freeze Telegram's internals: Java classes/methods can
change with upstream updates, as well as the TL schema.


## Porting Python (Exteragram) plugins with AI

If you have a Python `.plugin` written for Exteragram, and want to port it to Xgram, there's an agent skill for that: `xgram-plugin-port`.

For the porting workflow and API mapping, see [python-plugin-porting.md](python-plugin-porting.md).

It maps the Python plugin APIs to their Xgram equivalents, and nudges the agent towards small single-purpose plugins, high-level APIs and data interception instead of a line-by-line translation full of JVM reflection and xposed hooks.

Install it into your plugin project with the [skills.sh](https://skills.sh) CLI:

```bash
npx skills add CheginiSoroush/Xgram --skill xgram-plugin-port
```

The skill only gets you a first draft. Review the result and test it on a device before publishing.

## TOC

- [getting-started.md](getting-started.md): how to get up and running with the plugins SDK
- [python-plugin-porting.md](python-plugin-porting.md): porting Python plugins to the Xgram plugin API
- [telegram.md](telegram.md): how to actually use the Telegram-related APIs
- [interception.md](interception.md): intercepting RPCs, updates and outgoing messages
- [grants.md](grants.md): detailed explanation of permissions
- [ui.md](ui.md): declarative UI and actions
- [elements.md](elements.md): screenshots of the UI elements
- [canvas.md](canvas.md): `xg.canvas`, as an alternative to PIL
- [engine.md](engine.md): runtime environment of the plugins
- [io.md](io.md): `fetch`, files, blobs, `localStorage`, the clipboard
- [jvm.md](jvm.md): unsafe low-level JVM reflection access via `xg.jvm`
- [xposed.md](xposed.md): unsafe low-level xposed-style hooks via `xg.xposed`
- [routines.md](routines.md): "routines", a small JS subset, compiled into an IR and executed fully in Java
