extends Node

const SAVE_PATH := "user://niq_battle_profile.cfg"
const COLORS: Array[Color] = [
	Color(1.0, 0.68, 0.12),
	Color(0.12, 0.62, 0.95),
	Color(0.20, 0.82, 0.48),
	Color(0.78, 0.30, 0.90),
	Color(0.92, 0.25, 0.30),
	Color(0.88, 0.88, 0.88)
]
const COLOR_NAMES := ["Dorado", "Azul", "Verde", "Violeta", "Rojo", "Plata"]

var nickname := "Jugador"
var color_index := 0

func _ready() -> void:
	load_profile()

func load_profile() -> void:
	var cfg := ConfigFile.new()
	if cfg.load(SAVE_PATH) == OK:
		nickname = str(cfg.get_value("profile", "nickname", "Jugador"))
		color_index = clampi(int(cfg.get_value("profile", "color_index", 0)), 0, COLORS.size() - 1)

func save_profile(new_name: String, new_color_index: int) -> bool:
	var clean_name := new_name.strip_edges()
	if clean_name.is_empty():
		return false
	nickname = clean_name.substr(0, 16)
	color_index = clampi(new_color_index, 0, COLORS.size() - 1)
	var cfg := ConfigFile.new()
	cfg.set_value("profile", "nickname", nickname)
	cfg.set_value("profile", "color_index", color_index)
	return cfg.save(SAVE_PATH) == OK

func get_avatar_color() -> Color:
	return COLORS[color_index]
