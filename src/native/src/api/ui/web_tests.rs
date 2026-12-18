use super::*;
use crate::runtime::Dispose;
use crate::sandbox::grants::CachedGrantHost;
use rquickjs::{Context, Runtime};
use std::cell::RefCell;

#[derive(Default)]
struct TestWebHost {
  opens: RefCell<Vec<(i64, String)>>,
  closes: RefCell<Vec<i64>>,
  tabs: RefCell<Vec<(i64, String)>>,
  unregisters: RefCell<Vec<i64>>,
  open_tabs: RefCell<Vec<i64>>,
  posts: RefCell<Vec<(i64, String)>>,
  /// a refusal wire some host calls answer with, keyed by the op that should fail
  fail_open: std::cell::Cell<bool>,
  fail_post: std::cell::Cell<bool>,
}

impl WebHost for TestWebHost {
  fn web_open(&self, handle: i64, options_json: &str) -> Option<String> {
    self.opens.borrow_mut().push((handle, options_json.to_string()));
    if self.fail_open.get() {
      Some("Pnot-found|webOpen: the activity is gone|||".to_string())
    } else {
      None
    }
  }

  fn web_close(&self, handle: i64) -> Option<String> {
    self.closes.borrow_mut().push(handle);
    None
  }

  fn web_register_tab(&self, tab_id: i64, options_json: &str) -> Option<String> {
    self.tabs.borrow_mut().push((tab_id, options_json.to_string()));
    None
  }

  fn web_unregister_tab(&self, tab_id: i64) -> Option<String> {
    self.unregisters.borrow_mut().push(tab_id);
    None
  }

  fn web_open_tab(&self, tab_id: i64) -> Option<String> {
    self.open_tabs.borrow_mut().push(tab_id);
    None
  }

  fn web_post_message(&self, handle: i64, json: &str) -> Option<String> {
    self.posts.borrow_mut().push((handle, json.to_string()));
    if self.fail_post.get() {
      Some("Pnot-found|webPostMessage: this web view is not open|||".to_string())
    } else {
      None
    }
  }
}

type Disposing = crate::testing::harness::DisposeOnDrop<WebState>;
type Fixture = (
  Runtime,
  Context,
  Rc<TestWebHost>,
  Disposing,
  std::sync::Arc<crate::testing::harness::Logs>,
);

fn setup(grants: &[&str]) -> Fixture {
  let (rt, ctx) = crate::testing::harness::new_engine();
  let host = Rc::new(TestWebHost::default());
  let host_dyn: Rc<dyn WebHost> = host.clone();
  let grants = CachedGrantHost::new(grants);
  let logs = crate::testing::harness::Logs::new();
  let log = crate::testing::harness::log_sink(&logs);
  let lifecycle = Lifecycle::new();
  let state = ctx.with(|ctx| {
    let xg = crate::testing::harness::get_api_globals(&ctx);
    install_web(&ctx, host_dyn, grants, lifecycle, Rc::new(RequestIds::default()), log.clone(), &xg).unwrap()
  });
  let state = Disposing::new(&ctx, state, |ctx, state| state.dispose(ctx));
  (rt, ctx, host, state, logs)
}

const URL: &str = "https://example.com/page";

use crate::testing::harness::{catch_json, eval_json, eval_unit};

#[test]
fn open_requires_the_web_open_grant() {
  let (_rt, ctx, _host, _state, _logs) = setup(&[]);
  let caught = catch_json(&ctx, &format!("xg.web.open({{url: '{URL}'}})"));
  assert!(caught.contains("\"not-granted\"") && caught.contains("\"web.open\""), "caught: {caught}");
}

#[test]
fn open_answers_a_handle_with_the_host_options_and_a_closed_promise() {
  let (_rt, ctx, host, _state, _logs) = setup(&["web.open"]);
  let opened = eval_json(
    &ctx,
    &format!(
      "(() => {{ const v = xg.web.open({{url: '{URL}', title: 'Docs'}}); return [typeof v.postMessage, typeof v.close, typeof v.closed.then, v.__xgWebId > 0]; }})()"
    ),
  );
  assert_eq!(opened, r#"["function","function","function",true]"#);
  let opens = host.opens.borrow();
  assert_eq!(opens.len(), 1);
  let (handle, options) = &opens[0];
  assert!(*handle > 0);
  let parsed: serde_json::Value = serde_json::from_str(options).unwrap();
  assert_eq!(parsed["url"], URL);
  assert_eq!(parsed["title"], "Docs");
  // no onMessage, no script: the webview gets no bridge plumbing
  assert_eq!(parsed.get("bridge"), None);
}

#[test]
fn open_rejects_non_https_urls_and_bad_titles() {
  let (_rt, ctx, _host, _state, _logs) = setup(&["web.open"]);
  for (code, why) in [
    ("xg.web.open({url: 'http://example.com'})", "https address"),
    ("xg.web.open({url: 'file:///etc/passwd'})", "https address"),
    ("xg.web.open({url: 'https://a b.com'})", "whitespace"),
    ("xg.web.open({url: 'https://ok.com', title: ''})", "title"),
  ] {
    let caught = catch_json(&ctx, code);
    assert!(caught.contains("TypeError") && caught.contains(why), "{code}: {caught}");
  }
}

#[test]
fn an_on_message_view_gets_the_bridge_flag() {
  let (_rt, ctx, host, _state, _logs) = setup(&["web.open", "web.bridge"]);
  eval_unit(&ctx, &format!("xg.web.open({{url: '{URL}', onMessage: () => {{}}}})"));
  let parsed: serde_json::Value = serde_json::from_str(&host.opens.borrow()[0].1).unwrap();
  assert_eq!(parsed["bridge"], true);
}

#[test]
fn open_refuses_a_second_view_while_the_first_is_live() {
  let (_rt, ctx, _host, _state, _logs) = setup(&["web.open"]);
  eval_unit(&ctx, &format!("xg.web.open({{url: '{URL}'}})"));
  let caught = catch_json(&ctx, &format!("xg.web.open({{url: '{URL}'}})"));
  assert!(caught.contains("quota-exceeded"), "caught: {caught}");
}

#[test]
fn on_message_needs_the_web_bridge_grant() {
  let (_rt, ctx, _host, _state, _logs) = setup(&["web.open"]);
  let caught = catch_json(&ctx, &format!("xg.web.open({{url: '{URL}', onMessage: () => {{}}}})"));
  assert!(caught.contains("\"web.bridge\""), "caught: {caught}");
}

#[test]
fn script_needs_the_web_script_grant() {
  let (_rt, ctx, _host, _state, _logs) = setup(&["web.open"]);
  let caught = catch_json(&ctx, &format!("xg.web.open({{url: '{URL}', script: 'x'}})"));
  assert!(caught.contains("\"web.script\""), "caught: {caught}");
}

#[test]
fn a_host_refusal_on_open_throws_and_leaves_no_handle() {
  let (_rt, ctx, host, _state, _logs) = setup(&["web.open", "web.tabs"]);
  host.fail_open.set(true);
  let caught = catch_json(&ctx, &format!("xg.web.open({{url: '{URL}'}})"));
  assert!(caught.contains("not-found"), "caught: {caught}");
  assert_eq!(eval_json(&ctx, "xg.web.tabs().length"), "0");
}

#[test]
fn close_reaches_the_host_and_the_closed_promise_resolves() {
  let (_rt, ctx, host, state, _logs) = setup(&["web.open"]);
  eval_unit(
    &ctx,
    &format!(
      "globalThis.v = xg.web.open({{url: '{URL}'}}); v.closed.then(() => {{ globalThis.closed = true; }})"
    ),
  );
  let handle = host.opens.borrow()[0].0;
  eval_unit(&ctx, "v.close()");
  assert_eq!(*host.closes.borrow(), vec![handle]);
  // the host still owns the page: the promise resolves only when the host reports the close
  assert_eq!(eval_json(&ctx, "globalThis.closed === undefined"), "true");
  state.view_closed(&ctx, handle);
  assert_eq!(eval_json(&ctx, "globalThis.closed === true"), "true");
  // the handle is gone for good
  let caught = catch_json(&ctx, "v.postMessage({a: 1})");
  assert!(caught.contains("handle-expired"), "caught: {caught}");
}

#[test]
fn register_tab_requires_the_web_tabs_grant_and_validates_its_fields() {
  let (_rt, ctx, _host, _state, _logs) = setup(&[]);
  let caught =
    catch_json(&ctx, &format!("xg.web.registerTab({{id: 'docs', title: 'D', url: '{URL}'}})"));
  assert!(caught.contains("\"web.tabs\""), "caught: {caught}");

  let (_rt, ctx, _host, _state, _logs) = setup(&["web.tabs"]);
  let caught =
    catch_json(&ctx, &format!("xg.web.registerTab({{id: 'bad id!', title: 'D', url: '{URL}'}})"));
  assert!(caught.contains("may only hold ascii letters"), "caught: {caught}");
  let caught = catch_json(
    &ctx,
    &format!("xg.web.registerTab({{id: 'docs', title: 'D', url: '{URL}', scope: {{type: 'star'}}}})"),
  );
  assert!(caught.contains("'scope.type' must be"), "caught: {caught}");
}

#[test]
fn two_tabs_are_the_cap_and_re_registering_a_key_replaces_it() {
  let (_rt, ctx, host, _state, _logs) = setup(&["web.tabs"]);
  eval_unit(&ctx, &format!("xg.web.registerTab({{id: 'a', title: 'A', url: '{URL}'}})"));
  eval_unit(&ctx, &format!("xg.web.registerTab({{id: 'b', title: 'B', url: '{URL}'}})"));
  let caught =
    catch_json(&ctx, &format!("xg.web.registerTab({{id: 'c', title: 'C', url: '{URL}'}})"));
  assert!(caught.contains("quota-exceeded"), "caught: {caught}");
  assert_eq!(eval_json(&ctx, "xg.web.tabs().map(t => t.id).sort().join()"), "\"a,b\"");
  // replacing 'a' keeps the cap: one registers, one replaces
  eval_unit(&ctx, &format!("xg.web.registerTab({{id: 'a', title: 'A2', url: '{URL}'}})"));
  assert_eq!(eval_json(&ctx, "xg.web.tabs().map(t => t.title).sort().join()"), "\"A2,B\"");
  assert_eq!(host.tabs.borrow().len(), 3);
}

#[test]
fn tabs_bridge_and_script_grants_are_checked_independently() {
  let (_rt, ctx, _host, _state, _logs) = setup(&["web.tabs"]);
  let caught = catch_json(
    &ctx,
    &format!("xg.web.registerTab({{id: 't', title: 'T', url: '{URL}', onMessage: () => {{}}}})"),
  );
  assert!(caught.contains("\"web.bridge\""), "caught: {caught}");
  let caught = catch_json(
    &ctx,
    &format!("xg.web.registerTab({{id: 't', title: 'T', url: '{URL}', script: 'x'}})"),
  );
  assert!(caught.contains("\"web.script\""), "caught: {caught}");
}

#[test]
fn a_bridged_tab_carries_its_key_and_script_to_the_host() {
  let (_rt, ctx, host, _state, _logs) = setup(&["web.tabs", "web.bridge", "web.script"]);
  eval_unit(
    &ctx,
    &format!(
      "xg.web.registerTab({{id: 'docs', title: 'Docs', url: '{URL}', scope: {{type: 'bot', botId: 7}}, onMessage: () => {{}}, script: 'hi()'}})"
    ),
  );
  let tabs = host.tabs.borrow();
  let parsed: serde_json::Value = serde_json::from_str(&tabs[0].1).unwrap();
  assert_eq!(parsed["tabKey"], "docs");
  assert_eq!(parsed["script"], "hi()");
  let scope: serde_json::Value = serde_json::from_str(parsed["scope"].as_str().unwrap()).unwrap();
  assert_eq!(scope["type"], "bot");
  assert_eq!(scope["botId"], 7);
}

#[test]
fn open_tab_and_unregister_tab_route_by_the_plugin_key() {
  let (_rt, ctx, host, _state, _logs) = setup(&["web.tabs"]);
  eval_unit(&ctx, &format!("xg.web.registerTab({{id: 'docs', title: 'Docs', url: '{URL}'}})"));
  eval_unit(&ctx, "xg.web.openTab('docs')");
  assert_eq!(host.open_tabs.borrow().len(), 1);
  assert!(catch_json(&ctx, "xg.web.openTab('nope')").contains("not-found"));
  eval_unit(&ctx, "xg.web.unregisterTab('docs')");
  assert_eq!(host.unregisters.borrow().len(), 1);
  assert_eq!(eval_json(&ctx, "xg.web.tabs().length"), "0");
  assert!(catch_json(&ctx, "xg.web.unregisterTab('docs')").contains("not-found"));
}

#[test]
fn post_message_serializes_and_reaches_the_host() {
  let (_rt, ctx, host, _state, _logs) = setup(&["web.open", "web.tabs"]);
  eval_unit(&ctx, &format!("globalThis.v = xg.web.open({{url: '{URL}'}})"));
  let handle = host.opens.borrow()[0].0;
  eval_unit(&ctx, "v.postMessage({hello: [1, 2, 3]})");
  assert_eq!(host.posts.borrow()[0], (handle, r#"{"hello":[1,2,3]}"#.to_string()));
}

#[test]
fn post_message_refuses_circular_values_and_oversized_payloads() {
  let (_rt, ctx, _host, _state, _logs) = setup(&["web.open"]);
  eval_unit(&ctx, &format!("globalThis.v = xg.web.open({{url: '{URL}'}})"));
  let caught = catch_json(&ctx, "const a = []; a.push(a); v.postMessage(a)");
  assert!(caught.contains("not serializable") || caught.contains("circular"), "caught: {caught}");
  let caught = catch_json(&ctx, "v.postMessage('x'.repeat(300 * 1024))");
  assert!(caught.contains("quota-exceeded"), "caught: {caught}");
}

#[test]
fn a_host_refusal_on_post_message_propagates() {
  let (_rt, ctx, host, _state, _logs) = setup(&["web.open"]);
  eval_unit(&ctx, &format!("globalThis.v = xg.web.open({{url: '{URL}'}})"));
  host.fail_post.set(true);
  let caught = catch_json(&ctx, "v.postMessage({})");
  assert!(caught.contains("not-found"), "caught: {caught}");
  host.fail_post.set(false);
}

#[test]
fn dispatch_message_calls_the_stored_on_message() {
  let (_rt, ctx, host, state, logs) = setup(&["web.open", "web.bridge"]);
  eval_unit(
    &ctx,
    &format!("globalThis.got = null; xg.web.open({{url: '{URL}', onMessage: (m) => {{ globalThis.got = m; }} }})"),
  );
  let handle = host.opens.borrow()[0].0;
  state.dispatch_message(&ctx, handle, WEB_SLOT_MESSAGE, r#"{"n": 5}"#);
  assert_eq!(eval_json(&ctx, "globalThis.got"), r#"{"n":5}"#);
  // a slot other than the message slot is logged and dropped
  state.dispatch_message(&ctx, handle, 7, r#"{"n": 6}"#);
  assert_eq!(eval_json(&ctx, "globalThis.got"), r#"{"n":5}"#);
  assert!(logs.borrow().iter().any(|l| l.contains("no slot 7")));
}

#[test]
fn dispatch_message_reaches_tab_handles_too() {
  let (_rt, ctx, host, state, _logs) = setup(&["web.tabs", "web.bridge"]);
  eval_unit(
    &ctx,
    &format!(
      "globalThis.tabGot = null; xg.web.registerTab({{id: 't', title: 'T', url: '{URL}', onMessage: (m) => {{ globalThis.tabGot = m; }} }})"
    ),
  );
  let tab_id = host.tabs.borrow()[0].0;
  state.dispatch_message(&ctx, tab_id, WEB_SLOT_MESSAGE, "[1, 2]");
  assert_eq!(eval_json(&ctx, "globalThis.tabGot"), "[1,2]");
}

#[test]
fn engine_dispose_releases_every_handle() {
  let (_rt, ctx, _host, state, _logs) = setup(&["web.open", "web.tabs", "web.bridge"]);
  eval_unit(&ctx, &format!("xg.web.open({{url: '{URL}', onMessage: () => {{}}}})"));
  eval_unit(
    &ctx,
    &format!("xg.web.registerTab({{id: 't', title: 'T', url: '{URL}', onMessage: () => {{}}}})"),
  );
  let state: Rc<WebState> = state.clone();
  Dispose::dispose(&*state, &ctx);
  assert_eq!(eval_json(&ctx, "xg.web.tabs().length"), "0");
}
