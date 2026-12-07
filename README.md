<p align="center">
  <img src="astrogravity-logo.png" alt="Logo de Astrogravity, una letra A con degradado de colores" width="160">
</p>

<h1 align="center">Astrogravity: agente de código con IA para Android</h1>

<p align="center">
  Programa con un agente de IA directamente en tu celular Android.<br>
  Terminal Linux ARM64 local con <code>bash</code>, <code>python3</code> y <code>git</code>, sin necesidad de PC.
</p>

<p align="center">
  <a href="../../releases/latest"><b>Descargar APK</b></a> ·
  <a href="https://cruzangelsaid34.github.io/Antigravity/"><b>Página web</b></a>
</p>

<p align="center">
  Por <b>Angel Said</b>
</p>

<p align="center">
  <img alt="Licencia AGPL-3.0" src="https://img.shields.io/badge/licencia-AGPL--3.0-blue">
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-3ddc84">
  <img alt="arm64-v8a" src="https://img.shields.io/badge/arch-arm64--v8a-informational">
</p>

---

## ¿Qué es?

Astrogravity es una app gratuita y de código abierto para Android, hecha con Kotlin y Jetpack Compose. Te permite programar con un asistente de código con inteligencia artificial desde el teléfono: escribe y edita código, usa una terminal Linux (`bash`, `python3`, `git`) y automatiza tareas, todo en un entorno local con una interfaz pensada para pantallas táctiles.

Es una versión derivada de un proyecto de código abierto de [KuatoDev](https://github.com/KuatoDev) y colaboradores. **No es un producto oficial de Google.**

## Características

- **Interfaz móvil:** chat y editor de código con Jetpack Compose.
- **Linux local:** entorno ARM64 basado en Termux, con `bash`, `python3`, `git` y el gestor de paquetes `pkg`.
- **Agente:** usa el `language_server` de Google DeepMind, con inicio de sesión de Google por OAuth.
- **Segundo plano:** el servicio `agy-daemon` ejecuta tareas programadas (cron), vigila archivos y envía notificaciones.
- **Skills y plugins:** extensiones de la comunidad desde un catálogo.

## Requisitos

- Android 11 o superior.
- Procesador de 64 bits `arm64-v8a`.

## Instalación

1. Descarga el APK desde [Releases](../../releases/latest).
2. Ábrelo en tu teléfono y permite instalar apps de fuentes desconocidas cuando Android lo pida.
3. Abre la app e inicia sesión.

## Compilar el APK

### Con GitHub Actions (sin PC)

1. Coloca `android-build.yml` en `.github/workflows/`.
2. Ve a **Actions → Build APK (debug) → Run workflow**.
3. Al terminar, descarga el APK desde *Artifacts* o desde *Releases*.

### En tu computadora

Necesitas JDK 17 y Gradle 8.13 (o el wrapper del proyecto):

```bash
gradle assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/`.

> **Inicio de sesión con Google:** el proyecto lee la variable de entorno `AGY_OAUTH_CLIENT_SECRET` al compilar. Sin ese valor la app compila e instala, pero el login puede fallar. Define tu propio secreto si lo tienes.

## Página web (PWA)

Este repositorio también publica una página instalable en
[página web de Astrogravity](https://cruzangelsaid34.github.io/Antigravity/)
con la presentación del proyecto y un chat de demostración. **La PWA no ejecuta el agente:** solo la app nativa de Android lo hace.

## Estructura

| Ruta | Contenido |
| --- | --- |
| `app/` | Código fuente de la app Android (Kotlin) |
| `index.html`, `style.css`, `app.js`, `sw.js`, `manifest.json` | Página web / PWA |
| `.github/workflows/` | Compilación automática del APK |

## Cambios respecto al proyecto original

- Nuevo nombre y logotipo (Astrogravity).
- Página web / PWA con chat de demostración.
- Workflow para compilar el APK de depuración sin claves de firma.

El identificador interno del paquete Android se conserva del original.

## Preguntas frecuentes

**¿Astrogravity es gratis?**
Sí. Es de código abierto bajo licencia AGPL-3.0 y puedes descargar el APK sin costo desde [Releases](../../releases/latest).

**¿Puedo programar en Android sin computadora?**
Sí. La app incluye un editor de código y una terminal Linux ARM64 con `bash`, `python3` y `git`, así que puedes editar, ejecutar scripts y usar control de versiones desde el celular.

**¿Funciona en iPhone o en el navegador?**
No. La app es solo para Android 11 o superior con procesador `arm64-v8a`. La [página web](https://cruzangelsaid34.github.io/Antigravity/) es una PWA informativa con un chat de demostración y no ejecuta el agente.

**¿Es un producto oficial de Google?**
No. Es un proyecto independiente, derivado de un proyecto de código abierto de KuatoDev, y no está afiliado a Google.

**¿Por qué no puedo iniciar sesión con Google?**
Al compilar tú mismo el proyecto necesitas definir `AGY_OAUTH_CLIENT_SECRET`. Sin ese valor, el login puede fallar.

## Créditos y licencia

- **Astrogravity** (nombre, logotipo, página web y adaptaciones): Angel Said.
- Basado en un proyecto de código abierto de KuatoDev y colaboradores.
- Entorno base: [Termux](https://github.com/termux).
- Agente: Google DeepMind. Este proyecto es independiente y no está afiliado a Google.

Modificaciones © 2026 Angel Said. Distribuido bajo la licencia **GNU AGPL-3.0**. Consulta el archivo [LICENSE](LICENSE). Si modificas y distribuyes este proyecto, o lo ofreces como servicio en red, debes publicar tu código fuente bajo la misma licencia y conservar estos créditos.
