// Over Visuals - сайт без своего сервера. Аккаунты лежат в accounts.json (соль + хэш PBKDF2-SHA256),
// регистрация - через GitHub Issue, его обрабатывает .github/workflows/register.yml.
import { viewer, MODES } from "./esp-view.js";
import { menu, hex6 } from "./menu.js";
import { sky } from "./sky.js";
const REPO = "ReworkEeg/over-visuals", ITER = 120000, $ = (id) => document.getElementById(id);

// ---------- небо ----------
sky($("sky"), $("skyDrag")).then((set) => {
  if (!set) return;
  for (const b of document.querySelectorAll("#skies button")) b.onclick = () => { set(b.dataset.sky); document.querySelectorAll("#skies button").forEach((x) => x.setAttribute("aria-pressed", x === b)); };
  $("skies").hidden = false;
}).catch((e) => console.warn("Небо не запустилось:", e));

// ---------- просмотр Target ESP и меню ----------
const st = { mode: 11, color: 0x00aaff, speed: 1, size: 1, dist: 100, cross: 0 };
const COLORS = [0x00aaff, 0xffffff, 0x9b5cff, 0xff4d6d, 0x3ddc84, 0xffb52e];
let m;
const chips = $("modes"), sw = $("colors");
const pick = (k, v) => { st[k] = v; sync(); m?.fromViewer(); };
MODES.forEach((n, i) => { const b = document.createElement("button"); b.type = "button"; b.textContent = n; b.onclick = () => pick("mode", i); chips.append(b); });
COLORS.forEach((c) => { const b = document.createElement("button"); b.type = "button"; b.style.setProperty("--c", hex6(c)); b.setAttribute("aria-label", "Цвет " + hex6(c)); b.onclick = () => pick("color", c); sw.prepend(b); });
sw.prepend(...[...sw.querySelectorAll("button")].reverse());
$("eColor").oninput = (e) => pick("color", parseInt(e.target.value.slice(1), 16));
for (const k of ["speed", "size", "dist"]) $("e-" + k).oninput = (e) => pick(k, +e.target.value);
$("cross").querySelectorAll("button").forEach((b, i) => (b.onclick = () => pick("cross", i)));
function sync() {
  [...chips.children].forEach((b, i) => b.setAttribute("aria-pressed", i === st.mode));
  sw.querySelectorAll("button").forEach((b, i) => b.setAttribute("aria-pressed", COLORS[i] === st.color));
  $("eColor").value = hex6(st.color).toLowerCase();
  $("espName").textContent = MODES[st.mode];
  $("cross").hidden = st.mode !== 14;
  $("cross").querySelectorAll("button").forEach((b, i) => b.setAttribute("aria-pressed", i === st.cross));
  for (const k of ["speed", "size", "dist"]) { const r = $("e-" + k); r.value = st[k]; r.style.setProperty("--p", ((st[k] - r.min) / (r.max - r.min)) * 100 + "%"); $("o-" + k).textContent = k === "dist" ? st[k] + " %" : st[k].toFixed(1); }
}
sync();
viewer($("esp"), st).then((v) => { window.ovView = v; $("zin").onclick = () => v.zoom(0.85); $("zout").onclick = () => v.zoom(1.18); })
  .catch((e) => { console.warn(e); $("espFail").hidden = false; });
menu($("menu"), { st, changed: sync }).then((x) => { m = x; x.reveal(); }).catch((e) => { console.warn(e); $("menu").textContent = "Меню не загрузилось. Обновите страницу."; });

new IntersectionObserver(([e]) => document.querySelector(".nav").classList.toggle("solid", !e.isIntersecting), { rootMargin: "-90px 0px 0px" }).observe(document.querySelector(".hero"));

// ---------- картинки ----------
const box = $("lightbox");
document.querySelectorAll(".shots button").forEach((b) => (b.onclick = () => { const i = b.querySelector("img"); $("lbImg").src = i.src; $("lbImg").alt = i.alt; $("lbText").textContent = b.querySelector("span").textContent; box.showModal(); }));
box.onclick = () => box.close();

// ---------- аккаунт ----------
const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
const unhex = (s) => new Uint8Array(s.match(/../g).map((h) => parseInt(h, 16)));
async function pbkdf2(password, saltHex, iter) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"]);
  return hex(await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt: unhex(saltHex), iterations: iter }, key, 256));
}
async function accounts() {
  // всегда из основного репозитория: туда пишет бот регистрации, даже если сайт открыт по другому адресу
  const r = await fetch(`https://raw.githubusercontent.com/${REPO}/main/docs/accounts.json?t=${Date.now()}`, { cache: "no-store" });
  if (!r.ok) throw new Error("не удалось загрузить список аккаунтов");
  return (await r.json()).users || [];
}
const session = {
  get() { try { return JSON.parse(localStorage.getItem("ov.session")); } catch { return null; } },
  set(u) { try { localStorage.setItem("ov.session", JSON.stringify({ login: u.login, uid: u.uid, created: u.created })); } catch { /* хранилище недоступно */ } },
  clear() { try { localStorage.removeItem("ov.session"); } catch { /* хранилище недоступно */ } },
};
function render() {
  const s = session.get();
  $("accIn").hidden = !s;
  $("accOut").hidden = !!s;
  $("navLogin").textContent = s ? s.login : "Войти";
  if (s) { $("pUid").textContent = s.uid; $("pLogin").textContent = s.login; }
}
const modal = $("modal");
function openModal(tab) { if (!modal.open) modal.showModal(); switchTab(tab); }
function switchTab(tab) {
  modal.querySelectorAll(".tabs button").forEach((b) => b.setAttribute("aria-pressed", b.dataset.tab === tab));
  $("loginForm").hidden = tab !== "login";
  $("registerForm").hidden = tab !== "register";
  $(tab === "login" ? "lLogin" : "rLogin").focus();
}
const msg = (id, text, ok) => { $(id).textContent = text; $(id).className = "msg " + (ok ? "ok" : "err"); };
$("loginForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const btn = e.submitter || $("loginForm").querySelector("[type=submit]");
  btn.disabled = true;
  msg("lMsg", "Проверка…", true);
  try {
    const who = $("lLogin").value.trim(), u = (await accounts()).find((x) => x.login.toLowerCase() === who.toLowerCase() || String(x.uid) === who);
    if (!u) throw new Error("аккаунт не найден (после регистрации подождите 1-2 минуты)");
    if ((await pbkdf2($("lPass").value, u.salt, u.iter || ITER)) !== u.hash) throw new Error("неверный пароль");
    session.set(u);
    $("lPass").value = "";
    msg("lMsg", "", true);
    modal.close();
    render();
  } catch (err) { msg("lMsg", "Ошибка: " + err.message); } finally { btn.disabled = false; }
});
$("registerForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const login = $("rLogin").value.trim(), pass = $("rPass").value, uid = $("rUid").value.trim();
  if (!/^[A-Za-z0-9_]{3,16}$/.test(login)) return msg("rMsg", "Логин: латиница, цифры и _, 3-16 символов");
  if (pass.length < 8) return msg("rMsg", "Пароль должен быть не короче 8 символов");
  if (pass !== $("rPass2").value) return msg("rMsg", "Пароли не совпадают");
  try {
    const users = await accounts();
    if (users.some((x) => x.login.toLowerCase() === login.toLowerCase())) return msg("rMsg", "Такой логин уже занят");
    if (uid && users.some((x) => String(x.uid) === uid)) return msg("rMsg", "UID " + uid + " уже занят, выберите другой или оставьте пустым");
  } catch { /* список недоступен - проверит бот */ }
  const salt = hex(crypto.getRandomValues(new Uint8Array(16))), hash = await pbkdf2(pass, salt, ITER);
  const body = "Заявка на аккаунт Over Visuals. Не меняйте текст ниже.\n\n```json\n" + JSON.stringify({ login, uid: uid ? Number(uid) : null, salt, hash, iter: ITER }) + "\n```\n";
  window.open(`https://github.com/${REPO}/issues/new?title=${encodeURIComponent("register: " + login)}&labels=register&body=${encodeURIComponent(body)}`, "_blank", "noopener");
  msg("rMsg", "В открывшейся вкладке GitHub нажмите «Submit new issue». Через минуту можно входить.", true);
});
modal.querySelectorAll(".tabs button").forEach((b) => (b.onclick = () => switchTab(b.dataset.tab)));
$("close").onclick = () => modal.close();
modal.addEventListener("click", (e) => { if (e.target === modal) modal.close(); });
$("navLogin").onclick = () => (session.get() ? $("account").scrollIntoView() : openModal("login"));
$("accLogin").onclick = () => openModal("login");
$("accReg").onclick = () => openModal("register");
$("logout").onclick = () => { session.clear(); render(); };
if (location.hash === "#register") openModal("register");
if (location.hash === "#login") openModal("login");
render();
