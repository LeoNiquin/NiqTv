# Control de trabajadores

Aplicación Android independiente dentro de este repositorio. Se mantiene en la carpeta `ControlTrabajadores/` para no modificar el proyecto de juego que existe en la raíz.

## Primera etapa
- Registro local de trabajadores.
- Asistencia por fecha y turno de día/noche.
- Tareas con cantidades y sumas automáticas.
- Registro de adelantos y pagos.
- Resumen por trabajador.
- Exportación CSV y vista de impresión para guardar como PDF.
- Interfaz oscura con amarillo, animaciones y almacenamiento local en el dispositivo.

## Compilar
El workflow `Build Control de trabajadores APK` compila esta carpeta con GitHub Actions y publica el APK debug como artefacto. Esta primera etapa guarda datos localmente en un solo dispositivo; el acceso sincronizado de trabajadores desde varios teléfonos requiere incorporar un backend y autenticación en una siguiente etapa.