# Control de trabajadores

Aplicación Android independiente dentro de este repositorio. Se mantiene en la carpeta `ControlTrabajadores/` para no modificar NIQ BATTLE ni el proyecto NiqTV.

## Funciones
- Contratas y trabajadores.
- Asistencia por fecha: DÍA, DOBLA y MEDIA TAREA.
- Cierre individual y cierre mensual con historial.
- Pagos, adelantos, jornal diario y saldo pendiente.
- Días trabajados y reportes CSV/Excel y PDF.
- Respaldo local JSON e importación.
- Interfaz oscura con amarillo, animaciones y asistente de voz.

## Sincronización en la nube
- Usa Supabase Auth para iniciar sesión o crear una cuenta.
- Publica automáticamente los tareos al guardar y permite actualizar manualmente.
- Permite recuperar los datos publicados de la cuenta.
- Los dispositivos deben usar la misma cuenta para compartir la información.
- El formato anterior de publicación incluía trabajadores, contratas y asistencia; las nuevas publicaciones incluyen además el conjunto completo de datos para futuras recuperaciones.
- La tabla usada por la integración es `tareo_publicado_usuarios`.

## Compilar
El workflow `Build Control de trabajadores APK` compila esta carpeta con GitHub Actions y publica el APK debug como artefacto. El identificador de paquete de Android se conserva para actualizar la misma aplicación sin desinstalarla.
