extends Node

# Progresión local de prueba. El rango competitivo online se validará
# posteriormente en el servidor para evitar manipulación del cliente.
const TIERS := [
	{"name": "BRONCE", "min": 0},
	{"name": "PLATA", "min": 100},
	{"name": "ORO", "min": 250},
	{"name": "PLATINO", "min": 500},
	{"name": "DIAMANTE", "min": 850},
	{"name": "ÉLITE", "min": 1300},
	{"name": "LEYENDA", "min": 1900}
]
var practice_points: int = 0
const SAVE_PATH := "user://niq_battle_progress.cfg"

func _ready() -> void:
	var config := ConfigFile.new()
	if config.load(SAVE_PATH) == OK:
		practice_points = int(config.get_value("progress", "practice_points", 0))

func add_practice_points(amount: int) -> void:
	practice_points = max(0, practice_points + max(0, amount))
	var config := ConfigFile.new()
	config.set_value("progress", "practice_points", practice_points)
	config.save(SAVE_PATH)

func get_tier_name() -> String:
	var current := "BRONCE"
	for tier in TIERS:
		if practice_points >= int(tier.min):
			current = str(tier.name)
	return current

func get_points() -> int:
	return practice_points

func get_next_threshold() -> int:
	for tier in TIERS:
		if practice_points < int(tier.min):
			return int(tier.min)
	return int(TIERS[-1].min)

func get_progress_text() -> String:
	var next_value := get_next_threshold()
	if next_value == int(TIERS[-1].min) and practice_points >= next_value:
		return "LEYENDA · %d pts" % practice_points
	return "%s · %d / %d pts" % [get_tier_name(), practice_points, next_value]
