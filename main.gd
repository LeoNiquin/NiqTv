extends Node3D

const BOT_COUNT := 6
const PLAYER_SPEED := 7.0
const BOT_SPEED := 2.1

var player: CharacterBody3D
var camera: Camera3D
var health := 100
var ammo := 30
var eliminations := 0
var bots: Array[CharacterBody3D] = []
var touch_move := Vector2.ZERO
var fire_requested := false
var hud: Label
var health_bar: ProgressBar
var ammo_label: Label
var status_label: Label

func _ready() -> void:
	_build_world()
	_build_player()
	_build_bots()
	_build_hud()
	Input.mouse_mode = Input.MOUSE_MODE_CAPTURED

func _build_world() -> void:
	var env := WorldEnvironment.new()
	var environment := Environment.new()
	environment.background_mode = Environment.BG_SKY
	environment.sky = Sky.new()
	environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	environment.ambient_light_color = Color(0.55, 0.62, 0.75)
	environment.ambient_light_energy = 0.8
	env.environment = environment
	add_child(env)

	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-48, -30, 0)
	sun.light_energy = 1.4
	add_child(sun)

	_box(Vector3(0, -0.5, 0), Vector3(90, 1, 90), Color(0.16, 0.22, 0.19), true)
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

func _build_player() -> void:
	player = CharacterBody3D.new()
	player.position = Vector3(0, 1, 0)
	var capsule := CapsuleMesh.new()
	capsule.radius = 0.48
	capsule.height = 1.9
	var visual := MeshInstance3D.new()
	visual.mesh = capsule
	var mat := StandardMaterial3D.new()
	mat.albedo_color = Color(0.9, 0.65, 0.12)
	visual.material_override = mat
	player.add_child(visual)
	var collision := CollisionShape3D.new()
	var cap_shape := CapsuleShape3D.new()
	cap_shape.radius = 0.48
	cap_shape.height = 1.9
	collision.shape = cap_shape
	player.add_child(collision)
	add_child(player)

	camera = Camera3D.new()
	camera.position = Vector3(0, 5.5, 9.0)
	camera.rotation_degrees = Vector3(-22, 0, 0)
	camera.current = true
	player.add_child(camera)

func _build_bots() -> void:
	for i in range(BOT_COUNT):
		var bot := CharacterBody3D.new()
		bot.position = Vector3(randf_range(-25, 25), 1, randf_range(-25, 25))
		if bot.position.length() < 10:
			bot.position.x += 18
		var mesh := MeshInstance3D.new()
		var capsule := CapsuleMesh.new()
		capsule.radius = 0.48
		capsule.height = 1.8
		mesh.mesh = capsule
		var mat := StandardMaterial3D.new()
		mat.albedo_color = Color(0.72, 0.16, 0.12)
		mesh.material_override = mat
		bot.add_child(mesh)
		var shape := CollisionShape3D.new()
		var cap := CapsuleShape3D.new()
		cap.radius = 0.48
		cap.height = 1.8
		shape.shape = cap
		bot.add_child(shape)
		add_child(bot)
		bots.append(bot)

func _build_hud() -> void:
	var layer := CanvasLayer.new()
	add_child(layer)
	var root := Control.new()
	root.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	layer.add_child(root)

	var title := Label.new()
	title.text = "NIQ  BATTLE   •   SUPERVIVENCIA"
	title.position = Vector2(28, 18)
	title.add_theme_font_size_override("font_size", 25)
	title.add_theme_color_override("font_color", Color(1, 0.78, 0.16))
	root.add_child(title)

	hud = Label.new()
	hud.position = Vector2(30, 62)
	hud.add_theme_font_size_override("font_size", 20)
	root.add_child(hud)

	health_bar = ProgressBar.new()
	health_bar.position = Vector2(30, 98)
	health_bar.size = Vector2(230, 18)
	health_bar.max_value = 100
	health_bar.value = health
	root.add_child(health_bar)

	ammo_label = Label.new()
	ammo_label.position = Vector2(-210, 28)
	ammo_label.set_anchors_preset(Control.PRESET_TOP_RIGHT)
	ammo_label.add_theme_font_size_override("font_size", 24)
	ammo_label.add_theme_color_override("font_color", Color(1, 0.82, 0.28))
	root.add_child(ammo_label)

	status_label = Label.new()
	status_label.position = Vector2(0, 30)
	status_label.set_anchors_preset(Control.PRESET_CENTER_TOP)
	status_label.add_theme_font_size_override("font_size", 22)
	root.add_child(status_label)

	_add_touch_button(root, "▲", Vector2(105, -170), Vector2(58, 58), "forward")
	_add_touch_button(root, "▼", Vector2(105, -48), Vector2(58, 58), "back")
	_add_touch_button(root, "◀", Vector2(42, -109), Vector2(58, 58), "left")
	_add_touch_button(root, "▶", Vector2(168, -109), Vector2(58, 58), "right")
	_add_touch_button(root, "FIRE", Vector2(-165, -125), Vector2(120, 90), "fire")

func _add_touch_button(root: Control, caption: String, offset: Vector2, dimensions: Vector2, action: String) -> void:
	var button := Button.new()
	button.text = caption
	button.size = dimensions
	button.position = offset
	button.set_anchors_preset(Control.PRESET_BOTTOM_LEFT if action != "fire" else Control.PRESET_BOTTOM_RIGHT)
	button.add_theme_font_size_override("font_size", 20)
	button.modulate = Color(1, 1, 1, 0.88)
	root.add_child(button)
	if action == "fire":
		button.button_down.connect(func(): fire_requested = true)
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
	if event is InputEventMouseMotion and Input.mouse_mode == Input.MOUSE_MODE_CAPTURED:
		player.rotate_y(-event.relative.x * 0.003)
	if event is InputEventKey and event.pressed and event.keycode == KEY_ESCAPE:
		Input.mouse_mode = Input.MOUSE_MODE_VISIBLE
	if event is InputEventMouseButton and event.pressed:
		Input.mouse_mode = Input.MOUSE_MODE_CAPTURED

func _physics_process(delta: float) -> void:
	if player == null:
		return
	var keyboard := Input.get_vector("move_left", "move_right", "move_forward", "move_back")
	var move := keyboard + touch_move
	move = move.limit_length()
	var direction := (player.global_transform.basis * Vector3(move.x, 0, move.y)).normalized()
	player.velocity.x = direction.x * PLAYER_SPEED
	player.velocity.z = direction.z * PLAYER_SPEED
	player.velocity.y -= 22.0 * delta
	player.move_and_slide()

	for bot in bots:
		if not is_instance_valid(bot):
			continue
		var to_player := player.global_position - bot.global_position
		to_player.y = 0
		if to_player.length() > 1.6:
			var chase := to_player.normalized()
			bot.velocity.x = chase.x * BOT_SPEED
			bot.velocity.z = chase.z * BOT_SPEED
			bot.velocity.y -= 22.0 * delta
			bot.move_and_slide()
		if to_player.length() < 2.0:
			health = max(0, health - int(5 * delta))

	if fire_requested or Input.is_action_just_pressed("fire"):
		fire_requested = false
		_shoot()
	_update_hud()

func _shoot() -> void:
	if ammo <= 0:
		status_label.text = "SIN MUNICIÓN"
		return
	ammo -= 1
	var from := camera.global_position
	var to := from + (-camera.global_transform.basis.z * 70.0)
	var query := PhysicsRayQueryParameters3D.create(from, to)
	query.exclude = [player]
	var hit := get_world_3d().direct_space_state.intersect_ray(query)
	if hit and hit.collider in bots:
		var target = hit.collider
		bots.erase(target)
		target.queue_free()
		eliminations += 1
		RankSystem.add_practice_points(25)
		status_label.text = "¡OBJETIVO ELIMINADO!"
	else:
		status_label.text = "DISPARO"
	if ammo == 0:
		status_label.text = "SIN MUNICIÓN · RECARGA AUTOMÁTICA"
		ammo = 30

func _update_hud() -> void:
	hud.text = "SUPERVIVIENTES: %d     ELIMINACIONES: %d\\nRANGO DE PRÁCTICA: %s" % [bots.size() + 1, eliminations, RankSystem.get_progress_text()]
	health_bar.value = health
	ammo_label.text = "MUNICIÓN  %02d" % ammo
	if health <= 0:
		status_label.text = "TE HAN ELIMINADO · REINICIA LA PARTIDA"
