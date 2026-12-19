use std::cell::RefCell;
use std::collections::HashMap;
use std::rc::Rc;

use rquickjs::{Ctx, Exception, Function, Object, Persistent, Result as JsResult, Value};

use crate::api::error::{call_callback, host_error_to_js, PluginErrorCode};
use crate::runtime::{enter_js, pump_jobs, Dispose};
use crate::sandbox::grants::{GrantHost, MATCH_EXACT};
use crate::sandbox::registry::Lifecycle;
use crate::utils::arguments::stringify_json;

/// hook kinds the host dispatches into; keep in sync with kotlin `PluginHooks` (doc §5)
pub(crate) const HOOK_SELECTION: i32 = 0;
pub(crate) const HOOK_SEARCH: i32 = 1;
pub(crate) const HOOK_SHARE: i32 = 2;
pub(crate) const HOOK_LOADER: i32 = 3;
pub(crate) const HOOK_CURSOR: i32 = 4;

pub(crate) const HOOK_COUNT: i32 = 5;

/// a declarative effect spec is configuration, not payload: 32kb is generous (doc §8)
const MAX_SPEC_BYTES: usize = 32 * 1024;
/// cursor events are gesture-scoped and the engine drops anything past 30/s (doc §8)
const CURSOR_MIN_INTERVAL_MS: u128 = 33;

pub trait HooksHost {
  /// `spec_json` carries the declarative effect spec; the empty string clears the hook host-side
  fn hooks_set(&self, hook: i32, spec_json: &str) -> Option<String>;
}

pub(crate) struct HookDef {
  handler: Option<Persistent<Function<'static>>>,
}

pub struct HookState {
  host: Rc<dyn HooksHost>,
  grants: Rc<dyn GrantHost>,
  lifecycle: Rc<Lifecycle>,
  pub(crate) log: crate::Log,
  /// one handler slot per hook kind: the doc §8 quota is 1 handler per hook per plugin
  hooks: RefCell<HashMap<i32, HookDef>>,
  /// the last cursor dispatch instant: the engine-side half of the 30/s throttle
  cursor_last: RefCell<Option<std::time::Instant>>,
}

/// validates a declarative effect spec for one hook kind. Specs are host-owned drawing rules,
/// so every key must be known: an unknown key is the plugin guessing at host internals (doc §5)
fn check_spec<'js>(ctx: &Ctx<'js>, hook: i32, spec: &Object<'js>) -> JsResult<String> {
  let json = stringify_json(ctx, spec.clone().into_value(), "hooks: the spec is not serializable")?;
  if json.len() > MAX_SPEC_BYTES {
    return Err(Exception::throw_type(ctx, &format!("hooks: the spec is past the {MAX_SPEC_BYTES}-byte limit")));
  }
  let allowed: &[&str] = match hook {
    // selection and search are event-only in v1: the payloads carry shapes, not content
    HOOK_SELECTION | HOOK_SEARCH => &[],
    HOOK_SHARE => &["suppressStock"],
    HOOK_LOADER => &["style", "color"],
    HOOK_CURSOR => &["glow", "color"],
    _ => &[],
  };
  for key in spec.keys::<String>() {
    let key = key?;
    if !allowed.contains(&key.as_str()) {
      return Err(Exception::throw_type(
        ctx,
        &format!("hooks: unknown spec key '{key}' for this hook (allowed: {})", allowed.join(", ")),
      ));
    }
  }
  let style: Option<String> = spec.get("style")?;
  if let Some(style) = style {
    let valid = match hook {
      HOOK_LOADER => matches!(style.as_str(), "default" | "percent" | "neon"),
      _ => style == "default",
    };
    if !valid {
      return Err(Exception::throw_type(ctx, &format!("hooks: unknown spec style '{style}'")));
    }
  }
  Ok(json)
}

fn check_hook_kind<'js>(ctx: &Ctx<'js>, hook: i32) -> JsResult<()> {
  if !(0..HOOK_COUNT).contains(&hook) {
    return Err(Exception::throw_type(ctx, "hooks: unknown hook kind"));
  }
  Ok(())
}

/// serializes the registration the host consumes: the hook kind plus the declarative spec
struct HostOptions {
  json: String,
}

fn serialize_host_options(spec_json: &str) -> HostOptions {
  // the wire is the spec verbatim; "" (cleared) travels the same op
  HostOptions { json: spec_json.to_string() }
}

pub fn install_hooks<'js>(
  ctx: &Ctx<'js>,
  host: Rc<dyn HooksHost>,
  grants: Rc<dyn GrantHost>,
  lifecycle: Rc<Lifecycle>,
  log: crate::Log,
  globals: &crate::api::Globals<'js>,
) -> JsResult<Rc<HookState>> {
  let state = Rc::new(HookState {
    host,
    grants,
    lifecycle,
    log,
    hooks: RefCell::new(HashMap::new()),
    cursor_last: RefCell::new(None),
  });

  let ui = globals.get_namespace(ctx, "ui")?;
  let hooks = {
    let existing: Result<Object, _> = ui.get("hooks");
    match existing {
      Ok(object) => object,
      Err(_) => {
        let fresh = Object::new(ctx.clone())?;
        ui.set("hooks", fresh.clone())?;
        fresh
      }
    }
  };

  {
    let state2 = state.clone();
    hooks.set(
      "onSelection",
      Function::new(
        ctx.clone(),
        move |ctx: Ctx<'js>, handler: Function<'js>| {
          let no_opts = Value::new_undefined(ctx.clone());
          state2.js_register(
            &ctx,
            HOOK_SELECTION,
            "ui.hooks.selection",
            "onSelection",
            Some(handler),
            no_opts,
          )
        },
      )?,
    )?;
  }
  {
    let state2 = state.clone();
    hooks.set(
      "onSearchResults",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>, handler: Function<'js>| {
        let no_opts = Value::new_undefined(ctx.clone());
        state2.js_register(&ctx, HOOK_SEARCH, "ui.hooks.search", "onSearchResults", Some(handler), no_opts)
      })?,
    )?;
  }
  {
    let state2 = state.clone();
    hooks.set(
      "registerShareHandler",
      Function::new(
        ctx.clone(),
        move |ctx: Ctx<'js>, handler: Function<'js>, opts: rquickjs::function::Opt<Value<'js>>| {
          state2.js_register(
            &ctx,
            HOOK_SHARE,
            "ui.hooks.share",
            "registerShareHandler",
            Some(handler),
            opts.0.unwrap_or_else(|| Value::new_undefined(ctx.clone())),
          )
        },
      )?,
    )?;
  }
  {
    let state2 = state.clone();
    hooks.set(
      "onMediaLoader",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>, opts: Object<'js>| {
        state2.js_register(&ctx, HOOK_LOADER, "ui.hooks.loader", "onMediaLoader", None, opts.into_value())
      })?,
    )?;
  }
  {
    let state2 = state.clone();
    hooks.set(
      "onCursor",
      Function::new(
        ctx.clone(),
        move |ctx: Ctx<'js>, handler: Function<'js>, opts: rquickjs::function::Opt<Value<'js>>| {
          state2.js_register(
            &ctx,
            HOOK_CURSOR,
            "ui.hooks.cursor",
            "onCursor",
            Some(handler),
            opts.0.unwrap_or_else(|| Value::new_undefined(ctx.clone())),
          )
        },
      )?,
    )?;
  }

  Ok(state)
}

impl HookState {
  /// one registration path for all five hooks: the grant is per-hook, the quota is one slot per
  /// hook kind, and re-registering replaces the previous handler (the count stays honest)
  #[allow(clippy::too_many_arguments)]
  fn js_register<'js>(
    self: &Rc<Self>,
    ctx: &Ctx<'js>,
    hook: i32,
    grant: &'static str,
    what: &'static str,
    handler: Option<Function<'js>>,
    opts: Value<'js>,
  ) -> JsResult<Object<'js>> {
    self.grants.check_grant(ctx, grant, None, MATCH_EXACT)?;
    check_hook_kind(ctx, hook)?;
    let spec_json = if opts.is_undefined() || opts.is_null() {
      String::new()
    } else if opts.is_function() {
      return Err(Exception::throw_type(ctx, &format!("{what}: the spec must be an object")));
    } else {
      let obj = opts
        .as_object()
        .ok_or_else(|| Exception::throw_type(ctx, &format!("{what}: the spec must be an object")))?;
      check_spec(ctx, hook, obj)?
    };

    self.hooks.borrow_mut().insert(
      hook,
      HookDef {
        handler: handler.map(|f| Persistent::save(ctx, f)),
      },
    );
    let options = serialize_host_options(&spec_json);
    if let Some(refusal) = self.host.hooks_set(hook, &options.json) {
      return Err(ctx.throw(host_error_to_js(ctx, &refusal)?));
    }

    let out = Object::new(ctx.clone())?;
    let state2 = self.clone();
    out.set(
      "setSpec",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>, spec: Object<'js>| state2.js_set_spec(&ctx, hook, what, spec))?,
    )?;
    let state2 = self.clone();
    out.set("remove", Function::new(ctx.clone(), move |ctx: Ctx<'js>| state2.js_remove(&ctx, hook, what))?)?;
    Ok(out)
  }

  fn js_set_spec<'js>(
    self: &Rc<Self>,
    ctx: &Ctx<'js>,
    hook: i32,
    what: &'static str,
    spec: Object<'js>,
  ) -> JsResult<()> {
    if !self.hooks.borrow().contains_key(&hook) {
      return PluginErrorCode::HandleExpired.throw(ctx, &format!("{what}: this hook has been removed"));
    }
    let spec_json = check_spec(ctx, hook, &spec)?;
    let options = serialize_host_options(&spec_json);
    if let Some(refusal) = self.host.hooks_set(hook, &options.json) {
      return Err(ctx.throw(host_error_to_js(ctx, &refusal)?));
    }
    Ok(())
  }

  fn js_remove<'js>(self: &Rc<Self>, ctx: &Ctx<'js>, hook: i32, what: &'static str) -> JsResult<()> {
    let Some(def) = self.hooks.borrow_mut().remove(&hook) else {
      return PluginErrorCode::HandleExpired.throw(ctx, &format!("{what}: this hook has been removed"));
    };
    if let Some(handler) = def.handler {
      let _ = handler.restore(ctx);
    }
    let options = serialize_host_options("");
    if let Some(refusal) = self.host.hooks_set(hook, &options.json) {
      return Err(ctx.throw(host_error_to_js(ctx, &refusal)?));
    }
    Ok(())
  }

  /// whether the hook kind has a live handler; the test suite uses it to assert the drain
  #[cfg(test)]
  pub(crate) fn has(&self, hook: i32) -> bool {
    self.hooks.borrow().contains_key(&hook)
  }

  /// the host fired a hook event: look the handler up by hook kind and hand it the json payload.
  /// cursor events are throttled here too: 30/s is a doc quota, so the engine enforces it even
  /// when the emitting listener is generous
  pub(crate) fn dispatch_event(&self, context: &rquickjs::Context, hook: i32, json: &str) {
    if self.lifecycle.is_unloading() {
      return;
    }
    if hook == HOOK_CURSOR {
      let now = std::time::Instant::now();
      let due = self
        .cursor_last
        .borrow()
        .map(|last| now.duration_since(last).as_millis() >= CURSOR_MIN_INTERVAL_MS)
        .unwrap_or(true);
      if !due {
        return;
      }
      *self.cursor_last.borrow_mut() = Some(now);
    }
    let target = self.hooks.borrow().get(&hook).and_then(|def| def.handler.clone());
    let Some(persistent) = target else {
      (self.log)(&format!("hooks: kind {hook} has no handler registered"));
      return;
    };
    enter_and_call(self, context, hook, persistent, json);
  }
}

fn enter_and_call(
  state: &HookState,
  context: &rquickjs::Context,
  hook: i32,
  persistent: Persistent<Function<'static>>,
  json: &str,
) {
  enter_js(context, |ctx| {
    let function = match persistent.restore(&ctx) {
      Ok(f) => f,
      Err(e) => {
        (state.log)(&format!("hooks: kind {hook} handler could not be restored: {e}"));
        return;
      }
    };
    let arg = match ctx.json_parse(json) {
      Ok(v) => v,
      Err(e) => {
        (state.log)(&format!("hooks: kind {hook} payload is not json: {e}"));
        return;
      }
    };
    call_callback(&ctx, &state.log, "hooks handler", &function, (arg,));
  });
  pump_jobs(context, state.log.as_ref());
}

impl Dispose for HookState {
  fn dispose(&self, context: &rquickjs::Context) {
    enter_js(context, |ctx| {
      for (_, def) in self.hooks.borrow_mut().drain() {
        if let Some(f) = def.handler {
          let _ = f.restore(&ctx);
        }
      }
    });
  }
}

#[cfg(test)]
#[path = "hooks_tests.rs"]
mod tests;
