extends Control

var status_label: Label
var room_label: Label
var ip_input: LineEdit
var start_button: Button

func _ready() -> void:
	_build_ui()
	NetSession.status_changed.connect(_show_status)
	NetSession.room_ready.connect(_show_room)
	NetSession.connection_closed.connect(_reset_room)

func _build_ui() -> void:
	var bg := ColorRect.new()
	bg.color = Color(0.035, 0.045, 0.065)
	bg.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	add_child(bg)

	var panel := PanelContainer.new()
	panel.set_anchors_preset(Control.PRESET_CENTER)
	panel.position = Vector2(-270, -275)
	panel.size = Vector2(540, 550)
	add_child(panel)
	var style := StyleBoxFlat.new()
	style.bg_color = Color(0.09, 0.11, 0.14)
	style.set_corner_radius_all(18)
	style.set_border_width_all(2)
	style.border_color = Color(0.95, 0.68, 0.12)
	panel.add_theme_stylebox_override("panel", style)

	var col := VBoxContainer.new()
	col.add_theme_constant_override("separation", 18)
	col.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	col.add_theme_constant_override("margin_left", 28)
	col.add_theme_constant_override("margin_right", 28)
	col.add_theme_constant_override("margin_top", 28)
	col.add_theme_constant_override("margin_bottom", 28)
	panel.add_child(col)

	var title := Label.new()
	title.text = "NIQ BATTLE"
	title.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	title.add_theme_font_size_override("font_size", 42)
	title.add_theme_color_override("font_color", Color(1, 0.75, 0.12))
	col.add_child(title)

	var subtitle := Label.new()
	subtitle.text = "BATALLA · CREA UNA SALA O ÚNETE"
	subtitle.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	subtitle.add_theme_font_size_override("font_size", 16)
	col.add_child(subtitle)

	var host_button := _button("CREAR SALA", true)
	host_button.pressed.connect(func(): NetSession.host_room())
	col.add_child(host_button)

	ip_input = LineEdit.new()
	ip_input.placeholder_text = "IP del anfitrión (ej. 181.xxx.xxx.xxx)"
	ip_input.custom_minimum_size.y = 48
	col.add_child(ip_input)

	var join_button := _button("UNIRSE A UNA SALA", false)
	join_button.pressed.connect(func(): NetSession.join_room(ip_input.text))
	col.add_child(join_button)

	room_label = Label.new()
	room_label.text = "SALA: todavía no creada"
	room_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	room_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	col.add_child(room_label)

	status_label = Label.new()
	status_label.text = "Elige crear una sala o unirte con la IP del anfitrión."
	status_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	status_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	status_label.custom_minimum_size.y = 58
	col.add_child(status_label)

	start_button = _button("INICIAR PARTIDA", true)
	start_button.disabled = true
	start_button.pressed.connect(func(): NetSession.start_match())
	col.add_child(start_button)

	var note := Label.new()
	note.text = "PRUEBA MULTIJUGADOR INICIAL · 12 JUGADORES MÁXIMO\nPara conexiones por internet se necesita abrir/reenviar el puerto UDP 8910 o alojar un servidor público."
	note.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	note.add_theme_font_size_override("font_size", 13)
	note.add_theme_color_override("font_color", Color(0.68, 0.72, 0.78))
	col.add_child(note)

func _button(caption: String, highlighted: bool) -> Button:
	var b := Button.new()
	b.text = caption
	b.custom_minimum_size.y = 52
	b.add_theme_font_size_override("font_size", 18)
	var normal := StyleBoxFlat.new()
	normal.bg_color = Color(0.82, 0.55, 0.08) if highlighted else Color(0.17, 0.21, 0.27)
	normal.set_corner_radius_all(10)
	b.add_theme_stylebox_override("normal", normal)
	var hover := normal.duplicate()
	hover.bg_color = Color(1, 0.7, 0.12) if highlighted else Color(0.24, 0.3, 0.38)
	b.add_theme_stylebox_override("hover", hover)
	return b

func _show_status(message: String) -> void:
	status_label.text = message
	if NetSession.is_host:
		start_button.disabled = false

func _show_room(code: String) -> void:
	room_label.text = "SALA: %s" % code
	start_button.disabled = false

func _reset_room() -> void:
	start_button.disabled = true
