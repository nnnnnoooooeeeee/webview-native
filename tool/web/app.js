//========== WEBVIEW APK BUILDER: DESKTOP WINDOW SCRIPT ==========
// Draws every screen and talks to tool/gui.py through window.pywebview.api.
// Views: setup, apps, edit, build (progress + results), key, settings.

"use strict";

//========== STATE ==========

const S = {
  view: "apps",
  data: null,            // get_state() result
  selected: new Set(),   // folders ticked on the apps screen
  query: "",
  editing: false,        // apps screen: a click on an icon edits that app
  number: null,          // build number field
  edit: null,            // { old, form, icon: {path, dataUrl}, text, json, appIdLocked, touched: {folder, applicationId} }
  build: null,           // { number, apps: [...], details, finished }
  keyTab: "existing",
  keyReplace: false,     // signing screen: show the forms although a release key is in use
  fonts: null,           // font names for text icons, loaded when first needed
  setup: null,           // { label, percent, error }
};

const api = (name, ...args) => window.pywebview.api[name](...args);
const $ = (sel) => document.querySelector(sel);

/** Escapes text for HTML. */
const esc = (v) => String(v ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

//========== ICONS ==========
// Stroke icons (24px grid), drawn with currentColor.

const ICONS = {
  folder: '<path d="M4 20h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.7-.9l-.8-1.2A2 2 0 0 0 7.9 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"/>',
  key: '<circle cx="7.5" cy="15.5" r="4.5"/><path d="m10.7 12.3 9.3-9.3M17 6l3 3M14.5 8.5l2 2"/>',
  sliders: '<path d="M4 6h10M20 6h0M4 12h4M14 12h6M4 18h12"/><circle cx="17" cy="6" r="2"/><circle cx="11" cy="12" r="2"/><circle cx="19" cy="18" r="2"/>',
  check: '<path d="M20 6 9 17l-5-5"/>',
  x: '<path d="M18 6 6 18M6 6l12 12"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>',
  alert: '<path d="M12 3 2 20h20L12 3Z"/><path d="M12 10v4M12 17h.01"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>',
  edit: '<path d="M4 20h4L19 9l-4-4L4 16v4Z"/>',
  trash: '<path d="M3 6h18M8 6V4h8v2M6 6l1 15h10l1-15M10 11v6M14 11v6"/>',
  image: '<rect x="3" y="3" width="18" height="18" rx="4"/><circle cx="9" cy="9" r="2"/><path d="m21 15-5-5L5 21"/>',
  lock: '<rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',
  back: '<path d="m15 18-6-6 6-6"/>',
};
const icon = (name, size = 20) => `<svg class="icon" width="${size}" height="${size}" viewBox="0 0 24 24" aria-hidden="true">${ICONS[name]}</svg>`;

//========== HELPERS ==========

function snackbar(text) {
  const el = $("#snackbar");
  el.textContent = text;
  el.classList.add("show");
  clearTimeout(snackbar.timer);
  snackbar.timer = setTimeout(() => el.classList.remove("show"), 4000);
}

function applyTheme() {
  const theme = S.data?.settings?.theme || "system";
  if (theme === "system") document.documentElement.removeAttribute("data-theme");
  else document.documentElement.setAttribute("data-theme", theme);
}

function initials(name) {
  return (name || "?").split(/\s+/).filter(Boolean).map((w) => (/^\d+$/.test(w) ? w : w[0])).join("").slice(0, 3).toUpperCase();
}

/** Text color that can be read on a #RRGGBB background. */
function inkOn(color) {
  const [r, g, b] = [1, 3, 5].map((i) => parseInt(color.slice(i, i + 2), 16));
  return r * 0.299 + g * 0.587 + b * 0.114 > 140 ? "#1C1F4A" : "#FFFFFF";
}

/** The app's icon on its background color; its initials when there is no icon. */
function tile(app, size = 50) {
  const color = RE.color.test(app.iconBackground || "") ? app.iconBackground : "#FFFFFF";
  const inner = app.icon ? `<img src="${app.icon}" alt="">` : esc(initials(app.appName));
  const box = size === 50 ? "" : `width:${size}px;height:${size}px;border-radius:${Math.round(size * 0.32)}px;font-size:${Math.round(size * 0.3)}px;`;
  return `<span class="tile" style="${box}background:${color};color:${inkOn(color)}">${inner}</span>`;
}

const appOf = (folder) => S.data.apps.find((a) => a.folder === folder) || { folder, appName: folder };

/** The name below an icon: the folder when several apps share one name. */
function labelOf(app) {
  return S.data.apps.filter((a) => a.appName === app.appName).length > 1 ? app.folder : app.appName;
}

/** A thick check, cross or pencil for badges and step marks. */
const glyph = (name, size = 10) =>
  `<svg class="icon" width="${size}" height="${size}" viewBox="0 0 24 24" style="stroke-width:4" aria-hidden="true">${ICONS[name]}</svg>`;
const badge = (name, bg, ink, border = "var(--ground)") =>
  `<span class="badge" style="background:${bg};color:${ink};border-color:${border}">${glyph(name)}</span>`;
const progressRing = (share) => `conic-gradient(var(--pri) ${Math.round(share * 360)}deg, var(--rest) 0deg)`;
const countOf = (n) => (n === 1 ? "1 app" : `${n} apps`);

/** Folder name from an app name: lower case, each run of other characters becomes one "-". */
const slug = (name) => name.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
const suggestId = (name) => {
  let id = slug(name).replace(/-/g, "") || "app";
  if (/^\d/.test(id)) id = "app" + id;
  return "com.example." + id;
};
const RE = {
  url: /^https?:\/\/\S+$/i,
  appId: /^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$/,
  version: /^\d+(\.\d+){0,3}$/,
  color: /^#[0-9a-fA-F]{6}$/,
  folder: /^[a-zA-Z0-9][a-zA-Z0-9._-]*$/,
};

/** A labelled input of the app form. updateEdit() puts its error in the <em> next to the label. */
function field({ id, label, value, title = "", locked = false, placeholder = "", extra = "", style = "" }) {
  return `<div class="field" id="f-${id}" style="${style}" title="${esc(title)}">
    <label for="${id}">${esc(label)}<em id="h-${id}"></em></label>
    <div class="line"><input class="in" id="${id}" data-bind="${id}" value="${esc(value)}" placeholder="${esc(placeholder)}" ${locked ? "disabled" : ""} autocomplete="off" spellcheck="false">${extra}</div>
  </div>`;
}

/** A labelled input of the signing screen. */
function keyField(id, label, { attrs = "", extra = "", style = "flex:1 1 0" } = {}) {
  return `<div class="field" style="${style}"><label for="${id}">${label}</label>
    <div class="line"><input class="in" id="${id}" autocomplete="off" spellcheck="false" ${attrs}>${extra}</div></div>`;
}

/** A row of choices; options are [value, label, disabled]. */
function segment(act, key, options, value) {
  return `<div class="seg">${options.map(([v, label, off]) =>
    `<button data-act="${act}" data-${key}="${v}" aria-pressed="${v === value}" ${off ? "disabled" : ""}>${label}</button>`).join("")}</div>`;
}

const note = (kind, html) => `<div class="note ${kind}">${icon("alert")}<span class="text">${html}</span></div>`;

//========== SHELL ==========

const backButton = (label) =>
  `<button class="btn sm ic" data-act="nav" data-view="apps" aria-label="${label}" title="${label}">${icon("back", 17)}</button>`;

/** The bar at the bottom: the sections on the left (if nav is set), the screen's own buttons on the right. */
function dock(buttons, { active = "", nav = true, busy = false } = {}) {
  const debug = S.data.key.status !== "release";
  const item = (view, ic, label, extra = "") =>
    `<button class="nav${active === view ? " on" : ""}" data-act="nav" data-view="${view}" aria-label="${label}" title="${label}" ${active === view ? 'aria-current="page"' : ""} ${busy ? "disabled" : ""}>${icon(ic, 19)}${extra}</button>`;
  const sections = !nav ? "" : `
    <button class="nav" data-act="open-dist" aria-label="Output folder" title="Output folder">${icon("folder", 19)}</button>
    ${item("key", "key", debug ? "Signing: debug key" : "Signing: release key", debug ? '<span class="dot"></span>' : "")}
    ${item("settings", "sliders", "Settings")}
    <span class="sep"></span>`;
  return `<div class="dock">${sections}${buttons}</div>`;
}

function render() {
  applyTheme();
  const app = $("#app");
  const d = S.data;
  if (!d) return;
  if (S.build && !S.build.finished && S.view !== "build") S.view = "build";
  const views = { setup: viewSetup, apps: viewApps, edit: viewEdit, build: viewBuild, key: viewKey, settings: viewSettings };
  // Redrawing the same screen must not jump: keep the scroll position and the focused button.
  const same = render.last === S.view;
  const tops = same ? [...app.querySelectorAll(".scroll")].map((el) => el.scrollTop) : [];
  const focused = same && app.contains(document.activeElement) ? { ...document.activeElement.dataset } : null;
  app.innerHTML = views[S.view]();
  render.last = S.view;
  app.querySelectorAll(".scroll").forEach((el, i) => { if (tops[i]) el.scrollTop = tops[i]; });
  if (focused?.act) {
    [...app.querySelectorAll(`[data-act="${focused.act}"]`)]
      .find((el) => Object.entries(focused).every(([k, v]) => el.dataset[k] === v))?.focus({ preventScroll: true });
  }
  if (S.view === "edit") updateEdit();
}

async function reload() {
  S.data = await api("get_state");
  if (S.number == null) S.number = S.data.nextBuild;
  if (!S.data.env.ok && S.view === "apps") S.view = "setup";
  render();
}

//========== SETUP ==========

function viewSetup() {
  const env = S.data.env;
  const full = env.mode === "full";
  const row = (ok, title, detail) => `<div class="row well"><span class="mark ${ok ? "ok" : "bad"}">${glyph(ok ? "check" : "x", 15)}</span>
      <span class="grow col"><b>${title}</b><span class="soft small cut" title="${esc(detail)}">${esc(detail)}</span></span></div>`;
  const s = S.setup;
  const busy = s && !s.error && !s.done;
  const percent = Math.round(s?.percent || 0);
  return `<section class="sheet scroll" style="margin-top:10px;padding:22px;gap:16px">
      <div class="line" style="gap:16px;flex-shrink:0">
        <span class="mark hero ${env.ok ? "ok" : "warn"}">${icon(env.ok ? "check" : "alert", 36)}</span>
        <div class="grow"><h2>${env.ok ? "All set" : "A few tools are missing"}</h2>
        <p class="soft">${env.ok ? "Everything needed for building is installed."
          : full ? "Full builds need Java 17+ and the Android SDK. The builder can install both for you (about 1 GB, once)."
          : "Building needs Java 17+. The builder can install it for you (about 190 MB, once)."}</p></div>
      </div>
      <div class="col" style="gap:8px;flex-shrink:0">
        ${row(true, "Python", "Found: " + env.python)}
        ${row(!!env.java, "Java 17 or newer", env.java || "Not found in tools, JAVA_HOME, PATH or Android Studio")}
        ${!full ? "" : row(!!env.sdk, "Android SDK", env.sdk || "Not found in tools, local.properties, ANDROID_HOME or Android Studio")}
      </div>
      ${s?.error ? note("bad", "Setup failed: " + esc(s.error)) : ""}
      ${busy ? `<div class="col" style="gap:7px;flex-shrink:0"><div class="line"><b class="grow">${esc(s.label || "Starting…")}</b><span class="soft">${percent}%</span></div>
        <div class="track" role="progressbar" aria-valuenow="${percent}" aria-valuemin="0" aria-valuemax="100"><span style="width:${percent}%"></span></div></div>` : ""}
    </section>
    ${dock(`<span class="grow"></span>
      ${env.ok ? `<button class="btn pri" data-act="nav" data-view="apps">Continue</button>`
        : `<button class="btn bare" data-act="check-env" ${busy ? "disabled" : ""}>Check again</button>
           <button class="btn pri" data-act="install-tools" ${busy ? "disabled" : ""}>Install for me</button>`}`)}`;
}

//========== APPS ==========

/** The grid of app icons; button(app) gives each one its attributes, ring and badge. */
function iconGrid(apps, button, extra = "") {
  return `<div class="icons scroll">${apps.map((a) => {
    const b = button(a);
    return `<button class="app${b.faded ? " faded" : ""}" ${b.attrs} title="${esc(a.appName)} · ${esc(a.folder)} · v${esc(a.versionName)}">
        <span class="ring" style="background:${b.ring || "transparent"}">${tile(a)}${b.badge || ""}</span><b>${esc(labelOf(a))}</b></button>`;
  }).join("")}${extra}</div>`;
}

function viewApps() {
  const d = S.data;
  const q = S.query.toLowerCase();
  const apps = d.apps.filter((a) => !q || a.appName.toLowerCase().includes(q) || a.folder.toLowerCase().includes(q));
  const n = S.selected.size;
  const none = d.apps.length === 0;
  const head = S.editing
    ? `<div class="head"><h1 class="grow">Choose an app to edit</h1><button class="btn sm on" data-act="edit-mode">Done</button></div>`
    : `<div class="head">
        <label class="search">${icon("search", 16)}<input id="search" data-bind="search" placeholder="Search apps" value="${esc(S.query)}" aria-label="Search apps"></label>
        <button class="btn sm ic" data-act="edit-mode" aria-label="Edit an app" title="Edit an app" ${none ? "disabled" : ""}>${icon("edit", 16)}</button>
        ${n && n === d.apps.length ? `<button class="btn sm" data-act="clear">Clear</button>` : `<button class="btn sm" data-act="select-all" ${none ? "disabled" : ""}>Select all</button>`}
      </div>`;
  const add = S.editing || q ? "" : `<button class="app" data-act="add"><span class="ring"><span class="newtile">${icon("plus", 22)}</span></span><b>Add app</b></button>`;
  const body = none
    ? `<div class="empty">
        <button class="newtile" style="width:84px;height:84px;border-radius:26px" data-act="add" aria-label="Add app">${icon("plus", 34)}</button>
        <h1 style="padding-top:8px">Add your first app</h1><p class="soft">It needs a name, a website URL and a square icon.</p></div>`
    : !apps.length ? `<div class="empty"><p class="soft">No app matches this search.</p></div>`
    : iconGrid(apps, (a) => {
      if (S.editing) return { attrs: `data-act="edit" data-folder="${esc(a.folder)}"`, badge: badge("edit", "var(--ink)", "var(--ground)") };
      const on = S.selected.has(a.folder);
      return { attrs: `data-act="toggle" data-folder="${esc(a.folder)}" aria-pressed="${on}"`, ring: on && "var(--pri)", badge: on && badge("check", "var(--pri)", "var(--on-pri)") };
    }, add);
  return `${head}${body}${dock(`
    <label class="grow line" style="gap:8px;white-space:nowrap" title="Last local build: ${d.lastBuild || "none"}">Build number
      <input class="in number" id="number" data-bind="number" value="${esc(S.number)}" inputmode="numeric"></label>
    <button class="btn pri" data-act="plan" ${n && !S.editing ? "" : "disabled"}>${n ? "Build " + countOf(n) : "Build"}</button>`)}`;
}

//========== EDIT ==========

function startEdit(folder) {
  const a = folder ? S.data.apps.find((x) => x.folder === folder) : null;
  S.edit = {
    old: folder || null,
    form: a ? { ...a } : { appName: "", appUrl: "https://", folder: "", applicationId: "", versionName: "1.0.0", iconBackground: "#FFFFFF", pullToRefresh: true },
    original: a,
    icon: null,
    text: null, // the text icon being made in the open panel
    json: false,
    appIdLocked: !!a,
    touched: { folder: !!a, applicationId: !!a },
  };
  S.editing = false;
  S.view = "edit";
  render();
}

function viewEdit() {
  const e = S.edit, f = e.form;
  const swatches = ["#FFFFFF", "#E0E0FF", "#B3F1C6", "#FFDDB4", "#FFD8E8", "#1B1B21"]
    .map((c) => `<button class="swatch${c.toLowerCase() === f.iconBackground.toLowerCase() ? " on" : ""}" style="background:${c}" data-act="swatch" data-color="${c}" aria-label="${c}"></button>`).join("");
  const bumps = !e.original ? "" : `<div class="line" style="gap:3px;flex-shrink:0">${[2, 1, 0].map((p) => {
    const v = bump(e.original.versionName, p);
    return `<button class="btn xs tall" style="padding:0 5px;font-size:11px" data-act="bump" data-version="${v}" title="Set the version to ${v}">${v}</button>`;
  }).join("")}</div>`;
  return `<div class="head">${backButton("Close without saving")}
      <h1 class="grow cut">${e.original ? "Edit " + esc(e.original.appName) : "Add app"}</h1>
      <button class="btn sm mono" data-act="json">${e.json ? "Form" : "config.json"}</button>
    </div>
    <section class="sheet scroll" ${e.json ? "" : "hidden"}><pre class="mono" id="preview-json" style="line-height:20px"></pre></section>
    <section class="sheet scroll" style="flex-direction:row;gap:18px;padding:16px 18px" ${e.json ? "hidden" : ""}>
      <div class="col" style="width:100px;flex-shrink:0;align-items:center;gap:8px">
        <button class="icon-pick" id="preview-icon" data-act="change-icon" aria-label="Change the icon"></button>
        <b class="cut" id="preview-name" style="max-width:100px;font-size:12px;font-weight:700"></b>
        <div class="line" style="gap:4px">
          <button class="btn xs" id="icon-image" style="padding:0 8px" data-act="pick-icon" title="Use an image: square PNG, 1024 × 1024 recommended">Image</button>
          <button class="btn xs" id="icon-text" style="padding:0 10px" data-act="text-icon" title="Make an icon from your own text">Text</button>
        </div>
        <div class="field" style="align-items:center;gap:6px;padding-top:4px" id="f-iconBackground">
          <span class="cap">Background</span>
          <div style="display:grid;grid-template-columns:repeat(3,26px);gap:6px">${swatches}</div>
          <input class="in mono" id="iconBackground" data-bind="iconBackground" value="${esc(f.iconBackground)}" aria-label="Icon background color" style="width:90px;height:30px;padding:0;text-align:center">
        </div>
      </div>
      <div class="grow col" style="gap:9px">
        <div id="edit-error"></div>
        ${field({ id: "appName", label: "App name", value: f.appName, placeholder: "Shown below the icon" })}
        ${field({ id: "appUrl", label: "Website URL", value: f.appUrl, title: "The page the app opens." })}
        <div class="line" style="gap:8px;align-items:flex-end">
          ${field({ id: "folder", label: "Folder", value: f.folder, title: "Filled in from the app name.", style: "flex:1 1 0" })}
          ${field({ id: "versionName", label: "Version", value: f.versionName, style: "width:78px;flex-shrink:0" })}
          ${bumps}
        </div>
        ${field({ id: "applicationId", label: "Application ID", value: f.applicationId, locked: e.appIdLocked,
          title: e.appIdLocked ? "Locked: changing it makes phones treat this as a different app." : "Unique. Do not change it after the app is released.",
          extra: e.appIdLocked ? `<button class="btn xs tall" data-act="unlock-id">Unlock</button>` : "" })}
        <label class="check" style="padding-top:3px" title="Swipe down at the top of the page to reload"><input type="checkbox" data-bind="pullToRefresh" ${f.pullToRefresh ? "checked" : ""}>Pull to refresh</label>
      </div>
    </section>
    ${dock(`${e.original ? `<button class="btn badtext" style="padding:0 14px" data-act="ask-delete">Delete app…</button>` : ""}
      <span class="grow"></span>
      <button class="btn bare" data-act="nav" data-view="apps">Cancel</button>
      <button class="btn pri" style="width:110px" data-act="save" id="save-btn">Save</button>`, { nav: false })}`;
}

function bump(version, part) {
  const p = version.split(".").map((x) => parseInt(x, 10) || 0);
  while (p.length < 3) p.push(0);
  p[part] += 1;
  for (let i = part + 1; i < p.length; i++) p[i] = 0;
  return p.join(".");
}

/** Validation and preview, updated on every keystroke without redrawing the inputs. */
function updateEdit() {
  const e = S.edit, f = e.form;
  if (!e.touched.folder) f.folder = slug(f.appName);
  if (!e.touched.applicationId) f.applicationId = suggestId(f.appName);
  for (const id of ["folder", "applicationId"]) {
    const input = document.getElementById(id);
    if (input && document.activeElement !== input) input.value = f[id];
  }
  const others = S.data.apps.filter((a) => a.folder !== e.old);
  const owner = others.find((a) => a.applicationId === f.applicationId);
  const errors = {
    appName: f.appName.trim() ? null : "Enter a name",
    appUrl: RE.url.test(f.appUrl) ? null : "Start with http:// or https://",
    folder: !RE.folder.test(f.folder) ? "Letters, digits, - _ ." : others.some((a) => a.folder === f.folder) ? "Already used" : null,
    versionName: RE.version.test(f.versionName) ? null : "Invalid",
    applicationId: !RE.appId.test(f.applicationId) ? "Use the form com.company.app" : owner ? `Already used by ${owner.appName}` : null,
    iconBackground: RE.color.test(f.iconBackground) ? null : "Use #RRGGBB",
  };
  // Fields of a new app that were not filled in yet are not shown as errors.
  const blank = { appName: !f.appName, appUrl: !e.original && f.appUrl === "https://", folder: !f.folder && !e.touched.folder };
  for (const [id, err] of Object.entries(errors)) {
    const shown = err && !blank[id] ? err : "";
    document.getElementById("f-" + id)?.classList.toggle("error", !!shown);
    const help = document.getElementById("h-" + id);
    if (help) { help.textContent = shown; help.title = shown; }
  }
  const iconUrl = e.icon?.dataUrl || e.original?.icon;
  if ($("#preview-icon")) {
    $("#preview-icon").innerHTML = iconUrl || e.original
      ? tile({ ...f, icon: iconUrl }, 78)
      : `<span class="newtile">${icon("image", 30)}</span>`;
  }
  $("#icon-image")?.classList.toggle("on", !!iconUrl && !f.iconText);
  $("#icon-text")?.classList.toggle("on", !!iconUrl && !!f.iconText);
  if ($("#preview-name")) $("#preview-name").textContent = f.appName || "App name";
  const json = { appName: f.appName, appUrl: f.appUrl, applicationId: f.applicationId, versionName: f.versionName, iconBackground: f.iconBackground, pullToRefresh: f.pullToRefresh, ...(f.iconText ? { iconText: f.iconText } : {}) };
  if ($("#preview-json")) $("#preview-json").textContent = `apps/${f.folder}/config.json\n\n` + JSON.stringify(json, null, 2);
  const valid = Object.values(errors).every((x) => !x) && (e.old || e.icon);
  if ($("#save-btn")) $("#save-btn").disabled = !valid;
}

//========== TEXT ICON ==========
// icon.png drawn from the user's own text. Transparent, so the icon background
// color stays a separate setting. The text's settings are kept in config.json
// ("iconText") so that it can be changed later.

const APP_FONT = "Nunito Sans";
const TEXT_COLORS = ["#FFFFFF", "#1C1F4A", "#3B41A5", "#1F6B43", "#A8231B", "#8A4510"];
const BACK_COLORS = ["#FFFFFF", "#E0E0FF", "#B3F1C6", "#FFDDB4", "#3B41A5", "#1B1B21"];

// Android shows 72 of the 108 dp of an adaptive icon, and the build insets icon.png
// by 20% (64.8 dp): it fills 90% of the shown part. Launchers never cut into the
// middle 66 dp circle, so text at 100% just fits into that circle.
const SAFE_CIRCLE = 66 / 64.8;

/** Draws the text into a square canvas, centered by its visible shape. */
function drawTextIcon(canvas, t) {
  const side = canvas.width;
  const c = canvas.getContext("2d");
  c.clearRect(0, 0, side, side);
  const lines = t.text.trim().split("\n").map((l) => l.trim());
  const setFont = (px) => { c.font = `${t.italic ? "italic " : ""}${t.bold ? 700 : 400} ${px}px "${t.font.replace(/["\\]/g, "")}", "${APP_FONT}", sans-serif`; };
  setFont(100);
  const m = lines.map((l) => c.measureText(l));
  const gap = 110; // line distance at 100px
  const width = Math.max(...m.map((x) => x.actualBoundingBoxLeft + x.actualBoundingBoxRight));
  const ascent = m[0].actualBoundingBoxAscent;
  const height = ascent + m[m.length - 1].actualBoundingBoxDescent + gap * (lines.length - 1);
  if (!(width > 0 && height > 0)) return;
  const scale = Math.min(side / width, side / height, (side * SAFE_CIRCLE) / Math.hypot(width, height)) * (t.size / 100);
  setFont(100 * scale);
  c.fillStyle = t.color;
  lines.forEach((l, i) => c.fillText(l,
    side / 2 - ((m[i].actualBoundingBoxRight - m[i].actualBoundingBoxLeft) / 2) * scale,
    side / 2 + (ascent - height / 2 + gap * i) * scale));
}

async function openTextIcon() {
  const e = S.edit, f = e.form;
  if (!S.fonts) S.fonts = (await api("list_fonts")) || [];
  const color = RE.color.test(f.iconBackground) ? f.iconBackground.toUpperCase() : "#FFFFFF";
  e.text = { text: initials(f.appName).replace("?", ""), font: APP_FONT, bold: true, italic: false, color: inkOn(color), size: 80, ...f.iconText, background: color };
  const t = e.text;
  const fonts = [...new Set([APP_FONT, t.font, ...S.fonts])];
  await document.fonts.load(`700 20px "${APP_FONT}"`);
  const toggle = (key, label, style) => `<button class="btn xs tall ic" style="${style}" data-act="text-toggle" data-key="${key}" aria-label="${label}" title="${label}">${label[0]}</button>`;
  const colors = (key, label, list) => `<div class="field"><span class="cap">${label}</span><div class="line">
      ${list.map((v) => `<button class="swatch" style="background:${v}" data-act="text-color" data-key="${key}" data-color="${v}" aria-label="${label} ${v}"></button>`).join("")}
      <input type="color" id="t-${key}-any" data-bind="t-${key}" aria-label="${label}, any color" title="Any color">
      <input class="in mono" id="t-${key}" data-bind="t-${key}" aria-label="${label} code" style="height:28px;padding:0 4px;text-align:center" maxlength="7" spellcheck="false"></div></div>`;
  dialog("Text icon", `
    <h2>Text icon</h2>
    <div class="body scroll" style="flex-direction:row;gap:16px">
      <div class="col" style="width:112px;flex-shrink:0;align-items:center;gap:8px">
        <span class="mask" style="width:108px;height:108px;border-radius:34px"><canvas width="432" height="432"></canvas></span>
        <b class="cut" style="max-width:112px;font-size:12px;font-weight:700">${esc(f.appName || "App name")}</b>
        <div class="line" style="gap:10px">
          <span class="mask" style="width:50px;height:50px;border-radius:50%"><canvas width="200" height="200"></canvas></span>
          <span class="mask" style="width:50px;height:50px;border-radius:10px"><canvas width="200" height="200"></canvas></span>
        </div>
        <span class="soft small" style="text-align:center">As on phones: each one uses its own shape.</span>
      </div>
      <div class="grow col" style="gap:8px;padding:1px">
        <div class="field"><label for="t-text">Text</label><textarea class="in" id="t-text" data-bind="t-text" rows="2" maxlength="40" spellcheck="false" placeholder="Enter starts a new line">${esc(t.text)}</textarea></div>
        <div class="field"><label for="t-font">Font</label><div class="line">
          <select class="in" id="t-font" data-bind="t-font">${fonts.map((n) => `<option style="font-family:'${esc(n)}'" ${n === t.font ? "selected" : ""}>${esc(n)}</option>`).join("")}</select>
          ${toggle("bold", "Bold", "font-weight:800")}${toggle("italic", "Italic", "font-style:italic")}</div></div>
        <div class="field"><label for="t-size">Size<span id="t-size-value"></span></label><input type="range" id="t-size" data-bind="t-size" min="20" max="100" value="${t.size}"></div>
        ${colors("color", "Text color", TEXT_COLORS)}
        ${colors("background", "Background", BACK_COLORS)}
      </div>
    </div>
    <div class="actions"><button class="btn bare" data-act="close-dialog">Cancel</button>
      <button class="btn pri" id="t-use" data-act="use-text-icon">Use this icon</button></div>`);
  updateTextIcon();
  $("#t-text").focus();
}

/** Redraws the previews of the open panel without redrawing its inputs. */
function updateTextIcon() {
  const t = S.edit.text;
  document.querySelectorAll(".mask").forEach((el) => {
    el.style.background = t.background;
    drawTextIcon(el.firstElementChild, t);
  });
  for (const key of ["color", "background"]) {
    const code = $("#t-" + key);
    if (document.activeElement !== code) code.value = t[key];
    code.classList.toggle("wrong", !RE.color.test(code.value));
    $(`#t-${key}-any`).value = t[key].toLowerCase();
  }
  document.querySelectorAll('[data-act="text-color"]').forEach((el) => el.classList.toggle("on", el.dataset.color === t[el.dataset.key].toUpperCase()));
  document.querySelectorAll('[data-act="text-toggle"]').forEach((el) => { el.classList.toggle("on", t[el.dataset.key]); el.setAttribute("aria-pressed", t[el.dataset.key]); });
  $("#t-size-value").textContent = t.size + "%";
  $("#t-use").disabled = !t.text.trim();
}

/** An input of the panel changed; key is its data-bind without "t-". */
function textIconInput(key, value) {
  const t = S.edit.text;
  if (key === "size") t.size = Number(value);
  else if (key === "color" || key === "background") { if (RE.color.test(value)) t[key] = value.toUpperCase(); }
  else t[key] = value;
  updateTextIcon();
}

function useTextIcon() {
  const e = S.edit;
  const { background, ...settings } = e.text;
  const canvas = document.createElement("canvas");
  canvas.width = canvas.height = 1024;
  drawTextIcon(canvas, settings);
  e.icon = { dataUrl: canvas.toDataURL("image/png") };
  e.form.iconText = { ...settings, text: settings.text.trim() };
  e.form.iconBackground = background;
  closeDialog();
  render();
}

//========== BUILD ==========

async function showPlan() {
  const folders = [...S.selected];
  const number = parseInt(S.number, 10);
  if (!(number > 0)) return snackbar("The build number must be a whole number, starting at 1.");
  const plan = await api("plan", folders, number);
  const apps = folders.map(appOf);
  const fact = (name, value, mono = false) => `<dt>${name}</dt><dd ${mono ? 'class="mono"' : ""} title="${esc(value)}">${esc(value)}</dd>`;
  dialog("Start the build?", `
    <div class="line" style="gap:8px;flex-shrink:0"><div class="grow"><h2>Start the build?</h2>
      <p class="soft">${countOf(folders.length)}, ${plan.mode === "fast" ? "a few seconds" : "about a minute"} each.</p></div>
      ${apps.slice(0, 5).map((a) => tile(a, 32)).join("")}${apps.length > 5 ? `<b>+${apps.length - 5}</b>` : ""}</div>
    <div class="body scroll">
      <dl class="facts">
        ${fact("Apps", apps.map(labelOf).join(", "))}
        ${fact("Build number", number)}
        ${fact("Output", plan.output, true)}
        ${fact("Signing", plan.signing)}
        ${fact("Method", plan.mode === "fast" ? "Fast (ready-made template)" : "Full (Gradle)")}
        ${fact("Java", plan.java)}
        ${plan.mode === "full" ? fact("SDK", plan.sdk, true) : ""}
      </dl>
      ${plan.warnings.map((w) => note("warn", esc(w))).join("")}
    </div>
    <div class="actions"><button class="btn bare" data-act="close-dialog">Cancel</button>
      <button class="btn pri" data-act="start-build">Start build</button></div>`);
}

function startBuild() {
  closeDialog();
  const folders = [...S.selected];
  const number = parseInt(S.number, 10);
  S.build = {
    number,
    steps: S.data.env.steps,
    started: Date.now(),
    apps: folders.map((f) => ({ folder: f, name: labelOf(appOf(f)), status: "waiting", steps: [], line: "" })),
    details: false,
    finished: null,
  };
  S.query = "";
  S.view = "build";
  render();
  api("start_build", folders, number);
}

function viewBuild() {
  const b = S.build;
  if (!b) return viewApps();
  if (b.finished) return viewResults();
  const done = b.apps.filter((a) => !["waiting", "running"].includes(a.status)).length;
  const cur = b.apps.find((a) => a.status === "running");
  // Share of the build steps seen so far in the current app.
  const share = cur ? cur.steps.length / (b.steps.length + 1) : 0;
  const step = cur?.steps[cur.steps.length - 1] || (cur || !done ? "Starting…" : "Finishing…");
  return `<div class="head"><h1>Build ${b.number}</h1>
      <span class="grow sub"><span id="elapsed">${elapsed(b.started)}</span> elapsed</span>
      <button class="btn sm" data-act="details">${b.details ? "Show icons" : "Details"}</button></div>
    ${b.details ? buildDetails(b, cur, share, step) : buildIcons(b, share)}
    ${dock(`<span class="grow col"><b class="cut">Building ${Math.min(done + 1, b.apps.length)} of ${b.apps.length}</b>
        <span class="soft small cut">${cur ? esc(cur.name) + " · " : ""}${esc(step)}</span></span>
      <button class="btn" data-act="cancel-build">Cancel</button>`, { busy: true })}`;
}

/** The app icons while building: a ring fills around the current app. */
function buildIcons(b, share) {
  return iconGrid(S.data.apps, (a) => {
    const job = b.apps.find((x) => x.folder === a.folder);
    const attrs = `tabindex="-1" style="cursor:default"`;
    if (!job) return { attrs, faded: true };
    if (job.status === "ok") return { attrs, ring: "var(--ok)", badge: badge("check", "var(--ok)", "var(--on-ok)") };
    if (["failed", "cancelled"].includes(job.status)) return { attrs, ring: "var(--bad)", badge: badge("x", "var(--bad)", "var(--on-bad)") };
    return { attrs, ring: job.status === "running" ? progressRing(share) : "var(--rest)" };
  });
}

/** The steps of the current app, the queue and the latest output line. */
function buildDetails(b, cur, share, step) {
  const steps = b.steps.map((s) => {
    const i = cur ? cur.steps.indexOf(s) : -1;
    const now = i >= 0 && i === cur.steps.length - 1;
    return `<li class="${now ? "now" : i >= 0 ? "done" : "later"}"><i>${glyph("check")}</i><span class="cut">${esc(s)}</span></li>`;
  }).join("");
  const queue = b.apps.map((a) => {
    const width = a.status === "running" ? Math.round(share * 100) : a.status === "waiting" ? 0 : 100;
    const color = a.status === "ok" ? "var(--ok)" : ["failed", "cancelled"].includes(a.status) ? "var(--bad)" : "var(--pri)";
    const text = { ok: `Built in ${a.seconds?.toFixed(0)}s`, running: "Building…", failed: "Failed", cancelled: "Cancelled", waiting: "Waiting" }[a.status];
    return `<div class="line" style="gap:10px;flex-shrink:0"><b class="cut" style="width:92px;flex-shrink:0">${esc(a.name)}</b>
      <span class="track grow"><span style="width:${width}%;background:${color}"></span></span>
      <span class="soft small" style="width:76px;flex-shrink:0;text-align:right">${text}</span></div>`;
  }).join("");
  return `<section class="sheet" aria-label="Build details">
      ${cur ? `<div class="line" style="gap:18px;flex-shrink:0">
        <span style="padding:7px;flex-shrink:0;border-radius:32px;background:${progressRing(share)}">${tile(appOf(cur.folder), 82)}</span>
        <ol class="steps">${steps}</ol></div>` : `<span class="soft">${step}</span>`}
      <div class="grow col scroll" style="gap:6px;min-height:0">${queue}</div>
      <div class="log mono cut" id="log-line">${esc(cur?.line || " ")}</div>
    </section>`;
}

function elapsed(start) {
  const s = Math.floor((Date.now() - start) / 1000);
  return `${Math.floor(s / 3600)}:${String(Math.floor(s / 60) % 60).padStart(2, "0")}:${String(s % 60).padStart(2, "0")}`;
}

function viewResults() {
  const b = S.build, fin = b.finished;
  const ok = b.apps.filter((a) => a.status === "ok");
  const title = fin.cancelled ? "Build cancelled" : ok.length === b.apps.length ? (ok.length === 1 ? "Your APK is ready" : `All ${ok.length} APKs are ready`) : `${ok.length} of ${b.apps.length} APKs ready`;
  const rows = b.apps.map((a) => {
    const good = a.status === "ok", failed = a.status === "failed";
    const mark = good ? badge("check", "var(--ok)", "var(--on-ok)", "var(--sheet)")
      : failed ? badge("x", "var(--bad)", "var(--on-bad)", "var(--sheet)") : badge("x", "var(--soft)", "var(--sheet)", "var(--sheet)");
    const reason = failed ? (a.reason || []).join("\n") + ((a.hints || []).length ? "\n\n" + a.hints.join("\n") : "") : "";
    const sub = good ? esc(a.name_apk) : failed ? "Failed" : "Cancelled";
    return `<div class="col" style="flex-shrink:0;gap:6px;padding:3px 0">
      <div class="row"><span style="position:relative">${tile(appOf(a.folder), 38)}${mark}</span>
        <span class="grow col"><b class="cut">${esc(a.name)}</b><span class="soft small cut" title="${sub}">${sub}</span></span>
        ${good ? `<span class="soft small" style="white-space:nowrap">${esc(a.size)}</span><button class="btn xs" data-act="reveal" data-path="${esc(a.apk)}" aria-label="Show in folder" title="Show in folder">${icon("folder", 16)}</button>` : ""}
        ${failed ? `<button class="btn xs bad" data-act="retry" data-folder="${esc(a.folder)}">Retry</button>` : ""}</div>
      ${reason ? `<pre class="note bad mono scroll">${esc(reason)}</pre>` : ""}</div>`;
  }).join("");
  return `<div class="head"><h1 style="flex-shrink:0">${title}</h1><span class="grow sub cut">Build ${b.number} · ${Math.round(fin.seconds)}s</span>
      <button class="btn sm" data-act="reveal" data-path="${esc(fin.log)}" title="${esc(fin.log)}">Open log</button></div>
    <section class="sheet scroll" aria-label="Results" style="padding:8px 12px 8px 16px;gap:2px">${rows}</section>
    ${dock(`<span class="grow"></span><button class="btn" data-act="build-more">Build more</button>
      <button class="btn ok" data-act="open-dist">Open folder</button>`)}`;
}

//========== SIGNING KEY ==========

function viewKey() {
  const k = S.data.key;
  const release = k.status === "release";
  if (release && !S.keyReplace) return viewReleaseKey(k);
  const existing = S.keyTab === "existing";
  const browse = (act) => `<button class="btn xs tall" data-act="${act}">Browse…</button>`;
  const form = existing ? `<section class="sheet scroll">
      ${note("warn", release ? `The release key ${esc(k.alias)} stays in use until you choose another one here.`
        : "No release key yet. APKs are signed with this computer's debug key, so they can't update apps installed from another computer or from GitHub.")}
      ${keyField("k-path", "Keystore file (.jks, .keystore, .p12)", { attrs: 'placeholder="Choose a file"', extra: browse("pick-keystore"), style: "" })}
      <div class="line" style="gap:8px">${keyField("k-store", "Keystore password", { attrs: 'type="password"' })}${keyField("k-keypass", "Key password (if different)", { attrs: 'type="password"' })}</div>
      ${keyField("k-alias-in", "Key alias (empty: the first key)", { style: "" })}
    </section>` : `<section class="sheet scroll" style="gap:7px;padding:14px 16px">
      <div class="line" style="gap:8px">${keyField("c-name", "Your name or company", { style: "flex:5 1 0" })}${keyField("c-org", "Organization (optional)", { style: "flex:5 1 0" })}${keyField("c-country", "Country", { attrs: 'maxlength="2" placeholder="ID"', style: "width:56px;flex-shrink:0" })}</div>
      <div class="line" style="gap:8px">${keyField("c-alias", "Key alias", { attrs: 'value="upload"' })}
        <div class="field" style="flex:1 1 0"><label for="c-years">Valid for</label>
          <select class="in" id="c-years">${[25, 27, 30, 40, 50].map((y) => `<option value="${y}" ${y === 27 ? "selected" : ""}>${y} years</option>`).join("")}</select></div></div>
      <div class="line" style="gap:8px;align-items:flex-end">${keyField("c-pass", "Password (6 or more)", { attrs: 'type="password" title="Write it down: you need it to restore a backup."' })}${keyField("c-pass2", "Confirm password", { attrs: 'type="password"' })}
        <button class="btn xs tall" data-act="gen-pass">Generate</button></div>
      ${keyField("c-path", "Save keystore to", { extra: browse("pick-save-keystore"), style: "" })}
      ${note("warn", "Back up the keystore file and its password. If either is lost, phones must uninstall the apps before the next update.")}
    </section>`;
  return `<div class="head">${backButton("Back to apps")}<h1 class="grow cut">Signing key</h1>
      ${segment("key-tab", "tab", [["existing", "Use existing"], ["create", "Create new"]], S.keyTab)}</div>
    ${form}
    ${dock(`<span class="grow"></span>${release ? `<button class="btn bare" data-act="key-replace">Cancel</button>` : ""}
      ${existing ? `<button class="btn pri" data-act="key-import">Use this key</button>` : `<button class="btn pri" data-act="key-create">Create key</button>`}`, { active: "key" })}`;
}

function viewReleaseKey(k) {
  return `<div class="head">${backButton("Back to apps")}<h1 class="grow">Signing key</h1><button class="btn sm" data-act="key-replace">Replace key</button></div>
    <section class="sheet scroll" style="gap:16px;padding:22px">
      <div class="line" style="gap:16px;flex-shrink:0"><span class="mark hero ${k.problem ? "bad" : "ok"}">${icon(k.problem ? "alert" : "key", 36)}</span>
        <div class="grow"><h2>Release key: ${esc(k.alias)}</h2><p class="soft">${k.problem ? esc(k.problem) : "One key for every app, so phones accept each new APK as an update."}</p></div></div>
      <dl class="facts wrap" style="row-gap:12px">
        ${k.problem ? "" : `<dt>Valid until</dt><dd>${esc(k.validUntil || "?")}</dd>`}
        <dt>File</dt><dd class="mono">${esc(k.path)}</dd>
        ${k.fingerprint ? `<dt>SHA-256</dt><dd class="mono">${esc(k.fingerprint)}</dd>` : ""}
      </dl>
    </section>
    ${dock(`<span class="grow"></span><button class="btn badtext" style="padding:0 10px" data-act="remove-key">Stop using</button>
      <button class="btn pri" data-act="show-secrets">GitHub secrets</button>`, { active: "key" })}`;
}

async function showSecrets() {
  const s = await api("key_secrets");
  if (!s) return;
  S.secrets = s;
  const rows = Object.entries(s).map(([k, v]) => `<div class="row well" style="padding:0 6px 0 14px;border-radius:14px"><b class="mono" style="flex-shrink:0;font-weight:600">${k}</b>
    <span class="grow soft mono cut" style="text-align:right">${k.includes("PASSWORD") ? "••••••••" : esc(v.slice(0, 60))}</span>
    <button class="btn xs" style="background:var(--sheet)" data-act="copy-secret" data-name="${k}">Copy</button></div>`).join("");
  dialog("GitHub secrets", `<div><h2>GitHub secrets</h2>
    <p class="soft">Add these in your repository under Settings, Secrets and variables, Actions, so builds on GitHub use the same key.</p></div>
    <div class="body scroll" style="gap:6px">${rows}</div><div class="actions"><button class="btn pri" data-act="close-dialog">Done</button></div>`);
}

//========== SETTINGS ==========

function viewSettings() {
  const theme = S.data.settings.theme || "system";
  const { env } = S.data;
  const help = !env.fastAvailable ? "Fast builds need the template. Make it with: python tool/build_apk.py --update-template"
    : env.mode === "fast" ? "Fills in a ready-made app and takes a few seconds. Pick Full when you changed the code in the app folder."
    : "Compiles the code in the app folder with Gradle: pick it when you changed that code. It needs the Android SDK.";
  const tools = env.mode === "full" ? env.sdk || "Android SDK not found" : "Tools for building";
  const row = (title, sub, button) => `<div class="row"><span class="grow col"><b class="cut">${esc(title)}</b><span class="soft small cut" title="${esc(sub)}">${esc(sub)}</span></span>${button}</div>`;
  return `<div class="head">${backButton("Back to apps")}<h1 class="grow">Settings</h1></div>
    <section class="sheet scroll" style="gap:8px;padding:14px 20px">
      <div class="row"><b class="grow">Theme</b>${segment("theme", "theme", [["system", "System"], ["light", "Light"], ["dark", "Dark"]], theme)}</div>
      <div class="row"><b class="grow">Build method</b>${segment("build-mode", "mode", [["fast", "Fast", !env.fastAvailable], ["full", "Full"]], env.mode)}</div>
      <p class="soft small" style="padding-bottom:6px;flex-shrink:0">${help}</p>
      ${row("Project folder", S.data.workspace, `<button class="btn sm" data-act="reveal" data-path="${esc(S.data.workspace)}">Open</button>`)}
      ${row(env.java || "Java not found", tools, `<button class="btn sm" data-act="nav" data-view="setup">Setup</button>`)}
    </section>
    ${dock(`<span class="grow soft small cut" style="text-align:right;padding-right:10px">WebView APK Builder ${esc(S.data.version)}</span>`, { active: "settings" })}`;
}

//========== DIALOGS ==========

function dialog(label, html) {
  $("#dialog-root").innerHTML = `<div class="scrim" data-act="scrim"><div class="up" role="dialog" aria-modal="true" aria-label="${esc(label)}">${html}</div></div>`;
}
function closeDialog() { $("#dialog-root").innerHTML = ""; }

function askDelete() {
  const e = S.edit;
  dialog("Delete app", `
    <div class="line" style="gap:14px"><span class="mark" style="width:48px;height:48px;border-radius:16px;background:var(--bad-bg);color:var(--bad-ink)">${icon("trash", 24)}</span>
      <div class="grow"><h2>Delete ${esc(e.original.appName)}?</h2>
      <p class="soft">The folder goes to the Recycle Bin, so you can restore it. Phones that already have the app keep it.</p></div></div>
    <label class="check"><input type="checkbox" id="del-apks">Also delete its APKs in the output folder</label>
    <div class="field"><label for="del-confirm">Type ${esc(e.old)} to confirm</label><input class="in" id="del-confirm" data-bind="del-confirm" autocomplete="off" spellcheck="false"></div>
    <div class="actions"><button class="btn bare" data-act="close-dialog">Cancel</button>
      <button class="btn bad" id="del-btn" data-act="delete" disabled>Delete app</button></div>`);
}

//========== ACTIONS ==========

const actions = {
  nav: (el) => { S.view = el.dataset.view; S.editing = false; S.keyReplace = false; if (S.view === "apps") S.edit = null; render(); },
  "open-dist": () => api("open_dist"),
  reveal: (el) => api("open_path", el.dataset.path),
  toggle: (el) => {
    const f = el.dataset.folder;
    S.selected.has(f) ? S.selected.delete(f) : S.selected.add(f);
    render();
  },
  "edit-mode": () => { S.editing = !S.editing; S.query = ""; render(); },
  edit: (el) => startEdit(el.dataset.folder),
  json: () => { S.edit.json = !S.edit.json; render(); },
  details: () => { S.build.details = !S.build.details; render(); },
  add: () => startEdit(null),
  "select-all": () => { S.data.apps.forEach((a) => S.selected.add(a.folder)); render(); },
  clear: () => { S.selected.clear(); render(); },
  plan: () => showPlan(),
  "start-build": () => startBuild(),
  "cancel-build": () => api("cancel_build"),
  "build-more": () => { S.build = null; S.view = "apps"; reload(); },
  retry: (el) => { S.selected = new Set([el.dataset.folder]); S.build = null; S.view = "apps"; render(); showPlan(); },
  "close-dialog": () => closeDialog(),
  scrim: (el, ev) => { if (ev.target === el) closeDialog(); },
  "check-env": async () => { S.setup = null; await reload(); },
  "install-tools": () => { S.setup = { label: "Starting…", percent: 0 }; render(); api("install_tools"); },
  swatch: (el) => { S.edit.form.iconBackground = el.dataset.color; render(); },
  bump: (el) => { S.edit.form.versionName = el.dataset.version; render(); },
  "unlock-id": () => { S.edit.appIdLocked = false; render(); },
  "pick-icon": async () => { const r = await api("pick_icon"); if (r) { S.edit.icon = r; S.edit.form.iconText = null; updateEdit(); } },
  "change-icon": () => actions[S.edit.form.iconText ? "text-icon" : "pick-icon"](),
  "text-icon": () => openTextIcon(),
  "text-toggle": (el) => { S.edit.text[el.dataset.key] = !S.edit.text[el.dataset.key]; updateTextIcon(); },
  "text-color": (el) => textIconInput(el.dataset.key, el.dataset.color),
  "use-text-icon": () => useTextIcon(),
  save: async () => {
    const e = S.edit;
    const err = await api("save_app", e.form, e.old, e.icon?.path || null, e.icon && !e.icon.path ? e.icon.dataUrl : null);
    if (err) { $("#edit-error").innerHTML = note("bad", esc(err)); return; }
    snackbar(`${e.form.appName} saved`);
    S.view = "apps"; S.edit = null; reload();
  },
  "ask-delete": () => askDelete(),
  delete: async () => {
    const e = S.edit;
    await api("delete_app", e.old, $("#del-apks").checked);
    closeDialog();
    S.selected.delete(e.old);
    snackbar(`${e.original.appName} moved to the Recycle Bin`);
    S.view = "apps"; S.edit = null; reload();
  },
  "key-replace": () => { S.keyReplace = !S.keyReplace; render(); },
  "key-tab": (el) => { S.keyTab = el.dataset.tab; render(); },
  "pick-keystore": async () => { const p = await api("pick_keystore"); if (p) $("#k-path").value = p; },
  "pick-save-keystore": async () => { const p = await api("pick_save_keystore"); if (p) $("#c-path").value = p; },
  "gen-pass": () => {
    // 20 characters from a 56-symbol set (no look-alikes): about 116 bits of randomness.
    const chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    const bytes = crypto.getRandomValues(new Uint32Array(20));
    const pass = Array.from(bytes, (b) => chars[b % chars.length]).join("");
    $("#c-pass").value = pass; $("#c-pass2").value = pass;
    $("#c-pass").type = "text";
  },
  "key-import": async () => {
    const path = $("#k-path").value.trim();
    if (!path) return snackbar("Choose a keystore file first.");
    const err = await api("key_import", { path, storePassword: $("#k-store").value, keyPassword: $("#k-keypass").value, alias: $("#k-alias-in").value });
    if (err) return snackbar(err);
    S.keyReplace = false;
    snackbar("The key is now used for every build."); reload();
  },
  "key-create": async () => {
    const o = { alias: $("#c-alias").value.trim(), password: $("#c-pass").value, name: $("#c-name").value.trim(),
      org: $("#c-org").value.trim(), country: $("#c-country").value.trim().toUpperCase(), years: $("#c-years").value, path: $("#c-path").value.trim() };
    if (!o.alias || !o.name || !o.path) return snackbar("Fill in the alias, your name and where to save the keystore.");
    if (o.password.length < 6) return snackbar("The password needs at least 6 characters.");
    if (o.password !== $("#c-pass2").value) return snackbar("The two passwords are not the same.");
    const err = await api("key_create", o);
    if (err) return snackbar(err);
    S.keyReplace = false;
    snackbar("Key created. Back up the keystore file now."); reload();
  },
  "remove-key": async () => { await api("key_remove"); reload(); },
  "show-secrets": () => showSecrets(),
  "copy-secret": async (el) => { await navigator.clipboard.writeText(S.secrets[el.dataset.name]); snackbar(`${el.dataset.name} copied`); },
  "build-mode": async (el) => {
    await api("set_setting", "buildMode", el.dataset.mode);
    await reload();
    if (!S.data.env.ok) { S.view = "setup"; S.setup = null; render(); }
  },
  theme: async (el) => { S.data.settings.theme = el.dataset.theme; await api("set_setting", "theme", el.dataset.theme); render(); },
};

document.addEventListener("click", (ev) => {
  const el = ev.target.closest("[data-act]");
  if (!el || !actions[el.dataset.act] || el.disabled) return;
  $("#snackbar").classList.remove("show"); // an old message must not cover the next screen
  actions[el.dataset.act](el, ev);
});

document.addEventListener("input", (ev) => {
  const bind = ev.target.dataset.bind;
  if (!bind) return;
  if (bind === "search") { S.query = ev.target.value; const pos = ev.target.selectionStart; render(); const s = $("#search"); s.focus(); s.setSelectionRange(pos, pos); return; }
  if (bind === "number") { S.number = ev.target.value.replace(/\D/g, ""); return; }
  if (bind === "del-confirm") { $("#del-btn").disabled = ev.target.value.trim() !== S.edit.old; return; }
  if (bind.startsWith("t-")) { textIconInput(bind.slice(2), ev.target.value); return; }
  if (S.view === "edit") {
    const f = S.edit.form;
    if (bind === "pullToRefresh") f.pullToRefresh = ev.target.checked;
    else f[bind] = bind === "appName" ? ev.target.value : ev.target.value.trim();
    if (bind === "folder" || bind === "applicationId") S.edit.touched[bind] = true;
    updateEdit();
  }
});

//========== BACKEND EVENTS ==========

window.onBackendEvent = (event, data) => {
  const b = S.build;
  const app = b && data && data.folder ? b.apps.find((a) => a.folder === data.folder) : null;
  switch (event) {
    case "build:app":
      if (!app) return;
      Object.assign(app, data);
      if (data.name) app.name_apk = data.name;
      app.name = labelOf(appOf(app.folder));
      render();
      break;
    case "build:step":
      if (app) { app.steps = data.steps; render(); }
      break;
    case "build:log":
      if (app) { app.line = data.line; const el = $("#log-line"); if (el) el.textContent = data.line; }
      break;
    case "build:finished":
      if (b) { b.finished = data; S.data.lastBuild = b.number; S.number = b.number + 1; render(); }
      break;
    case "setup:progress":
      S.setup = { ...data }; render();
      break;
    case "setup:done":
      S.setup = { label: "Done", percent: 100, done: true }; reload();
      break;
    case "setup:error":
      S.setup = { error: data }; render();
      break;
  }
};

// Keeps the elapsed time ticking while a build runs.
setInterval(() => { const el = $("#elapsed"); if (el && S.build) el.textContent = elapsed(S.build.started); }, 1000);

window.addEventListener("pywebviewready", reload);
