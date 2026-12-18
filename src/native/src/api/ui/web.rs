use std::cell::RefCell;
use std::collections::HashMap;
use std::rc::Rc;

use rquickjs::{Ctx, Exception, Function, Object, Persistent, Result as JsResult, Value};

use crate::api::error::{call_callback, host_error_to_js, PluginErrorCode};
use crate::runtime::{enter_js, pump_jobs, Dispose, PendingSettle};
use crate::sandbox::grants::{GrantHost, MATCH_EXACT};
use crate::sandbox::registry::{Lifecycle, RequestIds};
use crate::utils::arguments::{field, opt_fn, opt_str, req_str, stringify_json};

/// the one slot the host dispatches into a web handle (keep in sync with kotlin `PluginWeb`)
pub(crate) const WEB_SLOT_MESSAGE: u32 = 1;

/// web views stay one per plugin, tabs two: both are windows over remote content (doc §8)
const MAX_VIEWS: usize = 1;
const MAX_TABS: usize = 2;
/// a page url is an address, not a payload: 2048 keeps it honest
const MAX_URL_LEN: usize = 2048;
const MAX_TITLE_CHARS: usize = 200;
const MAX_TAB_ID_CHARS: usize = 64;
/// bridge payloads are serialized and counted before they cross (doc §8)
const MAX_MESSAGE_BYTES: usize = 256 * 1024;
/// an injected script is code the user consented to by name, so it stays quotable
const MAX_SCRIPT_BYTES: usize = 64 * 1024;
/// tab metadata (id/title/icon/url/scope) persists host-side: 64kb is generous
const MAX_TAB_META_BYTES: usize = 64 * 1024;

pub trait WebHost {
  fn web_open(&self, handle: i64, options_json: &str) -> Option<String>;
  fn web_close(&self, handle: i64) -> Option<String>;
  fn web_register_tab(&self, tab_id: i64, options_json: &str) -> Option<String>;
  fn web_unregister_tab(&self, tab_id: i64) -> Option<String>;
  fn web_open_tab(&self, tab_id: i64) -> Option<String>;
  fn web_post_message(&self, handle: i64, json: &str) -> Option<String>;
}

pub(crate) struct WebViewDef {
  #[allow(dead_code)]
  url: String,
  closed: Option<PendingSettle>,
  on_message: Option<Persistent<Function<'static>>>,
}

pub(crate) struct WebTabDef {
  /// the plugin-chosen string id; the numeric handle is this entry's key
  id: String,
  #[allow(dead_code)]
  title: String,
  url: String,
  on_message: Option<Persistent<Function<'static>>>,
}

pub struct WebState {
  host: Rc<dyn WebHost>,
  grants: Rc<dyn GrantHost>,
  lifecycle: Rc<Lifecycle>,
  pub(crate) log: crate::Log,
  /// web handles allocate from the ui id space, so one shared `RequestIds` keeps every
  /// page/surface/view/tab id unique and the host's uiEvent/uiPageClosed dispatch unambiguous
  pub(crate) ids: Rc<RequestIds>,
  views: RefCell<HashMap<i64, WebViewDef>>,
  tabs: RefCell<HashMap<i64, WebTabDef>>,
}

fn check_url<'js>(ctx: &Ctx<'js>, what: &str, url: &str) -> JsResult<()> {
  if url.is_empty() || url.len() > MAX_URL_LEN {
    return Err(Exception::throw_type(
      ctx,
      &format!("{what}: 'url' must be 1..{MAX_URL_LEN} characters"),
    ));
  }
  if !url.starts_with("https://") {
    return Err(Exception::throw_type(
      ctx,
      &format!("{what}: 'url' must be an https address (no file, http or other schemes)"),
    ));
  }
  if url.chars().any(|c| c.is_whitespace()) {
    return Err(Exception::throw_type(ctx, &format!("{what}: 'url' must not contain whitespace")));
  }
  Ok(())
}

fn check_title<'js>(ctx: &Ctx<'js>, what: &str, title: &str) -> JsResult<()> {
  if title.is_empty() || title.chars().count() > MAX_TITLE_CHARS {
    return Err(Exception::throw_type(
      ctx,
      &format!("{what}: 'title' must be 1..{MAX_TITLE_CHARS} characters"),
    ));
  }
  Ok(())
}

fn check_tab_id<'js>(ctx: &Ctx<'js>, what: &str, id: &str) -> JsResult<()> {
  if id.is_empty() || id.len() > MAX_TAB_ID_CHARS {
    return Err(Exception::throw_type(
      ctx,
      &format!("{what}: 'id' must be 1..{MAX_TAB_ID_CHARS} characters"),
    ));
  }
  if !id.chars().all(|c| c.is_ascii_alphanumeric() || c == '.' || c == '_' || c == '-') {
    return Err(Exception::throw_type(
      ctx,
      &format!("{what}: 'id' may only hold ascii letters, digits, '.', '_' and '-'"),
    ));
  }
  Ok(())
}

fn check_script<'js>(ctx: &Ctx<'js>, what: &str, script: &str) -> JsResult<()> {
  if script.len() > MAX_SCRIPT_BYTES {
    return Err(Exception::throw_type(
      ctx,
      &format!("{what}: 'script' is past the {MAX_SCRIPT_BYTES}-byte limit"),
    ));
  }
  Ok(())
}

/// the scope names the tab can be pinned to later; v1 persists it verbatim for the host ui.
/// JS hands it over as an object, so the raw value is serialized before the shape check.
fn check_scope<'js>(ctx: &Ctx<'js>, what: &str, scope: &Value<'js>) -> JsResult<String> {
  let obj = scope
    .as_object()
    .ok_or_else(|| Exception::throw_type(ctx, &format!("{what}: 'scope' must be an object with a 'type'")))?;
  let ty = obj
    .get::<_, Option<String>>("type")?
    .ok_or_else(|| Exception::throw_type(ctx, &format!("{what}: 'scope' must be an object with a 'type'")))?;
  if !matches!(ty.as_str(), "global" | "bot" | "chat") {
    return Err(Exception::throw_type(
      ctx,
      &format!("{what}: 'scope.type' must be 'global', 'bot' or 'chat'"),
    ));
  }
  stringify_json(ctx, scope.clone(), "registerTab: 'scope' is not serializable")
}

/// serializes the shared open/register options the host consumes. `bridge` marks whether the
/// webview gets the message plumbing (an `onMessage`, a plugin `script`, or a persistent tab),
/// a `script` rides along only when the plugin granted `web.script`, and a `tabKey` marks the
/// entry as a persistent tab
struct HostOptions {
  json: String,
}

#[allow(clippy::too_many_arguments)]
fn serialize_host_options<'js>(
  ctx: &Ctx<'js>,
  url: &str,
  title: Option<&str>,
  tab_key: Option<&str>,
  icon: Option<&str>,
  scope: Option<&str>,
  script: Option<&str>,
  bridge: bool,
) -> JsResult<HostOptions> {
  let out = Object::new(ctx.clone())?;
  out.set("url", url)?;
  if let Some(title) = title {
    out.set("title", title)?;
  }
  if let Some(key) = tab_key {
    out.set("tabKey", key)?;
  }
  if let Some(icon) = icon {
    out.set("icon", icon)?;
  }
  if let Some(scope) = scope {
    out.set("scope", scope)?;
  }
  if let Some(script) = script {
    out.set("script", script)?;
  }
  if bridge {
    out.set("bridge", true)?;
  }
  Ok(HostOptions { json: stringify_json(ctx, out.into_value(), "web: serialization produced no output")? })
}

pub fn install_web<'js>(
  ctx: &Ctx<'js>,
  host: Rc<dyn WebHost>,
  grants: Rc<dyn GrantHost>,
  lifecycle: Rc<Lifecycle>,
  ids: Rc<RequestIds>,
  log: crate::Log,
  globals: &crate::api::Globals<'js>,
) -> JsResult<Rc<WebState>> {
  let state = Rc::new(WebState {
    host,
    grants,
    lifecycle,
    log,
    ids,
    views: RefCell::new(HashMap::new()),
    tabs: RefCell::new(HashMap::new()),
  });

  let web = globals.get_namespace(ctx, "web")?;

  {
    let state2 = state.clone();
    web.set(
      "open",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>, opts: Object<'js>| state2.js_open(&ctx, opts))?,
    )?;
  }
  {
    let state2 = state.clone();
    web.set(
      "registerTab",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>, opts: Object<'js>| state2.js_register_tab(&ctx, opts))?,
    )?;
  }
  {
    let state2 = state.clone();
    web.set(
      "unregisterTab",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>, id: String| state2.js_unregister_tab(&ctx, &id))?,
    )?;
  }
  {
    let state2 = state.clone();
    web.set(
      "tabs",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>| state2.js_tabs(&ctx))?,
    )?;
  }
  {
    let state2 = state.clone();
    web.set(
      "openTab",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>, id: String| state2.js_open_tab(&ctx, &id))?,
    )?;
  }

  Ok(state)
}

impl WebState {
  fn js_open<'js>(self: &Rc<Self>, ctx: &Ctx<'js>, opts: Object<'js>) -> JsResult<Object<'js>> {
    self.grants.check_grant(ctx, "web.open", None, MATCH_EXACT)?;
    if self.views.borrow().len() >= MAX_VIEWS {
      return PluginErrorCode::QuotaExceeded(MAX_VIEWS as i64, MAX_VIEWS as i64).throw(
        ctx,
        &format!("open: {MAX_VIEWS} web view is already open"),
      );
    }
    let url = req_str(ctx, &opts, "open", "url")?;
    check_url(ctx, "open", &url)?;
    let title = opt_str(ctx, &opts, "open", "title")?;
    if let Some(title) = &title {
      check_title(ctx, "open", title)?;
    }
    let on_message = opt_fn(ctx, &opts, "open", "onMessage")?;
    if on_message.is_some() {
      self.grants.check_grant(ctx, "web.bridge", None, MATCH_EXACT)?;
    }
    let script = opt_str(ctx, &opts, "open", "script")?;
    if script.is_some() {
      self.grants.check_grant(ctx, "web.script", None, MATCH_EXACT)?;
      check_script(ctx, "open", script.as_deref().unwrap_or_default())?;
    }

    let handle = self.ids.alloc();
    let options = serialize_host_options(
      ctx,
      &url,
      title.as_deref(),
      None,
      None,
      None,
      script.as_deref(),
      on_message.is_some(),
    )?;
    if let Some(refusal) = self.host.web_open(handle, &options.json) {
      return Err(ctx.throw(crate::api::error::host_error_to_js(ctx, &refusal)?));
    }

    let (promise, settle) = PendingSettle::new(ctx)?;
    if !self.lifecycle.is_unloading() {
      self.views.borrow_mut().insert(
        handle,
        WebViewDef {
          url,
          closed: Some(settle),
          on_message: on_message.map(|f| Persistent::save(ctx, f)),
        },
      );
    }

    let view = Object::new(ctx.clone())?;
    view.set("__xgWebId", handle as f64)?;
    let state2 = self.clone();
    view.set(
      "postMessage",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>, value: Value<'js>| {
        state2.js_post_message(&ctx, handle, value)
      })?,
    )?;
    let state2 = self.clone();
    view.set(
      "close",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>| {
        if !state2.views.borrow().contains_key(&handle) {
          return PluginErrorCode::HandleExpired.throw(&ctx, "close: this web view has been disposed");
        }
        if let Some(refusal) = state2.host.web_close(handle) {
          return Err(ctx.throw(host_error_to_js(&ctx, &refusal)?));
        }
        Ok(())
      })?,
    )?;
    view.set("closed", promise)?;

    Ok(view)
  }

  fn js_register_tab<'js>(self: &Rc<Self>, ctx: &Ctx<'js>, opts: Object<'js>) -> JsResult<Object<'js>> {
    self.grants.check_grant(ctx, "web.tabs", None, MATCH_EXACT)?;
    let id = req_str(ctx, &opts, "registerTab", "id")?;
    check_tab_id(ctx, "registerTab", &id)?;
    let title = req_str(ctx, &opts, "registerTab", "title")?;
    check_title(ctx, "registerTab", &title)?;
    let url = req_str(ctx, &opts, "registerTab", "url")?;
    check_url(ctx, "registerTab", &url)?;
    let icon = opt_str(ctx, &opts, "registerTab", "icon")?;
    let scope_raw: Value = field(ctx, &opts, "registerTab", "scope")?;
    let scope = if scope_raw.is_undefined() || scope_raw.is_null() {
      None
    } else {
      Some(check_scope(ctx, "registerTab", &scope_raw)?)
    };
    let on_message = opt_fn(ctx, &opts, "registerTab", "onMessage")?;
    if on_message.is_some() {
      self.grants.check_grant(ctx, "web.bridge", None, MATCH_EXACT)?;
    }
    let script = opt_str(ctx, &opts, "registerTab", "script")?;
    if script.is_some() {
      self.grants.check_grant(ctx, "web.script", None, MATCH_EXACT)?;
      check_script(ctx, "registerTab", script.as_deref().unwrap_or_default())?;
    }

    // re-registering the same plugin-chosen id replaces the entry; a fresh key keeps the count honest
    self.tabs.borrow_mut().retain(|_, def| def.id != id);
    if self.tabs.borrow().len() >= MAX_TABS {
      return PluginErrorCode::QuotaExceeded(MAX_TABS as i64, MAX_TABS as i64).throw(
        ctx,
        &format!("registerTab: {MAX_TABS} tabs are already registered"),
      );
    }

    let tab_id = self.ids.alloc();
    let options = serialize_host_options(
      ctx,
      &url,
      Some(&title),
      Some(&id),
      icon.as_deref(),
      scope.as_deref(),
      script.as_deref(),
      true,
    )?;
    if options.json.len() > MAX_TAB_META_BYTES {
      return Err(Exception::throw_type(
        ctx,
        &format!("registerTab: metadata is past the {MAX_TAB_META_BYTES}-byte limit"),
      ));
    }
    if let Some(refusal) = self.host.web_register_tab(tab_id, &options.json) {
      return Err(ctx.throw(crate::api::error::host_error_to_js(ctx, &refusal)?));
    }

    if !self.lifecycle.is_unloading() {
      self.tabs.borrow_mut().insert(
        tab_id,
        WebTabDef {
          id,
          title,
          url,
          on_message: on_message.map(|f| Persistent::save(ctx, f)),
        },
      );
    }

    let tab = Object::new(ctx.clone())?;
    tab.set("id", opts.get::<_, Value>("id")?)?;
    tab.set("__xgWebId", tab_id as f64)?;
    let state2 = self.clone();
    tab.set(
      "open",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>| {
        if !state2.tabs.borrow().contains_key(&tab_id) {
          return PluginErrorCode::HandleExpired.throw(&ctx, "open: this tab has been unregistered");
        }
        if let Some(refusal) = state2.host.web_open_tab(tab_id) {
          return Err(ctx.throw(host_error_to_js(&ctx, &refusal)?));
        }
        Ok(())
      })?,
    )?;
    let state2 = self.clone();
    tab.set(
      "postMessage",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>, value: Value<'js>| {
        state2.js_post_message(&ctx, tab_id, value)
      })?,
    )?;
    Ok(tab)
  }

  fn js_unregister_tab<'js>(self: &Rc<Self>, ctx: &Ctx<'js>, id: &str) -> JsResult<()> {
    self.grants.check_grant(ctx, "web.tabs", None, MATCH_EXACT)?;
    let found = self
      .tabs
      .borrow()
      .iter()
      .find(|(_, def)| def.id == id)
      .map(|(key, _)| *key);
    let Some(tab_id) = found else {
      return PluginErrorCode::NotFound.throw(ctx, &format!("unregisterTab: no tab '{id}' is registered"));
    };
    self.tabs.borrow_mut().remove(&tab_id);
    self.host.web_unregister_tab(tab_id);
    Ok(())
  }

  fn js_open_tab<'js>(self: &Rc<Self>, ctx: &Ctx<'js>, id: &str) -> JsResult<()> {
    self.grants.check_grant(ctx, "web.tabs", None, MATCH_EXACT)?;
    let found = self
      .tabs
      .borrow()
      .iter()
      .find(|(_, def)| def.id == id)
      .map(|(key, _)| *key);
    let Some(tab_id) = found else {
      return PluginErrorCode::NotFound.throw(ctx, &format!("openTab: no tab '{id}' is registered"));
    };
    if let Some(refusal) = self.host.web_open_tab(tab_id) {
      return Err(ctx.throw(crate::api::error::host_error_to_js(ctx, &refusal)?));
    }
    Ok(())
  }

  fn js_tabs<'js>(self: &Rc<Self>, ctx: &Ctx<'js>) -> JsResult<rquickjs::Array<'js>> {
    self.grants.check_grant(ctx, "web.tabs", None, MATCH_EXACT)?;
    let tabs = self.tabs.borrow();
    let out = rquickjs::Array::new(ctx.clone())?;
    for (i, (key, def)) in tabs.iter().enumerate() {
      let entry = Object::new(ctx.clone())?;
      entry.set("id", def.id.as_str())?;
      entry.set("title", def.title.as_str())?;
      entry.set("url", def.url.as_str())?;
      entry.set("__xgWebId", *key as f64)?;
      out.set(i, entry)?;
    }
    Ok(out)
  }

  fn js_post_message<'js>(self: &Rc<Self>, ctx: &Ctx<'js>, handle: i64, value: Value<'js>) -> JsResult<()> {
    let open = self.views.borrow().contains_key(&handle) || self.tabs.borrow().contains_key(&handle);
    if !open {
      return PluginErrorCode::HandleExpired.throw(ctx, "postMessage: this web view or tab has been disposed");
    }
    let json = stringify_json(ctx, value, "postMessage: the value is not serializable")?;
    if json.len() > MAX_MESSAGE_BYTES {
      return PluginErrorCode::QuotaExceeded(MAX_MESSAGE_BYTES as i64, json.len() as i64).throw(
        ctx,
        &format!("postMessage: the message is past the {MAX_MESSAGE_BYTES}-byte limit"),
      );
    }
    if let Some(refusal) = self.host.web_post_message(handle, &json) {
      return Err(ctx.throw(crate::api::error::host_error_to_js(ctx, &refusal)?));
    }
    Ok(())
  }

  /// whether the dispatch entry (kotlin `uiEvent`) belongs to a web view or tab
  pub(crate) fn handles(&self, handle: i64) -> bool {
    self.views.borrow().contains_key(&handle) || self.tabs.borrow().contains_key(&handle)
  }

  pub(crate) fn view_handles(&self, handle: i64) -> bool {
    self.views.borrow().contains_key(&handle)
  }

  /// the webview posted a message: slot `WEB_SLOT_MESSAGE` calls the stored `onMessage`
  pub(crate) fn dispatch_message(self: &Rc<Self>, context: &rquickjs::Context, handle: i64, slot: u32, json: &str) {
    if self.lifecycle.is_unloading() {
      return;
    }
    if slot != WEB_SLOT_MESSAGE {
      (self.log)(&format!("web: there is no slot {slot} on a web handle"));
      return;
    }
    let target: Option<Persistent<Function<'static>>> = {
      let views = self.views.borrow();
      let tabs = self.tabs.borrow();
      views
        .get(&handle)
        .and_then(|def| def.on_message.clone())
        .or_else(|| tabs.get(&handle).and_then(|def| def.on_message.clone()))
    };
    let Some(persistent) = target else {
      (self.log)(&format!("web: handle {handle} has no onMessage to answer"));
      return;
    };
    enter_and_call(self, context, handle, persistent, json);
  }

  /// the host closed the webview: the `closed` promise resolves and the handle is gone
  pub(crate) fn view_closed(&self, context: &rquickjs::Context, handle: i64) {
    let def = self.views.borrow_mut().remove(&handle);
    let Some(def) = def else {
      return;
    };
    if let Some(settle) = def.closed {
      enter_js_settle(self, context, settle);
    }
  }
}

fn enter_and_call(
  state: &WebState,
  context: &rquickjs::Context,
  handle: i64,
  persistent: Persistent<Function<'static>>,
  json: &str,
) {
  enter_js(context, |ctx| {
    let function = match persistent.restore(&ctx) {
      Ok(f) => f,
      Err(e) => {
        (state.log)(&format!("web: handle {handle} onMessage could not be restored: {e}"));
        return;
      }
    };
    let arg = match ctx.json_parse(json) {
      Ok(v) => v,
      Err(e) => {
        (state.log)(&format!("web: handle {handle} message is not json: {e}"));
        return;
      }
    };
    call_callback(&ctx, &state.log, "web onMessage", &function, (arg,));
  });
  pump_jobs(context, state.log.as_ref());
}

fn enter_js_settle(state: &WebState, context: &rquickjs::Context, settle: PendingSettle) {
  enter_js(context, |ctx| {
    let _ = settle.resolve_with(&ctx, Value::new_undefined(ctx.clone()));
  });
  pump_jobs(context, state.log.as_ref());
}

impl Dispose for WebState {
  fn dispose(&self, context: &rquickjs::Context) {
    enter_js(context, |ctx| {
      for (_, def) in self.views.borrow_mut().drain() {
        if let Some(settle) = def.closed {
          settle.release(&ctx);
        }
        if let Some(f) = def.on_message {
          let _ = f.restore(&ctx);
        }
      }
      for (_, def) in self.tabs.borrow_mut().drain() {
        if let Some(f) = def.on_message {
          let _ = f.restore(&ctx);
        }
      }
    });
  }
}

#[cfg(test)]
#[path = "web_tests.rs"]
mod tests;
