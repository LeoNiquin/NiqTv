extends Control

var status_label: Label
var room_label: Label
var ip_input: LineEdit
var start_button: Button
var nickname_input: LineEdit
var color_picker: OptionButton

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
	panel.position = Vector2(-320, -430)
	panel.size = Vector2(640, 860)
	add_child(panel)
	var style := StyleBoxFlat.new()
	style.bg_color = Color(0.09, 0.11, 0.14)
	style.set_corner_radius_all(22)
	style.set_border_width_all(2)
	style.border_color = Color(0.95, 0.68, 0.12)
	style.set_content_margin_all(22)
	panel.add_theme_stylebox_override("panel", style)

	var col := VBoxContainer.new()
	col.add_theme_constant_override("separation", 10)
	panel.add_child(col)

	var title := Label.new()
	title.text = "NIQ BATTLE"
	title.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	title.add_theme_font_size_override("font_size", 40)
	title.add_theme_color_override("font_color", Color(1, 0.75, 0.12))
	col.add_child(title)

	var subtitle := Label.new()
	subtitle.text = "SUPERVIVENCIA · CREA TU PERSONAJE"
	subtitle.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	subtitle.add_theme_font_size_override("font_size", 15)
	col.add_child(subtitle)

	var profile_title := Label.new()
	profile_title.text = "TU PERSONAJE"
	profile_title.add_theme_color_override("font_color", Color(1, 0.75, 0.12))
	profile_title.add_theme_font_size_override("font_size", 18)
	col.add_child(profile_title)

	nickname_input = LineEdit.new()
	nickname_input.placeholder_text = "Escribe tu nombre de jugador"
	nickname_input.text = ProfileData.nickname
	nickname_input.custom_minimum_size.y = 48
	col.add_child(nickname_input)

	color_picker = OptionButton.new()
	color_picker.custom_minimum_size.y = 48
	for color_name in ProfileData.COLOR_NAMES:
		color_picker.add_item("Aspecto: " + color_name)
	color_picker.select(ProfileData.color_index)
	col.add_child(color_picker)

	var save_button := _button("GUARDAR PERSONAJE", false)
	save_button.pressed.connect(_save_character)
	col.add_child(save_button)

	var solo_button := _button("JUGAR SOLO · PRÁCTICA", true)
	solo_button.pressed.connect(_start_solo)
	col.add_child(solo_button)

	var google_button := _button("CONTINUAR CON GOOGLE", false)
	google_button.pressed.connect(_google_sign_in)
	col.add_child(google_button)

	var separator := HSeparator.new()
	col.add_child(separator)

	var online_title := Label.new()
	online_title.text = "MULTIJUGADOR POR IP"
	online_title.add_theme_color_override("font_color", Color(1, 0.75, 0.12))
	col.add_child(online_title)

	var host_button := _button("CREAR SALA", false)
	host_button.pressed.connect(_host_room)
	col.add_child(host_button)

	ip_input = LineEdit.new()
	ip_input.placeholder_text = "IP del anfitrión"
	ip_input.custom_minimum_size.y = 48
	col.add_child(ip_input)

	var join_button := _button("UNIRSE A UNA SALA", false)
	join_button.pressed.connect(_join_room)
	col.add_child(join_button)

	room_label = Label.new()
	room_label.text = "SALA: todavía no creada"
	room_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	room_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	col.add_child(room_label)

	status_label = Label.new()
	status_label.text = "Puedes jugar en práctica sin conexión."
	status_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	status_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	status_label.custom_minimum_size.y = 42
	col.add_child(status_label)

	start_button = _button("INICIAR PARTIDA ONLINE", true)
	start_button.disabled = true
	start_button.pressed.connect(func(): NetSession.start_match())
	col.add_child(start_button)

func _button(caption: String, highlighted: bool) -> Button:
	var b := Button.new()
	b.text = caption
	b.custom_minimum_size.y = 48
	b.add_theme_font_size_override("font_size", 16)
	var normal := StyleBoxFlat.new()
	normal.bg_color = Color(0.82, 0.55, 0.08) if highlighted else Color(0.17, 0.21, 0.27)
	normal.set_corner_radius_all(10)
	b.add_theme_stylebox_override("normal", normal)
	var hover := normal.duplicate()
	hover.bg_color = Color(1, 0.7, 0.12) if highlighted else Color(0.24, 0.3, 0.38)
	b.add_theme_stylebox_override("hover", hover)
	return b

func _save_character() -> bool:
	if not ProfileData.save_profile(nickname_input.text, color_picker.selected):
		status_label.text = "Escribe un nombre para tu personaje."
		return false
	status_label.text = "Personaje guardado: %s · %s" % [ProfileData.nickname, ProfileData.COLOR_NAMES[ProfileData.color_index]]
	return true

func _start_solo() -> void:
	if _save_character():
		NetSession.start_offline_match()

func _host_room() -> void:
	if _save_character():
		NetSession.host_room()

func _join_room() -> void:
	if _save_character():
		NetSession.join_room(ip_input.text)

func _google_sign_in() -> void:
	status_label.text = "El acceso real con Google todavía requiere configurar Firebase y OAuth."

func _show_status(message: String) -> void:
	status_label.text = message
	if NetSession.is_host:
		start_button.disabled = false

func _show_room(code: String) -> void:
	room_label.text = "SALA: %s" % code
	start_button.disabled = false

func _reset_room() -> void:
	start_button.disabled = true
