# NiqTV

NiqTV es una aplicación Android en Kotlin + Jetpack Compose, pensada para teléfonos y Android TV. Utiliza Media3/ExoPlayer para reproducir enlaces compatibles dentro de la propia aplicación.

## Funciones implementadas en el proyecto
- Interfaz oscura con detalles amarillo/dorado y navegación por Inicio, TV en vivo, Deportes, Películas y Series.
- Biblioteca local persistente: los enlaces agregados permanecen guardados al cerrar y volver a abrir la app.
- Formulario para registrar nombre, URL y categoría.
- Validación básica de enlaces HTTP/HTTPS.
- Búsqueda por nombre dentro de cada sección.
- Eliminación de elementos de la biblioteca.
- Reproductor integrado para fuentes compatibles HLS (.m3u8) y MP4, sin depender de VLC.
- Mensajes básicos cuando el reproductor no puede abrir una fuente.
- Icono de aplicación NiqTV.
- Flujo de GitHub Actions para compilar un APK de depuración y publicarlo como artefacto.

## Importante: contenido y proveedores
La aplicación no incluye canales, listas IPTV, películas ni series de terceros. Para mostrar programación real se deben agregar URLs o integrar un proveedor/catálogo con autorización y derechos de distribución. Un enlace puede dejar de funcionar o bloquear la reproducción en apps externas; NiqTV no puede garantizar la disponibilidad de servicios de terceros.

La biblioteca actual se guarda localmente en el dispositivo. No hay todavía cuentas de usuario, sincronización en la nube, catálogo automático, guía EPG, favoritos sincronizados ni sistema de suscripción.

## Generar el APK
1. Abre la pestaña **Actions** del repositorio.
2. Selecciona **Build NiqTV APK**.
3. Abre la ejecución más reciente y espera a que termine correctamente.
4. Descarga el artefacto **NiqTV-debug**.

El APK de depuración sirve para pruebas. Antes de publicar la aplicación se debe probar en teléfonos y Android TV reales, revisar permisos, estabilidad, compatibilidad de fuentes y generar una versión firmada de lanzamiento.
