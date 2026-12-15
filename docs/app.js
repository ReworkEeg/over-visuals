// Over Visuals — тестовый сайт без своего сервера.
// Аккаунты лежат в accounts.json этого же репозитория (соль + хэш PBKDF2-SHA256), регистрация - через GitHub Issue,
// которую обрабатывает .github/workflows/register.yml.
"use strict";

// Репозиторий "владелец/название". На GitHub Pages определяется сам по адресу сайта.
const REPO = (() => {
  const fixed = "ReworkEeg/over-visuals"; // сайт живёт и на Netlify, там адрес репозитория не угадать
  if (fixed) return fixed;
  const host = location.hostname;
  if (host.endsWith(".github.io")) {
    const owner = host.replace(".github.io", "");
    const first = location.pathname.split("/").filter(Boolean)[0];
    return owner + "/" + (first || host);
  }
  return "";
})();
const ITER = 120000;
const $ = (id) => document.getElementById(id);

const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
const unhex = (s) => new Uint8Array(s.match(/../g).map((h) => parseInt(h, 16)));

async function pbkdf2(password, saltHex, iter) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt: unhex(saltHex), iterations: iter }, key, 256);
  return hex(bits);
}

async function accounts() {
  const r = await fetch("accounts.json?t=" + Date.now(), { cache: "no-store" });
  if (!r.ok) throw new Error("не удалось загрузить список аккаунтов");
  return (await r.json()).users || [];
}

// ---------- сессия ----------
const session = {
  get() { try { return JSON.parse(localStorage.getItem("ov.session")); } catch { return null; } },
  set(u) { localStorage.setItem("ov.session", JSON.stringify({ login: u.login, uid: u.uid, created: u.created })); },
  clear() { localStorage.removeItem("ov.session"); },
};

function render() {
  const s = session.get();
  $("navLogin").hidden = !!s;
  $("navUser").hidden = !s;
  $("dlLocked").hidden = !!s;
  $("profile").hidden = !s;
  if (s) {
    $("navUid").textContent = "UID " + s.uid;
    $("navName").textContent = s.login;
    $("pUid").textContent = s.uid;
    $("pLogin").textContent = s.login;
    $("pDate").textContent = s.created ? new Date(s.created).toLocaleDateString("ru-RU") : "—";
    $("accHint").textContent = "Вы вошли. В лаунчере нажмите «Войти» и введите тот же логин и пароль.";
  } else {
    $("accHint").textContent = "Необязателен: с ним в лаунчере и в игре ваш ник и UID. Можно играть и просто с ником.";
  }
  const rel = "https://github.com/" + (REPO || "ReworkEeg/over-visuals") + "/releases/latest/download/";
  $("dlLauncher").href = rel + "OverVisualsLauncher.exe";
  $("dlJar4").href = rel + "over-visuals-1.21.4.jar";
  $("dlJar11").href = rel + "over-visuals-1.21.11.jar";
}

// ---------- окно входа ----------
function openModal(tab) {
  $("modal").hidden = false;
  switchTab(tab);
}
function switchTab(tab) {
  document.querySelectorAll(".tabs button").forEach((b) => b.classList.toggle("active", b.dataset.tab === tab));
  $("loginForm").hidden = tab !== "login";
  $("registerForm").hidden = tab !== "register";
  (tab === "login" ? $("lLogin") : $("rLogin")).focus();
}
function msg(id, text, ok) {
  $(id).textContent = text;
  $(id).className = "msg " + (ok ? "ok" : "err");
}

$("loginForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const btn = e.submitter;
  btn.disabled = true;
  msg("lMsg", "Проверка…", true);
  try {
    const who = $("lLogin").value.trim();
    const users = await accounts();
    const u = users.find((x) => x.login.toLowerCase() === who.toLowerCase() || String(x.uid) === who);
    if (!u) throw new Error("аккаунт не найден (после регистрации подождите 1-2 минуты)");
    const hash = await pbkdf2($("lPass").value, u.salt, u.iter || ITER);
    if (hash !== u.hash) throw new Error("неверный пароль");
    session.set(u);
    $("modal").hidden = true;
    $("lPass").value = "";
    render();
    location.hash = "download";
  } catch (err) {
    msg("lMsg", "Ошибка: " + err.message);
  } finally {
    btn.disabled = false;
  }
});

$("registerForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const login = $("rLogin").value.trim(), pass = $("rPass").value, uid = $("rUid").value.trim();
  if (!/^[A-Za-z0-9_]{3,16}$/.test(login)) return msg("rMsg", "Логин: латиница, цифры и _, 3-16 символов");
  if (pass.length < 8) return msg("rMsg", "Пароль должен быть не короче 8 символов");
  if (pass !== $("rPass2").value) return msg("rMsg", "Пароли не совпадают");
  if (!REPO) return msg("rMsg", "Сайт не знает свой репозиторий: впишите его в app.js (REPO)");
  try {
    const users = await accounts();
    if (users.some((x) => x.login.toLowerCase() === login.toLowerCase())) return msg("rMsg", "Такой логин уже занят");
    if (uid && users.some((x) => String(x.uid) === uid)) return msg("rMsg", "UID " + uid + " уже занят, выберите другой или оставьте пустым");
  } catch (err) { /* список недоступен - проверит бот */ }
  const salt = hex(crypto.getRandomValues(new Uint8Array(16)));
  const hash = await pbkdf2(pass, salt, ITER);
  const body = "Заявка на аккаунт Over Visuals. Не меняйте текст ниже.\n\n```json\n" +
    JSON.stringify({ login, uid: uid ? Number(uid) : null, salt, hash, iter: ITER }) + "\n```\n";
  const url = "https://github.com/" + REPO + "/issues/new?title=" + encodeURIComponent("register: " + login) +
    "&labels=register&body=" + encodeURIComponent(body);
  window.open(url, "_blank", "noopener");
  msg("rMsg", "Откройте вкладку GitHub и нажмите «Submit new issue». Через минуту можно входить.", true);
});

document.querySelectorAll(".tabs button").forEach((b) => b.addEventListener("click", () => switchTab(b.dataset.tab)));
$("close").onclick = () => ($("modal").hidden = true);
$("modal").addEventListener("click", (e) => { if (e.target.id === "modal") $("modal").hidden = true; });
document.addEventListener("keydown", (e) => { if (e.key === "Escape") $("modal").hidden = true; });
$("navLogin").onclick = $("dlLogin").onclick = () => openModal("login");
$("dlRegister").onclick = () => openModal("register");
$("logout").onclick = () => { session.clear(); render(); };
document.querySelectorAll(".gallery img").forEach((img) => img.addEventListener("click", () => {
  $("lbImg").src = img.src;
  $("lightbox").hidden = false;
}));
$("lightbox").onclick = () => ($("lightbox").hidden = true);
if (location.hash === "#register") openModal("register");
if (location.hash === "#login") openModal("login");
render();
