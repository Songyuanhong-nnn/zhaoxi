# 朝夕 Zhaoxi

<div align="center">

<img src="../assets/img/cover-16x9.jpg" alt="朝夕 Zhaoxi" width="100%" />

**Una frase se convierte en agenda, te concentras como en un pequeño pueblo y cada día es tu propia obra.**  
App de planificación, hábitos y concentración local-first: Android nativo + PWA web multiplataforma + escritorio Windows.

[![Release](https://img.shields.io/github/v/release/Songyuanhong-nnn/zhaoxi?color=0E7C74&label=release)](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest)
[![Platform](https://img.shields.io/badge/platform-Android%208.0%2B%20%C2%B7%20Web%20%C2%B7%20Windows-2BC0AE)](https://songyuanhong-nnn.github.io/zhaoxi/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF)](https://kotlinlang.org)

**Idiomas / Languages:**
[简体中文](../../README.md) · [English](../../README.en.md) · [日本語](../../README.ja.md) · [한국어](../../README.ko.md) · [Deutsch](de.md) · [Français](fr.md) · **Español** · [Русский](ru.md)

[Descargar APK](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) · [Abrir versión web](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) · [Sitio web](https://songyuanhong-nnn.github.io/zhaoxi/) · [Cambios](https://github.com/songyuanhong-nnn/zhaoxi/blob/main/CHANGELOG.md)

</div>

---

## Qué es esto

Zhaoxi es una app de planificación y concentración **local-first**. Escribe una frase y cuatro puertas deterministas la convierten en tarea / examen / reunión / encargo con fecha y hora. Hoy, Calendario, Concentración y Mi trabajan juntos; los datos se quedan en el dispositivo, sin registro y sin conexión.

- **Análisis en una frase**: puertas de tiempo, objetivo, tipo y recordatorio; lenguaje coloquial, fechas relativas, rangos y plazos
- **Hoy y Calendario**: agenda del día, tira semanal, calendario mensual, planificación inteligente, libro de cuentas aparte
- **Hábitos y widget**: calendario de hábitos + widget 4×4 para registrar sin abrir la app
- **Concentración · Pueblo píxel**: temporizador de taller para ganar monedas; 8 habitantes generativos con horarios, memoria y charla
- **Horario y exámenes**: OCR sin conexión para cuadrículas de horario y comprobantes de examen
- **Herramientas**: vocabulario de inglés, noticias diarias, calculadora de matrices, traductor de pantalla, diario
- **Control remoto y transferencia**: trackpad remoto e intercambio de fotos / vídeos / documentos por el mismo Wi-Fi, punto de acceso o Bluetooth
- **IA y MCP opcionales**: conecta tu modelo compatible con OpenAI o deja que el asistente del móvil lea y escriba por MCP

## Funciones principales

| Módulo | Qué hace |
|---|---|
| Análisis inteligente | Cuatro puertas (tiempo / objetivo / tipo / recordatorio): lenguaje hablado, fechas relativas, rangos, plazos |
| Hoy y Calendario | Agenda por urgencia, tira semanal, vista mensual, planificación, cuentas |
| Hábitos y widget | Etiquetas y calendario de hábitos; widget 4×4 con columnas y confirmación |
| Concentración · Pueblo | Temporizador de taller con monedas; 8 habitantes con memoria, horarios, chat y afinidad; sala compartida |
| Horario y exámenes | OCR sin conexión para horarios y comprobantes; clases y exámenes aparecen en Calendario y Hoy |
| Herramientas | Control del móvil y transferencia, vocabulario, noticias, matriz, traductor, diario |
| Transferencia | Canal propio (TCP 47812 / Bluetooth), hasta 2 GB, SHA-256, bidireccional |
| Actualización y copia | Comprobación e instalación de GitHub Release en la app; exportar / importar JSON |

## Novedades de v2.14.0

- **Pueblo píxel compartido en Android, Web y PC**: crea o únete a un mundo LAN (el móvil, el navegador o un PC Windows pueden ser anfitrión) o a una sala en la nube. Cada usuario controla su propio NPC en un mapa 1280×820 con 12 huertos detallados, 58 puntos interactivos, NPC de cumpleaños y fechas festivas exactas. En la web, pulsa «进入共享世界».
- **Verificación real de Star en GitHub**: consulta pública de la lista de estrellas (solo consulta) y verificación personal con token temporal (no se guarda), con deduplicación en servidor por ID de GitHub y cuenta antes de dar +20 monedas.
- **Concentración y pulido**: 12 ruidos blancos mezclables con temporizador, 2048 animado (deslizamiento, fusión y aparición), variantes Schulte y clasificación, página Hoy reorganizada, secretario integrado en detalles/mapa/contabilidad/captura, inicio puro sin tareas de ejemplo, tareas pasadas en Historial y animaciones de transición en toda la app.
- **Guía de API Key de Amap para principiantes**: 5 pasos ilustrados para una clave de Web Service con prueba real y traducción de códigos de error.

## Novedades de v2.14.0

- **Hoy y Calendario más limpios**: clima + meta del día en una sola tarjeta principal (explicación del cojín incluida); Hoy solo muestra dos tarjetas (proceso próximo y tarea próxima, cumpleaños primero, completadas ocultas, solo la más cercana abierta); salud, inglés y cena en un bloque plegable; noticias según tu especialidad; Calendario solo con las pestañas «Calendario | Cuentas» y el historial y la sincronización móvil arriba a la derecha.
- **Títulos nominales y cuotas de IA (clave en el servidor)**: títulos locales más cortos; análisis con Agnes AI gratis **2 veces al día por usuario** (análisis local ilimitado y gratis) y verificación IA de OCR de fotos con baja confianza (<85 %) **4 veces al mes gratis** (solo texto enmascarado, sin fotos, reembolso automático de cuota si falla). Créditos extra con **códigos de invitación** o **paquetes de créditos** (sin doble abono).
- **Conflictos, avisos previos y puente con IA**: solapamientos confirmados (conservar/reemplazar/borrar), avisos 10/30 min, 1 h, 1 día antes; compartir, procesar texto seleccionado, portapapeles y prompt de exportación de memoria.
- **MatrixReducer externo y doble modo de concentración**: instalación directa desde Releases de MatrixReducer (SHA-256); alterna entre Concentración Clásica minimalista (ajustes plegados) y Modo Pueblo (inicio en un toque); ruido blanco que se apaga sin fallos al desmarcar; fotos de recuerdo en la Memoria; subir avatar y cambiar nombre; transición de Ajustes suave. **267** pruebas JUnit superadas.

## Descarga y uso

### Descarga

| Plataforma | Cómo | Nota |
|---|---|---|
| Android | [`zhaoxi-v2.14.0.apk`](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) | Android 8.0+, arm64-v8a, ~19.0 MB, OCR sin conexión incluido |
| Windows | `zhaoxi-pc-v2.14.0.exe` (Releases) | Doble clic: abre la misma app web en una ventana de Edge / Chrome |
| iPhone / iPad | Abrir la [app web](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) → Compartir → Añadir a inicio | PWA, funciona sin conexión; carcasa nativa con el código iOS firmado en Xcode |
| Cualquier sistema | Abrir la [app web](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) en el navegador | PWA multiplataforma; comparte sala de concentración Wi-Fi con Android |

### Empezar en tres pasos

1. Instalar y abrir; completar la revisión inicial de permisos (notificaciones / alarmas exactas / segundo plano, puede ser después)
2. Tocar el « ＋ » naranja de abajo, escribir una frase, revisar el resultado y subirlo a la agenda
3. En « Mi → Herramientas » abrir calendario de hábitos, widget, vocabulario, control remoto y transferencia

## Capturas

| Hoy | Mi · Herramientas | Concentración |
|---|---|---|
| <img src="../assets/img/shot-today.jpg" width="240" /> | <img src="../assets/img/shot-me.jpg" width="240" /> | <img src="../assets/img/shot-focus.jpg" width="240" /> |

## Más

- **Datos y privacidad**: Todo se guarda en el dispositivo por defecto. IA y MCP son opcionales; la copia JSON permite cambiar de dispositivo.
- **Límites de plataforma**: La concentración forzada en web depende del navegador (se registran cambios de pestaña). iOS es PWA o código autofirmado. HarmonyOS NEXT no instala APK de Android.
- **Compilación**: `gradle :app:testDebugUnitTest` ejecuta 267 pruebas unitarias; `gradle :app:assembleRelease` genera el APK. App web en `webapp/` (Node 18+, `node webapp/server.mjs` abre una sala LAN).
- **Stack**: JDK 21 · Gradle 8.13 · AGP 8.12 · Kotlin 2.2 · Jetpack Compose; minSdk 26, targetSdk 35.
- **Cambios**: Detalle por versión en [CHANGELOG.md](https://github.com/songyuanhong-nnn/zhaoxi/blob/main/CHANGELOG.md). Versión actual: v2.14.0.

---

Autor: Banana · [GitHub](https://github.com/Songyuanhong-nnn)
