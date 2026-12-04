# NiqTV

Aplicación Android para celular y Android TV, desarrollada con Kotlin, Jetpack Compose y Media3/ExoPlayer integrado.

## Funciones incluidas
- Interfaz oscura con acentos amarillos.
- Secciones Inicio, TV en vivo, Deportes, Películas y Series.
- Agregar enlaces HTTP/HTTPS autorizados (HLS .m3u8 o MP4).
- Reproducción dentro de la propia aplicación; no requiere instalar VLC ni otro reproductor.

## Pendiente
Los canales se guardan temporalmente en memoria. Películas y series están preparadas como secciones de catálogo, aún sin proveedor conectado. No se incluyen listas IPTV ni contenido de terceros. El proyecto debe compilarse y probarse en Android Studio antes de distribuir el APK.

## Compilar
Abrir esta carpeta en Android Studio, sincronizar Gradle y ejecutar la configuración `app`. GitHub Actions también intenta generar el APK de depuración en cada push a `main`.
