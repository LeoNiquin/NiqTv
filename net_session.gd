extends Node

const PORT := 8910
const MAX_CLIENTS := 12
var peer: ENetMultiplayerPeer
var is_host := false

signal status_changed(message: String)
signal room_ready(room_code: String)
signal connection_closed

func host_room() -> void:
	close_room()
	peer = ENetMultiplayerPeer.new()
	var error := peer.create_server(PORT, MAX_CLIENTS)
	if error != OK:
		status_changed.emit("No se pudo crear la sala. Código: %s" % error)
		return
	multiplayer.multiplayer_peer = peer
	is_host = true
	room_ready.emit("IP LOCAL · PUERTO %d" % PORT)
	status_changed.emit("Sala creada. Comparte tu IP pública y puerto %d." % PORT)

func join_room(address: String) -> void:
	close_room()
	if address.strip_edges().is_empty():
		status_changed.emit("Escribe la dirección IP del anfitrión.")
		return
	peer = ENetMultiplayerPeer.new()
	var error := peer.create_client(address.strip_edges(), PORT)
	if error != OK:
		status_changed.emit("No se pudo iniciar la conexión. Código: %s" % error)
		return
	multiplayer.multiplayer_peer = peer
	is_host = false
	status_changed.emit("Conectando a %s:%d..." % [address.strip_edges(), PORT])

func start_offline_match() -> void:
	# Reinicia explícitamente el peer offline antes de cambiar de escena.
	# Así evitamos dejar MultiplayerAPI sin peer al entrar a la partida local.
	if peer != null:
		peer.close()
	peer = null
	is_host = false
	multiplayer.multiplayer_peer = OfflineMultiplayerPeer.new()
	var error := get_tree().change_scene_to_file("res://Main.tscn")
	if error != OK:
		status_changed.emit("No se pudo abrir la partida de práctica. Error: %s" % error)

func close_room() -> void:
	if multiplayer.multiplayer_peer != null:
		multiplayer.multiplayer_peer.close()
		multiplayer.multiplayer_peer = null
	peer = null
	is_host = false
	connection_closed.emit()

func start_match() -> void:
	if not is_host:
		status_changed.emit("Solo el anfitrión puede iniciar la partida.")
		return
	_load_match.rpc()

@rpc("authority", "call_local", "reliable")
func _load_match() -> void:
	get_tree().change_scene_to_file("res://Main.tscn")

func _ready() -> void:
	multiplayer.connected_to_server.connect(_on_connected)
	multiplayer.connection_failed.connect(_on_connection_failed)
	multiplayer.server_disconnected.connect(_on_server_disconnected)
	multiplayer.peer_connected.connect(_on_peer_connected)

func _on_connected() -> void:
	status_changed.emit("Conectado a la sala. Esperando al anfitrión...")

func _on_connection_failed() -> void:
	status_changed.emit("Conexión fallida. Revisa IP, puerto y red.")
	close_room()

func _on_server_disconnected() -> void:
	status_changed.emit("El anfitrión cerró la sala.")
	close_room()

func _on_peer_connected(id: int) -> void:
	status_changed.emit("Jugador conectado: %d" % id)
