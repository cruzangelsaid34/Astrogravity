'use strict';
// URL del servidor del agente. Si está vacía, el chat responde en modo demo.
// Se envía POST { messages:[{role,content}] } y se espera { reply:"texto" }.
const API_URL = '';
const KEY = 'antigravity-chat-v1';

const $ = id => document.getElementById(id);
const log = $('log'), form = $('form'), msg = $('msg');
let history = [];
try { history = JSON.parse(localStorage.getItem(KEY)) || []; } catch (e) {}

const DEMO = [
  [/apk|descarg|instal/i, 'Descarga el APK desde el botón de arriba (sección Releases) y ábrelo en un Android 11+ arm64-v8a. Android te pedirá permitir instalar apps de esta fuente.'],
  [/pwa|web|navegador/i, 'Esta página es una PWA: sirve para presentar el proyecto y probar el chat. El agente completo corre solo en la app nativa de Android.'],
  [/pkg|paquete/i, 'Con pkg instalas herramientas desde la terminal de la app:\n```\npkg install git\n```'],
  [/python|bash|git|termin/i, 'La app trae un Linux ARM64 local con bash y python3. Ejemplo:\n```\npython3 -c "print(\'hola desde Android\')"\n```'],
  [/licen|agpl|cr[eé]dit/i, 'El proyecto es de KuatoDev y colaboradores, bajo licencia AGPL-3.0. Los créditos están al final de la página.']
];
const FALLBACK = 'Modo demo: prueba preguntar por el APK, pkg, python, la PWA o la licencia.';

function esc(s){return s.replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));}

function render(role, text){
  const d = document.createElement('div');
  d.className = 'b ' + (role === 'user' ? 'me' : 'ai');
  const parts = text.split(/```(?:\w+)?\n?([\s\S]*?)```/);
  parts.forEach((p, i) => {
    if (i % 2) {
      const pre = document.createElement('pre'); pre.textContent = p.trim(); d.appendChild(pre);
      const b = document.createElement('button'); b.className = 'copy'; b.type = 'button'; b.textContent = 'Copiar';
      b.onclick = () => { (navigator.clipboard ? navigator.clipboard.writeText(p.trim()) : Promise.reject()).then(() => { b.textContent = 'Copiado'; }, () => { b.textContent = 'No se pudo copiar'; }); };
      d.appendChild(b);
    } else if (p.trim()) {
      d.appendChild(document.createTextNode(p.trim()));
      if (i < parts.length - 1) d.appendChild(document.createElement('br'));
    }
  });
  log.appendChild(d); log.scrollTop = log.scrollHeight; return d;
}
function save(){ try { localStorage.setItem(KEY, JSON.stringify(history.slice(-50))); } catch (e) {} }

async function reply(q){
  if (!API_URL) { const hit = DEMO.find(([r]) => r.test(q)); return hit ? hit[1] : FALLBACK; }
  const r = await fetch(API_URL, { method:'POST', headers:{'Content-Type':'application/json'}, body: JSON.stringify({ messages: history }) });
  if (!r.ok) throw new Error('HTTP ' + r.status);
  return (await r.json()).reply || 'El servidor no devolvió respuesta.';
}

form.addEventListener('submit', async e => {
  e.preventDefault();
  const q = msg.value.trim(); if (!q) return;
  msg.value = '';
  history.push({ role:'user', content:q }); render('user', q);
  const wait = render('assistant', '…');
  try {
    const a = await reply(q);
    wait.remove(); history.push({ role:'assistant', content:a }); render('assistant', a);
  } catch (err) {
    wait.remove(); render('assistant', 'No pude conectar con el servidor. Revisa API_URL o tu conexión e intenta de nuevo.');
  }
  save();
});
$('clear').onclick = () => { history = []; log.innerHTML = ''; save(); render('assistant', 'Historial borrado. ¿Qué quieres saber?'); };

if (API_URL) $('mode').textContent = 'Conectado a tu servidor.';
if (history.length) history.forEach(m => render(m.role, m.content));
else render('assistant', 'Hola, soy la demo de Antigravity. Pregúntame cómo instalar la app o qué incluye.');

// Instalación PWA
let deferred;
window.addEventListener('beforeinstallprompt', e => { e.preventDefault(); deferred = e; $('install').hidden = false; });
$('install').onclick = async () => { if (!deferred) return; deferred.prompt(); await deferred.userChoice; deferred = null; $('install').hidden = true; };
window.addEventListener('appinstalled', () => { $('install').hidden = true; });

if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => {});
