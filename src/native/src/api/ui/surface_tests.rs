use super::SURFACE_ID_KEY;
use crate::api::ui::pages::{UiHost, UiState};
use crate::runtime::Dispose;
use crate::testing::harness::eval_or_panic;
use rquickjs::{Context, Runtime};
use std::cell::RefCell;
use std::rc::Rc;

#[derive(Default)]
struct SurfaceHost {
  opened: RefCell<Vec<i64>>,
  invalidated: RefCell<Vec<i64>>,
}

impl UiHost for SurfaceHost {
  fn ui_open_page(&self, _: i64) -> Option<String> {
    None
  }
  fn ui_open_surface(&self, id: i64) -> Option<String> {
    self.opened.borrow_mut().push(id);
    None
  }
  fn ui_open_fragment(&self, _: i64) -> Option<String> {
    None
  }
  fn ui_open_screen(&self, _: &str) -> Option<String> {
    None
  }
  fn ui_register_settings(&self, _: i64) {}
  fn ui_unregister_settings(&self, _: i64) {}
  fn ui_invalidate(&self, id: i64) {
    self.invalidated.borrow_mut().push(id);
  }
  fn ui_open_menu(&self, _: i64, _: i64, _: &str, _: &str) -> Option<String> {
    None
  }
  fn ui_open_dialog_entry_menu(&self, _: i64, _: i64, _: &str) -> Option<String> {
    None
  }
  fn ui_open_text_entity_menu(&self, _: i64, _: i64, _: &str) -> Option<String> {
    None
  }
}

type Disposing = crate::testing::harness::DisposeOnDrop<UiState>;

type Fixture = (Runtime, Context, Disposing, Rc<SurfaceHost>, std::sync::Arc<crate::testing::harness::Logs>);

fn setup() -> Fixture {
  let (rt, ctx) = crate::testing::harness::new_engine();
  let host = Rc::new(SurfaceHost::default());
  let host_dyn: Rc<dyn UiHost> = host.clone();
  let logs = crate::testing::harness::Logs::new();
  let log = crate::testing::harness::log_sink(&logs);
  let state = ctx.with(|ctx| {
    let xg = crate::testing::harness::get_api_globals(&ctx);
    crate::api::ui::pages::install_ui(&ctx, host_dyn, crate::sandbox::registry::Lifecycle::new(), log, None, &xg).unwrap()
  });
  let state = Disposing::new(&ctx, state, |ctx, state| state.dispose(ctx));
  (rt, ctx, state, host, logs)
}

/// builds a surface exercising every stage-a node and returns the surface id the host saw on open
fn build_full_surface(ctx: &Context, host: &Rc<SurfaceHost>) -> i64 {
  ctx.with(|ctx| {
    ctx
      .eval::<(), _>(
        r#"
          globalThis.__state = { on: false, log: [] };
          const s = globalThis.__state;
          const surface = xg.ui.surface({
            title: 'Board',
            content: () => xg.ui.column({
              id: 'root',
              scroll: true,
              spacing: 8,
              children: [
                xg.ui.header('Tracks'),
                xg.ui.row({
                  id: 'track-1',
                  onClick: () => { s.log.push('row-tap'); },
                  onLongPress: () => { s.log.push('row-long'); },
                  children: [
                    xg.ui.image({ id: 'cover-1', source: 'cache/c1.jpg', height: 56, corner: 6 }),
                    xg.ui.column({
                      grow: 1,
                      children: [
                        xg.ui.text({ text: 'Song one', style: 'body', weight: 600, ellipsize: true }),
                        xg.ui.text({ text: 'Artist', style: 'caption' }),
                      ],
                    }),
                    xg.ui.check({ id: 'sel-1', text: 'own', checked: s.on, onChange: v => { s.on = v; } }),
                  ],
                }),
                xg.ui.progress({ id: 'scan', indeterminate: false, value: 0.5 }),
                xg.ui.divider(),
                xg.ui.spacer({ height: 12 }),
                xg.ui.stack({ children: [xg.ui.text({ text: 'overlay me', align: 'center' })] }),
                xg.ui.button({ id: 'pick', text: 'Pick folder', onClick: () => { s.log.push('folder'); } }),
              ],
            }),
            overlays: () => [xg.ui.text({ text: '3 selected', style: 'caption' })],
            bottomButton: { text: 'Send 1', onClick: () => { s.log.push('send'); } },
            onClose: () => { s.log.push('close'); },
          });
          surface.open();
          globalThis.__surface = surface;
        "#,
      )
      .unwrap();
  });
  *host.opened.borrow().last().unwrap()
}

#[test]
fn surface_render_serializes_the_whole_tree() {
  let (_rt, ctx, state, host, logs) = setup();
  let id = build_full_surface(&ctx, &host);
  let json = state.render(&ctx, id).unwrap_or_else(|| panic!("render failed: {:?}", logs.borrow()));
  let root: serde_json::Value = serde_json::from_str(&json).expect("payload is json");
  assert_eq!(root["title"], "Board");
  assert_eq!(root["root"]["type"], "column");
  assert_eq!(root["root"]["scroll"], true);
  assert_eq!(root["root"]["spacing"], 8);
  assert_eq!(root["root"]["key"], "i:root#1");

  let children = root["root"]["children"].as_array().expect("children");
  assert_eq!(children.len(), 7);
  assert_eq!(children[0]["type"], "header");
  assert_eq!(children[1]["type"], "row");
  assert_eq!(children[1]["key"], "i:track-1#1");
  assert!(children[1]["onClick"].as_u64().expect("slot") >= 1);

  let row_children = children[1]["children"].as_array().expect("row children");
  assert_eq!(row_children[0]["type"], "image");
  assert_eq!(row_children[0]["source"], "cache/c1.jpg");
  assert_eq!(row_children[0]["height"], 56);
  assert_eq!(row_children[0]["corner"], 6);
  assert_eq!(row_children[1]["grow"], 1);
  assert_eq!(row_children[2]["type"], "check");
  assert!(row_children[2]["onChange"].as_u64().is_some());

  assert_eq!(children[2]["type"], "progress");
  assert_eq!(children[2]["value"], 0.5);
  assert_eq!(children[3]["type"], "divider");
  assert_eq!(children[4]["type"], "spacer");
  assert_eq!(children[4]["height"], 12);
  assert_eq!(children[5]["type"], "stack");
  assert_eq!(children[6]["type"], "button");

  let overlays = root["overlays"].as_array().expect("overlays");
  assert_eq!(overlays.len(), 1);
  assert_eq!(overlays[0]["text"], "3 selected");

  let bottom = &root["bottomButton"];
  assert_eq!(bottom["text"], "Send 1");
  assert_eq!(bottom["key"], "b");
}

#[test]
fn surface_events_reach_the_latest_slots() {
  let (_rt, ctx, state, host, logs) = setup();
  let id = build_full_surface(&ctx, &host);
  let json = state.render(&ctx, id).unwrap_or_else(|| panic!("render failed: {:?}", logs.borrow()));
  let root: serde_json::Value = serde_json::from_str(&json).unwrap();
  let row_slot = root["root"]["children"][1]["onClick"].as_u64().unwrap() as u32;
  let bottom_slot = root["bottomButton"]["onClick"].as_u64().unwrap() as u32;

  // the second render retires the first render's slots; dispatch after a re-render must find the
  // new ones, and a stale slot must silently no-op
  state.dispatch_event(&ctx, id, row_slot, "");
  state.dispatch_event(&ctx, id, bottom_slot, "");
  let log: Vec<String> = eval_or_panic(&ctx, "globalThis.__state.log");
  assert_eq!(log, vec!["row-tap".to_string(), "send".to_string()]);

  let json2 = state.render(&ctx, id).expect("second render");
  let root2: serde_json::Value = serde_json::from_str(&json2).unwrap();
  let row_slot2 = root2["root"]["children"][1]["onClick"].as_u64().unwrap() as u32;
  state.dispatch_event(&ctx, id, row_slot2, "");
  let log: Vec<String> = eval_or_panic(&ctx, "globalThis.__state.log");
  assert_eq!(log.len(), 3, "the re-rendered slot still fires");
}

#[test]
fn surface_invalidate_reroutes_through_the_host() {
  let (_rt, ctx, _state, host, _logs) = setup();
  let id = build_full_surface(&ctx, &host);
  ctx.with(|ctx| {
    ctx.eval::<(), _>("globalThis.__surface.invalidate()").unwrap();
  });
  assert_eq!(*host.invalidated.borrow().last().unwrap(), id);
}

#[test]
fn surface_on_close_fires_and_transient_disposes() {
  let (_rt, ctx, state, _host, _logs) = setup();
  ctx.with(|ctx| {
    ctx
      .eval::<(), _>(
        r#"
          globalThis.__closed = 0;
          const surface = xg.ui.surface({
            title: 'temp',
            transient: true,
            content: () => xg.ui.text({ text: 'hi' }),
            onClose: () => { globalThis.__closed += 1; },
          });
          globalThis.__surface2 = surface;
        "#,
      )
      .unwrap();
  });
  let id = eval_or_panic::<f64>(&ctx, &format!("globalThis.__surface2['{SURFACE_ID_KEY}']")) as i64;
  state.close_page(&ctx, id);
  let closed = eval_or_panic::<f64>(&ctx, "globalThis.__closed") as i64;
  assert_eq!(closed as i64, 1);
  // a transient surface is gone after close: invalidate refuses
  let refused = ctx.with(|ctx| {
    ctx
      .eval::<bool, _>("(() => { try { globalThis.__surface2.invalidate(); return false } catch (e) { return String(e).includes('disposed') } })()")
      .unwrap()
  });
  assert!(refused, "invalidate on a closed transient surface must refuse");
}

#[test]
fn surface_rejects_unknown_nodes_and_past_the_quota() {
  let (_rt, ctx, state, _host, logs) = setup();
  ctx.with(|ctx| {
    ctx
      .eval::<(), _>(
        r#"
          globalThis.__badUnknown = xg.ui.surface({ title: 'x', content: () => ({ __xgUi: 'warp' }) });
          let deep = xg.ui.text({ text: 'leaf' });
          for (let i = 0; i < 45; i++) deep = xg.ui.column({ children: [deep] });
          globalThis.__badDeep = xg.ui.surface({ title: 'x', content: () => deep });
          const row = () => xg.ui.row({ children: [xg.ui.text({ text: 'a' }), xg.ui.text({ text: 'b' })] });
          const column = () => xg.ui.column({ children: Array.from({ length: 700 }, row) });
          const board = xg.ui.column({ children: Array.from({ length: 4 }, column) });
          globalThis.__badMany = xg.ui.surface({ title: 'x', content: () => board });
        "#,
      )
      .unwrap();
  });
  let unknown_id = eval_or_panic::<f64>(&ctx, &format!("globalThis.__badUnknown['{SURFACE_ID_KEY}']")) as i64;
  assert!(state.render(&ctx, unknown_id).is_none(), "an untagged node type fails the render");
  assert!(logs.borrow().iter().any(|l| l.contains("unknown element type")));

  let deep_id = eval_or_panic::<f64>(&ctx, &format!("globalThis.__badDeep['{SURFACE_ID_KEY}']")) as i64;
  assert!(state.render(&ctx, deep_id).is_none(), "past the depth limit fails");
  assert!(logs.borrow().iter().any(|l| l.contains("nesting is deeper")));

  let many_id = eval_or_panic::<f64>(&ctx, &format!("globalThis.__badMany['{SURFACE_ID_KEY}']")) as i64;
  assert!(state.render(&ctx, many_id).is_none(), "past the node limit fails");
  assert!(logs.borrow().iter().any(|l| l.contains("node limit")));
}

#[test]
fn surface_containers_validate_children_and_options() {
  let (_rt, ctx, _state, _host, _logs) = setup();
  ctx.with(|ctx| {
    let no_children = ctx
      .eval::<bool, _>("(() => { try { xg.ui.column({}) } catch (e) { return String(e).includes('children') } })()")
      .unwrap();
    assert!(no_children, "column without children must fail at the factory");

    let bad_selection = ctx
      .eval::<bool, _>("(() => { try { xg.ui.column({ children: [], selection: 'single' }) } catch (e) { return String(e).includes('multiple') } })()")
      .unwrap();
    assert!(bad_selection, "selection must be 'multiple'");

    let bad_text_style = ctx
      .eval::<bool, _>("(() => { try { xg.ui.text({ text: 'a', style: 'headline' }) } catch (e) { return String(e).includes('style') } })()")
      .unwrap();
    assert!(bad_text_style);

    let bad_progress = ctx
      .eval::<bool, _>("(() => { try { xg.ui.progress({ value: 2 }) } catch (e) { return String(e).includes('between 0 and 1') } })()")
      .unwrap();
    assert!(bad_progress);

    let bad_image = ctx
      .eval::<bool, _>("(() => { try { xg.ui.image({ source: '' }) } catch (e) { return String(e).includes('source') } })()")
      .unwrap();
    assert!(bad_image);

    let bad_spacer = ctx
      .eval::<bool, _>("(() => { try { xg.ui.spacer({ height: -1 }) } catch (e) { return String(e).includes('height') } })()")
      .unwrap();
    assert!(bad_spacer);
  });
}

#[test]
fn a_page_and_a_surface_share_one_id_space_but_one_map_each() {
  let (_rt, ctx, _state, _host, _logs) = setup();
  ctx.with(|ctx| {
    ctx
      .eval::<(), _>(
        r#"
          globalThis.__page = xg.ui.settingsPage({ title: 'p', items: () => [xg.ui.header('h')] });
          globalThis.__surface3 = xg.ui.surface({ title: 's', content: () => xg.ui.text({ text: 't' }) });
        "#,
      )
      .unwrap();
  });
  // a surface handle is not a page handle: openPage refuses it
  let refused = ctx.with(|ctx| {
    ctx
      .eval::<bool, _>(
        "(() => { try { xg.ui.openPage(globalThis.__surface3); return false } catch (e) { return String(e).includes('expected a settings page') } })()",
      )
      .unwrap()
  });
  assert!(refused, "openPage must not accept a surface handle");
  let page_id = eval_or_panic::<f64>(&ctx, "globalThis.__page['__xgPageId']") as i64;
  let surface_id = eval_or_panic::<f64>(&ctx, &format!("globalThis.__surface3['{SURFACE_ID_KEY}']")) as i64;
  assert_ne!(page_id, surface_id, "one allocator, no collisions");
}

#[test]
fn surface_grid_serializes_columns_and_the_reorder_slot() {
  let (_rt, ctx, state, host, _logs) = setup();
  ctx.with(|ctx| {
    ctx
      .eval::<(), _>(
        r#"
          globalThis.__state = { log: [] };
          const s = globalThis.__state;
          const surface = xg.ui.surface({
            title: 'Board',
            content: () => xg.ui.grid({
              id: 'board',
              columns: 3,
              spacing: 8,
              dragEnabled: true,
              onReorder: move => { s.log.push(move.from + '>' + move.to); },
              children: [
                xg.ui.row({ id: 'c1', draggable: true, children: [xg.ui.text({ text: 'card 1' })] }),
                xg.ui.row({ id: 'c2', children: [xg.ui.text({ text: 'card 2' })] }),
                xg.ui.row({ id: 'c3', draggable: true, children: [xg.ui.text({ text: 'card 3' })] }),
              ],
            }),
          });
          surface.open();
        "#,
      )
      .unwrap();
  });
  let id = *host.opened.borrow().last().unwrap();
  let json = state.render(&ctx, id).unwrap_or_else(|| panic!("render failed"));
  let root: serde_json::Value = serde_json::from_str(&json).expect("payload is json");
  let grid = &root["root"];
  assert_eq!(grid["type"], "grid");
  assert_eq!(grid["columns"], 3);
  assert_eq!(grid["spacing"], 8);
  assert_eq!(grid["dragEnabled"], true);
  let children = grid["children"].as_array().expect("children");
  assert_eq!(children.len(), 3);
  assert_eq!(children[0]["draggable"], true);
  assert!(children[1].get("draggable").is_none());
  assert_eq!(children[2]["draggable"], true);
  let slot = grid["onReorder"].as_u64().expect("slot") as u32;
  state.dispatch_event(&ctx, id, slot, r#"{"from":0,"to":2}"#);
  let log: Vec<String> = eval_or_panic(&ctx, "globalThis.__state.log");
  assert_eq!(log, vec!["0>2".to_string()]);
}

#[test]
fn surface_column_on_load_more_dispatches_when_wired() {
  let (_rt, ctx, state, host, _logs) = setup();
  ctx.with(|ctx| {
    ctx
      .eval::<(), _>(
        r#"
          globalThis.__state = { log: [] };
          const s = globalThis.__state;
          const surface = xg.ui.surface({
            title: 'List',
            content: () => xg.ui.column({
              id: 'root',
              scroll: true,
              onLoadMore: () => { s.log.push('more'); },
              children: [xg.ui.text({ text: 'a' })],
            }),
          });
          surface.open();
        "#,
      )
      .unwrap();
  });
  let id = *host.opened.borrow().last().unwrap();
  let json = state.render(&ctx, id).unwrap_or_else(|| panic!("render failed"));
  let root: serde_json::Value = serde_json::from_str(&json).expect("payload is json");
  assert_eq!(root["root"]["type"], "column");
  let slot = root["root"]["onLoadMore"].as_u64().expect("slot") as u32;
  state.dispatch_event(&ctx, id, slot, "");
  let log: Vec<String> = eval_or_panic(&ctx, "globalThis.__state.log");
  assert_eq!(log, vec!["more".to_string()]);
  // a re-render hands out a fresh slot for the same callback; the stale slot no-ops
  let json2 = state.render(&ctx, id).expect("second render");
  let root2: serde_json::Value = serde_json::from_str(&json2).unwrap();
  let slot2 = root2["root"]["onLoadMore"].as_u64().unwrap() as u32;
  assert_ne!(slot, slot2, "slots advance across renders");
  state.dispatch_event(&ctx, id, slot, "");
  let log: Vec<String> = eval_or_panic(&ctx, "globalThis.__state.log");
  assert_eq!(log.len(), 1, "stale slot stays silent");
  state.dispatch_event(&ctx, id, slot2, "");
  let log: Vec<String> = eval_or_panic(&ctx, "globalThis.__state.log");
  assert_eq!(log, vec!["more".to_string(), "more".to_string()]);
}

#[test]
fn surface_pager_and_grid_reject_bad_options() {
  let (_rt, ctx, _state, _host, _logs) = setup();
  ctx.with(|ctx| {
    let checks: Vec<(&str, &str)> = vec![
      ("no pages", "xg.ui.pager({})"),
      (
        "past the page cap",
        "xg.ui.pager({ pages: Array.from({ length: 65 }, () => xg.ui.text({ text: 'x' })) })",
      ),
      ("initial out of range", "xg.ui.pager({ pages: [xg.ui.text({ text: 'x' })], initialPage: 3 })"),
      ("negative initial", "xg.ui.pager({ pages: [xg.ui.text({ text: 'x' })], initialPage: -1 })"),
      ("fractional initial", "xg.ui.pager({ pages: [xg.ui.text({ text: 'x' })], initialPage: 0.5 })"),
      ("missing columns", "xg.ui.grid({ children: [] })"),
      ("zero columns", "xg.ui.grid({ columns: 0, children: [] })"),
      ("seven columns", "xg.ui.grid({ columns: 7, children: [] })"),
      ("fractional columns", "xg.ui.grid({ columns: 2.5, children: [] })"),
      ("negative spacing", "xg.ui.grid({ columns: 2, spacing: -1, children: [] })"),
      ("no children", "xg.ui.grid({ columns: 2 })"),
    ];
    for (why, expr) in checks {
      let threw = ctx
        .eval::<bool, _>(format!("(() => {{ try {{ {expr} }} catch (e) {{ return true }} }})()"))
        .unwrap();
      assert!(threw, "{why} must fail at the factory");
    }
  });
}

#[test]
fn surface_pager_events_reach_the_latest_slots() {
  let (_rt, ctx, state, host, logs) = setup();
  ctx.with(|ctx| {
    ctx
      .eval::<(), _>(
        r#"
          globalThis.__state = { log: [] };
          const s = globalThis.__state;
          const surface = xg.ui.surface({
            title: 'Feed',
            content: () => xg.ui.pager({
              id: 'feed',
              initialPage: 0,
              onPageChange: index => { s.log.push('page-' + index); },
              pages: [
                xg.ui.column({ id: 'p0', children: [xg.ui.text({ text: 'intro' })] }),
                xg.ui.column({ id: 'p1', children: [xg.ui.text({ text: 'one' })] }),
                xg.ui.column({ id: 'p2', children: [xg.ui.text({ text: 'two' })] }),
              ],
            }),
          });
          surface.open();
        "#,
      )
      .unwrap();
  });
  let id = *host.opened.borrow().last().unwrap();
  let json = state.render(&ctx, id).unwrap_or_else(|| panic!("render failed: {:?}", logs.borrow()));
  let root: serde_json::Value = serde_json::from_str(&json).expect("payload is json");
  let pager = &root["root"];
  assert_eq!(pager["type"], "pager");
  assert_eq!(pager["initialPage"], 0);
  let pages = pager["children"].as_array().expect("pages");
  assert_eq!(pages.len(), 3);
  assert_eq!(pages[0]["type"], "column");
  assert_eq!(pages[0]["key"], "i:p0#1");
  let slot = pager["onPageChange"].as_u64().expect("slot") as u32;
  state.dispatch_event(&ctx, id, slot, "2");
  let log: Vec<String> = eval_or_panic(&ctx, "globalThis.__state.log");
  assert_eq!(log, vec!["page-2".to_string()]);
}
