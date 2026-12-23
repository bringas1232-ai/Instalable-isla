# Isla Note v2.3 · Proyecto nativo Android (Kotlin)

Mejoras incluidas en **v2.3**:
- **Apertura táctil corregida en HyperOS**: se eliminó `FLAG_LAYOUT_NO_LIMITS` (que desplazaba/bloqueaba los toques en la parte superior), se activó `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` y se añadió una zona táctil mínima garantizada con respuesta visual al tocar.
- **Color de fondo con vista previa en vivo**: paleta de 9 colores claramente distintos, aro selector activo, campo hexadecimal sincronizado y actualización directa al servicio.
- **Anti-colisión real con la isla de Xiaomi (HyperOS)**: detecta llamadas, grabadora, temporizador, música, navegación y notificaciones *focus/island* de HyperOS y permite **ocultar automáticamente tu isla** o **bajar su posición** (más botón para simularla 5 segundos).
- **Interfaz oscura refinada**: diseño limpio y sobrio sin botones chillantes.
- **Filtro anti-ruido en el asistente de voz**: la escucha continua inicia apagada por defecto y, si la activas, exige coincidencia exacta de la palabra clave + confianza mínima + un comando real para no activarse con ruido ambiental.

Configuración inicial exportada:
- Asistente: `Activo` · Palabra clave: `Bob` · Escucha continua: `Activa`
- Anti-colisión Xiaomi: `Activa`
- Color de fondo: `#1714d7` (opacidad `10%`)
- Posición inicial: X `0` · Y `5` · Ancho `80%` · Alto `100%`

## Compilar el APK gratis en GitHub Actions
1. Descomprime este `.zip`.
2. Reemplaza los archivos en tu repositorio de GitHub (asegurándote de subir también `.github/workflows/build-apk.yml`).
3. Ve a **Actions** → **Compilar APK de Isla Note** → **Run workflow**.
4. Descarga **IslaNote-APK**, descomprime e instala `app-debug.apk` encima de la versión anterior.
