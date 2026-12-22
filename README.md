# Isla Note · Proyecto nativo Android (Kotlin)

Este proyecto está configurado con tus ajustes actuales de **Isla Note** para tu **Xiaomi Redmi Note 14 Pro+ 5G (HyperOS)**.

- Anclaje: `floating`
- Forma: `split`
- Borde en reposo: `breathing`
- Color de fondo: `#1714d7` (opacidad `10%`)
- Posición inicial: X `0` · Y `5` · Ancho `80%` · Alto `100%`

---

## Opción 1 (la más fácil): Compilar el APK gratis en GitHub sin instalar nada

1. Descomprime este archivo `.zip`.
2. Entra a [github.com](https://github.com) y crea un **repositorio nuevo** (público o privado).
3. Sube todos los archivos de la carpeta **incluyendo la carpeta oculta `.github/workflows/build-apk.yml`**.
4. Ve a la pestaña **Actions** del repositorio → selecciona **"Compilar APK de Isla Note"** → dale a **Run workflow** (o espera 2-3 minutos si ya se disparó automáticamente).
5. Cuando termine con palomita verde, entra a la ejecución y descarga el archivo **`IslaNote-APK`** al final de la página.
6. Descomprime `IslaNote-APK.zip`, pasa `app-debug.apk` a tu Xiaomi y tócalo para instalarlo.

---

## Opción 2: Compilarlo e instalarlo directo desde Android Studio

1. Instala **Android Studio** (versión reciente).
2. Abre Android Studio → **Open** → selecciona esta carpeta descomprimida.
3. Espera a que termine **Gradle Sync** (necesita conexión a internet la primera vez).
4. En tu Xiaomi activa **Opciones de desarrollador** y **Depuración por USB** (y *Instalar vía USB*).
5. Conecta el teléfono por cable y presiona el botón verde **Run ▶**.

---

## Permisos obligatorios en Xiaomi HyperOS

Después de instalar la app en tu teléfono:

1. Abre **Isla Note**.
2. Toca **"Permitir superposición sobre apps"** y activa el permiso.
3. Toca **"Permitir acceso a notificaciones"** y activa **Isla Note** (en HyperOS espera 10 segundos y acepta la advertencia).
4. Toca **"Sin restricciones de batería"** y activa también **Inicio automático** en *Ajustes → Apps → Isla Note* para que HyperOS no la cierre.
5. Toca **"Activar Isla Note"** y prueba con **"Enviar notificación de prueba"**.
6. Usa los botones **`-1` / `+1`** dentro de la app para dejarla centrada exactamente sobre tu cámara.
