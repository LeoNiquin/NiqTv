extends Node3D

const BOT_COUNT := 6
const PLAYER_SPEED := 7.0
const BOT_SPEED := 2.1
const CROUCH_SPEED := 3.2
const JUMP_VELOCITY := 7.2

var player: CharacterBody3D
var camera: Camera3D
var network_players: Dictionary = {}
var net_send_accumulator := 0.0
const NET_SEND_INTERVAL := 0.05
var offline_mode := false
var health := 100
var ammo := 12
var magazine_size := 12
var weapon_name := "PISTOLA"
var weapon_damage := 1
var weapon_fire_delay := 0.32
var weapon_kind := "pistol"
var eliminations := 0
var bots: Array[CharacterBody3D] = []
var touch_move := Vector2.ZERO
var fire_requested := false
var reload_requested := false
var jump_requested := false
var crouching := false
var aiming := false
var match_elapsed := 0.0
var fire_cooldown := 0.0
var bot_attack_accumulator := 0.0
var hud: Label
var timer_label: Label
var health_bar: ProgressBar
var ammo_label: Label
var status_label: Label
var shot_audio: AudioStreamPlayer
var hit_audio: AudioStreamPlayer
var reload_audio: AudioStreamPlayer
var footstep_audio: AudioStreamPlayer
var pickup_audio: AudioStreamPlayer
var footstep_accumulator := 0.0
var crosshair: Label
var camera_pitch := deg_to_rad(-24.0)
var recoil_amount := 0.0
var minimap_panel: Panel
var minimap_player_marker: ColorRect
var minimap_bot_markers: Array[ColorRect] = []
var startup_diagnostic: Label
var startup_diagnostic_layer: CanvasLayer

func _show_startup_stage(message: String) -> void:
	if startup_diagnostic == null:
		startup_diagnostic_layer = CanvasLayer.new()
		startup_diagnostic_layer.layer = 100
		startup_diagnostic = Label.new()
		startup_diagnostic.position = Vector2(18, 150)
		startup_diagnostic.size = Vector2(680, 120)
		startup_diagnostic.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
		startup_diagnostic.add_theme_font_size_override("font_size", 22)
		startup_diagnostic.add_theme_color_override("font_color", Color(1.0, 0.82, 0.22))
		startup_diagnostic.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 1))
		startup_diagnostic.add_theme_constant_override("shadow_offset_x", 2)
		startup_diagnostic.add_theme_constant_override("shadow_offset_y", 2)
		startup_diagnostic_layer.add_child(startup_diagnostic)
		add_child(startup_diagnostic_layer)
	startup_diagnostic.text = "NIQ BATTLE · DIAGNÓSTICO\\n" + message
	startup_diagnostic.show()


func _ready() -> void:
	_show_startup_stage("1/6 · Iniciando motor y cámara")
	# Crear una cámara independiente antes de cargar geometría: permite ver
	# el escenario incluso si falla la creación del avatar.
	var boot_camera := Camera3D.new()
	boot_camera.name = "BootDiagnosticCamera"
	boot_camera.position = Vector3(0, 12, 18)
	boot_camera.look_at(Vector3.ZERO, Vector3.UP)
	boot_camera.fov = 76.0
	boot_camera.far = 220.0
	add_child(boot_camera)
	boot_camera.make_current()
	# Android ya administra el modo inmersivo; cambiar el modo de ventana
	# desde el juego puede dejar una superficie negra en algunos dispositivos.
	if not OS.has_feature("mobile"):
		DisplayServer.window_set_mode(DisplayServer.WINDOW_MODE_FULLSCREEN)
	_show_startup_stage("2/6 · Preparando partida")
	offline_mode = multiplayer.multiplayer_peer == null or multiplayer.multiplayer_peer is OfflineMultiplayerPeer
	_show_startup_stage("3/6 · Construyendo mapa 3D")
	_build_world()
	_show_startup_stage("4/6 · Cargando armas y objetos")
	_build_pickups()
	shot_audio = AudioStreamPlayer.new()
	shot_audio.stream = _make_sound(95.0, 0.16, true)
	add_child(shot_audio)
	hit_audio = AudioStreamPlayer.new()
	hit_audio.stream = _make_sound(660.0, 0.22, false)
	add_child(hit_audio)
	reload_audio = AudioStreamPlayer.new()
	reload_audio.stream = _make_sound(240.0, 0.38, true)
	reload_audio.volume_db = -5.0
	add_child(reload_audio)
	footstep_audio = AudioStreamPlayer.new()
	footstep_audio.stream = _make_sound(85.0, 0.10, true)
	footstep_audio.volume_db = -14.0
	add_child(footstep_audio)
	pickup_audio = AudioStreamPlayer.new()
	pickup_audio.stream = _make_sound(880.0, 0.20, false)
	pickup_audio.volume_db = -7.0
	add_child(pickup_audio)
	_show_startup_stage("5/6 · Creando personajes y enemigos")
	if offline_mode:
		_build_bots()
		_spawn_network_player(multiplayer.get_unique_id(), Vector3(0, 1, 0))
	elif multiplayer.is_server():
		_build_bots()
		_spawn_network_player.rpc(multiplayer.get_unique_id(), Vector3(0, 1, 0))
		for peer_id in multiplayer.get_peers():
			_spawn_network_player.rpc(peer_id, _spawn_position_for(peer_id))
	else:
		_request_player_list.rpc_id(1)
	_show_startup_stage("6/6 · Activando controles y HUD")
	_build_hud()
	_show_startup_stage("PARTIDA CARGADA · Si se queda aquí, envíame una captura")
	# Reafirma la cámara después de que todos los nodos estén dentro del árbol.
	call_deferred("_ensure_active_camera")
	await get_tree().create_timer(8.0).timeout
	if is_instance_valid(startup_diagnostic_layer):
		startup_diagnostic_layer.queue_free()
	if not offline_mode:
		if not multiplayer.peer_connected.is_connected(_on_network_peer_connected):
			multiplayer.peer_connected.connect(_on_network_peer_connected)
		if not multiplayer.peer_disconnected.is_connected(_on_network_peer_disconnected):
			multiplayer.peer_disconnected.connect(_on_network_peer_disconnected)

func _ensure_active_camera() -> void:
	if camera != null and is_instance_valid(camera):
		camera.make_current()
		return
	# Cámara de respaldo: evita iniciar una partida sin vista 3D.
	var fallback := Camera3D.new()
	fallback.name = "StartupFallbackCamera"
	fallback.position = Vector3(0, 10, 16)
	fallback.look_at(Vector3(0, 0, 0), Vector3.UP)
	fallback.fov = 76.0
	fallback.far = 180.0
	add_child(fallback)
	fallback.make_current()

func _make_sound(frequency: float, duration: float, noisy: bool) -> AudioStreamWAV:
	var rate := 22050
	var count := int(rate * duration)
	var samples := PackedByteArray()
	samples.resize(count * 2)
	for i in range(count):
		var t := float(i) / float(rate)
		var envelope := exp(-t * (17.0 if noisy else 8.0))
		var wave := sin(TAU * frequency * t)
		if noisy:
			wave = wave * 0.45 + randf_range(-1.0, 1.0) * 0.55
		var harmonic := sin(TAU * frequency * 2.03 * t) * 0.22
		var sample_value := int(clampf((wave * 0.78 + harmonic) * envelope, -1.0, 1.0) * 22000.0)
		samples.encode_s16(i * 2, sample_value)
	var stream := AudioStreamWAV.new()
	stream.format = AudioStreamWAV.FORMAT_16_BITS
	stream.mix_rate = rate
	stream.stereo = false
	stream.data = samples
	return stream

func _build_world() -> void:
	var env := WorldEnvironment.new()
	var environment := Environment.new()
	# Fondo de color sólido para máxima compatibilidad con móviles GLES3.
	# Evita depender del shader de cielo procedural, que puede fallar en
	# algunos controladores Android y dejar la vista completamente negra.
	environment.background_mode = Environment.BG_COLOR
	environment.background_color = Color(0.20, 0.29, 0.36)
	environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	environment.ambient_light_color = Color(0.72, 0.76, 0.80)
	environment.ambient_light_energy = 1.0
	environment.tonemap_mode = Environment.TONE_MAPPER_LINEAR
	environment.tonemap_exposure = 1.0
	environment.fog_enabled = false
	env.environment = environment
	add_child(env)

	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-48, -30, 0)
	sun.light_energy = 1.4
	add_child(sun)

	_box(Vector3(0, -0.5, 0), Vector3(110, 1, 110), Color(0.20, 0.25, 0.20), true)
	# Main asphalt lanes and painted road markings.
	_box(Vector3(0, 0.012, 0), Vector3(8.0, 0.025, 110), Color(0.105, 0.12, 0.13), false)
	_box(Vector3(0, 0.03, 0), Vector3(0.12, 0.02, 110), Color(0.88, 0.76, 0.36), false)
	_box(Vector3(-4.15, 0.025, 0), Vector3(0.16, 0.02, 110), Color(0.78, 0.78, 0.70), false)
	_box(Vector3(4.15, 0.025, 0), Vector3(0.16, 0.02, 110), Color(0.78, 0.78, 0.70), false)
	for i in range(22):
		var x := randf_range(-34, 34)
		var z := randf_range(-34, 34)
		if Vector2(x, z).length() < 9:
			x += 16
		var size := Vector3(randf_range(2.0, 5.0), randf_range(1.5, 3.2), randf_range(2.0, 5.0))
		_box(Vector3(x, size.y / 2.0, z), size, Color(0.25, 0.29, 0.34), true)
	for i in range(12):
		var x := randf_range(-38, 38)
		var z := randf_range(-38, 38)
		_box(Vector3(x, 1.1, z), Vector3(1.0, 2.2, 1.0), Color(0.32, 0.25, 0.16), true)
	for i in range(18):
		var x := randf_range(-48, 48)
		var z := randf_range(-48, 48)
		if absf(x) < 8.0:
			continue
		_add_tree(Vector3(x, 0, z))
	for i in range(10):
		var x := randf_range(-32, 32)
		var z := randf_range(-32, 32)
		if Vector2(x, z).length() > 12.0:
			_add_crate(Vector3(x, 0, z))
	_add_container(Vector3(-15, 0, -13), Color(0.56, 0.20, 0.13))
	_add_container(Vector3(17, 0, 14), Color(0.12, 0.30, 0.40))
	# Reconocible roadside lighting and combat cover.
	for z in [-40.0, -20.0, 20.0, 40.0]:
		_add_streetlight(Vector3(-6.2, 0, z))
		_add_streetlight(Vector3(6.2, 0, z))
	_add_outpost(Vector3(-25, 0, 4), Color(0.78, 0.48, 0.16))
	_add_outpost(Vector3(26, 0, -5), Color(0.20, 0.48, 0.62))
	_add_barricade(Vector3(-9, 0, -9), 0.35)
	_add_barricade(Vector3(10, 0, 10), -0.45)
	_add_barricade(Vector3(-29, 0, 24), 0.15)
	_add_barricade(Vector3(30, 0, -25), -0.2)
	# Extra defensive positions and scattered terrain debris.
	_add_sandbag_cover(Vector3(-18, 0, 18), 0.25)
	_add_sandbag_cover(Vector3(19, 0, -19), -0.35)
	_add_sandbag_cover(Vector3(0, 0, 32), 0.0)
	for rock_pos in [Vector3(-35, 0, -10), Vector3(35, 0, 12), Vector3(-8, 0, 42), Vector3(12, 0, -42)]:
		_add_rock_cluster(rock_pos)

	# Nuevos puntos de referencia y zonas de combate para que el mapa tenga
	# siluetas variadas, rutas alternativas y coberturas reconocibles.
	_add_watchtower(Vector3(-38, 0, 30))
	_add_watchtower(Vector3(38, 0, -30))
	_add_ruined_wall(Vector3(-4, 0, -31), 0.18)
	_add_ruined_wall(Vector3(5, 0, 31), -0.22)
	_add_bush_field()
	_add_terrain_ridges()

	# Low perimeter markers make the playable area easier to read.
	for x in [-48.0, 48.0]:
		for z in range(-40, 41, 10):
			_box(Vector3(x, 0.55, float(z)), Vector3(0.45, 1.1, 0.45), Color(0.78, 0.68, 0.42), true)


func _add_watchtower(pos: Vector3) -> void:
	# Torre de vigilancia metálica con plataforma elevada y escalera.
	for x in [-1.25, 1.25]:
		for z in [-1.25, 1.25]:
			_add_part_at(self, CylinderMesh.new(), pos + Vector3(x, 2.3, z), Vector3(0.11, 2.3, 0.11), Color(0.18, 0.22, 0.24))
	_box(pos + Vector3(0, 4.55, 0), Vector3(3.2, 0.22, 3.2), Color(0.28, 0.32, 0.34), true)
	_box(pos + Vector3(0, 5.65, 0), Vector3(3.5, 0.16, 3.5), Color(0.16, 0.20, 0.22), false)
	for y in range(1, 9):
		_box(pos + Vector3(-1.65, float(y) * 0.48, 0), Vector3(0.75, 0.07, 0.12), Color(0.75, 0.55, 0.24), false)
	_box(pos + Vector3(0, 5.15, -1.48), Vector3(2.9, 0.72, 0.10), Color(0.20, 0.25, 0.27), false)

func _add_ruined_wall(pos: Vector3, angle: float) -> void:
	var wall := StaticBody3D.new()
	wall.position = pos
	wall.rotation.y = angle
	for i in range(6):
		var height := randf_range(0.8, 1.8)
		var block := MeshInstance3D.new()
		var mesh := BoxMesh.new()
		mesh.size = Vector3(1.15, height, 0.55)
		block.mesh = mesh
		block.position = Vector3(float(i - 3) * 1.05, height * 0.5, 0)
		var mat := StandardMaterial3D.new()
		mat.albedo_color = Color(0.34, 0.35, 0.32).lerp(Color(0.48, 0.42, 0.32), randf() * 0.5)
		mat.roughness = 1.0
		block.material_override = mat
		wall.add_child(block)
	var collision := CollisionShape3D.new()
	var shape := BoxShape3D.new()
	shape.size = Vector3(6.3, 1.4, 0.62)
	collision.shape = shape
	collision.position.y = 0.7
	wall.add_child(collision)
	add_child(wall)

func _add_bush_field() -> void:
	for i in range(42):
		var x := randf_range(-46.0, 46.0)
		var z := randf_range(-46.0, 46.0)
		if absf(x) < 6.0 or Vector2(x, z).length() < 11.0:
			continue
		var bush := SphereMesh.new()
		var scale := Vector3(randf_range(0.45, 0.9), randf_range(0.35, 0.65), randf_range(0.45, 0.9))
		_add_part_at(self, bush, Vector3(x, scale.y * 0.55, z), scale, Color(0.13, 0.23, 0.13).lerp(Color(0.25, 0.31, 0.16), randf() * 0.6))

func _add_terrain_ridges() -> void:
	# Lomas bajas en el horizonte para dar profundidad sin bloquear el campo.
	for i in range(12):
		var side := -1.0 if i % 2 == 0 else 1.0
		var z := -44.0 + float(i) * 7.5
		var ridge := SphereMesh.new()
		_add_part_at(self, ridge, Vector3(side * 53.0, -1.8, z), Vector3(15.0, 5.5, 9.0), Color(0.25, 0.29, 0.24))

func _add_streetlight(pos: Vector3) -> void:
	_add_part_at(self, CylinderMesh.new(), pos + Vector3(0, 3.0, 0), Vector3(0.10, 3.0, 0.10), Color(0.16, 0.19, 0.22))
	_box(pos + Vector3(0.65, 5.75, 0), Vector3(1.35, 0.12, 0.12), Color(0.16, 0.19, 0.22), false)
	_add_part_at(self, SphereMesh.new(), pos + Vector3(1.25, 5.68, 0), Vector3(0.28, 0.18, 0.28), Color(1.0, 0.78, 0.38))
	var lamp := OmniLight3D.new()
	lamp.position = pos + Vector3(1.25, 5.45, 0)
	lamp.light_color = Color(1.0, 0.72, 0.38)
	lamp.light_energy = 0.75
	lamp.omni_range = 9.0
	add_child(lamp)

func _add_outpost(pos: Vector3, accent_color: Color) -> void:
	# Small guard post with a doorway, slit windows and a roof.
	_box(pos + Vector3(0, 0.12, 0), Vector3(7.0, 0.24, 6.0), Color(0.24, 0.28, 0.29), true)
	_box(pos + Vector3(-3.2, 1.55, 0), Vector3(0.6, 3.1, 6.0), Color(0.34, 0.37, 0.36), true)
	_box(pos + Vector3(3.2, 1.55, 0), Vector3(0.6, 3.1, 6.0), Color(0.34, 0.37, 0.36), true)
	_box(pos + Vector3(0, 1.55, 2.7), Vector3(5.8, 3.1, 0.6), Color(0.30, 0.34, 0.34), true)
	_box(pos + Vector3(0, 3.18, 0), Vector3(7.4, 0.28, 6.4), Color(0.15, 0.19, 0.22), true)
	_box(pos + Vector3(0, 2.72, -2.72), Vector3(2.0, 0.12, 0.12), accent_color, false)
	_box(pos + Vector3(-1.25, 2.1, -2.72), Vector3(0.12, 0.8, 0.12), accent_color, false)
	_box(pos + Vector3(1.25, 2.1, -2.72), Vector3(0.12, 0.8, 0.12), accent_color, false)
	_box(pos + Vector3(0, 1.65, -2.72), Vector3(0.9, 0.08, 0.10), Color(0.08, 0.12, 0.14), false)

func _add_barricade(pos: Vector3, angle: float) -> void:
	var barrier := StaticBody3D.new()
	barrier.position = pos
	barrier.rotation.y = angle
	var base := BoxMesh.new()
	base.size = Vector3(3.4, 0.85, 0.72)
	var mesh := MeshInstance3D.new()
	mesh.mesh = base
	var material := StandardMaterial3D.new()
	material.albedo_color = Color(0.42, 0.36, 0.25)
	material.roughness = 1.0
	mesh.material_override = material
	barrier.add_child(mesh)
	var stripe := MeshInstance3D.new()
	var stripe_mesh := BoxMesh.new()
	stripe_mesh.size = Vector3(3.42, 0.14, 0.74)
	stripe.mesh = stripe_mesh
	stripe.position.y = 0.2
	var stripe_material := StandardMaterial3D.new()
	stripe_material.albedo_color = Color(0.95, 0.68, 0.16)
	stripe_material.roughness = 0.9
	stripe.material_override = stripe_material
	barrier.add_child(stripe)
	var collision := CollisionShape3D.new()
	var shape := BoxShape3D.new()
	shape.size = Vector3(3.4, 0.85, 0.72)
	collision.shape = shape
	barrier.add_child(collision)
	add_child(barrier)



func _add_sandbag_cover(pos: Vector3, angle: float) -> void:
	var cover := StaticBody3D.new()
	cover.position = pos
	cover.rotation.y = angle
	for i in range(5):
		var bag := MeshInstance3D.new()
		var bag_mesh := BoxMesh.new()
		bag_mesh.size = Vector3(1.05, 0.42, 0.58)
		bag.mesh = bag_mesh
		bag.position = Vector3(float(i - 2) * 0.88, 0.24, 0)
		var bag_material := StandardMaterial3D.new()
		bag_material.albedo_color = Color(0.48, 0.43, 0.30)
		bag_material.roughness = 1.0
		bag.material_override = bag_material
		cover.add_child(bag)
	var collision := CollisionShape3D.new()
	var shape := BoxShape3D.new()
	shape.size = Vector3(4.8, 0.48, 0.62)
	collision.shape = shape
	collision.position.y = 0.24
	cover.add_child(collision)
	add_child(cover)

func _add_rock_cluster(pos: Vector3) -> void:
	var rock_colors := [Color(0.31, 0.34, 0.32), Color(0.39, 0.38, 0.33), Color(0.25, 0.29, 0.28)]
	for i in range(3):
		var rock := SphereMesh.new()
		var rock_scale := Vector3(randf_range(0.75, 1.35), randf_range(0.45, 0.8), randf_range(0.65, 1.15))
		_add_part_at(self, rock, pos + Vector3(randf_range(-1.0, 1.0), rock_scale.y * 0.45, randf_range(-0.8, 0.8)), rock_scale, rock_colors[i])

func _add_tree(pos: Vector3) -> void:
	var trunk := CylinderMesh.new()
	trunk.top_radius = 0.18
	trunk.bottom_radius = 0.28
	trunk.height = 2.0
	_add_part_at(self, trunk, pos + Vector3(0, 1.0, 0), Vector3.ONE, Color(0.24, 0.15, 0.09))
	var crown := SphereMesh.new()
	_add_part_at(self, crown, pos + Vector3(0, 2.25, 0), Vector3(1.55, 1.7, 1.55), Color(0.12, 0.25, 0.16))

func _add_crate(pos: Vector3) -> void:
	_box(pos + Vector3(0, 0.65, 0), Vector3(1.3, 1.3, 1.3), Color(0.38, 0.29, 0.17), true)
	_box(pos + Vector3(0, 0.67, -0.67), Vector3(0.12, 1.15, 0.035), Color(0.20, 0.16, 0.11), false)

func _add_container(pos: Vector3, color: Color) -> void:
	_box(pos + Vector3(0, 1.35, 0), Vector3(7.0, 2.7, 2.8), color, true)
	for x in range(-3, 4):
		_box(pos + Vector3(float(x), 1.35, -1.43), Vector3(0.07, 2.5, 0.06), color.darkened(0.3), false)

func _add_part_at(parent: Node3D, mesh_resource: PrimitiveMesh, pos: Vector3, part_scale: Vector3, color: Color) -> void:
	var material := StandardMaterial3D.new()
	material.albedo_color = color
	material.roughness = 0.88
	var part := MeshInstance3D.new()
	part.mesh = mesh_resource
	part.position = pos
	part.scale = part_scale
	part.material_override = material
	parent.add_child(part)

func _box(pos: Vector3, size: Vector3, color: Color, collision: bool) -> void:
	var body := StaticBody3D.new() if collision else Node3D.new()
	body.position = pos
	var mesh := MeshInstance3D.new()
	var shape_mesh := BoxMesh.new()
	shape_mesh.size = size
	mesh.mesh = shape_mesh
	var material := StandardMaterial3D.new()
	material.albedo_color = color
	material.roughness = 0.9
	mesh.material_override = material
	body.add_child(mesh)
	if collision:
		var shape := CollisionShape3D.new()
		var box_shape := BoxShape3D.new()
		box_shape.size = size
		shape.shape = box_shape
		body.add_child(shape)
	add_child(body)


func _build_pickups() -> void:
	# Collectibles add a reason to explore the arena and recover during practice.
	var placements := [
		{"position": Vector3(-12, 0.55, 7), "kind": "medkit"},
		{"position": Vector3(13, 0.55, -8), "kind": "medkit"},
		{"position": Vector3(-22, 0.55, -18), "kind": "ammo"},
		{"position": Vector3(24, 0.55, 19), "kind": "ammo"},
		{"position": Vector3(4, 0.55, 25), "kind": "medkit"},
		{"position": Vector3(-5, 0.55, -25), "kind": "ammo"},
		{"position": Vector3(-18, 0.65, 3), "kind": "weapon_rifle"},
		{"position": Vector3(18, 0.65, -20), "kind": "weapon_shotgun"},
		{"position": Vector3(2, 0.65, 18), "kind": "weapon_smg"}
	]
	for item in placements:
		var pickup := Area3D.new()
		pickup.name = "Pickup_" + str(item.kind)
		pickup.position = item.position
		pickup.set_meta("kind", item.kind)
		var mesh := MeshInstance3D.new()
		var is_medkit := item.kind == "medkit"
		var is_weapon := str(item.kind).begins_with("weapon_")
		var shape_mesh: PrimitiveMesh = CylinderMesh.new() if is_medkit else (CapsuleMesh.new() if is_weapon else BoxMesh.new())
		if shape_mesh is CylinderMesh:
			(shape_mesh as CylinderMesh).top_radius = 0.38
			(shape_mesh as CylinderMesh).bottom_radius = 0.38
			(shape_mesh as CylinderMesh).height = 0.65
		else:
			if shape_mesh is CapsuleMesh:
				(shape_mesh as CapsuleMesh).radius = 0.20
				(shape_mesh as CapsuleMesh).height = 1.0
			else:
				(shape_mesh as BoxMesh).size = Vector3(0.62, 0.62, 0.62)
		mesh.mesh = shape_mesh
		var material := StandardMaterial3D.new()
		material.albedo_color = Color(0.12, 0.85, 0.36) if is_medkit else (Color(0.20, 0.72, 1.0) if is_weapon else Color(1.0, 0.68, 0.12))
		material.emission_enabled = true
		material.emission = material.albedo_color * 0.35
		mesh.material_override = material
		pickup.add_child(mesh)
		var collision := CollisionShape3D.new()
		var sphere := SphereShape3D.new()
		sphere.radius = 1.35
		collision.shape = sphere
		pickup.add_child(collision)
		pickup.body_entered.connect(_on_pickup_body_entered.bind(pickup))
		add_child(pickup)

func _on_pickup_body_entered(body: Node3D, pickup: Area3D) -> void:
	if body != player or not is_instance_valid(pickup):
		return
	var kind: String = pickup.get_meta("kind", "ammo")
	if kind.begins_with("weapon_"):
		var weapon := kind.trim_prefix("weapon_")
		_equip_weapon(weapon)
	elif kind == "medkit":
		if health >= 100:
			return
		health = mini(100, health + 35)
		status_label.text = "BOTIQUÍN · +35 VIDA"
	else:
		if ammo >= magazine_size:
			return
		ammo = mini(magazine_size, ammo + 15)
		status_label.text = "MUNICIÓN · +15 BALAS"
	if pickup_audio != null:
		pickup_audio.play()
	pickup.queue_free()

func _spawn_position_for(peer_id: int) -> Vector3:
	var angle := float(peer_id) * 2.399
	return Vector3(cos(angle) * 7.0, 1.0, sin(angle) * 7.0)

@rpc("any_peer", "call_remote", "reliable")
func _request_player_list() -> void:
	if not multiplayer.is_server():
		return
	var requester := multiplayer.get_remote_sender_id()
	for peer_id in network_players.keys():
		_spawn_network_player.rpc_id(requester, int(peer_id), network_players[peer_id].global_position)

@rpc("authority", "call_local", "reliable")
func _spawn_network_player(peer_id: int, spawn_position: Vector3) -> void:
	if network_players.has(peer_id):
		return
	var avatar := CharacterBody3D.new()
	avatar.name = "Player_%d" % peer_id
	avatar.position = spawn_position
	avatar.set_meta("peer_id", peer_id)
	var is_local_player := peer_id == multiplayer.get_unique_id()
	var avatar_color: Color = ProfileData.get_avatar_color() if is_local_player else (Color(1.0, 0.68, 0.12) if peer_id == 1 else Color(0.12, 0.62, 0.95))
	var avatar_name := ProfileData.nickname if is_local_player else "JUGADOR %d" % peer_id
	_build_humanoid(avatar, avatar_color, avatar_name, false)
	var collision := CollisionShape3D.new()
	var capsule_shape := CapsuleShape3D.new()
	capsule_shape.radius = 0.48
	capsule_shape.height = 1.9
	collision.shape = capsule_shape
	avatar.add_child(collision)
	add_child(avatar)
	network_players[peer_id] = avatar
	if peer_id == multiplayer.get_unique_id():
		player = avatar
		camera = Camera3D.new()
		camera.position = Vector3(0, 4.2, 8.0)
		camera_pitch = deg_to_rad(-20.0)
		camera.rotation_degrees = Vector3(-20, 0, 0)
		camera.fov = 76.0
		camera.far = 180.0
		camera.near = 0.05
		camera.current = false
		player.add_child(camera)
		camera.make_current()

func _on_network_peer_connected(peer_id: int) -> void:
	if multiplayer.is_server():
		_spawn_network_player.rpc(peer_id, _spawn_position_for(peer_id))

func _on_network_peer_disconnected(peer_id: int) -> void:
	if network_players.has(peer_id):
		var avatar: Node = network_players[peer_id]
		network_players.erase(peer_id)
		avatar.queue_free()

func _build_bots() -> void:
	var uniforms: Array[Color] = [Color(0.72, 0.16, 0.12), Color(0.20, 0.34, 0.25), Color(0.18, 0.28, 0.52), Color(0.52, 0.38, 0.16), Color(0.34, 0.20, 0.42), Color(0.24, 0.30, 0.33)]
	var classes := ["ASALTANTE", "EXPLORADOR", "TIRADOR", "VETERANO", "GUARDIA", "COMANDO"]
	for i in range(BOT_COUNT):
		var bot := CharacterBody3D.new()
		bot.position = Vector3(randf_range(-25, 25), 1, randf_range(-25, 25))
		bot.set_meta("health", 2 + (1 if i == 3 or i == 5 else 0))
		bot.set_meta("enemy_class", classes[i])
		bot.set_meta("attack_cooldown", randf_range(0.2, 1.2))
		bot.set_meta("patrol_angle", randf_range(-PI, PI))
		bot.set_meta("patrol_timer", randf_range(1.0, 3.0))
		if bot.position.length() < 10:
			bot.position.x += 18
		_build_humanoid(bot, uniforms[i], classes[i], true)
		var shape := CollisionShape3D.new()
		var cap := CapsuleShape3D.new()
		cap.radius = 0.48
		cap.height = 1.8
		shape.shape = cap
		bot.add_child(shape)
		add_child(bot)
		bots.append(bot)

func _build_humanoid(actor: Node3D, uniform_color: Color, tag_text: String, enemy: bool) -> void:
	# Silueta humana estilizada: formas redondeadas y extremidades segmentadas,
	# evitando brazos y piernas hechos con bloques cuadrados.
	var uniform := StandardMaterial3D.new()
	uniform.albedo_color = uniform_color
	uniform.roughness = 0.82
	var dark := StandardMaterial3D.new()
	dark.albedo_color = Color(0.035, 0.045, 0.055)
	dark.roughness = 0.72
	var armor := StandardMaterial3D.new()
	armor.albedo_color = uniform_color.darkened(0.24)
	armor.metallic = 0.18
	armor.roughness = 0.55
	var skin := StandardMaterial3D.new()
	skin.albedo_color = Color(0.62, 0.40, 0.29)
	skin.roughness = 0.9
	var visor := StandardMaterial3D.new()
	visor.albedo_color = Color(0.025, 0.16, 0.21)
	visor.metallic = 0.55
	visor.roughness = 0.2
	var accent := StandardMaterial3D.new()
	accent.albedo_color = Color(1.0, 0.72, 0.12) if not enemy else Color(1.0, 0.20, 0.12)
	accent.emission_enabled = true
	accent.emission = accent.albedo_color * 0.28

	# Cintura, torso anatómico y chaleco con volumen redondeado.
	var pelvis := CapsuleMesh.new()
	pelvis.radius = 0.23
	pelvis.height = 0.48
	_add_part(actor, pelvis, Vector3(0, -0.22, 0), Vector3.ONE, dark)
	var torso := CapsuleMesh.new()
	torso.radius = 0.31
	torso.height = 0.92
	_add_part(actor, torso, Vector3(0, 0.25, 0), Vector3(1.0, 1.0, 0.88), uniform)
	var vest := CapsuleMesh.new()
	vest.radius = 0.29
	vest.height = 0.76
	_add_part(actor, vest, Vector3(0, 0.28, -0.035), Vector3(1.0, 1.0, 0.90), armor)
	# Mochila visible desde la cámara en tercera persona.
	var pack := CapsuleMesh.new()
	pack.radius = 0.19
	pack.height = 0.62
	_add_part(actor, pack, Vector3(0, 0.25, 0.30), Vector3(1.0, 1.0, 0.72), dark)
	_add_part(actor, SphereMesh.new(), Vector3(-0.20, 0.22, 0.30), Vector3(0.16, 0.22, 0.15), uniform)
	_add_part(actor, SphereMesh.new(), Vector3(0.20, 0.22, 0.30), Vector3(0.16, 0.22, 0.15), uniform)

	# Cuello, cabeza, orejas y casco.
	_add_part(actor, CylinderMesh.new(), Vector3(0, 0.78, 0), Vector3(0.19, 0.22, 0.19), skin)
	_add_part(actor, SphereMesh.new(), Vector3(0, 1.02, -0.015), Vector3(0.30, 0.34, 0.29), skin)
	_add_part(actor, SphereMesh.new(), Vector3(-0.30, 1.02, 0), Vector3(0.075, 0.12, 0.09), skin)
	_add_part(actor, SphereMesh.new(), Vector3(0.30, 1.02, 0), Vector3(0.075, 0.12, 0.09), skin)
	var helmet := SphereMesh.new()
	_add_part(actor, helmet, Vector3(0, 1.17, 0.015), Vector3(0.35, 0.25, 0.34), dark)
	_add_part(actor, CylinderMesh.new(), Vector3(0, 1.10, -0.025), Vector3(0.92, 0.10, 0.88), armor)
	_add_part(actor, SphereMesh.new(), Vector3(0, 1.02, -0.265), Vector3(0.255, 0.105, 0.055), visor)
	_add_part(actor, SphereMesh.new(), Vector3(0, 0.88, -0.235), Vector3(0.12, 0.055, 0.055), dark)

	# Brazos articulados: hombro, brazo superior, codo, antebrazo y guante.
	_add_part(actor, SphereMesh.new(), Vector3(-0.36, 0.48, 0), Vector3(0.23, 0.24, 0.23), armor)
	_add_part(actor, SphereMesh.new(), Vector3(0.36, 0.48, 0), Vector3(0.23, 0.24, 0.23), armor)
	# Brazos montados sobre pivotes para animar el balanceo al correr.
	var left_arm := Node3D.new()
	left_arm.position = Vector3(-0.39, 0.43, 0)
	actor.add_child(left_arm)
	_add_capsule_segment(left_arm, Vector3.ZERO, Vector3(-0.14, -0.38, -0.08), 0.135, uniform)
	_add_capsule_segment(left_arm, Vector3(-0.14, -0.38, -0.08), Vector3(0.0, -0.65, -0.34), 0.115, uniform)
	_add_part(left_arm, SphereMesh.new(), Vector3(0.0, -0.65, -0.34), Vector3(0.13, 0.12, 0.13), dark)
	var right_arm := Node3D.new()
	right_arm.position = Vector3(0.39, 0.43, 0)
	actor.add_child(right_arm)
	_add_capsule_segment(right_arm, Vector3.ZERO, Vector3(0.14, -0.38, -0.08), 0.135, uniform)
	_add_capsule_segment(right_arm, Vector3(0.14, -0.38, -0.08), Vector3(-0.09, -0.55, -0.42), 0.115, uniform)
	_add_part(right_arm, SphereMesh.new(), Vector3(-0.09, -0.55, -0.42), Vector3(0.13, 0.12, 0.13), dark)

	# Piernas separadas con muslos, rodilleras, pantorrillas y botas.
	# Piernas con pivotes independientes: ciclo alternado de carrera.
	var left_leg := Node3D.new()
	left_leg.position = Vector3(-0.19, -0.30, 0)
	actor.add_child(left_leg)
	_add_capsule_segment(left_leg, Vector3.ZERO, Vector3(-0.03, -0.37, -0.015), 0.155, dark)
	_add_part(left_leg, SphereMesh.new(), Vector3(-0.03, -0.37, -0.035), Vector3(0.17, 0.16, 0.17), armor)
	_add_capsule_segment(left_leg, Vector3(-0.03, -0.37, -0.015), Vector3(-0.04, -0.69, -0.035), 0.125, uniform)
	_add_part(left_leg, CapsuleMesh.new(), Vector3(-0.04, -0.70, -0.12), Vector3(0.78, 0.42, 0.95), dark)
	var right_leg := Node3D.new()
	right_leg.position = Vector3(0.19, -0.30, 0)
	actor.add_child(right_leg)
	_add_capsule_segment(right_leg, Vector3.ZERO, Vector3(0.03, -0.37, -0.015), 0.155, dark)
	_add_part(right_leg, SphereMesh.new(), Vector3(0.03, -0.37, -0.035), Vector3(0.17, 0.16, 0.17), armor)
	_add_capsule_segment(right_leg, Vector3(0.03, -0.37, -0.015), Vector3(0.04, -0.69, -0.035), 0.125, uniform)
	_add_part(right_leg, CapsuleMesh.new(), Vector3(0.04, -0.70, -0.12), Vector3(0.78, 0.42, 0.95), dark)
	actor.set_meta("anim_left_arm", left_arm)
	actor.set_meta("anim_right_arm", right_arm)
	actor.set_meta("anim_left_leg", left_leg)
	actor.set_meta("anim_right_leg", right_leg)
	actor.set_meta("anim_phase", randf_range(0.0, TAU))
	actor.set_meta("anim_shot", 0.0)
	actor.set_meta("anim_reload", 0.0)

	# Rifle compacto en posición de combate, con culata, cañón y cargador.
	_add_part(actor, CapsuleMesh.new(), Vector3(0.22, -0.02, -0.48), Vector3(0.42, 0.13, 0.78), dark)
	_add_part(actor, BoxMesh.new(), Vector3(0.22, -0.12, -0.30), Vector3(0.14, 0.24, 0.16), armor)
	_add_part(actor, CylinderMesh.new(), Vector3(0.22, -0.015, -0.88), Vector3(0.045, 0.42, 0.045), dark)
	_add_part(actor, BoxMesh.new(), Vector3(0.22, -0.23, -0.43), Vector3(0.10, 0.22, 0.12), dark)
	_add_part(actor, SphereMesh.new(), Vector3(0, 0.45, -0.30), Vector3(0.07, 0.07, 0.035), accent)

	# Detalles extra de equipo: placas, correas, bolsillos, rodilleras y luces.
	_add_part(actor, BoxMesh.new(), Vector3(-0.18, 0.24, -0.285), Vector3(0.19, 0.22, 0.07), dark)
	_add_part(actor, BoxMesh.new(), Vector3(0.18, 0.24, -0.285), Vector3(0.19, 0.22, 0.07), dark)
	_add_part(actor, BoxMesh.new(), Vector3(0, -0.16, -0.27), Vector3(0.44, 0.09, 0.08), accent)
	_add_part(actor, SphereMesh.new(), Vector3(-0.22, -0.67, -0.17), Vector3(0.16, 0.13, 0.07), accent)
	_add_part(actor, SphereMesh.new(), Vector3(0.22, -0.67, -0.17), Vector3(0.16, 0.13, 0.07), accent)
	_add_part(actor, BoxMesh.new(), Vector3(-0.43, 0.18, 0.02), Vector3(0.13, 0.24, 0.22), armor)
	_add_part(actor, BoxMesh.new(), Vector3(0.43, 0.18, 0.02), Vector3(0.13, 0.24, 0.22), armor)
	_add_part(actor, SphereMesh.new(), Vector3(0, 1.22, -0.28), Vector3(0.075, 0.035, 0.035), accent)
	# Antena corta y radio en la mochila, con acabados distintos por clase.
	_add_part(actor, BoxMesh.new(), Vector3(-0.13, 0.43, 0.29), Vector3(0.12, 0.23, 0.12), armor)
	_add_part(actor, CylinderMesh.new(), Vector3(0.16, 0.56, 0.29), Vector3(0.025, 0.25, 0.025), dark)

	if enemy:
		_add_part(actor, SphereMesh.new(), Vector3(-0.43, 0.48, -0.04), Vector3(0.12, 0.12, 0.12), accent)
		_add_part(actor, SphereMesh.new(), Vector3(0.43, 0.48, -0.04), Vector3(0.12, 0.12, 0.12), accent)
	else:
		_add_part(actor, SphereMesh.new(), Vector3(0, 1.39, 0.02), Vector3(0.12, 0.10, 0.12), accent)

	var label := Label3D.new()
	label.text = tag_text
	label.position = Vector3(0, 1.62, 0)
	label.font_size = 26
	label.pixel_size = 0.006
	label.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	label.modulate = Color(1.0, 0.36, 0.25) if enemy else Color(1.0, 0.85, 0.35)
	actor.add_child(label)

func _add_capsule_segment(parent: Node3D, from: Vector3, to: Vector3, radius: float, material: Material) -> void:
	var direction := to - from
	var segment := CapsuleMesh.new()
	segment.radius = radius
	segment.height = maxf(direction.length() + radius * 2.0, radius * 2.0)
	var part := MeshInstance3D.new()
	part.mesh = segment
	part.material_override = material
	part.position = (from + to) * 0.5
	part.quaternion = Quaternion(Vector3.UP, direction.normalized())
	parent.add_child(part)

func _add_part(parent: Node3D, mesh_resource: PrimitiveMesh, part_position: Vector3, part_scale: Vector3, material: Material) -> void:
	var part := MeshInstance3D.new()
	mesh_resource.material = material
	part.mesh = mesh_resource
	part.position = part_position
	part.scale = part_scale
	parent.add_child(part)

func _build_hud() -> void:
	var layer := CanvasLayer.new()
	add_child(layer)
	var root := Control.new()
	root.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	layer.add_child(root)

	var title := Label.new()
	title.text = "NIQ BATTLE · SUPERVIVENCIA"
	title.position = Vector2(18, 18)
	title.add_theme_font_size_override("font_size", 23)
	title.add_theme_color_override("font_color", Color(1, 0.78, 0.16))
	root.add_child(title)

	timer_label = Label.new()
	timer_label.set_anchors_preset(Control.PRESET_TOP_RIGHT)
	timer_label.position = Vector2(-145, 68)
	timer_label.add_theme_font_size_override("font_size", 21)
	timer_label.add_theme_color_override("font_color", Color(1, 0.82, 0.28))
	root.add_child(timer_label)

	hud = Label.new()
	hud.position = Vector2(20, 58)
	hud.add_theme_font_size_override("font_size", 17)
	root.add_child(hud)

	health_bar = ProgressBar.new()
	health_bar.position = Vector2(20, 104)
	health_bar.size = Vector2(190, 16)
	health_bar.max_value = 100
	health_bar.value = health
	root.add_child(health_bar)

	ammo_label = Label.new()
	ammo_label.set_anchors_preset(Control.PRESET_TOP_RIGHT)
	ammo_label.position = Vector2(-170, 24)
	ammo_label.add_theme_font_size_override("font_size", 20)
	ammo_label.add_theme_color_override("font_color", Color(1, 0.82, 0.28))
	root.add_child(ammo_label)

	# Compact minimap: yellow arrow is the player, red dots are nearby bots.
	minimap_panel = Panel.new()
	minimap_panel.set_anchors_preset(Control.PRESET_TOP_RIGHT)
	minimap_panel.position = Vector2(-142, 112)
	minimap_panel.size = Vector2(120, 120)
	var map_style := StyleBoxFlat.new()
	map_style.bg_color = Color(0.025, 0.045, 0.055, 0.88)
	map_style.border_color = Color(0.95, 0.70, 0.16, 0.95)
	map_style.set_border_width_all(2)
	map_style.set_corner_radius_all(10)
	minimap_panel.add_theme_stylebox_override("panel", map_style)
	root.add_child(minimap_panel)
	var map_title := Label.new()
	map_title.text = "RADAR"
	map_title.position = Vector2(8, 3)
	map_title.add_theme_font_size_override("font_size", 10)
	map_title.add_theme_color_override("font_color", Color(0.92, 0.86, 0.62))
	minimap_panel.add_child(map_title)
	minimap_player_marker = ColorRect.new()
	minimap_player_marker.color = Color(1.0, 0.82, 0.12)
	minimap_player_marker.size = Vector2(9, 9)
	minimap_panel.add_child(minimap_player_marker)
	for i in range(BOT_COUNT):
		var marker := ColorRect.new()
		marker.color = Color(1.0, 0.20, 0.16)
		marker.size = Vector2(7, 7)
		minimap_panel.add_child(marker)
		minimap_bot_markers.append(marker)

	crosshair = Label.new()
	crosshair.text = "+"
	crosshair.set_anchors_preset(Control.PRESET_CENTER)
	crosshair.position = Vector2(-10, -19)
	crosshair.size = Vector2(20, 38)
	crosshair.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	crosshair.add_theme_font_size_override("font_size", 30)
	crosshair.add_theme_color_override("font_color", Color(1.0, 0.86, 0.34, 0.9))
	root.add_child(crosshair)

	status_label = Label.new()
	status_label.set_anchors_preset(Control.PRESET_CENTER_TOP)
	status_label.position = Vector2(-150, 34)
	status_label.size = Vector2(300, 50)
	status_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	status_label.add_theme_font_size_override("font_size", 18)
	root.add_child(status_label)

	_add_touch_button(root, "▲", Vector2(112, -190), Vector2(58, 58), "forward")
	_add_touch_button(root, "▼", Vector2(112, -66), Vector2(58, 58), "back")
	_add_touch_button(root, "◀", Vector2(48, -128), Vector2(58, 58), "left")
	_add_touch_button(root, "▶", Vector2(176, -128), Vector2(58, 58), "right")
	_add_touch_button(root, "RECARGAR", Vector2(-140, -224), Vector2(112, 58), "reload")
	_add_touch_button(root, "FIRE", Vector2(-140, -130), Vector2(112, 84), "fire")
	_add_touch_button(root, "SALTAR", Vector2(-270, -360), Vector2(104, 58), "jump")
	_add_touch_button(root, "APUNTAR", Vector2(-270, -292), Vector2(104, 58), "aim")
	_add_touch_button(root, "AGACHAR", Vector2(-270, -224), Vector2(104, 58), "crouch")

	var help := Label.new()
	help.text = "Desliza el dedo sobre la pantalla para girar la cámara"
	help.set_anchors_preset(Control.PRESET_CENTER_BOTTOM)
	help.position = Vector2(-170, -24)
	help.size = Vector2(340, 22)
	help.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	help.add_theme_font_size_override("font_size", 12)
	help.add_theme_color_override("font_color", Color(0.9, 0.9, 0.9, 0.8))
	root.add_child(help)

func _add_touch_button(root: Control, caption: String, offset: Vector2, dimensions: Vector2, action: String) -> void:
	var button := Button.new()
	button.text = caption
	var movement_control := action in ["forward", "back", "left", "right"]
	button.set_anchors_preset(Control.PRESET_BOTTOM_LEFT if movement_control else Control.PRESET_BOTTOM_RIGHT)
	button.position = offset
	button.size = dimensions
	button.add_theme_font_size_override("font_size", 20)
	button.modulate = Color(1, 1, 1, 0.88)
	root.add_child(button)
	if action == "fire":
		button.button_down.connect(func(): fire_requested = true)
	elif action == "reload":
		button.pressed.connect(_reload_weapon)
	elif action == "jump":
		button.pressed.connect(func(): jump_requested = true)
	elif action == "aim":
		button.button_down.connect(func(): aiming = true)
		button.button_up.connect(func(): aiming = false)
	elif action == "crouch":
		button.button_down.connect(func(): crouching = true)
		button.button_up.connect(func(): crouching = false)
	else:
		button.button_down.connect(func(): _set_touch_axis(action, true))
		button.button_up.connect(func(): _set_touch_axis(action, false))

func _set_touch_axis(action: String, pressed: bool) -> void:
	match action:
		"forward": touch_move.y = -1 if pressed else 0
		"back": touch_move.y = 1 if pressed else 0
		"left": touch_move.x = -1 if pressed else 0
		"right": touch_move.x = 1 if pressed else 0

func _unhandled_input(event: InputEvent) -> void:
	if player == null:
		return
	if event is InputEventScreenDrag:
		player.rotate_y(-event.relative.x * 0.003)
		if camera != null:
			camera_pitch = clampf(camera_pitch - event.relative.y * 0.003, deg_to_rad(-55), deg_to_rad(15))
	elif event is InputEventMouseMotion and not OS.has_feature("mobile") and Input.mouse_mode == Input.MOUSE_MODE_CAPTURED:
		player.rotate_y(-event.relative.x * 0.003)
		if camera != null:
			camera_pitch = clampf(camera_pitch - event.relative.y * 0.003, deg_to_rad(-55), deg_to_rad(15))
	elif event is InputEventKey and event.pressed and event.keycode == KEY_ESCAPE:
		Input.mouse_mode = Input.MOUSE_MODE_VISIBLE
	elif event is InputEventMouseButton and event.pressed and not OS.has_feature("mobile"):
		Input.mouse_mode = Input.MOUSE_MODE_CAPTURED

func _physics_process(delta: float) -> void:
	if player == null:
		return
	fire_cooldown = maxf(0.0, fire_cooldown - delta)
	if health <= 0:
		player.velocity = Vector3.ZERO
		_update_hud()
		return
	match_elapsed += delta
	var keyboard := Input.get_vector("move_left", "move_right", "move_forward", "move_back")
	var move := (keyboard + touch_move).limit_length()
	var direction := (player.global_transform.basis * Vector3(move.x, 0, move.y)).normalized()
	var movement_speed := CROUCH_SPEED if crouching else PLAYER_SPEED
	player.velocity.x = direction.x * movement_speed
	player.velocity.z = direction.z * movement_speed
	if jump_requested and player.is_on_floor():
		player.velocity.y = JUMP_VELOCITY
	jump_requested = false
	player.velocity.y -= 22.0 * delta
	player.move_and_slide()
	if move.length() > 0.12 and footstep_audio != null:
		footstep_accumulator += delta
		if footstep_accumulator >= 0.42:
			footstep_accumulator = 0.0
			footstep_audio.pitch_scale = randf_range(0.88, 1.12)
			footstep_audio.play()
	else:
		footstep_accumulator = 0.0

	if not offline_mode:
		net_send_accumulator += delta
		if net_send_accumulator >= NET_SEND_INTERVAL:
			net_send_accumulator = 0.0
			var my_id := multiplayer.get_unique_id()
			if multiplayer.is_server():
				_broadcast_player_state(my_id, player.global_position, player.rotation.y)
			else:
				_submit_player_state.rpc_id(1, player.global_position, player.rotation.y)

	if multiplayer.is_server():
		for bot in bots:
			if not is_instance_valid(bot):
				continue
			var to_player := player.global_position - bot.global_position
			to_player.y = 0
			var distance_to_player := to_player.length()
			var target_direction := to_player.normalized() if distance_to_player > 0.01 else Vector3.ZERO
			var patrol_timer := maxf(0.0, float(bot.get_meta("patrol_timer", 1.0)) - delta)
			var patrol_angle := float(bot.get_meta("patrol_angle", 0.0))
			if distance_to_player <= 34.0:
				if distance_to_player > 10.0:
					bot.velocity.x = target_direction.x * BOT_SPEED
					bot.velocity.z = target_direction.z * BOT_SPEED
				else:
					bot.velocity.x = move_toward(bot.velocity.x, 0.0, BOT_SPEED * delta)
					bot.velocity.z = move_toward(bot.velocity.z, 0.0, BOT_SPEED * delta)
				if distance_to_player > 0.1:
					bot.rotation.y = lerp_angle(bot.rotation.y, atan2(-target_direction.x, -target_direction.z), delta * 5.0)
			else:
				if patrol_timer <= 0.0:
					patrol_angle = randf_range(-PI, PI)
					patrol_timer = randf_range(1.5, 3.5)
				bot.velocity.x = cos(patrol_angle) * BOT_SPEED * 0.45
				bot.velocity.z = sin(patrol_angle) * BOT_SPEED * 0.45
				bot.rotation.y = lerp_angle(bot.rotation.y, patrol_angle, delta * 2.0)
			bot.set_meta("patrol_angle", patrol_angle)
			bot.set_meta("patrol_timer", patrol_timer)
			bot.velocity.y -= 22.0 * delta
			bot.move_and_slide()
			var attack_timer := maxf(0.0, float(bot.get_meta("attack_cooldown", 1.0)) - delta)
			if distance_to_player < 2.2 and attack_timer <= 0.0:
				health = max(0, health - 5)
				status_label.text = "¡%s TE ATACA!" % str(bot.get_meta("enemy_class", "ENEMIGO"))
				attack_timer = 1.8
			elif distance_to_player < 18.0 and attack_timer <= 0.0:
				health = max(0, health - 4)
				status_label.text = "¡TE DISPARA %s!" % str(bot.get_meta("enemy_class", "ENEMIGO"))
				attack_timer = randf_range(1.3, 2.0)
			bot.set_meta("attack_cooldown", attack_timer)

	if fire_requested or Input.is_action_just_pressed("fire"):
		fire_requested = false
		_shoot()
	if reload_requested:
		reload_requested = false
		_reload_weapon()
	if camera != null:
		recoil_amount = move_toward(recoil_amount, 0.0, delta * deg_to_rad(24.0))
		camera.rotation.x = clampf(camera_pitch - recoil_amount, deg_to_rad(-60), deg_to_rad(15))
		camera.fov = lerpf(camera.fov, 54.0 if aiming else 76.0, delta * 8.0)
	_update_character_animations(delta)
	_update_hud()

@rpc("any_peer", "call_remote", "unreliable")
func _submit_player_state(position: Vector3, yaw: float) -> void:
	if not multiplayer.is_server():
		return
	var sender := multiplayer.get_remote_sender_id()
	if not network_players.has(sender):
		return
	var avatar: CharacterBody3D = network_players[sender]
	avatar.global_position = position
	avatar.rotation.y = yaw
	_broadcast_player_state(sender, position, yaw)

func _broadcast_player_state(peer_id: int, position: Vector3, yaw: float) -> void:
	_apply_player_state.rpc(peer_id, position, yaw)

@rpc("authority", "call_remote", "unreliable")
func _apply_player_state(peer_id: int, position: Vector3, yaw: float) -> void:
	if not network_players.has(peer_id) or peer_id == multiplayer.get_unique_id():
		return
	var avatar: CharacterBody3D = network_players[peer_id]
	avatar.global_position = avatar.global_position.lerp(position, 0.65)
	avatar.rotation.y = yaw

func _update_character_animations(delta: float) -> void:
	if player != null and is_instance_valid(player):
		_animate_actor(player, delta, Vector2(player.velocity.x, player.velocity.z).length())
	for bot in bots:
		if is_instance_valid(bot):
			_animate_actor(bot, delta, Vector2(bot.velocity.x, bot.velocity.z).length())

func _animate_actor(actor: Node3D, delta: float, speed: float) -> void:
	var phase := float(actor.get_meta("anim_phase", 0.0))
	var moving := speed > 0.45
	var cadence := 13.0 if speed > PLAYER_SPEED * 0.72 else 8.5
	phase = fmod(phase + delta * (cadence if moving else 2.1), TAU)
	actor.set_meta("anim_phase", phase)
	var stride := sin(phase) * (0.78 if moving else 0.025)
	var counter_stride := sin(phase + PI) * (0.78 if moving else 0.025)
	var shot_time := maxf(0.0, float(actor.get_meta("anim_shot", 0.0)) - delta)
	var reload_time := maxf(0.0, float(actor.get_meta("anim_reload", 0.0)) - delta)
	actor.set_meta("anim_shot", shot_time)
	actor.set_meta("anim_reload", reload_time)
	var shot_pose := sin(clampf(shot_time / 0.24, 0.0, 1.0) * PI) * 0.22
	var reload_pose := sin(clampf(reload_time / 0.72, 0.0, 1.0) * PI)
	var is_local := actor == player
	var is_crouched := is_local and crouching
	var is_aiming := is_local and aiming
	var airborne := false
	if actor is CharacterBody3D:
		airborne = not (actor as CharacterBody3D).is_on_floor()
	var crouch_blend := 1.0 if is_crouched else 0.0
	var jump_blend := 1.0 if airborne else 0.0
	var aim_pose := -0.30 if is_aiming else 0.0
	var left_arm := actor.get_meta("anim_left_arm") as Node3D
	var right_arm := actor.get_meta("anim_right_arm") as Node3D
	var left_leg := actor.get_meta("anim_left_leg") as Node3D
	var right_leg := actor.get_meta("anim_right_leg") as Node3D
	if left_arm != null:
		var target_left := -stride * 0.42 - shot_pose + aim_pose - crouch_blend * 0.12
		left_arm.rotation.x = lerpf(left_arm.rotation.x, target_left + reload_pose * 0.48, delta * 12.0)
		left_arm.rotation.z = lerpf(left_arm.rotation.z, -0.05 - reload_pose * 0.12, delta * 10.0)
	if right_arm != null:
		var target_right := -counter_stride * 0.42 - shot_pose + aim_pose
		right_arm.rotation.x = lerpf(right_arm.rotation.x, target_right - reload_pose * 0.78, delta * 12.0)
		right_arm.rotation.z = lerpf(right_arm.rotation.z, 0.05 + reload_pose * 0.18, delta * 10.0)
	if left_leg != null:
		var target_left_leg := stride * (1.0 - crouch_blend * 0.55) + jump_blend * 0.35 + crouch_blend * 0.48
		left_leg.rotation.x = lerpf(left_leg.rotation.x, target_left_leg, delta * 12.0)
	if right_leg != null:
		var target_right_leg := counter_stride * (1.0 - crouch_blend * 0.55) - jump_blend * 0.35 + crouch_blend * 0.48
		right_leg.rotation.x = lerpf(right_leg.rotation.x, target_right_leg, delta * 12.0)

func _equip_weapon(kind: String) -> void:
	weapon_kind = kind
	match kind:
		"rifle":
			weapon_name = "RIFLE"
			magazine_size = 30
			weapon_damage = 2
			weapon_fire_delay = 0.12
		"shotgun":
			weapon_name = "ESCOPETA"
			magazine_size = 8
			weapon_damage = 3
			weapon_fire_delay = 0.62
		"smg":
			weapon_name = "SUBFUSIL"
			magazine_size = 32
			weapon_damage = 1
			weapon_fire_delay = 0.09
		_:
			weapon_name = "PISTOLA"
			magazine_size = 12
			weapon_damage = 1
			weapon_fire_delay = 0.32
	ammo = magazine_size
	status_label.text = "ARMA RECOGIDA: " + weapon_name
	_update_hud()

func _reload_weapon() -> void:
	if ammo < magazine_size and health > 0:
		if player != null:
			player.set_meta("anim_reload", 0.72)
		ammo = magazine_size
		status_label.text = "CARGADOR COMPLETO"
		if reload_audio != null:
			reload_audio.play()

func _spawn_combat_effect(effect_position: Vector3, effect_color: Color, effect_size: float, duration: float) -> void:
	var effect := MeshInstance3D.new()
	var sphere := SphereMesh.new()
	sphere.radius = 0.5
	sphere.height = 1.0
	effect.mesh = sphere
	var material := StandardMaterial3D.new()
	material.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	material.albedo_color = effect_color
	material.emission_enabled = true
	material.emission = effect_color * 2.0
	effect.material_override = material
	effect.global_position = effect_position
	effect.scale = Vector3.ONE * effect_size
	add_child(effect)
	var tween := create_tween()
	tween.tween_property(effect, "scale", Vector3.ZERO, duration).set_trans(Tween.TRANS_QUAD).set_ease(Tween.EASE_OUT)
	tween.tween_callback(effect.queue_free)

func _shoot() -> void:
	if camera == null or player == null or health <= 0 or fire_cooldown > 0.0:
		return
	if ammo <= 0:
		status_label.text = "PULSA RECARGAR"
		return
	fire_cooldown = weapon_fire_delay
	if player != null:
		player.set_meta("anim_shot", 0.24)
	recoil_amount = minf(recoil_amount + deg_to_rad(1.8 if not aiming else 1.0), deg_to_rad(7.0))
	ammo -= 1
	if shot_audio != null:
		shot_audio.play()
	var muzzle_position := camera.global_position + (-camera.global_transform.basis.z * 1.25)
	_spawn_combat_effect(muzzle_position, Color(1.0, 0.72, 0.20), 0.30, 0.09)
	var from := camera.global_position
	var to := from + (-camera.global_transform.basis.z * 70.0)
	var query := PhysicsRayQueryParameters3D.create(from, to)
	query.exclude = [player]
	var hit := get_world_3d().direct_space_state.intersect_ray(query)
	if hit:
		_spawn_combat_effect(hit.position, Color(1.0, 0.38, 0.12), 0.22, 0.16)
	if hit and hit.collider in bots:
		var target: CharacterBody3D = hit.collider
		var remaining_health := int(target.get_meta("health", 2)) - weapon_damage
		target.set_meta("health", remaining_health)
		if hit_audio != null:
			hit_audio.play()
		if remaining_health <= 0:
			bots.erase(target)
			target.queue_free()
			eliminations += 1
			RankSystem.add_practice_points(25)
			status_label.text = "¡SAQUEADOR ELIMINADO!"
		else:
			status_label.text = "IMPACTO · FALTA OTRO DISPARO"
	else:
		status_label.text = "DISPARO"
	if ammo == 0:
		status_label.text = "SIN MUNICIÓN · PULSA RECARGAR"

func _update_hud() -> void:
	hud.text = "SUPERVIVIENTES: %d     ELIMINACIONES: %d\nRANGO: %s" % [bots.size() + 1, eliminations, RankSystem.get_progress_text()]
	health_bar.value = health
	var total_seconds := int(match_elapsed)
	timer_label.text = "%02d:%02d" % [total_seconds / 60, total_seconds % 60]
	ammo_label.text = "%s  %02d/%02d" % [weapon_name, ammo, magazine_size]
	_update_minimap()
	if health <= 0:
		status_label.text = "TE HAN ELIMINADO · REINICIA LA PARTIDA"

func _update_minimap() -> void:
	if minimap_panel == null or player == null:
		return
	var player_x := clampf((player.global_position.x + 55.0) / 110.0, 0.0, 1.0)
	var player_z := clampf((player.global_position.z + 55.0) / 110.0, 0.0, 1.0)
	minimap_player_marker.position = Vector2(8.0 + player_x * 96.0, 18.0 + player_z * 94.0)
	for i in range(minimap_bot_markers.size()):
		var marker := minimap_bot_markers[i]
		if i < bots.size() and is_instance_valid(bots[i]):
			var bot := bots[i]
			var bot_x := clampf((bot.global_position.x + 55.0) / 110.0, 0.0, 1.0)
			var bot_z := clampf((bot.global_position.z + 55.0) / 110.0, 0.0, 1.0)
			marker.position = Vector2(9.0 + bot_x * 96.0, 19.0 + bot_z * 94.0)
			marker.visible = true
		else:
			marker.visible = false
