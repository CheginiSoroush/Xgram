use std::cell::{Cell, RefCell};
use std::collections::HashMap;
use std::rc::Rc;

use rquickjs::{Array, Ctx, Exception, Function, Object, Persistent, Result as JsResult, Value};

use crate::api::error::{host_error_to_js, PluginErrorCode};
use crate::api::ui::pages::{
  alloc_row_key, new_element, CallbackEntry, UiState, ELEMENT_TAG,
};
use crate::utils::arguments::{
  field, opt_bool, opt_fn, opt_num, opt_str, req_fn, req_num, req_str, req_text, stringify_json,
  write_input_text,
};

const SURFACE_ID_KEY: &str = "__xgSurfaceId";
const SURFACE_TRANSIENT_KEY: &str = "__xgSurfaceTransient";
const BOTTOM_BUTTON_KEY: &str = "b";

/// a node past this count fails the render: a declarative tree stays quotable (doc §8)
const MAX_NODES: usize = 2_000;
const MAX_DEPTH: usize = 30;
/// a pager stays a swipeable deck, not a lazy list: 64 pages is the doc's sensible cap
const MAX_PAGER_PAGES: usize = 64;
/// grid columns: 1..=6 keeps items readable on the narrowest phones
const MAX_GRID_COLUMNS: f64 = 6.0;

pub(crate) struct UiSurfaceDef {
  pub(crate) title: String,
  pub(crate) transient: bool,
  pub(crate) content_fn: Persistent<Function<'static>>,
  pub(crate) overlays_fn: Option<Persistent<Function<'static>>>,
  pub(crate) on_close: Option<Persistent<Function<'static>>>,
  pub(crate) bottom_text: Option<String>,
  pub(crate) bottom_on_click: Option<Persistent<Function<'static>>>,
  pub(crate) callbacks: RefCell<HashMap<u32, CallbackEntry>>,
  pub(crate) retained_icon_values: RefCell<Vec<Persistent<Value<'static>>>>,
  pub(crate) next_slot: Cell<u32>,
}

/// what one render pass accumulates while walking the tree
pub(crate) struct Walk<'js> {
  slots: Vec<(u32, Rc<str>, Function<'js>)>,
  retained: Vec<Value<'js>>,
  next_slot: u32,
  node_count: usize,
  key_counts: HashMap<String, u32>,
}

impl<'js> Walk<'js> {
  fn alloc_slot(&mut self, row: &Rc<str>, f: Function<'js>) -> u32 {
    let slot = self.next_slot;
    self.next_slot += 1;
    self.slots.push((slot, row.clone(), f));
    slot
  }
}

fn set_opt<'js, T: rquickjs::IntoJs<'js>>(out: &Object<'js>, key: &str, value: Option<T>) -> JsResult<()> {
  if let Some(v) = value {
    out.set(key, v)?;
  }
  Ok(())
}

/// `grow` spreads a child along the parent row (LinearLayout weight); gestures bind a tap/long-press
/// slot and `draggable` opts a grid child into reorder. All are legal on every node the surface
/// vocabulary owns.
fn set_layout_and_gestures<'js>(
  ctx: &Ctx<'js>,
  ty: &str,
  opts: &Object<'js>,
  out: &Object<'js>,
) -> JsResult<()> {
  set_opt(out, "grow", opt_num(ctx, opts, ty, "grow")?)?;
  set_opt(out, "draggable", opt_bool(ctx, opts, ty, "draggable")?)?;
  set_opt(out, "onClick", opt_fn(ctx, opts, ty, "onClick")?)?;
  set_opt(out, "onLongPress", opt_fn(ctx, opts, ty, "onLongPress")?)?;
  Ok(())
}

fn container<'js>(ctx: &Ctx<'js>, ty: &str, opts: Object<'js>) -> JsResult<Object<'js>> {
  let out = new_element(ctx, ty)?;
  set_opt(&out, "id", opt_str(ctx, &opts, ty, "id")?)?;
  set_layout_and_gestures(ctx, ty, &opts, &out)?;
  let raw: Value = field(ctx, &opts, ty, "children")?;
  let arr = raw
    .as_array()
    .ok_or_else(|| Exception::throw_type(ctx, &format!("{ty}: 'children' must be an array")))?;
  let children = Array::new(ctx.clone())?;
  for (i, child) in crate::utils::arguments::array_values(ctx, arr, &format!("{ty}: 'children'"))?.into_iter().enumerate() {
    children.set(i, child)?;
  }
  out.set("children", children)?;
  if ty == "column" {
    set_opt(&out, "scroll", opt_bool(ctx, &opts, "column", "scroll")?)?;
    set_opt(&out, "spacing", opt_num(ctx, &opts, "column", "spacing")?)?;
    set_opt(&out, "onLoadMore", opt_fn(ctx, &opts, "column", "onLoadMore")?)?;
    if let Some(selection) = opt_str(ctx, &opts, "column", "selection")? {
      if selection != "multiple" {
        return Err(Exception::throw_type(ctx, "column: 'selection' must be 'multiple'"));
      }
      out.set("selection", selection)?;
    }
  }
  if ty == "row" {
    if let Some(align) = opt_str(ctx, &opts, "row", "align")? {
      if !matches!(align.as_str(), "top" | "center" | "bottom") {
        return Err(Exception::throw_type(ctx, "row: 'align' must be 'top', 'center' or 'bottom'"));
      }
      out.set("align", align)?;
    }
  }
  Ok(out)
}

pub fn install_surface<'js>(
  ctx: &Ctx<'js>,
  state: &Rc<UiState>,
  ui: &Object<'js>,
) -> JsResult<()> {
  ui.set(
    "column",
    Function::new(ctx.clone(), |ctx: Ctx<'js>, opts: Object<'js>| container(&ctx, "column", opts))?,
  )?;
  ui.set(
    "row",
    Function::new(ctx.clone(), |ctx: Ctx<'js>, opts: Object<'js>| container(&ctx, "row", opts))?,
  )?;
  ui.set(
    "stack",
    Function::new(ctx.clone(), |ctx: Ctx<'js>, opts: Object<'js>| container(&ctx, "stack", opts))?,
  )?;
  ui.set(
    "pager",
    Function::new(ctx.clone(), |ctx: Ctx<'js>, opts: Object<'js>| {
      let out = new_element(&ctx, "pager")?;
      set_opt(&out, "id", opt_str(&ctx, &opts, "pager", "id")?)?;
      set_layout_and_gestures(&ctx, "pager", &opts, &out)?;
      let raw: Value = field(&ctx, &opts, "pager", "pages")?;
      let arr = raw.as_array().ok_or_else(|| Exception::throw_type(&ctx, "pager: 'pages' must be an array"))?;
      let pages = crate::utils::arguments::array_values(&ctx, arr, "pager: 'pages'")?;
      if pages.len() > MAX_PAGER_PAGES {
        return Err(Exception::throw_type(
          &ctx,
          &format!("pager: {} pages is past the {MAX_PAGER_PAGES} allowed", pages.len()),
        ));
      }
      let children = Array::new(ctx.clone())?;
      for (i, child) in pages.into_iter().enumerate() {
        children.set(i, child)?;
      }
      out.set("children", children)?;
      if let Some(initial) = opt_num(&ctx, &opts, "pager", "initialPage")? {
        if !initial.is_finite() || initial.fract() != 0.0 || initial < 0.0 {
          return Err(Exception::throw_type(&ctx, "pager: 'initialPage' must be a non-negative integer"));
        }
        let len = out.get::<_, Array>("children")?.len();
        if initial >= len as f64 {
          return Err(Exception::throw_type(&ctx, "pager: 'initialPage' must be inside the pages"));
        }
        out.set("initialPage", initial)?;
      }
      set_opt(&out, "onPageChange", opt_fn(&ctx, &opts, "pager", "onPageChange")?)?;
      Ok::<_, rquickjs::Error>(out)
    })?,
  )?;
  ui.set(
    "grid",
    Function::new(ctx.clone(), |ctx: Ctx<'js>, opts: Object<'js>| {
      let out = new_element(&ctx, "grid")?;
      set_opt(&out, "id", opt_str(&ctx, &opts, "grid", "id")?)?;
      set_layout_and_gestures(&ctx, "grid", &opts, &out)?;
      let columns = req_num(&ctx, &opts, "grid", "columns")?;
      if !columns.is_finite() || columns.fract() != 0.0 || !(1.0..=MAX_GRID_COLUMNS).contains(&columns) {
        return Err(Exception::throw_type(
          &ctx,
          &format!("grid: 'columns' must be an integer between 1 and {MAX_GRID_COLUMNS}"),
        ));
      }
      out.set("columns", columns)?;
      let raw: Value = field(&ctx, &opts, "grid", "children")?;
      let arr = raw.as_array().ok_or_else(|| Exception::throw_type(&ctx, "grid: 'children' must be an array"))?;
      let children = Array::new(ctx.clone())?;
      for (i, child) in crate::utils::arguments::array_values(&ctx, &arr, "grid: 'children'")?.into_iter().enumerate() {
        children.set(i, child)?;
      }
      out.set("children", children)?;
      if let Some(spacing) = opt_num(&ctx, &opts, "grid", "spacing")? {
        if !spacing.is_finite() || spacing < 0.0 || spacing > 4096.0 {
          return Err(Exception::throw_type(&ctx, "grid: 'spacing' must be between 0 and 4096 (dp)"));
        }
        out.set("spacing", spacing)?;
      }
      set_opt(&out, "dragEnabled", opt_bool(&ctx, &opts, "grid", "dragEnabled")?)?;
      set_opt(&out, "onReorder", opt_fn(&ctx, &opts, "grid", "onReorder")?)?;
      Ok::<_, rquickjs::Error>(out)
    })?,
  )?;
  ui.set(
    "text",
    Function::new(ctx.clone(), |ctx: Ctx<'js>, opts: Object<'js>| {
      let out = new_element(&ctx, "text")?;
      set_opt(&out, "id", opt_str(&ctx, &opts, "text", "id")?)?;
      set_layout_and_gestures(&ctx, "text", &opts, &out)?;
      // xgram: the type declares InputText like the sibling factories, so accept the rich form and
      // carry its entities through the element (the renderer already forwards textEntities)
      write_input_text(&out, "text", req_text(&ctx, &opts, "text", "text")?)?;
      if let Some(style) = opt_str(&ctx, &opts, "text", "style")? {
        if !matches!(style.as_str(), "title" | "body" | "caption" | "mono") {
          return Err(Exception::throw_type(&ctx, "text: 'style' must be 'title', 'body', 'caption' or 'mono'"));
        }
        out.set("style", style)?;
      }
      if let Some(weight) = opt_num(&ctx, &opts, "text", "weight")? {
        if !weight.is_finite() || !(100.0..=900.0).contains(&weight) || weight.fract() != 0.0 {
          return Err(Exception::throw_type(&ctx, "text: 'weight' must be an integer from 100 to 900"));
        }
        out.set("weight", weight)?;
      }
      if let Some(align) = opt_str(&ctx, &opts, "text", "align")? {
        if !matches!(align.as_str(), "start" | "center" | "end") {
          return Err(Exception::throw_type(&ctx, "text: 'align' must be 'start', 'center' or 'end'"));
        }
        out.set("align", align)?;
      }
      set_opt(&out, "ellipsize", opt_bool(&ctx, &opts, "text", "ellipsize")?)?;
      Ok::<_, rquickjs::Error>(out)
    })?,
  )?;
  ui.set(
    "image",
    Function::new(ctx.clone(), |ctx: Ctx<'js>, opts: Object<'js>| {
      let out = new_element(&ctx, "image")?;
      set_opt(&out, "id", opt_str(&ctx, &opts, "image", "id")?)?;
      set_layout_and_gestures(&ctx, "image", &opts, &out)?;
      let source = req_str(&ctx, &opts, "image", "source")?;
      if source.is_empty() {
        return Err(Exception::throw_type(&ctx, "image: 'source' must not be empty"));
      }
      out.set("source", source)?;
      if let Some(height) = opt_num(&ctx, &opts, "image", "height")? {
        if !height.is_finite() || height <= 0.0 || height > 4096.0 {
          return Err(Exception::throw_type(&ctx, "image: 'height' must be a positive number up to 4096 (dp)"));
        }
        out.set("height", height)?;
      }
      if let Some(aspect) = opt_num(&ctx, &opts, "image", "aspect")? {
        if !aspect.is_finite() || aspect <= 0.0 || aspect > 64.0 {
          return Err(Exception::throw_type(&ctx, "image: 'aspect' must be a positive width/height ratio up to 64"));
        }
        out.set("aspect", aspect)?;
      }
      if let Some(corner) = opt_num(&ctx, &opts, "image", "corner")? {
        if !corner.is_finite() || corner < 0.0 || corner > 1024.0 {
          return Err(Exception::throw_type(&ctx, "image: 'corner' must be a radius between 0 and 1024 (dp)"));
        }
        out.set("corner", corner)?;
      }
      Ok::<_, rquickjs::Error>(out)
    })?,
  )?;
  ui.set(
    "progress",
    Function::new(ctx.clone(), |ctx: Ctx<'js>, opts: Object<'js>| {
      let out = new_element(&ctx, "progress")?;
      set_opt(&out, "id", opt_str(&ctx, &opts, "progress", "id")?)?;
      set_layout_and_gestures(&ctx, "progress", &opts, &out)?;
      set_opt(&out, "indeterminate", opt_bool(&ctx, &opts, "progress", "indeterminate")?)?;
      if let Some(value) = opt_num(&ctx, &opts, "progress", "value")? {
        if !value.is_finite() || !(0.0..=1.0).contains(&value) {
          return Err(Exception::throw_type(&ctx, "progress: 'value' must be between 0 and 1"));
        }
        out.set("value", value)?;
      }
      Ok::<_, rquickjs::Error>(out)
    })?,
  )?;
  ui.set(
    "spacer",
    Function::new(ctx.clone(), |ctx: Ctx<'js>, opts: Object<'js>| {
      let out = new_element(&ctx, "spacer")?;
      set_opt(&out, "id", opt_str(&ctx, &opts, "spacer", "id")?)?;
      let height = req_num(&ctx, &opts, "spacer", "height")?;
      if !height.is_finite() || height < 0.0 || height > 4096.0 {
        return Err(Exception::throw_type(&ctx, "spacer: 'height' must be between 0 and 4096 (dp)"));
      }
      out.set("height", height)?;
      Ok::<_, rquickjs::Error>(out)
    })?,
  )?;
  ui.set(
    "divider",
    Function::new(ctx.clone(), |ctx: Ctx<'js>, opts: rquickjs::function::Opt<Object<'js>>| {
      let out = new_element(&ctx, "divider")?;
      if let Some(opts) = opts.0 {
        set_opt(&out, "id", opt_str(&ctx, &opts, "divider", "id")?)?;
      }
      Ok::<_, rquickjs::Error>(out)
    })?,
  )?;

  let state2 = state.clone();
  ui.set(
    "surface",
    Function::new(ctx.clone(), move |ctx: Ctx<'js>, opts: Object<'js>| state2.js_surface(&ctx, opts))?,
  )?;
  Ok(())
}

impl UiState {
  pub(crate) fn dispose_surface(&self, _ctx: &Ctx<'_>, surface_id: i64) {
    let def = self.surfaces.borrow_mut().remove(&surface_id);
    drop(def);
  }

  fn js_surface<'js>(self: &Rc<Self>, ctx: &Ctx<'js>, opts: Object<'js>) -> JsResult<Object<'js>> {
    let title = req_str(ctx, &opts, "surface", "title")?;
    let transient = opt_bool(ctx, &opts, "surface", "transient")?.unwrap_or_default();
    let content_fn = req_fn(ctx, &opts, "surface", "content")?;
    let overlays_fn = opt_fn(ctx, &opts, "surface", "overlays")?;
    let on_close = opt_fn(ctx, &opts, "surface", "onClose")?;

    let bottom: Value = field(ctx, &opts, "surface", "bottomButton")?;
    let (bottom_text, bottom_on_click) = if bottom.is_undefined() || bottom.is_null() {
      (None, None)
    } else {
      let obj = bottom
        .as_object()
        .ok_or_else(|| Exception::throw_type(ctx, "surface: 'bottomButton' must be an object"))?;
      (Some(req_str(ctx, obj, "bottomButton", "text")?), Some(req_fn(ctx, obj, "bottomButton", "onClick")?))
    };

    let surface_id = self.next_id.alloc();
    if !self.lifecycle.is_unloading() {
      self.surfaces.borrow_mut().insert(
        surface_id,
        UiSurfaceDef {
          title,
          transient,
          content_fn: Persistent::save(ctx, content_fn),
          overlays_fn: overlays_fn.map(|f| Persistent::save(ctx, f)),
          on_close: on_close.map(|f| Persistent::save(ctx, f)),
          bottom_text,
          bottom_on_click: bottom_on_click.map(|f| Persistent::save(ctx, f)),
          callbacks: RefCell::new(HashMap::new()),
          retained_icon_values: RefCell::new(Vec::new()),
          next_slot: Cell::new(1),
        },
      );
    }

    let surface = Object::new(ctx.clone())?;
    surface.set(SURFACE_ID_KEY, surface_id as f64)?;
    if transient {
      surface.set(SURFACE_TRANSIENT_KEY, true)?;
    }
    let state2 = self.clone();
    surface.set(
      "open",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>| {
        if !state2.surfaces.borrow().contains_key(&surface_id) {
          return PluginErrorCode::HandleExpired.throw(&ctx, "open: this surface has been disposed");
        }
        if let Some(err) = state2.host.ui_open_surface(surface_id) {
          return Err(ctx.throw(host_error_to_js(&ctx, &err)?));
        }
        Ok(())
      })?,
    )?;
    let state2 = self.clone();
    surface.set(
      "invalidate",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>| {
        if !state2.surfaces.borrow().contains_key(&surface_id) {
          return PluginErrorCode::HandleExpired.throw(&ctx, "invalidate: this surface has been disposed");
        }
        state2.host.ui_invalidate(surface_id);
        Ok(())
      })?,
    )?;
    let state2 = self.clone();
    surface.set(
      "dispose",
      Function::new(ctx.clone(), move |ctx: Ctx<'js>| {
        state2.dispose_surface(&ctx, surface_id);
      })?,
    )?;
    Ok(surface)
  }

  /// walks one node value into its render JSON. containers recurse; row-like leaves share the
  /// pages serializer; every node may carry `grow` (parent row weight) and tap gestures.
  fn walk_node<'js>(
    state: &UiState,
    ctx: &Ctx<'js>,
    value: &Value<'js>,
    depth: usize,
    walk: &mut Walk<'js>,
  ) -> JsResult<Object<'js>> {
    if depth > MAX_DEPTH {
      return Err(Exception::throw_type(ctx, &format!("surface: nesting is deeper than {MAX_DEPTH}")));
    }
    walk.node_count += 1;
    if walk.node_count > MAX_NODES {
      return Err(Exception::throw_type(ctx, &format!("surface: past the {MAX_NODES} node limit")));
    }
    let obj = value
      .as_object()
      .filter(|o| o.get::<_, Option<String>>(ELEMENT_TAG).ok().flatten().is_some())
      .ok_or_else(|| Exception::throw_type(ctx, "surface: content() must return only xg.ui elements"))?;
    let ty: String = obj.get(ELEMENT_TAG)?;
    let row = alloc_row_key(
      &mut walk.key_counts,
      &ty,
      obj.get::<_, Option<String>>("id")?.as_deref(),
      obj.get::<_, Option<String>>("text")?.as_deref(),
    );

    let out = Object::new(ctx.clone())?;
    out.set("type", ty.as_str())?;
    out.set("key", row.as_ref())?;

    match ty.as_str() {
      "column" | "row" | "stack" => {
        let children: Array = obj.get("children")?;
        let out_children = Array::new(ctx.clone())?;
        for (i, child) in children.iter::<Value>().enumerate() {
          let child = child?;
          let node = Self::walk_node(state, ctx, &child, depth + 1, walk)?;
          // layout props the parent consumes
          set_opt(&node, "grow", child_num(&child, "grow")?)?;
          set_opt(&node, "align", child_str(&child, "align")?)?;
          out_children.set(i, node)?;
        }
        out.set("children", out_children)?;
        if ty == "column" {
          set_opt(&out, "scroll", obj.get::<_, Option<bool>>("scroll")?)?;
          set_opt(&out, "spacing", obj.get::<_, Option<f64>>("spacing")?)?;
          set_opt(&out, "selection", obj.get::<_, Option<String>>("selection")?)?;
          if let Some(f) = obj.get::<_, Option<Function>>("onLoadMore")? {
            out.set("onLoadMore", walk.alloc_slot(&row, f))?;
          }
        }
        if ty == "row" {
          set_opt(&out, "align", obj.get::<_, Option<String>>("align")?)?;
        }
      }
      "pager" => {
        let children: Array = obj.get("children")?;
        let out_children = Array::new(ctx.clone())?;
        for (i, child) in children.iter::<Value>().enumerate() {
          let child = child?;
          let node = Self::walk_node(state, ctx, &child, depth + 1, walk)?;
          set_opt(&node, "grow", child_num(&child, "grow")?)?;
          set_opt(&node, "align", child_str(&child, "align")?)?;
          out_children.set(i, node)?;
        }
        out.set("children", out_children)?;
        set_opt(&out, "initialPage", obj.get::<_, Option<f64>>("initialPage")?)?;
        if let Some(f) = obj.get::<_, Option<Function>>("onPageChange")? {
          out.set("onPageChange", walk.alloc_slot(&row, f))?;
        }
      }
      "grid" => {
        let children: Array = obj.get("children")?;
        let out_children = Array::new(ctx.clone())?;
        for (i, child) in children.iter::<Value>().enumerate() {
          let child = child?;
          let node = Self::walk_node(state, ctx, &child, depth + 1, walk)?;
          set_opt(&node, "grow", child_num(&child, "grow")?)?;
          set_opt(&node, "draggable", child_bool(&child, "draggable")?)?;
          out_children.set(i, node)?;
        }
        out.set("children", out_children)?;
        out.set("columns", obj.get::<_, f64>("columns")?)?;
        set_opt(&out, "spacing", obj.get::<_, Option<f64>>("spacing")?)?;
        set_opt(&out, "dragEnabled", obj.get::<_, Option<bool>>("dragEnabled")?)?;
        if let Some(f) = obj.get::<_, Option<Function>>("onReorder")? {
          out.set("onReorder", walk.alloc_slot(&row, f))?;
        }
      }
      "image" => {
        set_opt(&out, "id", obj.get::<_, Option<String>>("id")?)?;
        out.set("source", obj.get::<_, String>("source")?)?;
        set_opt(&out, "height", obj.get::<_, Option<f64>>("height")?)?;
        set_opt(&out, "aspect", obj.get::<_, Option<f64>>("aspect")?)?;
        set_opt(&out, "corner", obj.get::<_, Option<f64>>("corner")?)?;
      }
      "text" => {
        set_opt(&out, "id", obj.get::<_, Option<String>>("id")?)?;
        out.set("text", obj.get::<_, String>("text")?)?;
        if let Some(entities) = obj.get::<_, Option<Value>>("textEntities")? {
          out.set("textEntities", entities)?;
        }
        set_opt(&out, "style", obj.get::<_, Option<String>>("style")?)?;
        set_opt(&out, "weight", obj.get::<_, Option<f64>>("weight")?)?;
        set_opt(&out, "align", obj.get::<_, Option<String>>("align")?)?;
        set_opt(&out, "ellipsize", obj.get::<_, Option<bool>>("ellipsize")?)?;
      }
      "progress" => {
        set_opt(&out, "id", obj.get::<_, Option<String>>("id")?)?;
        set_opt(&out, "indeterminate", obj.get::<_, Option<bool>>("indeterminate")?)?;
        set_opt(&out, "value", obj.get::<_, Option<f64>>("value")?)?;
      }
      "spacer" => {
        out.set("height", obj.get::<_, f64>("height")?)?;
      }
      "divider" => {}
      "header" | "separator" | "check" | "button" | "select" | "slider" | "native" => {
        let mut alloc = crate::api::ui::pages::SlotAlloc { slots: &mut walk.slots, next_slot: &mut walk.next_slot };
        crate::api::ui::pages::serialize_leaf(ctx, &ty, obj, &out, &row, state.jvm.as_ref(), &mut walk.retained, &mut alloc)?;
      }
      other => {
        return Err(Exception::throw_type(ctx, &format!("surface: unknown element type '{other}'")));
      }
    }

    // surface-owned gestures on the leaf types too (pages leaves carry their own slots)
    if matches!(
      ty.as_str(),
      "text" | "image" | "progress" | "spacer" | "divider" | "column" | "row" | "stack" | "pager" | "grid"
    ) {
      if let Some(f) = obj.get::<_, Option<Function>>("onClick")? {
        out.set("onClick", walk.alloc_slot(&row, f))?;
      }
      if let Some(f) = obj.get::<_, Option<Function>>("onLongPress")? {
        out.set("onLongPress", walk.alloc_slot(&row, f))?;
      }
      if let Some(grow) = obj.get::<_, Option<f64>>("grow")? {
        out.set("grow", grow)?;
      }
    }
    Ok(out)
  }

  pub(crate) fn try_render_surface<'js>(&self, ctx: &Ctx<'js>, surface_id: i64) -> JsResult<String> {
    let (content_fn, overlays_fn, title, bottom_text, bottom_on_click, mut next_slot) = {
      let surfaces = self.surfaces.borrow();
      let def = surfaces
        .get(&surface_id)
        .ok_or_else(|| Exception::throw_message(ctx, "render: unknown surface"))?;
      (
        def.content_fn.clone().restore(ctx)?,
        def.overlays_fn.as_ref().map(|p| p.clone().restore(ctx)).transpose()?,
        def.title.clone(),
        def.bottom_text.clone(),
        def.bottom_on_click.as_ref().map(|p| p.clone().restore(ctx)).transpose()?,
        def.next_slot.get(),
      )
    };

    let mut walk = Walk {
      slots: Vec::new(),
      retained: Vec::new(),
      next_slot,
      node_count: 0,
      key_counts: HashMap::new(),
    };

    let root_val: Value = content_fn.call(())?;
    let root = Self::walk_node(self, ctx, &root_val, 0, &mut walk)?;

    let out_overlays = Array::new(ctx.clone())?;
    if let Some(overlays_fn) = overlays_fn {
      let overlays_val: Value = overlays_fn.call(())?;
      let arr = overlays_val
        .as_array()
        .ok_or_else(|| Exception::throw_type(ctx, "surface: overlays() must return an array"))?;
      for (i, overlay) in crate::utils::arguments::array_values(ctx, arr, "surface: overlays")?.into_iter().enumerate() {
        let node = Self::walk_node(self, ctx, &overlay, 0, &mut walk)?;
        out_overlays.set(i, node)?;
      }
    }

    let payload = Object::new(ctx.clone())?;
    payload.set("title", title)?;
    payload.set("root", root)?;
    if out_overlays.len() > 0 {
      payload.set("overlays", out_overlays)?;
    }
    if let (Some(text), Some(f)) = (bottom_text, bottom_on_click) {
      let bottom = Object::new(ctx.clone())?;
      bottom.set("key", BOTTOM_BUTTON_KEY)?;
      bottom.set("text", text)?;
      bottom.set("onClick", walk.alloc_slot(&Rc::from(BOTTOM_BUTTON_KEY), f))?;
      payload.set("bottomButton", bottom)?;
    }

    next_slot = walk.next_slot;
    let slots = walk.slots;
    let retained = walk.retained;
    {
      let surfaces = self.surfaces.borrow();
      if let Some(def) = surfaces.get(&surface_id) {
        let mut cbs = def.callbacks.borrow_mut();
        for (_, entry) in cbs.drain() {
          let _ = entry.func.restore(ctx);
        }
        for (slot, row, f) in slots {
          cbs.insert(slot, CallbackEntry { func: Persistent::save(ctx, f), row });
        }
        for value in def
          .retained_icon_values
          .replace(retained.into_iter().map(|value| Persistent::save(ctx, value)).collect())
        {
          let _ = value.restore(ctx);
        }
        def.next_slot.set(next_slot);
      }
    }

    stringify_json(ctx, payload.into_value(), "render: serialization produced no output")
  }
}

fn child_num<'js>(value: &Value<'js>, key: &str) -> JsResult<Option<f64>> {
  Ok(value.as_object().and_then(|o| o.get::<_, Option<f64>>(key).ok().flatten()))
}

fn child_str<'js>(value: &Value<'js>, key: &str) -> JsResult<Option<String>> {
  Ok(value.as_object().and_then(|o| o.get::<_, Option<String>>(key).ok().flatten()))
}

fn child_bool<'js>(value: &Value<'js>, key: &str) -> JsResult<Option<bool>> {
  Ok(value.as_object().and_then(|o| o.get::<_, Option<bool>>(key).ok().flatten()))
}

#[cfg(test)]
#[path = "surface_tests.rs"]
mod tests;
