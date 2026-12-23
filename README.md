# Isla Note v2.4 · Proyecto nativo Android (Kotlin)

Mejoras incluidas en **v2.4**:
- **Toque directo en la cámara (HyperOS)**: nuevo servicio ligero de Accesibilidad (**Toque en cámara**) que monta la isla en la capa superior real de Android para abrirla sin bajarla de la cámara (más margen táctil inferior automático si no lo activas).
- **Anti-colisión lateral con isla de Xiaomi**: elige **Izquierda**, **Derecha** u **Ocultar** cuando Xiaomi despliega su isla nativa, ajustando **ancho, alto, redondeo circular %, separación X y altura Y** con vista previa en vivo.
- **Silueta simplificada**: solo **Cápsula** y **Barra** (se quitó *Squircle*).
- **Color de fondo instantáneo**: recarga directa en memoria sobre el servicio, trazado explícito del fondo y aumento automático de opacidad si estaba en 0%.
- **Interfaz oscura refinada** de v2.3 ahora con **8 pestañas desplazables**: `Control`, `Diseño`, `Apps`, `Notas`, `Tareas`, `Accesos`, `Asistente` y `Batería`.
- **Horizontal inteligente**: vuelve automáticamente a la cámara cada vez que giras el teléfono a horizontal y se despega más fácil cuando está fijada arriba.
- **Nuevas secciones dentro de la app**: **Notas rápidas**, **Grupos y reglas por app**, **Recordatorios de tareas** (con aviso directo a la isla) y **Accesos rápidos** (hasta 4 visibles dentro del panel desplegado).
- **Cambiar de pestaña deslizando**: desliza la pantalla a la izquierda o derecha para pasar entre las 8 pestañas sin estorbar controles ni deslizadores.
- **Actualización directa sin desinstalar**: el flujo de GitHub Actions ahora reutiliza una **firma fija** (`debug.keystore`) mediante caché y permite guardarla permanentemente en `app/islanote-debug.keystore`.

Configuración inicial exportada:
- Asistente: `Activo` · Palabra clave: `Bob` · Escucha continua: `Activa`
- Anti-colisión Xiaomi: `Activa`
- Color de fondo: `#1714d7` (opacidad `10%`)
- Posición inicial: X `0` · Y `5` · Ancho `80%` · Alto `100%`

## Compilar el APK gratis en GitHub Actions
1. Descomprime este `.zip`.
2. Reemplaza los archivos en tu repositorio de GitHub (asegurándote de subir también `.github/workflows/build-apk.yml`).
3. Ve a **Actions** → **Compilar APK de Isla Note** → **Run workflow**.
4. Descarga **IslaNote-APK**, descomprime e instala `app-debug.apk` (la primera vez con firma fija requiere desinstalar la versión anterior una sola vez; después ya se actualizará encima sin perder ajustes).
5. *(Opcional recomendado)* Descarga también el artefacto **IslaNote-Firma-Fija** y sube `islanote-debug.keystore` dentro de `app/` en tu repositorio para que la firma dure para siempre incluso si pasa mucho tiempo sin compilar.
6. *(Opcional recomendado)* En **Control → Toque en cámara (Accesibilidad)** activa **Isla Note · Toque en cámara** para que responda al primer toque justo sobre la cámara.
