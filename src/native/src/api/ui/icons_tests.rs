use super::*;
use crate::runtime::Dispose;
use std::cell::RefCell;

use rquickjs::{Context, Runtime};

const UNKNOWN_NAMES: &[&str] = &["nope", "lightbulb", "Settings", "constructor"];

fn curated_resource(name: &str) -> Option<String> {
  (!UNKNOWN_NAMES.contains(&name)).then(|| format!("msg_{name}"))
}
/// resolves everything except the names/sources a test deliberately withholds
pub(crate) struct TestIconHost {
  missing: Vec<String>,
  asked: RefCell<Vec<(i32, String)>>,
}

impl TestIconHost {
  pub(crate) fn without(missing: &[&str]) -> Rc<TestIconHost> {
    Rc::new(TestIconHost {
      missing: missing.iter().map(|s| (*s).to_string()).collect(),
      asked: RefCell::new(Vec::new()),
    })
  }
}

impl IconHost for TestIconHost {
  fn icon_resolves(&self, kind: i32, value: &str) -> bool {
    self.asked.borrow_mut().push((kind, value.to_string()));
    !self.missing.iter().any(|m| m == value)
  }

  fn common_icon(&self, name: &str) -> Option<String> {
    curated_resource(name)
  }
}

fn setup(missing: &[&str]) -> (Runtime, Context, Rc<TestIconHost>) {
  let (rt, ctx) = crate::testing::harness::new_engine();
  let host = TestIconHost::without(missing);
  let host_dyn: Rc<dyn IconHost> = host.clone();
  ctx.with(|ctx| {
    let xg = crate::testing::harness::get_api_globals(&ctx);
    install_icons(&ctx, host_dyn, None, &xg).unwrap();
  });
  (rt, ctx, host)
}

fn thrown_code(ctx: &Context, expr: &str) -> String {
  ctx.with(|ctx| {
    ctx
      .eval::<String, _>(format!(
        "(() => {{ try {{ {expr}; return 'did-not-throw' }} \
             catch (e) {{ return e instanceof xg.PluginError ? (e.code ?? e.name) : e.constructor.name }} }})()"
      ))
      .unwrap()
  })
}

use crate::testing::harness::eval_string;

#[test]
fn an_svg_is_bounded_and_declaration_free() {
  assert!(check_svg("<svg viewBox='0 0 24 24'><path d='M0 0h24v24H0z'/></svg>").is_ok());
  assert!(check_svg("<?xml version='1.0'?><svg><!-- a note --><path d='M0 0'/></svg>").is_ok());
  assert!(matches!(check_svg("not markup at all"), Err(SvgReject::NotSvg)));
  assert!(matches!(check_svg("<!DOCTYPE svg SYSTEM 'file:///etc/passwd'><svg></svg>"), Err(SvgReject::Markup),));
  assert!(matches!(check_svg("<svg><!ENTITY x '&x;&x;'/></svg>"), Err(SvgReject::Markup),));
  assert!(matches!(
    check_svg(&format!("<svg>{}</svg>", "x".repeat(SVG_LIMIT_BYTES))),
    Err(SvgReject::TooLarge(_)),
  ));
  let head = "<svg>";
  let tail = "</svg>";
  let filler = SVG_LIMIT_BYTES - head.len() - tail.len();
  assert!(check_svg(&format!("{head}{}{tail}", "x".repeat(filler))).is_ok());
}

#[test]
fn a_curated_name_the_app_dropped_is_not_found() {
  let (_rt, ctx, _host) = setup(&["msg_settings"]);
  assert_eq!(thrown_code(&ctx, "xg.icons.common('settings')"), "not-found");
  assert_eq!(eval_string(&ctx, "xg.icons.common('info').__xgIcon"), "rmsg_info");
}

#[test]
fn resource_icon_checks_shape_then_existence() {
  let (_rt, ctx, host) = setup(&["msg_nothing"]);
  assert_eq!(eval_string(&ctx, "xg.android.resourceIcon('msg_settings').__xgIcon"), "rmsg_settings");
  assert_eq!(thrown_code(&ctx, "xg.android.resourceIcon('msg_nothing')"), "not-found");
  assert_eq!(
    thrown_code(&ctx, "xg.android.resourceIcon('org.telegram.messenger:raw/notification')"),
    "TypeError",
  );
  let asked: Vec<String> = host.asked.borrow().iter().map(|(_, v)| v.clone()).collect();
  assert_eq!(asked, vec!["msg_settings".to_string(), "msg_nothing".to_string()]);
}

#[test]
fn preset_and_android_raw_animations_mint_the_same_icon_kind() {
  let (_rt, ctx, host) = setup(&["missing_animation"]);
  assert_eq!(eval_string(&ctx, "xg.icons.animation('success').__xgIcon"), "a0done");
  assert_eq!(eval_string(&ctx, "xg.icons.animation('loading').__xgIcon"), "a0timer_3");
  assert_eq!(eval_string(&ctx, "xg.android.rawAnimation('info').__xgIcon"), "a0info");
  assert_eq!(eval_string(&ctx, "xg.android.rawAnimation('info', { loop: true }).__xgIcon"), "a1info");
  assert_eq!(eval_string(&ctx, "xg.android.rawAnimation('info', { loop: 3 }).__xgIcon"), "an3:info");
  assert_eq!(eval_string(&ctx, "xg.android.rawAnimation('info', { static: true }).__xgIcon"), "asinfo");
  assert_eq!(thrown_code(&ctx, "xg.android.rawAnimation('info', { loop: true, static: true })"), "TypeError");
  for loop_value in ["-1", "1.5", "65536"] {
    assert_eq!(
      thrown_code(&ctx, &format!("xg.android.rawAnimation('info', {{ loop: {loop_value} }})")),
      "TypeError",
    );
  }
  assert_eq!(thrown_code(&ctx, "xg.icons.animation('unknown')"), "TypeError");
  assert_eq!(thrown_code(&ctx, "xg.android.rawAnimation('missing_animation')"), "not-found");
  assert!(host.asked.borrow().iter().all(|(kind, _)| *kind == KIND_RAW_ANIMATION));
}

#[test]
fn custom_emoji_requires_a_positive_int64_string() {
  let (_rt, ctx, _host) = setup(&[]);
  assert_eq!(eval_string(&ctx, "xg.icons.customEmoji('5361751237382052539').__xgIcon"), "e15361751237382052539");
  assert_eq!(
    eval_string(&ctx, "xg.icons.customEmoji('5361751237382052539', { loop: true }).__xgIcon"),
    "e15361751237382052539",
  );
  assert_eq!(
    eval_string(&ctx, "xg.icons.customEmoji('5361751237382052539', { static: true }).__xgIcon"),
    "es5361751237382052539",
  );
  assert_eq!(
    eval_string(&ctx, "xg.icons.customEmoji('5361751237382052539', { loop: false }).__xgIcon"),
    "e05361751237382052539",
  );
  assert_eq!(
    eval_string(&ctx, "xg.icons.customEmoji('5361751237382052539', { loop: 3 }).__xgIcon"),
    "en3:5361751237382052539",
  );
  assert_eq!(thrown_code(&ctx, "xg.icons.customEmoji('5361751237382052539', { loop: 'yes' })"), "TypeError");
  for bad in ["'0'", "'-1'", "'nope'", "42"] {
    assert_ne!(thrown_code(&ctx, &format!("xg.icons.customEmoji({bad})")), "did-not-throw");
  }
}

#[test]
fn sticker_selector_is_explicit_and_bounded() {
  let (_rt, ctx, _host) = setup(&[]);
  assert_eq!(eval_string(&ctx, "xg.icons.sticker({ slug: 'dogs', index: 2 }).__xgIcon"), "t1i2\ndogs");
  assert_eq!(
    eval_string(&ctx, "xg.icons.sticker({ slug: 'dogs', id: '5361751237382052539' }).__xgIcon"),
    "t1d5361751237382052539\ndogs",
  );
  assert_eq!(eval_string(&ctx, "xg.icons.sticker({ slug: 'dogs', emoji: '🐶' }).__xgIcon"), "t1e8J-Qtg\ndogs");
  assert_eq!(
    eval_string(&ctx, "xg.icons.sticker({ slug: 'dogs', index: 2, loop: true }).__xgIcon"),
    "t1i2\ndogs"
  );
  assert_eq!(
    eval_string(&ctx, "xg.icons.sticker({ slug: 'dogs', index: 2, static: true }).__xgIcon"),
    "tsi2\ndogs"
  );
  assert_eq!(
    eval_string(&ctx, "xg.icons.sticker({ slug: 'dogs', index: 2, loop: 3 }).__xgIcon"),
    "tn3:i2\ndogs"
  );
  for bad in [
    "{ slug: 'dogs' }",
    "{ slug: 'dogs', index: 0, emoji: '🐶' }",
    "{ slug: 'dogs', index: -1 }",
    "{ slug: 'bad/slugs', index: 0 }",
  ] {
    assert_eq!(thrown_code(&ctx, &format!("xg.icons.sticker({bad})")), "TypeError");
  }
}

#[test]
fn svg_refuses_before_it_asks_the_host() {
  let (_rt, ctx, host) = setup(&[]);
  assert_eq!(thrown_code(&ctx, "xg.icons.svg('hello')"), "TypeError");
  assert_eq!(thrown_code(&ctx, "xg.icons.svg('<!DOCTYPE svg><svg/>')"), "TypeError");
  assert_eq!(
    thrown_code(&ctx, &format!("xg.icons.svg('<svg>' + 'x'.repeat({SVG_LIMIT_BYTES}) + '</svg>')")),
    "quota-exceeded",
  );
  assert!(host.asked.borrow().is_empty());
}

#[test]
fn an_svg_the_host_cannot_parse_is_invalid_argument() {
  let source = "<svg><path d='not a path'/></svg>";
  let (_rt, ctx, host) = setup(&[source]);
  assert_eq!(thrown_code(&ctx, &format!("xg.icons.svg({source:?})")), "TypeError");
  assert_eq!(host.asked.borrow().len(), 1);
  assert_eq!(host.asked.borrow()[0].0, KIND_SVG);
}

pub(crate) struct SilentUiHost;

impl crate::api::ui::pages::UiHost for SilentUiHost {
  fn ui_open_fragment(&self, _: i64) -> Option<String> {
    None
  }
  fn ui_open_page(&self, _: i64) -> Option<String> {
    None
  }
  fn ui_open_surface(&self, _: i64) -> Option<String> {
    None
  }
  fn ui_open_screen(&self, _: &str) -> Option<String> {
    None
  }
  fn ui_register_settings(&self, _: i64) {}
  fn ui_unregister_settings(&self, _: i64) {}
  fn ui_invalidate(&self, _: i64) {}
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

/// the whole point of the descriptor: what crosses to the host is the spec, inside the row
#[test]
fn a_row_carries_its_icon_spec_into_the_render() {
  let (_rt, ctx, _host) = setup(&[]);
  let ui_host: Rc<dyn crate::api::ui::pages::UiHost> = Rc::new(SilentUiHost);
  let log: crate::Log = std::sync::Arc::new(|_| {});
  let state = ctx.with(|ctx| {
    crate::api::ui::pages::install_ui(
      &ctx,
      ui_host,
      crate::sandbox::registry::Lifecycle::new(),
      log,
      None,
      &crate::testing::harness::get_api_globals(&ctx),
    )
    .unwrap()
  });
  let state = crate::testing::harness::DisposeOnDrop::new(&ctx, state, |ctx, state| state.dispose(ctx));
  let page_id = ctx.with(|ctx| {
    ctx
      .eval::<f64, _>(
        r#"
          const page = xg.ui.settingsPage({
            title: 'Icons',
            items: () => [
              xg.ui.button({ text: 'Curated', icon: xg.icons.common('settings'), onClick: () => {} }),
              xg.ui.select({ text: 'Native', icon: xg.android.resourceIcon('msg_fave'),
                items: ['a'], selected: 0, onChange: () => {} }),
              xg.ui.button({ text: 'Inline', icon: xg.icons.svg('<svg><path d="M0 0"/></svg>'),
                onClick: () => {} }),
              xg.ui.button({ text: 'Animation', icon: xg.icons.animation('success'), onClick: () => {} }),
              xg.ui.button({ text: 'Emoji', icon: xg.icons.customEmoji('5361751237382052539'), onClick: () => {} }),
              xg.ui.button({ text: 'Sticker', icon: xg.icons.sticker({ slug: 'dogs', index: 2 }), onClick: () => {} }),
              xg.ui.button({ text: 'None', onClick: () => {} }),
            ],
          });
          page.__xgPageId
        "#,
      )
      .unwrap() as i64
  });
  let json = state.render(&ctx, page_id).expect("render failed");
  assert!(json.contains(r#""text":"Curated","icon":"rmsg_settings""#), "{json}");
  assert!(json.contains(r#""text":"Native","icon":"rmsg_fave""#), "{json}");
  assert!(json.contains(r#""icon":"s<svg><path d=\"M0 0\"/></svg>""#), "{json}");
  assert!(json.contains(r#""text":"Animation","icon":"a0done""#), "{json}");
  assert!(json.contains(r#""text":"Emoji","icon":"e15361751237382052539""#), "{json}");
  assert!(json.contains("\"text\":\"Sticker\",\"icon\":\"t1i2\\ndogs\""), "{json}");
  assert!(!json.contains(r#""text":"None","icon""#), "{json}");
}

#[test]
fn an_element_refuses_an_icon_it_was_not_handed() {
  let (_rt, ctx, _host) = setup(&[]);
  let ui_host: Rc<dyn crate::api::ui::pages::UiHost> = Rc::new(SilentUiHost);
  let log: crate::Log = std::sync::Arc::new(|_| {});
  let state = ctx.with(|ctx| {
    crate::api::ui::pages::install_ui(
      &ctx,
      ui_host,
      crate::sandbox::registry::Lifecycle::new(),
      log,
      None,
      &crate::testing::harness::get_api_globals(&ctx),
    )
    .unwrap()
  });
  let _state = crate::testing::harness::DisposeOnDrop::new(&ctx, state, |ctx, state| state.dispose(ctx));
  let make = |icon: &str| format!("xg.ui.button({{ text: 'x', icon: {icon}, onClick: () => {{}} }})");
  assert_eq!(thrown_code(&ctx, &make("{}")), "TypeError");
  assert_eq!(
    thrown_code(&ctx, &make(&format!("{{ __xgIcon: 's<svg>' + 'x'.repeat({SVG_LIMIT_BYTES}) }}"))),
    "TypeError",
  );
  assert_eq!(thrown_code(&ctx, &make("{ __xgIcon: 'q' }")), "TypeError");
  ctx.with(|ctx| {
    ctx.eval::<Value, _>(make("xg.icons.common('star')")).unwrap();
  });
}

/// on a device the oracle runs against real resources, the only place "every curated name is a drawable
/// this app ships" can be answered
#[test]
fn the_bundled_icons_test_plugin_passes() {
  let (rt, ctx) = crate::testing::harness::new_engine();
  let icon_host = TestIconHost::without(&["xg_no_such_drawable_anywhere", "xg_no_such_animation_anywhere"]);
  let log: crate::Log = std::sync::Arc::new(|_| {});
  let ui = ctx.with(|ctx| {
    let xg = crate::testing::harness::get_api_globals(&ctx);
    install_icons(&ctx, icon_host, None, &xg).unwrap();
    crate::api::ui::pages::install_ui(
      &ctx,
      Rc::new(SilentUiHost),
      crate::sandbox::registry::Lifecycle::new(),
      log,
      None,
      &xg,
    )
    .unwrap()
  });
  let ui = crate::testing::harness::DisposeOnDrop::new(&ctx, ui, |ctx, state| state.dispose(ctx));

  let lines = crate::testing::harness::run_capturing_console(&rt, &ctx, crate::testing::test_plugin!("icons-test.js"));
  drop(ui);

  crate::testing::harness::assert_oracle_exact(&lines, "icons test done", 31);
}

#[test]
fn an_avatar_icon_names_the_dialog_and_its_account() {
  let (_rt, ctx, _host) = setup(&[]);
  assert_eq!(eval_string(&ctx, "xg.icons.avatar(777000).__xgIcon"), "p-1:777000");
  assert_eq!(eval_string(&ctx, "xg.icons.avatar(-1001234567890, { account: 2 }).__xgIcon"), "p2:-1001234567890");
  assert_eq!(thrown_code(&ctx, "xg.icons.avatar(0)"), "TypeError");
  assert_eq!(thrown_code(&ctx, "xg.icons.avatar('777000')"), "TypeError");
  assert!(is_avatar_spec("-1:5") && is_avatar_spec("3:-100") && !is_avatar_spec("5") && !is_avatar_spec("-2:5") && !is_avatar_spec("0:0"));
}
