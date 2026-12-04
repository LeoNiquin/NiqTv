# NIQ BATTLE

Prototipo Android de arena de supervivencia 3D con menú de salas multijugador inicial.

## Funciones actuales
- Arena 3D de práctica, personaje, bots, disparos, vida y munición.
- Progreso de rangos local de práctica: Bronce, Plata, Oro, Platino, Diamante, Élite y Leyenda.
- Lobby para crear una sala ENet o conectarse a la IP de un anfitrión.
- El anfitrión puede ordenar el inicio de la escena de partida para los clientes conectados.
- Límite inicial de 12 conexiones; puerto UDP 8910.

## Probar con Godot
1. Instala Godot 4.3 o superior.
2. Importa el repositorio como proyecto Godot.
3. Ejecuta el proyecto; abre el menú NIQ BATTLE.
4. Para pruebas en una misma red, un jugador crea la sala y los demás escriben su IP local.
5. Para conexiones desde internet, el anfitrión debe permitir/reenviar UDP 8910 en su router o usar un servidor público.

## Limitaciones importantes
Esta es la primera base de salas y conexión ENet, no un multijugador competitivo terminado. Todavía falta sincronizar personajes, movimiento, disparos, daño, inventario y estado de la partida entre jugadores. No hay matchmaking público, cuentas en la nube ni ranking competitivo validado por servidor. Los puntos actuales son solo de práctica local. No compartas tu IP pública con desconocidos.

Juego original del género Battle Royale. NIQ BATTLE no utiliza recursos ni marcas de Free Fire.
