/* Antigravity Web — un solo JS.
   Agente de código con IA en el navegador: chat, archivos en IndexedDB,
   editor CodeMirror 6, terminal con Pyodide. Sin frameworks ni build. */
'use strict';

/* ---------- Utilidades ---------- */
const $ = (id) => document.getElementById(id);
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
function nowTime() { return new Date().toLocaleTimeString('es-MX', { hour: '2-digit', minute: '2-digit' }); }

/* ---------- Ajustes (localStorage; la clave NUNCA va en el código) ---------- */
const SETTINGS_KEY = 'antigravity-web-settings';
const DEFAULT_SETTINGS = { apiUrl: 'https://generativelanguage.googleapis.com/v1beta/openai/', provider: 'openai', model: 'gemini-3.8-flash', apiKey: '', theme: 'light', turbo: false };
function loadSettings() {
  try {
    const raw = localStorage.getItem(SETTINGS_KEY);
    return raw ? { ...DEFAULT_SETTINGS, ...JSON.parse(raw) } : { ...DEFAULT_SETTINGS };
  } catch (e) { return { ...DEFAULT_SETTINGS }; }
}
function saveSettings(next) {
  const merged = { ...loadSettings(), ...next };
  localStorage.setItem(SETTINGS_KEY, JSON.stringify(merged));
  applyTheme(merged.theme);
  return merged;
}
let settings = loadSettings();
function applyTheme(theme) {
  document.documentElement.setAttribute('data-theme', theme === 'light' ? 'light' : 'dark');
}
applyTheme(settings.theme);

/* ---------- Sistema de archivos virtual (IndexedDB) ---------- */
const DB_NAME = 'antigravity-web-fs';
const DB_STORE = 'files';
let dbPromise = null;
function openDB() {
  if (dbPromise) return dbPromise;
  dbPromise = new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, 1);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(DB_STORE)) db.createObjectStore(DB_STORE, { keyPath: 'path' });
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
  return dbPromise;
}
async function dbTx(mode, fn) {
  const db = await openDB();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(DB_STORE, mode);
    const store = tx.objectStore(DB_STORE);
    const out = fn(store);
    tx.oncomplete = () => resolve(out);
    tx.onerror = () => reject(tx.error);
  });
}
const fsGet = (path) => dbTx('readonly', (s) => new Promise((res, rej) => { const r = s.get(path); r.onsuccess = () => res(r.result || null); r.onerror = () => rej(r.error); }));
const fsPut = (entry) => dbTx('readwrite', (s) => { s.put(entry); });
const fsDelete = (path) => dbTx('readwrite', (s) => { s.delete(path); });
const fsAll = () => dbTx('readonly', (s) => new Promise((res, rej) => { const r = s.getAll(); r.onsuccess = () => res(r.result || []); r.onerror = () => rej(r.error); }));

function normPath(p) {
  if (!p) return '/';
  let out = '/' + String(p).replace(/\/+/g, '/').replace(/^\/+/, '').replace(/\/+$/, '');
  return out === '/' ? '/' : out;
}
function parentPath(p) { const n = normPath(p); const i = n.lastIndexOf('/'); return i <= 0 ? '/' : n.slice(0, i); }
function baseName(p) { const n = normPath(p); return n === '/' ? '/' : n.slice(n.lastIndexOf('/') + 1); }
function joinPath(dir, name) { return normPath((dir === '/' ? '' : dir) + '/' + name); }
function extOf(p) { const b = baseName(p); const i = b.lastIndexOf('.'); return i < 0 ? '' : b.slice(i + 1).toLowerCase(); }

async function fsEnsureDir(path) {
  const p = normPath(path);
  if (p === '/') return;
  const existing = await fsGet(p);
  if (existing) return;
  await fsEnsureDir(parentPath(p));
  await fsPut({ path: p, type: 'dir', content: '', updated: Date.now() });
}
async function fsWriteFile(path, content) {
  const p = normPath(path);
  await fsEnsureDir(parentPath(p));
  await fsPut({ path: p, type: 'file', content: String(content ?? ''), updated: Date.now() });
}
async function fsReadFile(path) {
  const entry = await fsGet(normPath(path));
  if (!entry) throw new Error('Archivo no encontrado: ' + path);
  if (entry.type !== 'file') throw new Error('No es un archivo: ' + path);
  return entry.content;
}
async function fsListDir(path) {
  const dir = normPath(path);
  const all = await fsAll();
  return all
    .filter((e) => parentPath(e.path) === dir && e.path !== '/')
    .sort((a, b) => (a.type === b.type ? a.path.localeCompare(b.path) : a.type === 'dir' ? -1 : 1));
}
async function fsDeleteRecursive(path) {
  const p = normPath(path);
  const all = await fsAll();
  for (const e of all) {
    if (e.path === p || e.path.startsWith(p + '/')) await fsDelete(e.path);
  }
}
async function fsRename(oldPath, newPath) {
  const oldP = normPath(oldPath); const newP = normPath(newPath);
  const all = await fsAll();
  const affected = all.filter((e) => e.path === oldP || e.path.startsWith(oldP + '/'));
  if (!affected.length) throw new Error('No existe: ' + oldPath);
  if (await fsGet(newP)) throw new Error('Ya existe: ' + newPath);
  await fsEnsureDir(parentPath(newP));
  for (const e of affected) {
    const target = e.path === oldP ? newP : newP + e.path.slice(oldP.length);
    await fsPut({ ...e, path: target, updated: Date.now() });
    await fsDelete(e.path);
  }
}

const SEED_FILES = {
  '/README.md': '# Antigravity Web\n\nTu espacio de trabajo. Crea archivos, edítalos y ejecútalos desde la terminal.\n\n- `main.py`: ejemplo de Python que puedes correr con `python main.py`.\n- `index.html`: ejemplo de página web.\n',
  '/main.py': 'def saludar(nombre):\n    return f"Hola, {nombre} 👋"\n\nprint(saludar("Ángel"))\nprint("Suma:", 2 + 3)\n',
  '/index.html': '<!DOCTYPE html>\n<html lang="es">\n<head><meta charset="UTF-8"><title>Mi página</title></head>\n<body><h1>Hola desde Antigravity Web</h1></body>\n</html>\n'
};
async function fsSeed() {
  const all = await fsAll();
  if (all.length) return;
  for (const [path, content] of Object.entries(SEED_FILES)) await fsWriteFile(path, content);
}

/* ---------- Navegación por pestañas ---------- */
let currentScreen = 'chat';
function showScreen(name) {
  currentScreen = name;
  document.querySelectorAll('.screen').forEach((s) => s.classList.toggle('active', s.id === 'screen-' + name));
  document.querySelectorAll('.nav-btn').forEach((b) => {
    const active = b.dataset.screen === name;
    b.classList.toggle('active', active);
    if (active) b.setAttribute('aria-current', 'page'); else b.removeAttribute('aria-current');
  });
  if (name === 'files') renderFileList();
  if (name === 'editor') ensureEditor();
  if (name === 'terminal') termFocus();
}
document.querySelectorAll('.nav-btn').forEach((b) => b.addEventListener('click', () => showScreen(b.dataset.screen)));

/* ---------- PWA: instalar ---------- */
let deferredPrompt = null;
window.addEventListener('beforeinstallprompt', (e) => {
  e.preventDefault();
  deferredPrompt = e;
  $('install-btn').hidden = false;
});
$('install-btn').addEventListener('click', async () => {
  if (!deferredPrompt) return;
  deferredPrompt.prompt();
  await deferredPrompt.userChoice;
  deferredPrompt = null;
  $('install-btn').hidden = true;
});
if ('serviceWorker' in navigator) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('./sw.js').catch(() => {});
  });
}

/* ---------- Estado de red ---------- */
function updateNetStatus() {
  const el = $('net-status');
  if (navigator.onLine) { el.textContent = 'En línea'; el.classList.remove('offline'); }
  else { el.textContent = 'Sin conexión'; el.classList.add('offline'); }
}
window.addEventListener('online', updateNetStatus);
window.addEventListener('offline', updateNetStatus);
updateNetStatus();

/* ---------- Chat ---------- */
const CHAT_KEY = 'antigravity-web-chat';
let chatHistory = [];
try { chatHistory = JSON.parse(localStorage.getItem(CHAT_KEY) || '[]'); } catch (e) { chatHistory = []; }
function persistChat() {
  try { localStorage.setItem(CHAT_KEY, JSON.stringify(chatHistory.slice(-100))); } catch (e) {}
}
let stopRequested = false;
let agentBusy = false;

function renderMarkdown(text) {
  const raw = (window.marked && window.marked.parse) ? window.marked.parse(String(text), { breaks: true }) : esc(text);
  const clean = (window.DOMPurify && window.DOMPurify.sanitize)
    ? window.DOMPurify.sanitize(raw, { FORBID_TAGS: ['script', 'iframe', 'form', 'object', 'embed'], FORBID_ATTR: ['onerror', 'onclick', 'onload'] })
    : raw;
  return clean;
}

function enhanceCodeBlocks(container) {
  container.querySelectorAll('pre').forEach((pre) => {
    if (pre.parentElement && pre.parentElement.classList.contains('code-block')) return;
    const code = pre.querySelector('code');
    const lang = code ? (Array.from(code.classList).find((c) => c.startsWith('language-')) || '').replace('language-', '') : '';
    const wrapper = document.createElement('div');
    wrapper.className = 'code-block';
    const actions = document.createElement('div');
    actions.className = 'code-actions';
    const copyBtn = document.createElement('button');
    copyBtn.type = 'button'; copyBtn.className = 'btn btn-sm'; copyBtn.textContent = 'Copiar';
    copyBtn.addEventListener('click', async () => {
      try { await navigator.clipboard.writeText(code ? code.textContent : pre.textContent); copyBtn.textContent = 'Copiado ✓'; }
      catch (e) { copyBtn.textContent = 'No se pudo copiar'; }
      setTimeout(() => { copyBtn.textContent = 'Copiar'; }, 1500);
    });
    actions.appendChild(copyBtn);
    if (lang === 'python' || lang === 'py') {
      const runBtn = document.createElement('button');
      runBtn.type = 'button'; runBtn.className = 'btn btn-sm'; runBtn.textContent = '▶ Ejecutar';
      runBtn.addEventListener('click', () => {
        showScreen('terminal');
        runPythonCode(code ? code.textContent : pre.textContent, 'bloque de código');
      });
      actions.appendChild(runBtn);
    }
    pre.parentNode.insertBefore(wrapper, pre);
    wrapper.appendChild(actions);
    wrapper.appendChild(pre);
  });
}

function addChatMessage(role, content, isError) {
  const div = document.createElement('div');
  div.className = 'msg ' + role + (isError ? ' error' : '');
  div.innerHTML = role === 'user' ? esc(content) : renderMarkdown(content);
  if (role !== 'user') enhanceCodeBlocks(div);
  $('chat-messages').appendChild(div);
  $('chat-messages').scrollTop = $('chat-messages').scrollHeight;
  return div;
}
function renderChatHistory() {
  $('chat-messages').innerHTML = '';
  for (const m of chatHistory) addChatMessage(m.role, m.content, m.error);
  if (!chatHistory.length) {
    addChatMessage('agent', 'Hola, soy tu agente de código. Puedo ayudarte a escribir y ejecutar Python, crear archivos y revisar tu proyecto.\n\nPrueba con: **"crea un archivo saludo.py"**, **"lista mis archivos"** o **"haz un ejemplo de Python"**.\n\nSi no configuras una API en Ajustes, trabajo en modo demo.');
  }
}
function pushChat(role, content, isError) {
  chatHistory.push({ role, content, error: !!isError });
  persistChat();
  return addChatMessage(role, content, isError);
}
function setChatStatus(text) {
  const el = $('chat-status');
  if (!text) { el.hidden = true; el.textContent = ''; return; }
  el.hidden = false; el.textContent = text;
}
function setAgentBusy(busy) {
  agentBusy = busy;
  $('chat-send').disabled = busy;
  $('chat-stop').hidden = !busy;
}
$('chat-stop').addEventListener('click', () => { stopRequested = true; setChatStatus('Deteniendo…'); });

/* ---------- Herramientas del agente (con aprobación) ---------- */
const MAX_AGENT_STEPS = 10;
const TOOL_DEFS = {
  read_file: 'Leer un archivo del proyecto',
  write_file: 'Escribir o crear un archivo',
  list_files: 'Listar archivos y carpetas',
  run_python: 'Ejecutar código Python con Pyodide'
};
function extractToolCalls(text) {
  const calls = [];
  const re = /```json\s*([\s\S]*?)```/g;
  let m;
  while ((m = re.exec(text)) !== null) {
    try {
      const obj = JSON.parse(m[1].trim());
      if (obj && typeof obj.tool === 'string' && TOOL_DEFS[obj.tool]) calls.push({ tool: obj.tool, args: obj.args || {} });
    } catch (e) { /* no es una llamada válida, se ignora */ }
  }
  return calls;
}
function stripToolJson(text) {
  return text.replace(/```json\s*[\s\S]*?```/g, '').trim();
}
function askToolApproval(call) {
  return new Promise((resolve) => {
    const card = document.createElement('div');
    card.className = 'tool-card';
    card.innerHTML = '<h3>El agente quiere usar una herramienta</h3>' +
      '<p><strong>' + esc(call.tool) + '</strong> — ' + esc(TOOL_DEFS[call.tool]) + '</p>' +
      '<p class="tool-args">' + esc(JSON.stringify(call.args, null, 2)) + '</p>';
    const actions = document.createElement('div');
    actions.className = 'tool-actions';
    const ok = document.createElement('button');
    ok.type = 'button'; ok.className = 'btn btn-primary'; ok.textContent = 'Aprobar';
    const no = document.createElement('button');
    no.type = 'button'; no.className = 'btn btn-danger'; no.textContent = 'Rechazar';
    ok.addEventListener('click', () => { card.remove(); resolve(true); });
    no.addEventListener('click', () => { card.remove(); resolve(false); });
    actions.appendChild(ok); actions.appendChild(no);
    card.appendChild(actions);
    $('tool-queue').appendChild(card);
    card.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
  });
}
async function executeTool(call) {
  const a = call.args || {};
  switch (call.tool) {
    case 'read_file': {
      const content = await fsReadFile(a.path);
      return 'Contenido de ' + a.path + ':\n```\n' + content.slice(0, 8000) + '\n```';
    }
    case 'write_file': {
      await fsWriteFile(a.path, a.content || '');
      await renderFileList();
      return 'Archivo guardado: ' + a.path;
    }
    case 'list_files': {
      const items = await fsListDir(a.path || '/');
      if (!items.length) return 'La carpeta ' + (a.path || '/') + ' está vacía.';
      return 'Archivos en ' + (a.path || '/') + ':\n' + items.map((i) => (i.type === 'dir' ? '📁 ' : '📄 ') + i.path).join('\n');
    }
    case 'run_python': {
      const out = await runPythonCode(a.code || '', 'herramienta del agente');
      return 'Salida de Python:\n```\n' + out.slice(0, 8000) + '\n```';
    }
    default: throw new Error('Herramienta desconocida: ' + call.tool);
  }
}

/* ---------- Llamada a la API (OpenAI / Anthropic) ---------- */
function apiHeaders() {
  const headers = { 'Content-Type': 'application/json' };
  if (settings.apiKey) {
    if (settings.provider === 'anthropic') {
      headers['x-api-key'] = settings.apiKey;
      headers['anthropic-version'] = '2023-06-01';
    } else {
      headers['Authorization'] = 'Bearer ' + settings.apiKey;
    }
  }
  return headers;
}
function apiBody(messages) {
  const model = settings.model || 'gemini-3.8-flash';
  const system = 'Eres un agente de código que ayuda en español. Cuando necesites leer, escribir, listar archivos o ejecutar Python, responde SOLO con un bloque ```json con {"tool": "...", "args": {...}}. Herramientas: read_file {path}, write_file {path, content}, list_files {path}, run_python {code}. El usuario aprueba cada acción antes de ejecutarse.';
  if (settings.provider === 'anthropic') {
    return { model, max_tokens: 2048, system, messages: messages.filter((m) => m.role !== 'system').map((m) => ({ role: m.role, content: m.content })) };
  }
  return { model, stream: true, messages: [{ role: 'system', content: system }, ...messages] };
}
function friendlyApiError(status, text) {
  if (status === 401 || status === 403) return 'Clave inválida o sin permiso (error ' + status + '). Revisa la clave en Ajustes.';
  if (status === 429) return 'Límite de peticiones alcanzado (error 429). Espera un momento e inténtalo de nuevo.';
  if (status === 404) return 'La URL o el modelo no existen (error 404). Revisa la URL de la API y el modelo en Ajustes.';
  if (status >= 500) return 'El servidor de la API falló (error ' + status + '). Inténtalo más tarde.';
  return 'La API respondió con error ' + status + (text ? ': ' + text.slice(0, 200) : '') + '.';
}
async function streamFromApi(messages, onChunk, signal) {
  const isAnthropic = settings.provider === 'anthropic';
  const body = apiBody(messages);
  if (isAnthropic) body.stream = true;
  const res = await fetch(settings.apiUrl, { method: 'POST', headers: apiHeaders(), body: JSON.stringify(body), signal });
  if (!res.ok) throw new Error(friendlyApiError(res.status, await res.text().catch(() => '')));
  if (!res.body) throw new Error('La API no devolvió un cuerpo de respuesta.');
  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  let full = '';
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const lines = buffer.split('\n');
    buffer = lines.pop();
    for (const line of lines) {
      const trimmed = line.trim();
      if (!trimmed.startsWith('data:')) continue;
      const data = trimmed.slice(5).trim();
      if (data === '[DONE]') continue;
      try {
        const json = JSON.parse(data);
        let piece = '';
        if (isAnthropic) {
          if (json.type === 'content_block_delta' && json.delta && json.delta.text) piece = json.delta.text;
          if (json.type === 'message_delta' && json.delta && json.delta.text) piece = json.delta.text;
        } else {
          piece = (json.choices && json.choices[0] && json.choices[0].delta && json.choices[0].delta.content) || '';
        }
        if (piece) { full += piece; onChunk(piece, full); }
      } catch (e) { /* línea incompleta, se ignora */ }
    }
  }
  return full;
}

/* ---------- Respuestas demo (sin API) ---------- */
function demoReply(userText) {
  const t = userText.toLowerCase();
  if (/(lista|muestra|qué archivos|que archivos|mis archivos)/.test(t)) {
    return 'Voy a revisar tus archivos primero:\n\n```json\n{"tool": "list_files", "args": {"path": "/"}} \n```';
  }
  if (/crea(r)? (un )?archivo|nuevo archivo|escribe (un )?archivo/.test(t)) {
    const name = (userText.match(/([A-Za-z0-9_.-]+\.(py|js|html|css|md|txt))/) || [])[1] || 'saludo.py';
    return 'Creo el archivo **' + name + '** con un ejemplo:\n\n```json\n{"tool": "write_file", "args": {"path": "/' + name + '", "content": "print(\\"Hola desde ' + name + ' 👋\\")\\n"}} \n```';
  }
  if (/python|ejecuta|código|programa|suma|hola/.test(t)) {
    return 'Aquí tienes un ejemplo en Python. Puedes pulsar **Ejecutar** en el bloque:\n\n```python\ndef saludar(nombre):\n    return f"Hola, {nombre} 👋"\n\nprint(saludar("Ángel"))\nprint("La suma de 2 + 3 es:", 2 + 3)\n```\n\n¿Quieres que lo guarde en un archivo o que haga otro ejemplo?';
  }
  if (/lee|abre|muestra el contenido|contenido de/.test(t)) {
    const name = (userText.match(/([A-Za-z0-9_.\/-]+\.(py|js|html|css|md|txt))/) || [])[1] || 'main.py';
    return 'Leo el archivo **' + name + '**:\n\n```json\n{"tool": "read_file", "args": {"path": "/' + name.replace(/^\//, '') + '"}} \n```';
  }
  return 'Entendido. En modo demo puedo:\n\n- **Listar tus archivos** ("lista mis archivos")\n- **Crear un archivo** ("crea un archivo saludo.py")\n- **Leer un archivo** ("lee main.py")\n- **Mostrar y ejecutar Python** ("haz un ejemplo de Python")\n\nConfigura una API en **Ajustes** para respuestas reales con un modelo de IA.';
}
async function streamDemo(text, onChunk) {
  let full = '';
  const parts = text.split(/(?<=[.!?]\n|\n\n)/).filter(Boolean);
  for (const part of parts) {
    if (stopRequested) break;
    for (let i = 0; i < part.length; i += 6) {
      if (stopRequested) break;
      const chunk = part.slice(i, i + 6);
      full += chunk;
      onChunk(chunk, full);
      await sleep(settings.turbo ? 6 : 18);
    }
  }
  return full;
}

/* ---------- Flujo del agente ---------- */
async function agentTurn(userText) {
  setAgentBusy(true);
  stopRequested = false;
  const messages = [{ role: 'user', content: userText }];
  const historyForApi = chatHistory.filter((m) => !m.error).slice(-12).map((m) => ({ role: m.role, content: m.content }));
  try {
    let steps = 0;
    let currentText = userText;
    while (steps < MAX_AGENT_STEPS) {
      if (stopRequested) { pushChat('agent', 'Detenido por ti.'); break; }
      steps++;
      setChatStatus('El agente está pensando…');
      const bubble = addChatMessage('agent', '');
      let full = '';
      const renderChunk = (chunk, total) => {
        full = total;
        bubble.innerHTML = renderMarkdown(total);
        enhanceCodeBlocks(bubble);
        $('chat-messages').scrollTop = $('chat-messages').scrollHeight;
      };
      if (!navigator.onLine) throw new Error('Sin conexión a internet. Revisa tu red e inténtalo de nuevo.');
      if (settings.apiUrl) {
        const controller = new AbortController();
        const stopWatcher = setInterval(() => { if (stopRequested) controller.abort(); }, 200);
        try {
          full = await streamFromApi([...historyForApi, { role: 'user', content: currentText }], renderChunk, controller.signal);
        } finally { clearInterval(stopWatcher); }
      } else {
        full = await streamDemo(demoReply(currentText), renderChunk);
      }
      setChatStatus('');
      const calls = extractToolCalls(full);
      const visible = stripToolJson(full);
      bubble.innerHTML = renderMarkdown(visible || full);
      enhanceCodeBlocks(bubble);
      chatHistory.push({ role: 'agent', content: visible || full });
      persistChat();
      if (!calls.length) break;
      const results = [];
      for (const call of calls) {
        if (stopRequested) { results.push('Cancelado por el usuario.'); break; }
        const approved = await askToolApproval(call);
        if (!approved) { results.push('El usuario rechazó ' + call.tool + '.'); continue; }
        setChatStatus('Ejecutando ' + call.tool + '…');
        try {
          const out = await executeTool(call);
          results.push(out);
        } catch (e) {
          results.push('Error en ' + call.tool + ': ' + e.message);
        }
      }
      setChatStatus('');
      currentText = 'Resultado de las herramientas:\n' + results.join('\n\n');
      if (stopRequested) break;
    }
    if (steps >= MAX_AGENT_STEPS) pushChat('agent', 'Llegué al límite de 10 pasos para este mensaje. Puedes pedirme que continúe.');
  } catch (e) {
    const msg = e && e.name === 'AbortError' ? 'Detenido por ti.' : (e && e.message ? e.message : 'Ocurrió un error inesperado.');
    if (e && e.name === 'AbortError') pushChat('agent', msg);
    else pushChat('agent', '⚠️ ' + msg, true);
  } finally {
    setChatStatus('');
    setAgentBusy(false);
  }
}

$('chat-form').addEventListener('submit', (e) => {
  e.preventDefault();
  if (agentBusy) return;
  const text = $('chat-input').value.trim();
  if (!text) return;
  $('chat-input').value = '';
  pushChat('user', text);
  agentTurn(text);
});

/* ---------- Controles del chat: modelo, Turbo, micrófono, nueva conversación ---------- */
function syncTurboButton() {
  const btn = $('turbo-btn');
  if (!btn) return;
  btn.setAttribute('aria-pressed', settings.turbo ? 'true' : 'false');
  btn.classList.toggle('on', !!settings.turbo);
}
const chatModelEl = $('chat-model');
if (chatModelEl) {
  chatModelEl.addEventListener('change', () => {
    settings = saveSettings({ model: chatModelEl.value });
    const setModel = $('set-model');
    if (setModel) setModel.value = chatModelEl.value;
  });
}
const turboBtn = $('turbo-btn');
if (turboBtn) {
  turboBtn.addEventListener('click', () => {
    settings = saveSettings({ turbo: !settings.turbo });
    syncTurboButton();
  });
}
const micBtn = $('mic-btn');
if (micBtn) {
  micBtn.addEventListener('click', () => {
    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SR) { setChatStatus('El dictado por voz no está disponible en este navegador.'); setTimeout(() => setChatStatus(''), 2500); return; }
    const rec = new SR();
    rec.lang = 'es-MX';
    rec.interimResults = false;
    micBtn.classList.add('listening');
    rec.onresult = (e) => {
      const t = e.results[0][0].transcript;
      const input = $('chat-input');
      input.value = (input.value + ' ' + t).trim();
      input.focus();
    };
    rec.onend = () => micBtn.classList.remove('listening');
    rec.onerror = () => { micBtn.classList.remove('listening'); setChatStatus('No se pudo usar el micrófono.'); setTimeout(() => setChatStatus(''), 2500); };
    try { rec.start(); } catch (e) { micBtn.classList.remove('listening'); }
  });
}
const attachBtn = $('chat-attach');
if (attachBtn) attachBtn.addEventListener('click', () => $('fs-import-input').click());
const newChatBtn = $('new-chat-btn');
if (newChatBtn) {
  newChatBtn.addEventListener('click', () => {
    if (agentBusy) return;
    chatHistory = [];
    persistChat();
    renderChatHistory();
  });
}

/* ---------- Archivos: interfaz ---------- */
let fsCurrentDir = '/';
let editorCurrentFile = null;

async function renderFileList() {
  const listEl = $('fs-list');
  if (!listEl) return;
  $('fs-path').textContent = fsCurrentDir;
  const fsTitle = $('fs-title');
  if (fsTitle) fsTitle.textContent = fsCurrentDir === '/' ? 'antigravity-web' : baseName(fsCurrentDir);
  const items = await fsListDir(fsCurrentDir);
  listEl.innerHTML = '';
  if (!items.length) {
    const li = document.createElement('li');
    li.className = 'fs-empty';
    li.textContent = 'Carpeta vacía. Crea un archivo o una carpeta.';
    listEl.appendChild(li);
    return;
  }
  for (const item of items) {
    const li = document.createElement('li');
    li.className = 'fs-item';
    const icon = document.createElement('span');
    icon.textContent = item.type === 'dir' ? '📁' : '📄';
    icon.setAttribute('aria-hidden', 'true');
    const nameBtn = document.createElement('button');
    nameBtn.type = 'button'; nameBtn.className = 'fs-name'; nameBtn.textContent = baseName(item.path);
    nameBtn.addEventListener('click', async () => {
      if (item.type === 'dir') { fsCurrentDir = item.path; await renderFileList(); }
      else { await openInEditor(item.path); showScreen('editor'); }
    });
    const meta = document.createElement('span');
    meta.className = 'fs-meta';
    meta.textContent = item.type === 'dir' ? 'carpeta' : ((item.content || '').length + ' caracteres');
    const renameBtn = document.createElement('button');
    renameBtn.type = 'button'; renameBtn.className = 'btn btn-sm'; renameBtn.textContent = 'Renombrar';
    renameBtn.addEventListener('click', async () => {
      const next = window.prompt('Nuevo nombre:', baseName(item.path));
      if (!next || next === baseName(item.path)) return;
      try { await fsRename(item.path, joinPath(parentPath(item.path), next)); await renderFileList(); }
      catch (e) { window.alert(e.message); }
    });
    const delBtn = document.createElement('button');
    delBtn.type = 'button'; delBtn.className = 'btn btn-sm'; delBtn.textContent = 'Borrar';
    delBtn.addEventListener('click', async () => {
      if (!window.confirm('¿Borrar ' + item.path + '?')) return;
      await fsDeleteRecursive(item.path);
      if (editorCurrentFile === item.path) editorCurrentFile = null;
      await renderFileList();
    });
    li.append(icon, nameBtn, meta, renameBtn, delBtn);
    listEl.appendChild(li);
  }
}
$('fs-up').addEventListener('click', async () => { fsCurrentDir = parentPath(fsCurrentDir); await renderFileList(); });
$('fs-new-file').addEventListener('click', async () => {
  const name = window.prompt('Nombre del archivo (por ejemplo, notas.py):');
  if (!name) return;
  try {
    await fsWriteFile(joinPath(fsCurrentDir, name), '');
    await renderFileList();
    await openInEditor(joinPath(fsCurrentDir, name));
    showScreen('editor');
  } catch (e) { window.alert(e.message); }
});
$('fs-new-dir').addEventListener('click', async () => {
  const name = window.prompt('Nombre de la carpeta:');
  if (!name) return;
  await fsEnsureDir(joinPath(fsCurrentDir, name));
  await renderFileList();
});

/* Importar / exportar zip */
function loadScriptOnce(src) {
  return new Promise((resolve, reject) => {
    if (document.querySelector('script[src="' + src + '"]')) return resolve();
    const s = document.createElement('script');
    s.src = src; s.onload = resolve; s.onerror = () => reject(new Error('No se pudo cargar ' + src));
    document.head.appendChild(s);
  });
}
const JSZIP_URL = 'https://cdnjs.cloudflare.com/ajax/libs/jszip/3.10.1/jszip.min.js';
$('fs-import').addEventListener('click', () => $('fs-import-input').click());
$('fs-import-input').addEventListener('change', async (e) => {
  const files = Array.from(e.target.files || []);
  for (const f of files) {
    try {
      const text = await f.text();
      await fsWriteFile(joinPath(fsCurrentDir, f.name), text);
    } catch (err) { window.alert('No se pudo importar ' + f.name + ': ' + err.message); }
  }
  e.target.value = '';
  await renderFileList();
});
$('fs-export').addEventListener('click', async () => {
  try {
    await loadScriptOnce(JSZIP_URL);
    const zip = new window.JSZip();
    const all = await fsAll();
    for (const entry of all) {
      if (entry.type === 'file') zip.file(entry.path.replace(/^\//, ''), entry.content);
    }
    const blob = await zip.generateAsync({ type: 'blob' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = 'antigravity-web-archivos.zip';
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 5000);
  } catch (err) {
    window.alert('No se pudo exportar el zip: ' + err.message);
  }
});

/* ---------- Editor (CodeMirror 6 con respaldo simple) ---------- */
let cmView = null;
let cmLoaded = false;
let editorReady = false;
const LANG_LOADERS = {
  py: () => import('@codemirror/lang-python').then((m) => m.python()),
  python: () => import('@codemirror/lang-python').then((m) => m.python()),
  js: () => import('@codemirror/lang-javascript').then((m) => m.javascript()),
  javascript: () => import('@codemirror/lang-javascript').then((m) => m.javascript()),
  html: () => import('@codemirror/lang-html').then((m) => m.html()),
  htm: () => import('@codemirror/lang-html').then((m) => m.html()),
  css: () => import('@codemirror/lang-css').then((m) => m.css()),
  md: () => import('@codemirror/lang-markdown').then((m) => m.markdown()),
  markdown: () => import('@codemirror/lang-markdown').then((m) => m.markdown())
};
function editorText() {
  if (cmView) return cmView.state.doc.toString();
  return $('editor-fallback').value;
}
function setEditorText(text) {
  if (cmView) {
    cmView.dispatch({ changes: { from: 0, to: cmView.state.doc.length, insert: text } });
  } else {
    $('editor-fallback').value = text;
  }
}
let saveTimer = null;
function scheduleSave() {
  $('editor-saved').textContent = 'Guardando…';
  clearTimeout(saveTimer);
  saveTimer = setTimeout(async () => {
    if (!editorCurrentFile) return;
    try {
      await fsWriteFile(editorCurrentFile, editorText());
      $('editor-saved').textContent = 'Guardado ' + nowTime();
    } catch (e) { $('editor-saved').textContent = 'Error al guardar'; }
  }, 600);
}
async function ensureEditor() {
  if (editorReady) return;
  editorReady = true;
  if (!editorCurrentFile) {
    const files = (await fsAll()).filter((e) => e.type === 'file');
    editorCurrentFile = files.length ? files[0].path : '/main.py';
  }
  await refreshEditorFileList();
  try {
    const [{ EditorView, basicSetup }, { EditorState }] = await Promise.all([
      import('@codemirror/view').then(async (view) => {
        const basic = await import('@codemirror/basic-setup');
        return { EditorView: view.EditorView, basicSetup: basic.basicSetup };
      }),
      import('@codemirror/state')
    ]);
    const lang = LANG_LOADERS[extOf(editorCurrentFile)];
    const extensions = [basicSetup, EditorView.updateListener.of(() => scheduleSave())];
    if (lang) { try { extensions.push(await lang()); } catch (e) {} }
    const content = await fsReadFile(editorCurrentFile).catch(() => '');
    cmView = new EditorView({
      state: EditorState.create({ doc: content, extensions }),
      parent: $('editor-wrap')
    });
    $('editor-fallback').hidden = true;
    cmLoaded = true;
  } catch (e) {
    cmLoaded = false;
    $('editor-fallback').hidden = false;
    $('editor-fallback').value = await fsReadFile(editorCurrentFile).catch(() => '');
    $('editor-fallback').addEventListener('input', scheduleSave);
  }
}
async function refreshEditorFileList() {
  const sel = $('editor-file');
  const files = (await fsAll()).filter((e) => e.type === 'file').sort((a, b) => a.path.localeCompare(b.path));
  sel.innerHTML = '';
  for (const f of files) {
    const opt = document.createElement('option');
    opt.value = f.path; opt.textContent = f.path;
    if (f.path === editorCurrentFile) opt.selected = true;
    sel.appendChild(opt);
  }
}
async function openInEditor(path) {
  editorCurrentFile = normPath(path);
  await refreshEditorFileList();
  if (cmView) {
    const lang = LANG_LOADERS[extOf(editorCurrentFile)];
    if (lang) {
      try {
        const ext = await lang();
        cmView.dispatch({ effects: [] });
        setEditorText(await fsReadFile(editorCurrentFile).catch(() => ''));
      } catch (e) { setEditorText(await fsReadFile(editorCurrentFile).catch(() => '')); }
    } else {
      setEditorText(await fsReadFile(editorCurrentFile).catch(() => ''));
    }
  } else if (editorReady) {
    $('editor-fallback').value = await fsReadFile(editorCurrentFile).catch(() => '');
  }
  $('editor-saved').textContent = 'Guardado';
}
$('editor-file').addEventListener('change', async (e) => { await openInEditor(e.target.value); });

/* ---------- Terminal + Pyodide ---------- */
let pyodide = null;
let pyodideLoading = null;
let termCwd = '/';
const PYODIDE_URL = 'https://cdn.jsdelivr.net/pyodide/v0.26.4/full/pyodide.js';

function termPrint(text, cls) {
  const out = $('term-output');
  const line = document.createElement('div');
  if (cls) line.className = cls;
  line.textContent = text;
  out.appendChild(line);
  out.scrollTop = out.scrollHeight;
}
function termFocus() { $('term-input').focus({ preventScroll: true }); }

async function ensurePyodide() {
  if (pyodide) return pyodide;
  if (pyodideLoading) return pyodideLoading;
  $('py-progress').hidden = false;
  pyodideLoading = (async () => {
    try {
      await loadScriptOnce(PYODIDE_URL);
      $('py-progress-text').textContent = '50%';
      $('py-progress-bar').value = 50;
      pyodide = await window.loadPyodide({ indexURL: 'https://cdn.jsdelivr.net/pyodide/v0.26.4/full/' });
      $('py-progress-text').textContent = '100%';
      $('py-progress-bar').value = 100;
      await sleep(300);
      $('py-progress').hidden = true;
      return pyodide;
    } catch (e) {
      $('py-progress').hidden = true;
      pyodideLoading = null;
      throw new Error('No se pudo cargar Pyodide (revisa tu conexión): ' + e.message);
    }
  })();
  return pyodideLoading;
}
async function runPythonCode(code, label) {
  try {
    termPrint('— Ejecutando Python (' + label + ') —', 'term-ok');
    const py = await ensurePyodide();
    let output = '';
    py.setStdout({ batched: (s) => { output += s + '\n'; } });
    py.setStderr({ batched: (s) => { output += s + '\n'; } });
    try {
      await py.runPythonAsync(code);
    } catch (e) {
      output += 'Error: ' + e.message + '\n';
    }
    const result = output.trim();
    termPrint(result || '(sin salida)');
    return result;
  } catch (e) {
    const msg = 'Error: ' + e.message;
    termPrint(msg, 'term-err');
    return msg;
  }
}
function resolveTermPath(arg) {
  if (!arg) return termCwd;
  if (arg.startsWith('/')) return normPath(arg);
  return normPath(termCwd + '/' + arg);
}
function parseCommand(line) {
  const parts = [];
  let cur = ''; let quote = null;
  for (const ch of line) {
    if (quote) {
      if (ch === quote) quote = null; else cur += ch;
    } else if (ch === '"' || ch === "'") { quote = ch; }
    else if (ch === ' ') { if (cur) { parts.push(cur); cur = ''; } }
    else cur += ch;
  }
  if (cur) parts.push(cur);
  return parts;
}
async function runShellCommand(line) {
  const args = parseCommand(line);
  const cmd = (args[0] || '').toLowerCase();
  const rest = args.slice(1);
  switch (cmd) {
    case '': return;
    case 'help': {
      termPrint('Comandos: ls [carpeta] · cat <archivo> · cd <carpeta> · mkdir <carpeta> · rm <ruta> · echo <texto> · pwd · clear · help · python <archivo> · py <código Python>');
      return;
    }
    case 'pwd': termPrint(termCwd); return;
    case 'clear': $('term-output').innerHTML = ''; return;
    case 'ls': {
      const dir = resolveTermPath(rest[0] || termCwd);
      const items = await fsListDir(dir);
      termPrint(items.length ? items.map((i) => (i.type === 'dir' ? '📁 ' : '📄 ') + baseName(i.path)).join('  ') : '(vacío)');
      return;
    }
    case 'cat': {
      if (!rest[0]) { termPrint('Uso: cat <archivo>', 'term-err'); return; }
      try { termPrint(await fsReadFile(resolveTermPath(rest[0]))); }
      catch (e) { termPrint('Error: ' + e.message, 'term-err'); }
      return;
    }
    case 'cd': {
      const target = resolveTermPath(rest[0] || '/');
      if (target === '/') { termCwd = '/'; return; }
      const entry = await fsGet(target);
      if (!entry || entry.type !== 'dir') { termPrint('Error: carpeta no encontrada: ' + target, 'term-err'); return; }
      termCwd = target;
      return;
    }
    case 'mkdir': {
      if (!rest[0]) { termPrint('Uso: mkdir <carpeta>', 'term-err'); return; }
      await fsEnsureDir(resolveTermPath(rest[0]));
      termPrint('Carpeta creada: ' + resolveTermPath(rest[0]));
      return;
    }
    case 'rm': {
      if (!rest[0]) { termPrint('Uso: rm <ruta>', 'term-err'); return; }
      const target = resolveTermPath(rest[0]);
      if (target === '/') { termPrint('Error: no se puede borrar la raíz.', 'term-err'); return; }
      await fsDeleteRecursive(target);
      termPrint('Borrado: ' + target);
      return;
    }
    case 'echo': termPrint(rest.join(' ')); return;
    case 'python': {
      if (!rest[0]) { termPrint('Uso: python <archivo.py>', 'term-err'); return; }
      const code = await fsReadFile(resolveTermPath(rest[0])).catch((e) => { termPrint('Error: ' + e.message, 'term-err'); return null; });
      if (code !== null) await runPythonCode(code, rest[0]);
      return;
    }
    case 'py': {
      const code = line.replace(/^py\s+/i, '');
      if (!code) { termPrint('Uso: py <código Python>', 'term-err'); return; }
      await runPythonCode(code, 'terminal');
      return;
    }
    default:
      termPrint('Comando no encontrado: ' + cmd + '. Escribe help.', 'term-err');
  }
}
$('term-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  const input = $('term-input');
  const line = input.value.trim();
  if (!line) return;
  input.value = '';
  termPrint('$ ' + line, 'term-cmd');
  await runShellCommand(line);
});

/* ---------- Ajustes: interfaz ---------- */
function fillSettingsForm() {
  $('set-api-url').value = settings.apiUrl;
  $('set-provider').value = settings.provider;
  $('set-model').value = settings.model;
  $('set-api-key').value = settings.apiKey;
  $('set-theme').value = settings.theme;
  const chatModel = $('chat-model');
  if (chatModel) chatModel.value = settings.model;
  syncTurboButton();
}
$('settings-form').addEventListener('submit', (e) => {
  e.preventDefault();
  settings = saveSettings({
    apiUrl: $('set-api-url').value.trim(),
    provider: $('set-provider').value,
    model: $('set-model').value.trim() || 'gemini-3.8-flash',
    apiKey: $('set-api-key').value,
    theme: $('set-theme').value
  });
  const chatModel = $('chat-model');
  if (chatModel) chatModel.value = settings.model;
  syncTurboButton();
  const note = $('settings-saved');
  note.hidden = false;
  setTimeout(() => { note.hidden = true; }, 2500);
});
$('set-clear').addEventListener('click', async () => {
  if (!window.confirm('¿Borrar TODOS los datos (archivos, chat y ajustes)?')) return;
  const db = await openDB();
  db.close();
  await new Promise((res, rej) => { const r = indexedDB.deleteDatabase(DB_NAME); r.onsuccess = res; r.onerror = () => rej(r.error); });
  localStorage.removeItem(CHAT_KEY);
  localStorage.removeItem(SETTINGS_KEY);
  dbPromise = null;
  chatHistory = [];
  await fsSeed();
  renderChatHistory();
  termPrint('Datos borrados. Archivos de ejemplo restaurados.', 'term-ok');
  window.alert('Datos borrados.');
});

/* ---------- Inicio ---------- */
(async function init() {
  try { await fsSeed(); } catch (e) { /* IndexedDB no disponible: la app sigue en modo limitado */ }
  fillSettingsForm();
  renderChatHistory();
  await renderFileList();
  termPrint('Antigravity Web — terminal lista. Escribe help para ver los comandos.');
  termPrint('Python se carga solo cuando lo usas (Pyodide).');
  /* Pantalla de inicio: se oculta sola cuando la app está lista. */
  const splash = $('splash');
  if (splash) {
    setTimeout(() => { const s = $('splash-status'); if (s) s.textContent = 'Iniciando agente…'; }, 900);
    setTimeout(() => { splash.classList.add('done'); setTimeout(() => splash.remove(), 600); }, 1700);
  }
})();
