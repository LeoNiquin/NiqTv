# NIQ BATTLE

Prototipo Android de supervivencia 3D con salas ENet y sincronización inicial de avatares.

## Incluye
- Creador inicial de personaje: nombre y selección de color guardados localmente en el dispositivo.
- Botón de acceso con Google en la pantalla inicial; la autenticación real requiere configurar Firebase Authentication y OAuth para Android.
- Lobby para crear sala o unirse mediante IP del anfitrión.
- Conexión ENet con límite inicial de 12 jugadores y puerto UDP 8910.
- Avatares diferenciados por jugador.
- El anfitrión retransmite posiciones y orientación para que los clientes vean el movimiento de los demás.
- Arena de práctica y rangos locales Bronce, Plata, Oro, Platino, Diamante, Élite y Leyenda.

## Probar
1. Instala Godot 4.3 o superior e importa este repositorio.
2. Ejecuta el proyecto en dos dispositivos o instancias.
3. En uno pulsa CREAR SALA; en el otro introduce la IP del anfitrión y pulsa UNIRSE.
4. El anfitrión pulsa INICIAR PARTIDA.
5. Para jugar por internet, el anfitrión necesita permitir/reenviar UDP 8910 o usar un servidor público. En una misma red, usa la IP local.

## Estado real del multijugador
Esta etapa sincroniza la aparición de jugadores y sus posiciones/orientación mediante el anfitrión. Es una prueba técnica inicial: el movimiento todavía se acepta desde el cliente y no tiene validación anti-trampas; disparos, impactos, vida, eliminaciones, botín, zona segura, matchmaking, cuentas y clasificación competitiva aún no están sincronizados ni implementados. Los rangos actuales son de práctica local.

Siguiente trabajo: autoridad completa del servidor para movimiento y disparos, sincronización de daño/eliminaciones y pruebas de red. Para un servicio público estable se necesitará desplegar un servidor dedicado; GitHub aloja el código y compila la APK, pero no mantiene las partidas en vivo.

NIQ BATTLE es un juego original del género Battle Royale y no utiliza recursos ni marcas de Free Fire.
