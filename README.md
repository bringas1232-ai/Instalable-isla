# Isla Note v2.2 · Proyecto nativo Android (Kotlin)

Incluye **panel completo dentro de la app del teléfono** (4 pestañas: **Control**, **Diseño**, **Asistente**, **Batería**), **asistente de voz personalizable** (voz femenina/masculina, permiso de micrófono, comandos personalizados, escucha por palabra clave como *"Bob abre Facebook"* y botón de micrófono dentro de la isla con sugerencias), **halo luminoso de escucha**, **borde adaptativo suave según la app abierta**, **isla horizontal arrastrable** con **deslizar izq/der para eliminar notificaciones**, **apertura directa del chat/app al tocar el mensaje**, controles rápidos reales (Linterna, Wi-Fi, Sonido, Ajustes) y compilación automática en GitHub Actions.

Configuración inicial exportada:
- Asistente: `Activo` · Palabra clave: `Bob` · Voz: `Masculina`
- Anclaje: `floating` · Forma: `capsule`
- Borde en reposo: `breathing`
- Color de fondo: `#1714d7` (opacidad `10%`)
- Posición inicial: X `0` · Y `5` · Ancho `80%` · Alto `100%`

## Compilar el APK gratis en GitHub Actions
1. Descomprime este `.zip`.
2. Reemplaza los archivos en tu repositorio de GitHub (asegurándote de subir también `.github/workflows/build-apk.yml`).
3. Ve a **Actions** → **Compilar APK de Isla Note** → **Run workflow**.
4. Descarga **IslaNote-APK**, descomprime e instala `app-debug.apk` encima de la versión anterior.
