# NiqTV

Aplicación Android en Kotlin + Jetpack Compose para teléfonos y Android TV. Incluye reproductor integrado Media3/ExoPlayer.

## Funciones presentes en el código
- Interfaz oscura con detalles dorados y secciones Inicio, TV en vivo, Deportes, Películas y Series.
- Biblioteca local persistente: los enlaces agregados se conservan al cerrar la aplicación.
- Alta manual de contenido por nombre, enlace HTTP/HTTPS y categoría.
- Importación de listas M3U desde archivos del dispositivo.
- Detección básica de categorías desde el atributo `group-title` (deportes, películas y series).
- Evita importar dos veces la misma URL.
- Búsqueda y eliminación de elementos.
- Reproductor integrado con módulos Media3 para MP4, HLS (.m3u8) y DASH (.mpd).
- Icono de aplicación NiqTV.
- Compilación automática de APK de depuración mediante GitHub Actions.

## Contenido y derechos
NiqTV no trae canales, películas ni series de terceros preinstalados. Debes importar únicamente listas M3U o enlaces de proveedores que tengas autorización para usar y distribuir. No se garantiza que un enlace de terceros funcione siempre: puede expirar, requerir autenticación, DRM o bloquear la reproducción externa.

## Lo que todavía requiere configuración o trabajo
- Proveedor/catálogo autorizado para programación en vivo, películas y series.
- Guía EPG, logos y metadatos enriquecidos.
- Cuentas, perfiles y sincronización en la nube (requiere elegir y configurar backend, por ejemplo Firebase).
- Pruebas funcionales en modelos reales de Android y Android TV.
- Firma de versión release y política de privacidad antes de distribuir públicamente.

La biblioteca actual se guarda solo en el dispositivo y no se sincroniza entre equipos.

## Generar APK de prueba
1. Abre **Actions** en GitHub.
2. Selecciona **Build NiqTV APK**.
3. Abre la ejecución más reciente y espera que termine correctamente.
4. Descarga el artefacto **NiqTV-debug**.

El APK debug es para pruebas. No es todavía una versión release firmada para publicación.
