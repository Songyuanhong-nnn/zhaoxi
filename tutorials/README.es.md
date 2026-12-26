# Guía de usuario de Zhaoxi v2.5.2

Zhaoxi es una app de planificación y hábitos que funciona primero sin conexión: una frase se convierte en tareas programadas, los hábitos viven en un calendario, un widget 4×4 se queda en tu pantalla de inicio y la IA solo se ejecuta cuando pulsas, usando tu propia API.

## 1. Instalación y primera apertura

Descarga el APK (unos 3.5 MB). Requiere Android 8.0 o superior. Ábrelo desde el gestor de archivos y permite «Instalar apps desconocidas».

En el primer inicio se muestra una revisión de permisos. Solo incluye una frase de ejemplo y no precarga ninguna tarea. Al pulsar «Entrar en Zhaoxi», Hoy aparece vacío y empiezas con tres hábitos editables: Estudio, Ejercicio y Dejar de fumar y beber.


## 2. Revisión de permisos: notificaciones, alarmas exactas, segundo plano

En la pantalla inicial o en Yo → Revisión de permisos puedes comprobar y activar cada punto:

- Notificaciones: recordatorios de tareas, entregas y aviso diario de registro.
- Alarmas exactas: dispara los recordatorios a tiempo; sin permisos Android puede retrasarlos 1–3 minutos.
- Segundo plano: desactiva la optimización de batería para restaurar los recordatorios tras reiniciar.
En Xiaomi HyperOS / MIUI permite también el inicio automático y desactiva el ahorro de batería. En HarmonyOS 2–4 permite la actividad en segundo plano en los ajustes de batería/inicio de apps.


## 3. Desglose inteligente: una frase en tarjetas

Pulsa el botón central «+», escribe un párrafo como «Tengo que terminar los deberes de cálculo antes de mañana; este sábado hay una reunión; el domingo debo avisar a alguien de esta tarea» y pulsa «Empezar desglose».

Cuatro filtros locales actúan en orden: tiempo (mañana / este sábado / domingo / en dos semanas / fin de mes / 15:00), persona (avisar a alguien / hablar con el tutor), tipo (reunión / deberes / tarea) y recordatorio (reunión 30 min antes, deberes 60 min, tareas 30 min; todo el día a las 09:00).

Cada tarjeta muestra la frase detectada, fecha, hora, persona, tipo y confianza. Pulsa «Ajustar» para cambiar título, tipo, fecha, hora, persona y notas. Al pulsar «Subir todo» se guardan en el calendario: si hay algo para hoy vuelves a Hoy; si no, el calendario salta a esa fecha.

Las tareas sin hora se colocan hoy. «Antes de / para» se trata como fecha límite (23:59 por defecto).


## 4. Calendario de hábitos y widget 4×4

Pulsa el icono de diana arriba a la derecha en Hoy o abre Yo → Calendario de hábitos. Cambia de hábito con las pestañas; pulsa «+» para crear uno propio con icono y color.

Toca una fecha en la cuadrícula y pulsa «Registrar» abajo para marcarla o desmarcarla. Hoy y fechas pasadas se pueden marcar o rellenar; las futuras se bloquean. La racha se calcula al instante.

Para añadir el widget: en la página «Widget» de la app pulsa «Añadir a la pantalla de inicio». El diálogo del sistema muestra una vista previa 4×4; confirma. Si tu launcher no permite fijarlo con un toque, mantén pulsado un hueco → Widgets (o Widgets de escritorio / Widgets de ventana en HarmonyOS) → busca «Zhaoxi» → arrastra.

Dentro del widget: toca una pestaña para cambiar de hábito; toca una fecha para registrar o deshacer directamente; el botón inferior registra la fecha seleccionada (hoy por defecto); pulsa «›» o el mes para abrir el calendario de hábitos.

Compatibilidad: Android 8.0+ (colocación 4×4, cambio de pestañas, registro por fecha y sincronización probados en Android 16 con Pixel Launcher). Xiaomi HyperOS / MIUI y HarmonyOS 2–4 usan el mismo AppWidget estándar y deberían funcionar, aunque no se probaron en dispositivos físicos. HarmonyOS NEXT (5.x) ya no ejecuta APK y necesita un HAP nativo aparte.


## 5. Agente de IA: trae tu propio modelo

En Yo → AI Agent introduce una Base URL (por ejemplo https://api.openai.com/v1 o cualquier endpoint compatible con OpenAI Chat Completions), la API Key y el nombre del modelo. Pulsa «Probar conexión» y luego «Guardar».

Abre cualquier tarea → detalle → elige «Desglose detallado», «Tutoría de deberes» o «Diseñar un plan» en la tarjeta AI Assistant. El resultado sigue ese modo: pasos y tiempos, explicación con resolución guiada o hitos y planes de riesgo.

Privacidad: solo al pulsar se envían el título, tipo, hora, persona, notas y frase original de la tarea actual. La API Key permanece en el dispositivo, nunca se incluye en las exportaciones ni pasa por servidores nuestros. Solo se permite https; para depuración local se aceptan http://10.0.2.2, http://localhost y http://127.0.0.1.


## 6. Insignias, exportación y borrado

Yo → Insignias desbloquea de forma permanente 12 insignias según tu racha más larga: Inicio 1 / 3 / 7 días; Hábito 15 / 30 / 60 días; Largo plazo 100 / 180 / 365 días; Toda la vida 3 / 5 / 10 años.

Yo → Exportar datos con un toque guarda una copia JSON en Download/朝夕备份 (carpeta 朝夕备份) con tareas, registros, hábitos, apodo y preferencias de recordatorio diario; nunca incluye la API Key.

Borrar todos los datos elimina tareas, registros, hábitos, apodo, recordatorios y configuración de IA, y restaura los tres hábitos iniciales. No se puede deshacer: exporta antes.


## 7. Atajos al mantener pulsado el icono

Mantén pulsado el icono de la app para ver cuatro atajos: Desglose inteligente, Registro de hoy, Abrir calendario de hábitos y Ver ritmo e insignias.

«Registro de hoy» completa el registro diario al instante con confeti; «Desglose inteligente» abre directamente la pantalla de entrada.



## 8. Preguntas frecuentes

- ¿No encuentras el widget? Usa «Añadir a la pantalla de inicio» dentro de la página Widget. Algunos launchers agrupan los widgets en «Widgets de escritorio / Widgets de servicio / Widgets de ventana»; buscar «Zhaoxi» es más rápido. HarmonyOS NEXT no admite APK.
- ¿Los recordatorios llegan tarde? Activa notificaciones, alarmas exactas y segundo plano; en Xiaomi/Huawei permite el inicio automático y desactiva el ahorro de batería.
- ¿Falla la IA? Comprueba que la Base URL empiece por https:// (o sea una dirección local de depuración), que la clave y el modelo sean correctos y que haya red.
- ¿Dónde están mis datos? Solo en el almacenamiento privado del dispositivo. Desinstalar los borra; exporta antes.
- ¿Quedan tareas de demostración tras instalar encima? La versión estable no borra los datos locales antiguos; ejecuta una vez «Borrar todos los datos» en Yo.
- ¿Hay versión para iOS? Esta entrega es solo un APK de Android; iOS requeriría una app nativa en Swift.
