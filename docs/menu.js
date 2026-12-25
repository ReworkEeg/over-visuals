import { viewer, MODES } from "./esp-view.js";
const CATS = [["HUD", "monitor"], ["Визуалы", "eye"], ["Игрок", "person"], ["Мир", "cube"], ["Движение", "move"], ["Утилиты", "grid"], ["Избранное", "star"]];
const I = {
  monitor: '<rect x="3" y="4" width="18" height="12" rx="2"/><path d="M9 20h6M12 16v4"/>',
  eye: '<path d="M2 12s3.6-6.5 10-6.5S22 12 22 12s-3.6 6.5-10 6.5S2 12 2 12z"/><circle cx="12" cy="12" r="2.8"/>',
  person: '<circle cx="12" cy="8" r="4"/><path d="M5 20c.6-4 3.3-6 7-6s6.4 2 7 6z"/>',
  cube: '<path d="M12 3l8 4.500v9L12 21l-8-4.500v-9zM4 7.500l8 4.5 8-4.500M12 12v9"/>',
  move: '<path d="M3 7h10M3 12h17M3 17h10M16 8l4 4-4 4"/>',
  grid: '<rect x="4" y="4" width="6" height="6" rx="1.5"/><rect x="14" y="4" width="6" height="6" rx="1.5"/><rect x="4" y="14" width="6" height="6" rx="1.5"/><rect x="14" y="14" width="6" height="6" rx="1.5"/>',
  star: '<path d="M12 3.500l2.6 5.4 5.9.800-4.3 4.1 1 5.9-5.2-2.8-5.2 2.8 1-5.9-4.3-4.1 5.9-.800z"/>',
  chev: '<path d="M9 6l6 6-6 6"/>', search: '<circle cx="11" cy="11" r="6"/><path d="M16 16l4 4"/>', reset: '<path d="M4 12a8 8 0 1 0 2.5-5.800L4 8.500M4 4v4.500h4.5"/>',
};
export const icon = (n) => `<svg viewBox="0 0 24 24" aria-hidden="true">${I[n]}</svg>`;
const el = (tag, cls, html) => { const e = document.createElement(tag); if (cls) e.className = cls; if (html != null) e.innerHTML = html; return e; };
export const hsv = (h, s = 1, v = 1) => { const f = (n) => { const k = (n + h / 60) % 6; return Math.round(255 * (v - v * s * Math.max(0, Math.min(k, 4 - k, 1)))); }; return (f(5) << 16) | (f(3) << 8) | f(1); };
export const hex6 = (c) => "#" + (c & 0xffffff).toString(16).padStart(6, "0").toUpperCase();
const fmt = (v, st) => (st < 0.1 ? v.toFixed(2) : st < 1 ? v.toFixed(1) : String(Math.round(v)));
const KEY = "ov.menu";

export async function menu(root, esp) {
  const mods = await (await fetch("modules.json")).json();
  let saved = {};
  try { saved = JSON.parse(localStorage.getItem(KEY)) || {}; } catch { /* хранилище недоступно */ }
  const byId = {};
  for (const m of mods) {
    byId[m.id] = m;
    m.fav = false;
    m.def = m.on;
    for (const s of m.s) { if (s.t === "HUE") s.v = s.rgb >= 0 ? s.rgb : hsv(s.v, m.id === "targetesp" ? 1 : 0.8); s.def = s.t === "TEXT" ? s.x : s.v; }
    const o = saved[m.id];
    if (o) { m.on = o.on; m.fav = !!o.fav; for (const s of m.s) if (o[s.i] != null) s.v = o[s.i]; }
  }
  // Target ESP в меню и в просмотре ниже - одни и те же настройки
  const T = byId.targetesp, ts = Object.fromEntries(T.s.map((s) => [s.i, s])), link = { mode: "mode", hue: "color", speed: "speed", size: "size", dist: "dist", cross: "cross" };
  if (!saved.targetesp) { ts.mode.v = 11; ts.preview.v = 1; T.on = 1; }
  for (const k in link) esp.st[link[k]] = ts[k].v;
  let cat = 1, q = "", open = new Set(["targetesp"]), drop = null, sel = null;
  const save = () => {
    const o = {};
    for (const m of mods) { const d = { on: m.on, fav: m.fav }; for (const s of m.s) if (s.v !== s.def) d[s.i] = s.v; if (m.on !== m.def || m.fav || Object.keys(d).length > 2) o[m.id] = d; }
    o.targetesp ||= { on: T.on, fav: T.fav };
    try { localStorage.setItem(KEY, JSON.stringify(o)); } catch { /* хранилище недоступно */ }
  };
  const changed = (m, s) => { save(); if (m === T && s && link[s.i]) { esp.st[link[s.i]] = s.v; esp.changed("menu"); } side(); };

  root.innerHTML = `<nav class="m-side" aria-label="Разделы меню"><img src="img/logo.webp" alt="" width="68" height="68"></nav>
<div class="m-main"><div class="m-top"><label class="m-find">${icon("search")}<input id="menuFind" type="search" placeholder="Поиск функций…" autocomplete="off" aria-label="Поиск функций"></label>
<p class="m-name"><b>OVER VISUALS</b><span>148+mc1.21.4</span></p><button class="m-reset" type="button" title="Вернуть всё как было" aria-label="Сбросить настройки меню">${icon("reset")}</button></div><div class="m-list" tabindex="-1"></div></div>`;
  const sideEl = root.querySelector(".m-side"), list = root.querySelector(".m-list"), find = root.querySelector("#menuFind");
  CATS.forEach(([n, ic], i) => { const b = el("button", "m-cat", icon(ic) + `<span>${n}</span>`); b.type = "button"; b.onclick = () => { cat = i; q = find.value = ""; draw(true); }; sideEl.append(b); });

  const shown = (m) => m.s.filter((s) => !s.w || Object.entries(s.w).every(([k, v]) => { const c = m.s.find((x) => x.i === k); return !c || v.includes(+c.v); }));
  function setting(m, s) {
    const row = el("div", "s s-" + s.t.toLowerCase()), id = `s-${m.id}-${s.i}`, name = el("span", "s-n");
    name.textContent = s.n;
    name.id = id + "-n";
    if (s.t === "TOGGLE") {
      const b = el("button", "tg");
      b.type = "button"; b.setAttribute("role", "switch"); b.setAttribute("aria-labelledby", name.id); b.setAttribute("aria-checked", !!s.v);
      b.onclick = () => { s.v = s.v ? 0 : 1; b.setAttribute("aria-checked", !!s.v); changed(m, s); if (m.s.some((x) => x.w)) card(m); };
      row.append(name, b);
    } else if (s.t === "MODE") {
      const b = el("button", "dd"), key = id, sp = el("span");
      sp.textContent = s.m[s.v];
      b.append(sp); b.insertAdjacentHTML("beforeend", icon("chev"));
      b.type = "button"; b.setAttribute("aria-expanded", drop === key); b.setAttribute("aria-describedby", name.id);
      b.onclick = () => { drop = drop === key ? null : key; card(m); };
      row.append(name, b);
      if (drop === key) {
        const o = el("div", "opts");
        s.m.forEach((t, i) => { const x = el("button", i === s.v ? "on" : ""); x.type = "button"; x.textContent = t; x.onclick = () => { s.v = i; if (m !== T) drop = null; changed(m, s); card(m); }; o.append(x); });
        row.append(o);
      }
    } else if (s.t === "SLIDER") {
      const out = el("output"), r = el("input"), up = () => { out.textContent = fmt(+s.v, s.st); r.style.setProperty("--p", ((s.v - s.a) / (s.b - s.a)) * 100 + "%"); };
      Object.assign(r, { type: "range", min: s.a, max: s.b, step: s.st, id }); r.value = s.v; r.setAttribute("aria-labelledby", name.id);
      r.oninput = () => { s.v = +r.value; up(); changed(m, s); };
      up();
      row.append(name, out, r);
    } else if (s.t === "HUE") {
      const h = el("small"), c = el("input");
      c.type = "color"; c.id = id; c.value = hex6(s.v).toLowerCase(); h.textContent = hex6(s.v); c.setAttribute("aria-labelledby", name.id);
      c.oninput = () => { s.v = parseInt(c.value.slice(1), 16); h.textContent = hex6(s.v); changed(m, s); };
      row.append(name, h, c);
    } else if (s.t === "TEXT") {
      const t = el("input"); t.type = "text"; t.id = id; t.value = typeof s.v === "string" ? s.v : s.x; t.setAttribute("aria-labelledby", name.id);
      t.oninput = () => { s.v = t.value; changed(m, s); };
      row.append(name, t);
    } else if (s.t === "BIND") {
      const b = el("button", "key"); b.type = "button"; b.textContent = typeof s.v === "string" ? s.v : s.x;
      b.onclick = () => { b.textContent = "Нажмите клавишу…"; b.addEventListener("keydown", (e) => { e.preventDefault(); s.v = e.key === "Escape" ? "Нет" : e.code.replace(/^(Key|Digit)/, ""); b.textContent = s.v; changed(m, s); }, { once: true }); };
      row.append(name, b);
    } else { const t = el("small"); t.textContent = "кнопка в игре"; row.append(name, t); }
    return row;
  }
  const flip = (m) => { m.on = m.on ? 0 : 1; changed(m); card(m); };
  const unfold = (m) => { if (!m.s.length) return; open.has(m.id) ? open.delete(m.id) : open.add(m.id); drop = null; card(m); side(); };
  function build(m) {
    const c = el("article", "c" + (open.has(m.id) ? " open" : "") + (m.on ? " on" : "")), head = el("div", "c-h", icon(CATS[m.c][1])), h = el("h4"), d = el("p");
    c.dataset.id = m.id;
    h.textContent = m.n; d.textContent = m.d;
    const t = el("button", "tg"); t.type = "button"; t.setAttribute("role", "switch"); t.setAttribute("aria-checked", !!m.on); t.setAttribute("aria-label", m.n);
    head.append(h, t);
    const top = el("div", "c-t"), foot = el("div", "c-d");
    foot.append(d);
    if (m.s.length) { const a = el("button", "c-a", icon("chev")); a.type = "button"; a.setAttribute("aria-label", "Настройки " + m.n); a.setAttribute("aria-expanded", open.has(m.id)); a.onclick = (e) => { e.stopPropagation(); unfold(m); }; foot.append(a); }
    top.append(head, foot);
    top.onclick = () => flip(m);
    c.append(top);
    c.oncontextmenu = (e) => { if (e.target.closest("input")) return; e.preventDefault(); unfold(m); };
    if (open.has(m.id) && m.s.length) {
      const b = el("div", "c-s");
      for (const s of shown(m)) b.append(setting(m, s));
      const f = el("button", "fav" + (m.fav ? " on" : ""), icon("star") + `<span>${m.fav ? "В избранном" : "В избранное"}</span>`); f.type = "button";
      f.onclick = () => { m.fav = !m.fav; save(); if (cat === 6 && !q) draw(); else card(m); };
      b.append(f);
      c.append(b);
    }
    return c;
  }
  function card(m) {
    const old = list.querySelector(`[data-id="${m.id}"]`);
    if (!old) return;
    const act = old.contains(document.activeElement) ? [...old.querySelectorAll("button,input")].indexOf(document.activeElement) : -1;
    const n = build(m); old.replaceWith(n);
    if (act >= 0) n.querySelectorAll("button,input")[act]?.focus({ preventScroll: true });
  }
  function draw(top) {
    const s = q.toLowerCase().replace(/ /g, "");
    const items = mods.filter((m) => (s ? m.n.toLowerCase().replace(/ /g, "").includes(s) || m.d.toLowerCase().replace(/ /g, "").includes(s) : cat === 6 ? m.fav : m.c === cat)).sort((a, b) => a.n.localeCompare(b.n));
    // две независимые колонки: раскрытая карточка не растягивает соседнюю
    const L = el("div", "col"), R = el("div", "col");
    items.forEach((m, i) => { const c = build(m); c.style.order = i; (i % 2 ? R : L).append(c); });
    list.replaceChildren(L, R);
    if (!items.length) { const p = el("p", "m-empty"); p.textContent = s ? "Ничего не нашлось" : "Откройте настройки функции и нажмите «В избранное»"; list.replaceChildren(p); }
    if (top) list.scrollTop = 0;
    sideEl.querySelectorAll(".m-cat").forEach((b, i) => { b.classList.toggle("on", i === cat && !s); b.setAttribute("aria-pressed", i === cat && !s); });
    side();
  }
  find.oninput = () => { q = find.value.trim(); draw(true); };
  root.querySelector(".m-reset").onclick = () => { try { localStorage.removeItem(KEY); } catch { /* нет хранилища */ } for (const m of mods) { m.on = m.def; m.fav = false; for (const s of m.s) s.v = s.def; } ts.mode.v = 11; ts.preview.v = 1; T.on = 1; for (const k in link) esp.st[link[k]] = ts[k].v; esp.changed("menu"); open = new Set(["targetesp"]); drop = null; draw(true); };
  // панель «Превью» рядом с меню, как в моде
  const pan = document.getElementById("menuPreview"), cap = pan.querySelector("b"), cv = pan.querySelector("canvas");
  let made = false;
  function side() {
    const on = open.has("targetesp") && !!ts.preview.v && !!T.on && !!list.querySelector('[data-id="targetesp"]');
    pan.classList.toggle("off", !on);
    cap.textContent = MODES[ts.mode.v];
    if (on && !made) { made = true; viewer(cv, esp.st, true).catch(() => pan.remove()); }
  }
  esp.changed("menu");
  draw();
  return { fromViewer() { for (const k in link) ts[k].v = esp.st[link[k]]; save(); card(T); side(); }, reveal() { const c = list.querySelector('[data-id="targetesp"]'); if (c) list.scrollTop = c.offsetTop - 8; } };
}
