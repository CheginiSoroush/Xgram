use super::*;
use crate::runtime::Dispose;
use crate::sandbox::grants::CachedGrantHost;
use rquickjs::{Context, Runtime};
use std::cell::RefCell;

#[derive(Default)]
struct TestHooksHost {
  sets: RefCell<Vec<(i32, String)>>,
  fail_set: std::cell::Cell<bool>,
}

impl HooksHost for TestHooksHost {
  fn hooks_set(&self, hook: i32, spec_json: &str) -> Option<String> {
    self.sets.borrow_mut().push((hook, spec_json.to_string()));
    if self.fail_set.get() {
      Some("Pnot-found|hooksSet: the session is gone|||".to_string())
    } else {
      None
    }
  }
}

type Disposing = crate::testing::harness::DisposeOnDrop<HookState>;
type Fixture = (Runtime, Context, Rc<TestHooksHost>, Disposing, std::sync::Arc<crate::testing::harness::Logs>);

fn setup(grants: &[&str]) -> Fixture {
  let (rt, ctx) = crate::testing::harness::new_engine();
  let host = Rc::new(TestHooksHost::default());
  let host_dyn: Rc<dyn HooksHost> = host.clone();
  let grants = CachedGrantHost::new(grants);
  let logs = crate::testing::harness::Logs::new();
  let log = crate::testing::harness::log_sink(&logs);
  let lifecycle = Lifecycle::new();
  let state = ctx.with(|ctx| {
    let xg = crate::testing::harness::get_api_globals(&ctx);
    install_hooks(&ctx, host_dyn, grants, lifecycle, log.clone(), &xg).unwrap()
  });
  let state = Disposing::new(&ctx, state, |ctx, state| state.dispose(ctx));
  (rt, ctx, host, state, logs)
}

use crate::testing::harness::{catch_json, eval_json, eval_unit};

#[test]
fn on_selection_requires_the_selection_grant() {
  let (_rt, ctx, _host, _state, _logs) = setup(&[]);
  let caught = catch_json(&ctx, "xg.ui.hooks.onSelection(() => {})");
  assert!(caught.contains("\"not-granted\"") && caught.contains("\"ui.hooks.selection\""), "caught: {caught}");
}

#[test]
fn on_search_results_requires_the_search_grant() {
  let (_rt, ctx, _host, _state, _logs) = setup(&[]);
  let caught = catch_json(&ctx, "xg.ui.hooks.onSearchResults(() => {})");
  assert!(caught.contains("\"not-granted\"") && caught.contains("\"ui.hooks.search\""), "caught: {caught}");
}

#[test]
fn on_media_loader_requires_the_loader_grant() {
  let (_rt, ctx, _host, _state, _logs) = setup(&[]);
  let caught = catch_json(&ctx, "xg.ui.hooks.onMediaLoader({style: 'neon'})");
  assert!(caught.contains("\"not-granted\"") && caught.contains("\"ui.hooks.loader\""), "caught: {caught}");
}

#[test]
fn register_reaches_the_host_with_the_spec_and_returns_a_hook() {
  let (_rt, ctx, host, _state, _logs) = setup(&["ui.hooks.selection"]);
  eval_unit(&ctx, "globalThis.hookObj = xg.ui.hooks.onSelection(() => {})");
  let out = eval_json(&ctx, "({setSpec: typeof globalThis.hookObj.setSpec, remove: typeof globalThis.hookObj.remove})");
  assert!(out.contains("setSpec") && out.contains("remove"), "hook object: {out}");
  let sets = host.sets.borrow();
  assert_eq!(sets.len(), 1, "one host op");
  assert_eq!(sets[0].0, HOOK_SELECTION);
  assert_eq!(sets[0].1, "");
}

#[test]
fn register_without_a_spec_clears_the_wire_spec() {
  let (_rt, ctx, host, _state, _logs) = setup(&["ui.hooks.share"]);
  eval_unit(&ctx, "xg.ui.hooks.registerShareHandler(() => {})");
  let sets = host.sets.borrow();
  assert_eq!(sets.len(), 1);
  assert_eq!(sets[0].0, HOOK_SHARE);
  assert_eq!(sets[0].1, "");
}

#[test]
fn re_registering_replaces_the_handler_in_the_same_slot() {
  let (_rt, ctx, host, state, _logs) = setup(&["ui.hooks.cursor"]);
  eval_unit(&ctx, "xg.ui.hooks.onCursor(() => { globalThis.first = true; })");
  eval_unit(&ctx, "xg.ui.hooks.onCursor(() => { globalThis.second = true; })");
  assert_eq!(host.sets.borrow().len(), 2, "both registrations reached the host");
  state.dispatch_event(&ctx, HOOK_CURSOR, "{\"phase\":\"start\"}");
  let first = eval_json(&ctx, "{first: globalThis.first === true, second: globalThis.second === true}");
  assert!(first.contains("\"first\":false") && first.contains("\"second\":true"), "replaced handler: {first}");
}

#[test]
fn dispatch_event_calls_the_handler_with_the_payload() {
  let (_rt, ctx, _host, state, _logs) = setup(&["ui.hooks.selection"]);
  eval_unit(&ctx, "xg.ui.hooks.onSelection((payload) => { globalThis.got = payload; })");
  // dispatch outside the eval ctx: same path the jni export takes
  state.dispatch_event(&ctx, HOOK_SELECTION, "{\"active\":true,\"count\":2,\"dialogId\":42}");
  let got = eval_json(&ctx, "globalThis.got");
  assert!(
    got.contains("\"active\":true") && got.contains("\"count\":2") && got.contains("\"dialogId\":42"),
    "payload: {got}"
  );
}

#[test]
fn remove_clears_the_host_slot_and_blocks_dispatch() {
  let (_rt, ctx, host, _state, _logs) = setup(&["ui.hooks.search"]);
  eval_unit(&ctx, "globalThis.hook = xg.ui.hooks.onSearchResults((payload) => { globalThis.got = payload; }); globalThis.hook.remove()");
  {
    let sets = host.sets.borrow();
    assert_eq!(sets.len(), 2, "register + clear reached the host");
    assert_eq!(sets[1].1, "", "the clear op travels as the empty spec");
  }
  eval_unit(&ctx, "globalThis.got = null");
  _state.dispatch_event(&ctx, HOOK_SEARCH, "{\"query\":\"a\"}");
  let got = eval_json(&ctx, "globalThis.got");
  assert!(got.contains("null"), "removed hook must not dispatch: {got}");
  let caught = catch_json(&ctx, "globalThis.hook.setSpec({})");
  assert!(caught.contains("handle-expired"), "setSpec after remove: {caught}");
  let caught = catch_json(&ctx, "globalThis.hook.remove()");
  assert!(caught.contains("handle-expired"), "double remove: {caught}");
}

#[test]
fn set_spec_updates_the_host_spec() {
  let (_rt, ctx, host, _state, _logs) = setup(&["ui.hooks.loader"]);
  eval_unit(&ctx, "globalThis.hook = xg.ui.hooks.onMediaLoader({style: 'percent'})");
  eval_unit(&ctx, "globalThis.hook.setSpec({style: 'percent', color: '#ff0000'})");
  let sets = host.sets.borrow();
  assert_eq!(sets.len(), 2);
  assert_eq!(sets[1].1, "{\"style\":\"percent\",\"color\":\"#ff0000\"}");
}

#[test]
fn unknown_spec_keys_are_rejected() {
  let (_rt, ctx, _host, _state, _logs) = setup(&["ui.hooks.loader"]);
  let caught = catch_json(&ctx, "xg.ui.hooks.onMediaLoader({style: 'arc', treehouse: true})");
  assert!(caught.contains("unknown spec key 'treehouse'"), "caught: {caught}");
}

#[test]
fn unknown_spec_styles_are_rejected() {
  let (_rt, ctx, _host, _state, _logs) = setup(&["ui.hooks.loader"]);
  let caught = catch_json(&ctx, "xg.ui.hooks.onMediaLoader({style: 'baroque'})");
  assert!(caught.contains("unknown spec style 'baroque'"), "caught: {caught}");
}

#[test]
fn non_object_specs_are_rejected() {
  let (_rt, ctx, _host, _state, _logs) = setup(&["ui.hooks.cursor"]);
  let caught = catch_json(&ctx, "xg.ui.hooks.onCursor(() => {}, 'glide')");
  assert!(caught.contains("must be an object"), "caught: {caught}");
}

#[test]
fn event_only_hooks_ignore_extra_arguments() {
  let (_rt, ctx, host, _state, _logs) = setup(&["ui.hooks.selection"]);
  // v1 selection is event-only: an extra object rides along like any js extra argument
  eval_unit(&ctx, "xg.ui.hooks.onSelection(() => {}, {style: 'ios'})");
  assert_eq!(host.sets.borrow()[0].1, "", "no spec travels");
}

#[test]
fn cursor_events_past_30_per_second_are_dropped() {
  let (_rt, ctx, _host, _state, _logs) = setup(&["ui.hooks.cursor"]);
  eval_unit(&ctx, "globalThis.hits = 0; xg.ui.hooks.onCursor(() => { globalThis.hits += 1; })");
  _state.dispatch_event(&ctx, HOOK_CURSOR, "{\"phase\":\"start\"}");
  _state.dispatch_event(&ctx, HOOK_CURSOR, "{\"phase\":\"move\"}");
  std::thread::sleep(std::time::Duration::from_millis(35));
  _state.dispatch_event(&ctx, HOOK_CURSOR, "{\"phase\":\"end\"}");
  let hits = eval_json(&ctx, "globalThis.hits");
  assert_eq!(hits, "2", "throttle keeps the first of a burst and the post-gap event");
}

#[test]
fn a_host_refusal_stops_the_registration() {
  let (_rt, ctx, host, _state, _logs) = setup(&["ui.hooks.share"]);
  host.fail_set.set(true);
  let caught = catch_json(&ctx, "xg.ui.hooks.registerShareHandler(() => {})");
  assert!(caught.contains("not-found") && caught.contains("hooksSet"), "caught: {caught}");
}

#[test]
fn dispose_drains_the_handlers() {
  let (_rt, ctx, _host, state, _logs) = setup(&["ui.hooks.selection"]);
  eval_unit(&ctx, "xg.ui.hooks.onSelection(() => {})");
  // dispose runs on the owning context: the fixture wires it on drop, exercise it directly
  state.dispose(&ctx);
  assert!(!state.has(HOOK_SELECTION), "drained");
  state.dispatch_event(&ctx, HOOK_SELECTION, "{}");
}

#[test]
fn events_without_a_handler_log_and_return() {
  let (_rt, ctx, _host, state, logs) = setup(&["ui.hooks.loader"]);
  state.dispatch_event(&ctx, HOOK_LOADER, "{\"phase\":\"start\"}");
  let drained = logs.borrow();
  assert!(drained.iter().any(|line| line.contains("no handler registered")), "logs: {drained:?}");
}
