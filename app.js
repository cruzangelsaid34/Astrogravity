/* Antigravity PWA — un solo JS
 * Edita estas dos constantes para conectar tu backend:
 *  - APK_URL: enlace a GitHub Releases (botón "Descargar APK")
 *  - API_URL: URL de tu API de chat. Vacía = modo demo con respuestas simuladas.
 */
const APK_URL = "https://github.com/cruzangelsaid34/Antigravity/releases";
const API_URL = "";

const STORAGE_KEY = "antigravity-chat-v1";
const THEME_KEY = "antigravity-theme";

const $ = (s) => document.querySelector(s);

/* ---------- Tema oscuro / claro ---------- */
function applyTheme(theme) {
  document.documentElement.setAttribute("data-theme", theme);
  const btn = $("#themeToggle");
  if (btn) {
    btn.textContent = theme === "light" ? "☀" : "☾";
    btn.setAttribute("aria-pressed", String(theme === "light"));
  }
  try { localStorage.setItem(THEME_KEY, theme); } catch (e) { /* almacenamiento no disponible */ }
}
function initTheme() {
  let saved = null;
  try { saved = localStorage.getItem(THEME_KEY); } catch (e) { /* ignorar */ }
  if (saved === "light" || saved === "dark") { applyTheme(saved); return; }
  applyTheme(window.matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark");
}
$("#themeToggle")?.addEventListener("click", () => {
  const cur = document.documentElement.getAttribute("data-theme");
  applyTheme(cur === "light" ? "dark" : "light");
});

/* ---------- Botón APK ---------- */
const apkBtn = $("#apkButton");
if (apkBtn && APK_URL) apkBtn.href = APK_URL;

/* ---------- Instalar PWA ---------- */
let deferredPrompt = null;
const installBtn = $("#installButton");
const installHint = $("#installHint");
window.addEventListener("beforeinstallprompt", (e) => {
  e.preventDefault();
  deferredPrompt = e;
  if (installBtn) installBtn.hidden = false;
  if (installHint) installHint.hidden = true;
});
installBtn?.addEventListener("click", async () => {
  if (!deferredPrompt) return;
  deferredPrompt.prompt();
  await deferredPrompt.userChoice;
  deferredPrompt = null;
  installBtn.hidden = true;
});
window.addEventListener("appinstalled", () => {
  if (installBtn) installBtn.hidden = true;
  deferredPrompt = null;
});

/* ---------- Service Worker (rutas relativas: funciona en /Antigravity/) ---------- */
if ("serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("./sw.js").catch((err) => {
      console.warn("Service Worker no registrado:", err);
    });
  });
}

/* ---------- Estado offline ---------- */
const banner = $("#offlineBanner");
function updateOnline() {
  if (banner) banner.hidden = navigator.onLine;
}
window.addEventListener("online", updateOnline);
window.addEventListener("offline", updateOnline);

/* ---------- Chat demo ---------- */
const messagesEl = $("#messages");
const chatForm = $("#chatForm");
const chatInput = $("#chatInput");
const chatStatus = $("#chatStatus");

function renderMarkdown(text) {
  if (window.marked) {
    try { return window.marked.parse(text, { breaks: true }); } catch (e) { /* fallback */ }
  }
  const esc = text.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
  return "<p>" + esc.replace(/\n/g, "<br>") + "</p>";
}

function addCopyButtons(container) {
  container.querySelectorAll("pre").forEach((pre) => {
    if (pre.querySelector(".copy-btn")) return;
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "copy-btn";
    btn.textContent = "Copiar";
    btn.addEventListener("click", async () => {
      const code = pre.querySelector("code")?.textContent || pre.textContent;
      try { await navigator.clipboard.writeText(code); btn.textContent = "¡Copiado!"; }
      catch (e) { btn.textContent = "Error"; }
      setTimeout(() => { btn.textContent = "Copiar"; }, 1500);
    });
    pre.appendChild(btn);
  });
}

function loadHistory() {
  try { return JSON.parse(localStorage.getItem(STORAGE_KEY) || "[]"); } catch (e) { return []; }
}
function saveHistory(items) {
  try { localStorage.setItem(STORAGE_KEY, JSON.stringify(items.slice(-50))); } catch (e) { /* ignorar */ }
}

function addMessage(role, text, save = true) {
  if (!messagesEl) return null;
  const div = document.createElement("div");
  div.className = "msg " + (role === "user" ? "user" : "bot");
  if (role === "user") {
    div.textContent = text;
  } else {
    div.innerHTML = renderMarkdown(text);
    addCopyButtons(div);
  }
  messagesEl.appendChild(div);
  messagesEl.scrollTop = messagesEl.scrollHeight;
  if (save) {
    const h = loadHistory();
    h.push({ role, text });
    saveHistory(h);
  }
  return div;
}

function simulatedReply(userText) {
  const t = userText.toLowerCase();
  if (t.includes("hola") || t.includes("qué tal")) {
    return "¡Hola! 👋 Soy Antigravity, tu agente de código con IA.\n\nPuedo ayudarte a **escribir código**, revisar errores y explicar funciones. Prueba con algo como:\n\n```bash\npkg install python\n```";
  }
  if (t.includes("apk") || t.includes("descargar") || t.includes("instalar")) {
    return "Puedes descargar la app desde el botón **Descargar APK** de arriba, o instalar esta PWA con el botón **Instalar PWA**.\n\nRequisitos: Android 11+ y arquitectura **arm64-v8a**.";
  }
  if (t.includes("código") || t.includes("codigo") || t.includes("python") || t.includes("javascript") || t.includes("java")) {
    return "Claro, aquí tienes un ejemplo en Python:\n\n```python\ndef saludar(nombre):\n    return f\"Hola, {nombre}!\"\n\nprint(saludar(\"Ángel\"))\n```\n\nPídeme otro lenguaje o una función concreta y te ayudo.";
  }
  return "Entendido. En modo demo no tengo backend, pero cuando conectes `API_URL` en `app.js` responderé con el agente real.\n\nMientras tanto, puedo darte ejemplos de código, explicar comandos de `pkg` o contarte las funciones de Antigravity. ¿Qué quieres probar?";
}

async function sendToBackend(userText) {
  if (!API_URL) return simulatedReply(userText);
  const res = await fetch(API_URL, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ message: userText }),
  });
  if (!res.ok) throw new Error("API respondió " + res.status);
  const data = await res.json();
  return data.reply || data.message || data.text || JSON.stringify(data);
}

chatForm?.addEventListener("submit", async (e) => {
  e.preventDefault();
  const text = chatInput.value.trim();
  if (!text) return;
  addMessage("user", text);
  chatInput.value = "";
  chatInput.focus();
  const typing = addMessage("bot", "Escribiendo…", false);
  if (typing) typing.classList.add("typing");
  try {
    const reply = await sendToBackend(text);
    typing?.remove();
    addMessage("bot", reply);
  } catch (err) {
    typing?.remove();
    addMessage("bot", "⚠️ No pude conectar con el backend (`API_URL`). Revisa la URL en `app.js` o tu conexión.");
    console.warn(err);
  }
});

$("#clearChat")?.addEventListener("click", () => {
  try { localStorage.removeItem(STORAGE_KEY); } catch (e) { /* ignorar */ }
  if (messagesEl) messagesEl.innerHTML = "";
  addMessage("bot", "Historial borrado. ¿En qué te ayudo?", false);
});

/* ---------- Inicio ---------- */
initTheme();
updateOnline();
if (chatStatus) chatStatus.textContent = API_URL ? "Conectado al backend" : "Demo · sin backend";
loadHistory().forEach((m) => addMessage(m.role, m.text, false));
if (!loadHistory().length) {
  addMessage("bot", "¡Hola! 👋 Soy **Antigravity**, tu agente de código con IA.\n\nEscribe algo para probar el chat. Si hay código en mi respuesta, usa el botón **Copiar**.", false);
}
