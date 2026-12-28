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

## Novedades de v2.14.3

- **22 festividades mundiales, 14 chinas primero**: Año Nuevo Lunar, Faroles, Qingming, Barcos del Dragón, Qixi, Medio Otoño… más 8 fiestas internacionales. **Calendario lunar chino exacto 2020–2060** integrado (meses bisiestos verificados en los 14.952 días), decoraciones exclusivas, bendiciones NPC y vista previa.
- **Sin atravesar objetos y orden por profundidad**: carreteras rehechas sin cruzar edificios ni huertos, colisiones completas, etiquetas de alto contraste (WCAG ≥ 4,5).
- **Bloqueo de toques en horizontal**: solo mandan el joystick y el botón de interacción; tocar el mapa ya no mueve al personaje.
- **Pesca mirando el corcho**: adiós al clic repetido; picadas falsas y zona de enganche según calidad (36 % → 12 %); **17 especies de peces** para vender, comer o regalar a amigos (también en la web).
- Gorro de Papá Noel para todo el pueblo, confeti, galletas de jengibre y tarta de cumpleaños; mapa sobre el temporizador. **290** pruebas JUnit superadas.

## Descarga y uso

### Descarga

| Plataforma | Cómo | Nota |
|---|---|---|
| Android | [`zhaoxi-v2.14.3.apk`](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) | Android 8.0+, arm64-v8a, ~19.1 MB, OCR sin conexión incluido |
| Windows | `zhaoxi-pc-v2.14.3.exe` (Releases) | Doble clic: abre la misma app web en una ventana de Edge / Chrome |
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
- **Compilación**: `gradle :app:testDebugUnitTest` ejecuta 290 pruebas unitarias; `gradle :app:assembleRelease` genera el APK. App web en `webapp/` (Node 18+, `node webapp/server.mjs` abre una sala LAN).
- **Stack**: JDK 21 · Gradle 8.13 · AGP 8.12 · Kotlin 2.2 · Jetpack Compose; minSdk 26, targetSdk 35.
- **Cambios**: Detalle por versión en [CHANGELOG.md](https://github.com/songyuanhong-nnn/zhaoxi/blob/main/CHANGELOG.md). Versión actual: v2.14.3.

---

Autor: Banana · [GitHub](https://github.com/Songyuanhong-nnn)
