extends Node3D
# MedArena Prototype 1: onboarding + lobby + Cell Defender.
# All 3D art is generated in code (no external assets), EN primary + full AR.

var lang := "en"
var year := 1
var char_idx := 0
var screen := "onboard" # onboard | lobby | game
var font: Font = null

var ui: CanvasLayer
var world: Node3D
var hero: Node3D = null
var hero_parts := {}
var camera: Camera3D
var floaters: Array = []
var time := 0.0

# Game state
var player_pos := Vector3(0, 0, 6)
var player_hp := 100
var score := 0
var coins := 1250
var gems := 48
var wave := 0
var germs: Array = []
var shots: Array = []
var effects: Array = []
var fire_cd := 0.0
var firing := false
var joy_vec := Vector2.ZERO
var joy_id := -1
var joy_origin := Vector2.ZERO
var game_over := false
var paused_q := false
var damage := 1
var rapid := false
var hud_labels := {}
var audio: AudioStreamPlayer

const CHARS := [
	{"name_en":"Dr. Adam","name_ar":"د. آدم","role_en":"Emergency Doctor","role_ar":"طبيب طوارئ","female":false,"skin":Color(0.96,0.76,0.60),"hair":Color(0.10,0.07,0.05),"outfit":Color(0.05,0.55,0.75),"accent":Color(1.0,0.80,0.20),"hair_style":0},
	{"name_en":"Dr. Sara","name_ar":"د. سارة","role_en":"Surgeon","role_ar":"جرّاحة","female":true,"skin":Color(0.98,0.80,0.64),"hair":Color(0.25,0.12,0.05),"outfit":Color(0.10,0.70,0.45),"accent":Color(1.0,0.35,0.55),"hair_style":1},
	{"name_en":"Omar","name_ar":"عمر","role_en":"Paramedic","role_ar":"مسعف","female":false,"skin":Color(0.72,0.50,0.34),"hair":Color(0.05,0.05,0.05),"outfit":Color(0.95,0.45,0.10),"accent":Color(0.10,0.85,1.0),"hair_style":2},
	{"name_en":"Dr. Lina","name_ar":"د. لينا","role_en":"Pediatrician","role_ar":"طبيبة أطفال","female":true,"skin":Color(0.90,0.66,0.48),"hair":Color(0.45,0.20,0.08),"outfit":Color(0.55,0.30,0.95),"accent":Color(1.0,0.85,0.30),"hair_style":3},
	{"name_en":"Dr. Karim","name_ar":"د. كريم","role_en":"Cardiologist","role_ar":"طبيب قلب","female":false,"skin":Color(0.85,0.60,0.42),"hair":Color(0.15,0.15,0.18),"outfit":Color(0.85,0.15,0.25),"accent":Color(0.20,0.95,0.85),"hair_style":0},
	{"name_en":"Nour","name_ar":"نور","role_en":"Nurse Hero","role_ar":"ممرضة بطلة","female":true,"skin":Color(0.65,0.42,0.28),"hair":Color(0.08,0.05,0.10),"outfit":Color(0.10,0.80,0.85),"accent":Color(1.0,0.55,0.15),"hair_style":1},
	{"name_en":"Dr. Youssef","name_ar":"د. يوسف","role_en":"Researcher","role_ar":"باحث","female":false,"skin":Color(0.98,0.82,0.66),"hair":Color(0.55,0.35,0.15),"outfit":Color(0.15,0.35,0.95),"accent":Color(0.55,1.0,0.35),"hair_style":2},
	{"name_en":"Dr. Maya","name_ar":"د. مايا","role_en":"Neurologist","role_ar":"طبيبة أعصاب","female":true,"skin":Color(0.78,0.54,0.36),"hair":Color(0.12,0.08,0.20),"outfit":Color(0.95,0.25,0.65),"accent":Color(0.25,0.90,1.0),"hair_style":3},
]

const MODES := [
	{"en":"Cell Defender","ar":"مدافع الخلية","mode_en":"WAR","mode_ar":"حرب","color":Color(0.10,0.75,0.45),"ready":true},
	{"en":"Bloodstream Flight","ar":"طيران مجرى الدم","mode_en":"FLYING","mode_ar":"طيران","color":Color(0.90,0.20,0.30),"ready":false},
	{"en":"Pressure Lab","ar":"مختبر الضغط","mode_en":"PHYSICS","mode_ar":"فيزياء","color":Color(0.15,0.55,1.0),"ready":false},
	{"en":"ECG Runner","ar":"عدّاء التخطيط","mode_en":"FUN","mode_ar":"مسلّي","color":Color(1.0,0.65,0.10),"ready":false},
	{"en":"Ward Duel","ar":"مبارزة الجولة","mode_en":"MULTIPLAYER","mode_ar":"جماعي","color":Color(0.60,0.30,1.0),"ready":false},
]

const QUESTIONS := [
	{"q_en":"Which cell carries oxygen in blood?","q_ar":"أي خلية تحمل الأكسجين في الدم؟","opts_en":["Red blood cell","Platelet","Plasma cell"],"opts_ar":["كرية حمراء","صفيحة دموية","خلية بلازمية"],"correct":0},
	{"q_en":"What pumps blood through the body?","q_ar":"ما الذي يضخ الدم في الجسم؟","opts_en":["Liver","Heart","Lung"],"opts_ar":["الكبد","القلب","الرئة"],"correct":1},
	{"q_en":"Which organ filters blood to make urine?","q_ar":"أي عضو يرشّح الدم ليصنع البول؟","opts_en":["Spleen","Pancreas","Kidney"],"opts_ar":["الطحال","البنكرياس","الكلية"],"correct":2},
]

func t(en: String, ar: String) -> String:
	return ar if lang == "ar" else en

func _ready() -> void:
	if ResourceLoader.exists("res://assets/thmanyahsans_bold.otf"):
		font = load("res://assets/thmanyahsans_bold.otf")
	load_prefs()
	audio = AudioStreamPlayer.new()
	add_child(audio)
	build_world()
	ui = CanvasLayer.new()
	add_child(ui)
	show_onboard()

func load_prefs() -> void:
	var cfg := ConfigFile.new()
	if cfg.load("user://medarena.cfg") == OK:
		lang = str(cfg.get_value("prefs", "lang", "en"))
		year = int(cfg.get_value("prefs", "year", 1))
		char_idx = int(cfg.get_value("prefs", "char", 0))
		coins = int(cfg.get_value("prefs", "coins", 1250))
		profile["name"] = str(cfg.get_value("profile", "name", ""))
		profile["nickname"] = str(cfg.get_value("profile", "nickname", ""))
		profile["age"] = int(cfg.get_value("profile", "age", 0))
		profile["country"] = str(cfg.get_value("profile", "country", ""))
		profile["points"] = int(cfg.get_value("profile", "points", 0))
		profile["games"] = int(cfg.get_value("profile", "games", 0))
		profile["achievements"] = cfg.get_value("profile", "achievements", [])
		profile["account"] = str(cfg.get_value("profile", "account", "guest"))
		profile["email"] = str(cfg.get_value("profile", "email", ""))

func save_prefs() -> void:
	var cfg := ConfigFile.new()
	cfg.set_value("prefs", "lang", lang)
	cfg.set_value("prefs", "year", year)
	cfg.set_value("prefs", "char", char_idx)
	cfg.set_value("prefs", "coins", coins)
	cfg.set_value("profile", "name", str(profile["name"]))
	cfg.set_value("profile", "nickname", str(profile["nickname"]))
	cfg.set_value("profile", "age", int(profile["age"]))
	cfg.set_value("profile", "country", str(profile["country"]))
	cfg.set_value("profile", "points", int(profile["points"]))
	cfg.set_value("profile", "games", int(profile["games"]))
	cfg.set_value("profile", "achievements", profile["achievements"])
	cfg.set_value("profile", "account", str(profile["account"]))
	cfg.set_value("profile", "email", str(profile["email"]))
	cfg.save("user://medarena.cfg")

func mat(c: Color, emission := 0.0) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.albedo_color = c
	m.roughness = 0.55
	if emission > 0.0:
		m.emission_enabled = true
		m.emission = c
		m.emission_energy_multiplier = emission
	return m

func box(parent: Node, size: Vector3, pos: Vector3, c: Color, emission := 0.0) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	var mesh := BoxMesh.new()
	mesh.size = size
	mi.mesh = mesh
	mi.position = pos
	mi.material_override = mat(c, emission)
	parent.add_child(mi)
	return mi

func sphere(parent: Node, radius: float, pos: Vector3, c: Color, emission := 0.0, squash := 1.0) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	var mesh := SphereMesh.new()
	mesh.radius = radius
	mesh.height = radius * 2.0
	mesh.radial_segments = 24
	mesh.rings = 16
	mi.mesh = mesh
	mi.position = pos
	mi.scale = Vector3(1, squash, 1)
	mi.material_override = mat(c, emission)
	parent.add_child(mi)
	return mi

func capsule(parent: Node, radius: float, height: float, pos: Vector3, c: Color) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	var mesh := CapsuleMesh.new()
	mesh.radius = radius
	mesh.height = height
	mesh.radial_segments = 20
	mi.mesh = mesh
	mi.position = pos
	mi.material_override = mat(c)
	parent.add_child(mi)
	return mi

func cylinder(parent: Node, r_top: float, r_bot: float, height: float, pos: Vector3, c: Color, emission := 0.0) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	var mesh := CylinderMesh.new()
	mesh.top_radius = r_top
	mesh.bottom_radius = r_bot
	mesh.height = height
	mesh.radial_segments = 36
	mi.mesh = mesh
	mi.position = pos
	mi.material_override = mat(c, emission)
	parent.add_child(mi)
	return mi

func torus(parent: Node, inner: float, outer: float, pos: Vector3, c: Color, emission := 0.0) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	var mesh := TorusMesh.new()
	mesh.inner_radius = inner
	mesh.outer_radius = outer
	mesh.rings = 48
	mesh.ring_segments = 12
	mi.mesh = mesh
	mi.position = pos
	mi.material_override = mat(c, emission)
	parent.add_child(mi)
	return mi

func build_world() -> void:
	world = Node3D.new()
	add_child(world)
	var env := WorldEnvironment.new()
	var e := Environment.new()
	e.background_mode = Environment.BG_SKY
	var sky := Sky.new()
	var sm := ProceduralSkyMaterial.new()
	sm.sky_top_color = Color(0.05, 0.15, 0.45)
	sm.sky_horizon_color = Color(0.95, 0.45, 0.65)
	sm.ground_bottom_color = Color(0.02, 0.05, 0.12)
	sm.ground_horizon_color = Color(0.20, 0.35, 0.60)
	sky.sky_material = sm
	e.sky = sky
	e.ambient_light_source = Environment.AMBIENT_SOURCE_SKY
	e.ambient_light_energy = 0.9
	e.fog_enabled = true
	e.fog_light_color = Color(0.35, 0.45, 0.75)
	e.fog_density = 0.012
	e.glow_enabled = true
	env.environment = e
	world.add_child(env)
	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-48, -35, 0)
	sun.light_energy = 1.25
	sun.light_color = Color(1.0, 0.92, 0.80)
	sun.shadow_enabled = true
	world.add_child(sun)
	camera = Camera3D.new()
	camera.fov = 55.0
	world.add_child(camera)
	# Arena floor: layered discs + glowing rings
	cylinder(world, 19.0, 19.0, 0.6, Vector3(0, -0.3, 0), Color(0.04, 0.22, 0.32))
	cylinder(world, 16.5, 16.5, 0.25, Vector3(0, 0.02, 0), Color(0.06, 0.38, 0.45))
	var ring := torus(world, 15.9, 16.25, Vector3(0, 0.18, 0), Color(0.10, 0.90, 1.0), 1.6)
	ring.rotation_degrees = Vector3(90, 0, 0)
	var ring2 := torus(world, 8.8, 9.05, Vector3(0, 0.16, 0), Color(1.0, 0.75, 0.20), 1.2)
	ring2.rotation_degrees = Vector3(90, 0, 0)
	# Center cross emblem
	box(world, Vector3(2.6, 0.18, 0.9), Vector3(0, 0.16, 0), Color(1, 1, 1), 0.35)
	box(world, Vector3(0.9, 0.18, 2.6), Vector3(0, 0.17, 0), Color(1, 1, 1), 0.35)
	# Pillars with neon strips + floating medical orbs / cells
	var pillar_cols := [Color(0.10,0.85,1.0), Color(1.0,0.35,0.65), Color(1.0,0.80,0.20), Color(0.35,1.0,0.55)]
	for i in range(12):
		var a := TAU * float(i) / 12.0
		var p := Vector3(cos(a) * 21.0, 0, sin(a) * 21.0)
		var h := 6.0 + float(i % 3) * 2.2
		box(world, Vector3(1.6, h, 1.6), p + Vector3(0, h * 0.5, 0), Color(0.08, 0.14, 0.30))
		box(world, Vector3(0.28, h * 0.92, 0.28), p + Vector3(0, h * 0.5, 0) - Vector3(cos(a), 0, sin(a)) * 0.85, pillar_cols[i % 4], 2.0)
		sphere(world, 0.42, p + Vector3(0, h + 0.7, 0), pillar_cols[i % 4], 1.8)
	for i in range(26):
		var a := randf() * TAU
		var r := randf_range(9.0, 24.0)
		var col: Color = pillar_cols[i % 4]
		var s := sphere(world, randf_range(0.22, 0.65), Vector3(cos(a) * r, randf_range(2.5, 8.5), sin(a) * r), col, 1.1, 0.72)
		floaters.append({"node": s, "base_y": s.position.y, "phase": randf() * TAU, "speed": randf_range(0.6, 1.4)})
	# Distant hospital towers
	for i in range(9):
		var a := TAU * float(i) / 9.0 + 0.35
		var p := Vector3(cos(a) * 38.0, 0, sin(a) * 38.0)
		var h := randf_range(10.0, 22.0)
		box(world, Vector3(5, h, 5), p + Vector3(0, h * 0.5 - 1.0, 0), Color(0.05, 0.10, 0.24))
		box(world, Vector3(1.5, 0.5, 0.2), p + Vector3(0, h - 2.0, 0) - Vector3(cos(a), 0, sin(a)) * 2.6, Color(1, 0.25, 0.35), 1.6)
		box(world, Vector3(0.5, 1.5, 0.2), p + Vector3(0, h - 2.0, 0) - Vector3(cos(a), 0, sin(a)) * 2.6, Color(1, 0.25, 0.35), 1.6)
	rebuild_hero()

func rebuild_hero() -> void:
	if hero:
		hero.queue_free()
	hero = build_character(CHARS[char_idx])
	world.add_child(hero)
	hero.position = Vector3(0, 0, 2.5) if screen != "game" else player_pos

func build_character(d: Dictionary) -> Node3D:
	var root := Node3D.new()
	var outfit: Color = d["outfit"]
	var accent: Color = d["accent"]
	var skin: Color = d["skin"]
	var hair: Color = d["hair"]
	# legs + shoes
	for side in [-1.0, 1.0]:
		capsule(root, 0.20, 1.05, Vector3(0.24 * side, 0.62, 0), outfit.darkened(0.35))
		box(root, Vector3(0.34, 0.18, 0.62), Vector3(0.24 * side, 0.10, -0.10), Color(0.08, 0.08, 0.12))
		box(root, Vector3(0.36, 0.07, 0.64), Vector3(0.24 * side, 0.20, -0.10), accent, 0.7)
	# torso: scrubs + white coat panels + belt
	capsule(root, 0.52, 1.55, Vector3(0, 1.72, 0), outfit)
	box(root, Vector3(0.95, 1.15, 0.16), Vector3(0, 1.78, 0.46), Color(0.97, 0.98, 1.0))
	box(root, Vector3(0.16, 1.15, 0.18), Vector3(0, 1.78, 0.47), accent, 0.5)
	box(root, Vector3(1.02, 0.18, 0.95), Vector3(0, 1.18, 0), accent, 0.6)
	# cross badge
	box(root, Vector3(0.30, 0.10, 0.05), Vector3(-0.28, 2.05, 0.56), Color(1, 0.20, 0.30), 0.8)
	box(root, Vector3(0.10, 0.30, 0.05), Vector3(-0.28, 2.05, 0.56), Color(1, 0.20, 0.30), 0.8)
	# arms (animated in _process via hero_parts)
	var arm_l := Node3D.new()
	arm_l.position = Vector3(-0.58, 2.18, 0)
	root.add_child(arm_l)
	capsule(arm_l, 0.17, 1.0, Vector3(-0.10, -0.42, 0), outfit)
	sphere(arm_l, 0.19, Vector3(-0.16, -0.92, 0), skin)
	var arm_r := Node3D.new()
	arm_r.position = Vector3(0.58, 2.18, 0)
	root.add_child(arm_r)
	capsule(arm_r, 0.17, 1.0, Vector3(0.10, -0.42, 0), outfit)
	sphere(arm_r, 0.19, Vector3(0.16, -0.92, 0), skin)
	# antibody blaster in right hand
	var gun := Node3D.new()
	gun.position = Vector3(0.16, -0.92, -0.25)
	arm_r.add_child(gun)
	box(gun, Vector3(0.20, 0.26, 0.85), Vector3(0, 0, -0.25), Color(0.10, 0.12, 0.20))
	cylinder(gun, 0.11, 0.14, 0.55, Vector3(0, 0.05, -0.85), accent, 1.4).rotation_degrees = Vector3(90, 0, 0)
	sphere(gun, 0.17, Vector3(0, 0.22, -0.15), accent, 1.8)
	# head + face
	sphere(root, 0.46, Vector3(0, 2.82, 0), skin)
	for side in [-1.0, 1.0]:
		sphere(root, 0.065, Vector3(0.16 * side, 2.90, -0.42), Color(0.05, 0.05, 0.08))
		sphere(root, 0.10, Vector3(0.30 * side, 2.74, -0.38), Color(1.0, 0.55, 0.55), 0.0, 0.6)
	box(root, Vector3(0.20, 0.045, 0.04), Vector3(0, 2.66, -0.45), Color(0.55, 0.25, 0.25))
	# hair styles
	match int(d["hair_style"]):
		0:
			sphere(root, 0.49, Vector3(0, 2.98, 0.06), hair, 0.0, 0.78)
		1:
			sphere(root, 0.50, Vector3(0, 2.96, 0.08), hair, 0.0, 0.85)
			capsule(root, 0.34, 1.25, Vector3(0, 2.35, 0.38), hair)
		2:
			cylinder(root, 0.50, 0.52, 0.34, Vector3(0, 3.16, 0), accent, 0.4)
			box(root, Vector3(0.62, 0.08, 0.45), Vector3(0, 3.02, -0.55), accent, 0.4)
		3:
			sphere(root, 0.49, Vector3(0, 2.98, 0.06), hair, 0.0, 0.80)
			sphere(root, 0.26, Vector3(0, 3.38, 0.18), hair)
	# stethoscope
	var st := torus(root, 0.30, 0.37, Vector3(0, 2.28, -0.34), Color(0.10, 0.12, 0.18))
	st.rotation_degrees = Vector3(18, 0, 0)
	sphere(root, 0.11, Vector3(0.30, 2.02, -0.52), accent, 1.0)
	hero_parts = {"arm_l": arm_l, "arm_r": arm_r}
	return root

func build_germ(kind: int) -> Node3D:
	var root := Node3D.new()
	var cols := [Color(0.35, 0.95, 0.30), Color(0.75, 0.30, 1.0), Color(1.0, 0.45, 0.10)]
	var c: Color = cols[kind % 3]
	sphere(root, 0.62, Vector3(0, 0.85, 0), c, 0.55)
	for i in range(10):
		var a := TAU * float(i) / 10.0
		var spike := cylinder(root, 0.0, 0.13, 0.55, Vector3(cos(a) * 0.72, 0.85 + sin(a * 3.0) * 0.28, sin(a) * 0.72), c.lightened(0.25), 0.7)
		spike.rotation_degrees = Vector3(sin(a) * 80.0, 0, -cos(a) * 80.0)
		sphere(root, 0.13, Vector3(cos(a) * 0.95, 0.85 + sin(a * 3.0) * 0.36, sin(a) * 0.95), Color(1, 0.25, 0.35), 1.2)
	for side in [-1.0, 1.0]:
		sphere(root, 0.13, Vector3(0.22 * side, 1.02, -0.55), Color(1, 1, 1))
		sphere(root, 0.065, Vector3(0.22 * side, 1.02, -0.67), Color(0.85, 0.05, 0.10), 0.8)
	return root

# ---------- UI helpers ----------
func clear_ui() -> void:
	for ch in ui.get_children():
		ch.queue_free()
	hud_labels.clear()

func style_box(c: Color, radius := 22, border := Color(1,1,1,0.35), bw := 2) -> StyleBoxFlat:
	var s := StyleBoxFlat.new()
	s.bg_color = c
	s.corner_radius_top_left = radius
	s.corner_radius_top_right = radius
	s.corner_radius_bottom_left = radius
	s.corner_radius_bottom_right = radius
	s.border_color = border
	s.set_border_width_all(bw)
	s.shadow_color = Color(0, 0, 0, 0.45)
	s.shadow_size = 8
	s.shadow_offset = Vector2(0, 4)
	s.content_margin_left = 18
	s.content_margin_right = 18
	s.content_margin_top = 10
	s.content_margin_bottom = 10
	return s

func label(parent: Node, text: String, size: int, pos: Vector2, w: float, color := Color.WHITE, align := HORIZONTAL_ALIGNMENT_CENTER) -> Label:
	var l := Label.new()
	l.text = text
	l.position = pos
	l.size = Vector2(w, size * 1.5)
	l.horizontal_alignment = align
	l.add_theme_font_size_override("font_size", size)
	l.add_theme_color_override("font_color", color)
	l.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0.7))
	l.add_theme_constant_override("shadow_offset_x", 2)
	l.add_theme_constant_override("shadow_offset_y", 3)
	if font:
		l.add_theme_font_override("font", font)
	parent.add_child(l)
	return l

func button(parent: Node, text: String, pos: Vector2, sz: Vector2, c: Color, fsize := 30) -> Button:
	var b := Button.new()
	b.text = text
	b.position = pos
	b.size = sz
	b.add_theme_font_size_override("font_size", fsize)
	b.add_theme_color_override("font_color", Color.WHITE)
	b.add_theme_color_override("font_hover_color", Color.WHITE)
	b.add_theme_color_override("font_pressed_color", Color(1, 0.95, 0.75))
	if font:
		b.add_theme_font_override("font", font)
	b.add_theme_stylebox_override("normal", style_box(c, 24))
	b.add_theme_stylebox_override("hover", style_box(c.lightened(0.18), 24, Color.WHITE, 3))
	b.add_theme_stylebox_override("pressed", style_box(c.darkened(0.18), 24, Color(1, 0.85, 0.3), 3))
	b.add_theme_stylebox_override("disabled", style_box(Color(0.25, 0.28, 0.35, 0.85), 24))
	parent.add_child(b)
	return b

func panel(parent: Node, pos: Vector2, sz: Vector2, c: Color) -> Panel:
	var p := Panel.new()
	p.position = pos
	p.size = sz
	p.add_theme_stylebox_override("panel", style_box(c, 28))
	parent.add_child(p)
	return p

func vw() -> float:
	return get_viewport().get_visible_rect().size.x

func vh() -> float:
	return get_viewport().get_visible_rect().size.y

# ---------- Screens ----------
func show_onboard() -> void:
	screen = "onboard"
	clear_ui()
	if hero:
		hero.position = Vector3(0, 0, 2.5)
		hero.rotation = Vector3.ZERO
	var w := vw()
	var root := Control.new()
	root.set_anchors_preset(Control.PRESET_FULL_RECT)
	ui.add_child(root)
	label(root, "MedArena", 84, Vector2(0, 56), w, Color(1.0, 0.85, 0.25))
	label(root, t("Medical action games for every medical student", "ألعاب حركة طبية لكل طالب طب"), 30, Vector2(20, 160), w - 40, Color(0.85, 0.95, 1.0))
	var p := panel(root, Vector2(w * 0.08, vh() * 0.52), Vector2(w * 0.84, vh() * 0.40), Color(0.03, 0.10, 0.22, 0.88))
	label(p, t("Choose your language", "اختر لغتك"), 34, Vector2(0, 18), p.size.x, Color(0.55, 0.95, 1.0))
	var ben := button(p, "English", Vector2(p.size.x * 0.06, 78), Vector2(p.size.x * 0.42, 68), Color(0.05, 0.55, 0.95) if lang == "en" else Color(0.16, 0.22, 0.38), 32)
	ben.pressed.connect(func() -> void:
		lang = "en"
		save_prefs()
		show_onboard())
	var bar := button(p, "العربية", Vector2(p.size.x * 0.52, 78), Vector2(p.size.x * 0.42, 68), Color(0.05, 0.55, 0.95) if lang == "ar" else Color(0.16, 0.22, 0.38), 32)
	bar.pressed.connect(func() -> void:
		lang = "ar"
		save_prefs()
		show_onboard())
	label(p, t("Your medical school year", "سنتك في كلية الطب"), 32, Vector2(0, 168), p.size.x, Color(0.55, 0.95, 1.0))
	for i in range(5):
		var y := i + 1
		var bw2 := p.size.x * 0.16
		var b := button(p, str(y), Vector2(p.size.x * 0.05 + float(i) * (bw2 + p.size.x * 0.025), 226), Vector2(bw2, 64), Color(0.95, 0.55, 0.10) if year == y else Color(0.16, 0.22, 0.38), 34)
		b.pressed.connect(func() -> void:
			year = y
			save_prefs()
			show_onboard())
	var start := button(p, t("▶  START PLAYING", "▶  ابدأ اللعب"), Vector2(p.size.x * 0.12, p.size.y - 104), Vector2(p.size.x * 0.76, 82), Color(0.08, 0.78, 0.35), 38)
	start.pressed.connect(show_lobby)

func show_lobby() -> void:
	screen = "lobby"
	clear_ui()
	save_prefs()
	rebuild_hero()
	hero.position = Vector3(0, 0, 2.5)
	var w := vw()
	var root := Control.new()
	root.set_anchors_preset(Control.PRESET_FULL_RECT)
	ui.add_child(root)
	# Top bar
	panel(root, Vector2(14, 14), Vector2(w - 28, 76), Color(0.03, 0.10, 0.22, 0.82))
	label(root, "MedArena", 40, Vector2(28, 26), 250, Color(1.0, 0.85, 0.25), HORIZONTAL_ALIGNMENT_LEFT)
	label(root, "Lv.%d" % profile_level(), 28, Vector2(w - 430, 32), 110, Color(0.55, 0.95, 1.0))
	label(root, "● %d" % coins, 28, Vector2(w - 320, 32), 140, Color(1.0, 0.85, 0.25))
	label(root, "◆ %d" % gems, 28, Vector2(w - 180, 32), 110, Color(0.45, 0.90, 1.0))
	var langb := button(root, "EN/ع", Vector2(w - 92, 24), Vector2(66, 56), Color(0.16, 0.30, 0.55), 24)
	langb.pressed.connect(func() -> void:
		lang = "ar" if lang == "en" else "en"
		save_prefs()
		show_lobby())
	label(root, t("Year %d Arena" % year, "ساحة السنة %d" % year), 30, Vector2(0, 104), w, Color(0.85, 0.95, 1.0))
	var profb := button(root, t("👤 PROFILE", "👤 ملفي"), Vector2(16, 96), Vector2(190, 56), Color(0.20, 0.45, 0.85, 0.95), 26)
	profb.pressed.connect(show_profile)
	if str(profile["nickname"]) != "":
		label(root, str(profile["nickname"]), 26, Vector2(w - 316, 104), 300, Color(1.0, 0.92, 0.55), HORIZONTAL_ALIGNMENT_RIGHT)
	# Character switcher
	var d: Dictionary = CHARS[char_idx]
	var prev := button(root, "◀", Vector2(26, vh() * 0.42), Vector2(74, 92), Color(0.10, 0.35, 0.70, 0.92), 42)
	prev.pressed.connect(func() -> void:
		char_idx = (char_idx + CHARS.size() - 1) % CHARS.size()
		show_lobby())
	var nxt := button(root, "▶", Vector2(w - 100, vh() * 0.42), Vector2(74, 92), Color(0.10, 0.35, 0.70, 0.92), 42)
	nxt.pressed.connect(func() -> void:
		char_idx = (char_idx + 1) % CHARS.size()
		show_lobby())
	label(root, t(str(d["name_en"]), str(d["name_ar"])), 46, Vector2(0, vh() * 0.585), w, Color.WHITE)
	label(root, t(str(d["role_en"]), str(d["role_ar"])) + "  •  " + t("Female" if d["female"] else "Male", "أنثى" if d["female"] else "ذكر"), 27, Vector2(0, vh() * 0.585 + 62), w, Color(0.75, 0.92, 1.0))
	var dots := ""
	for i in range(CHARS.size()):
		dots += "● " if i == char_idx else "○ "
	label(root, dots, 24, Vector2(0, vh() * 0.585 + 104), w, Color(1.0, 0.85, 0.25))
	var brb := button(root, t("★ BODY ROYALE — Battle Royale inside the human body ★", "★ باتل رويال الجسم — داخل جسم الإنسان ★") if selected_br else t("☆ BODY ROYALE — tap to select flagship", "☆ باتل رويال الجسم — اضغط لاختيار الرائدة"), Vector2(w * 0.05, vh() * 0.672), Vector2(w * 0.90, 62), Color(0.92, 0.55, 0.05) if selected_br else Color(0.20, 0.24, 0.40), 27)
	brb.pressed.connect(func() -> void:
		selected_br = not selected_br
		show_lobby())
	# Game cards: each card shows OFFLINE / ONLINE per game nature
	var card_y := vh() * 0.735
	var card_w := (w - 48) / 5.0
	for i in range(MODES.size()):
		var m: Dictionary = MODES[i]
		var x := 16.0 + float(i) * (card_w + 4.0)
		var c: Color = m["color"]
		var card := panel(root, Vector2(x, card_y), Vector2(card_w, 150), Color(c.r, c.g, c.b, 0.88) if m["ready"] else Color(0.10, 0.14, 0.26, 0.88))
		label(card, t(str(m["mode_en"]), str(m["mode_ar"])), 19, Vector2(2, 8), card_w - 4, Color(1, 0.92, 0.55))
		label(card, t(str(m["en"]), str(m["ar"])), 21, Vector2(2, 42), card_w - 4, Color.WHITE)
		if m["ready"]:
			label(card, t("OFFLINE ✓", "أوفلاين ✓"), 19, Vector2(2, 92), card_w - 4, Color(0.65, 1.0, 0.70))
			label(card, t("ONLINE ✓", "أونلاين ✓"), 19, Vector2(2, 118), card_w - 4, Color(0.55, 0.95, 1.0))
		else:
			label(card, t("SOON", "قريباً"), 21, Vector2(2, 102), card_w - 4, Color(0.75, 0.82, 0.95))
	# Two clear play buttons
	var off := button(root, t("▶ OFFLINE PLAY", "▶ لعب أوفلاين"), Vector2(w * 0.05, vh() - 118), Vector2(w * 0.43, 92), Color(0.08, 0.78, 0.35), 34)
	off.pressed.connect(func() -> void: start_game(false, selected_br))
	var onl := button(root, t("🌐 ONLINE PLAY", "🌐 لعب أونلاين"), Vector2(w * 0.52, vh() - 118), Vector2(w * 0.43, 92), Color(0.55, 0.25, 0.95), 34)
	onl.pressed.connect(func() -> void: start_game(true, selected_br))

# ---------- Game ----------
var online := false
var br_mode := false
var selected_br := true
var bots: Array = []
var loot: Array = []
var zone_r := 17.0
var zone_node: MeshInstance3D = null
var drop_y := 0.0
var alive_count := 12
var remote_hero: Node3D = null
var remote_pos := Vector3(-4, 0, 6)
var net_status := ""

func start_game(is_online: bool, is_br := false) -> void:
	online = is_online
	br_mode = is_br
	screen = "game"
	game_over = false
	paused_q = false
	player_hp = 100
	score = 0
	wave = 0
	damage = 1
	rapid = false
	player_pos = Vector3(0, 0, 7)
	clear_entities()
	rebuild_hero()
	hero.position = player_pos
	if online:
		remote_hero = build_character(CHARS[(char_idx + 3) % CHARS.size()])
		world.add_child(remote_hero)
		remote_hero.position = remote_pos
		net_connect()
	build_hud()
	if br_mode:
		start_br()
	else:
		next_wave()

func clear_entities() -> void:
	for g in germs:
		if is_instance_valid(g["node"]):
			g["node"].queue_free()
	for s in shots:
		if is_instance_valid(s["node"]):
			s["node"].queue_free()
	for e in effects:
		if is_instance_valid(e["node"]):
			e["node"].queue_free()
	germs.clear()
	shots.clear()
	effects.clear()
	for b in bots:
		if is_instance_valid(b["node"]):
			b["node"].queue_free()
	for l in loot:
		if is_instance_valid(l["node"]):
			l["node"].queue_free()
	bots.clear()
	loot.clear()
	if zone_node and is_instance_valid(zone_node):
		zone_node.queue_free()
	zone_node = null
	if remote_hero and is_instance_valid(remote_hero):
		remote_hero.queue_free()
	remote_hero = null

func build_hud() -> void:
	clear_ui()
	var w := vw()
	var root := Control.new()
	root.set_anchors_preset(Control.PRESET_FULL_RECT)
	root.mouse_filter = Control.MOUSE_FILTER_IGNORE
	ui.add_child(root)
	panel(root, Vector2(12, 12), Vector2(w - 24, 84), Color(0.03, 0.10, 0.22, 0.80))
	hud_labels["hp"] = label(root, "", 32, Vector2(26, 24), 300, Color(1.0, 0.45, 0.55), HORIZONTAL_ALIGNMENT_LEFT)
	hud_labels["score"] = label(root, "", 32, Vector2(w * 0.36, 24), w * 0.30, Color(1.0, 0.85, 0.25))
	hud_labels["wave"] = label(root, "", 30, Vector2(w - 330, 24), 210, Color(0.55, 0.95, 1.0), HORIZONTAL_ALIGNMENT_RIGHT)
	var back := button(root, "✕", Vector2(w - 92, 18), Vector2(68, 64), Color(0.85, 0.20, 0.30, 0.95), 34)
	back.pressed.connect(end_to_lobby)
	if online:
		hud_labels["net"] = label(root, t("Connecting to Nakama…", "جارٍ الاتصال بناكاما…"), 25, Vector2(0, 108), w, Color(0.75, 0.95, 1.0))
	label(root, t("Drag left side to move • Hold FIRE", "اسحب يساراً للحركة • اضغط مطولاً للإطلاق"), 24, Vector2(0, vh() - 52), w, Color(1, 1, 1, 0.85))
	var fire := button(root, t("FIRE", "أطلق"), Vector2(w - 196, vh() - 250), Vector2(168, 168), Color(0.92, 0.25, 0.20, 0.94), 40)
	fire.button_down.connect(func() -> void: firing = true)
	fire.button_up.connect(func() -> void: firing = false)
	update_hud()

func update_hud() -> void:
	if hud_labels.has("hp"):
		hud_labels["hp"].text = "♥ %d" % maxi(player_hp, 0)
	if hud_labels.has("score"):
		hud_labels["score"].text = "★ %d" % score
	if hud_labels.has("wave"):
		if br_mode:
			hud_labels["wave"].text = t("Alive %d • Zone %dm" % [alive_count, int(zone_r)], "الأحياء %d • المنطقة %dm" % [alive_count, int(zone_r)])
		else:
			hud_labels["wave"].text = t("Wave %d/3 • Germs %d" % [wave, germs.size()], "موجة %d/3 • جراثيم %d" % [wave, germs.size()])
	if online and hud_labels.has("net") and net_status != "":
		hud_labels["net"].text = net_status

func next_wave() -> void:
	wave += 1
	if wave > 3:
		finish_game(true)
		return
	var count := 4 + wave * 2
	for i in range(count):
		spawn_germ(i)
	update_hud()

func spawn_germ(i: int) -> void:
	var a := randf() * TAU
	var r := randf_range(12.0, 15.0)
	var node := build_germ(i)
	node.position = Vector3(cos(a) * r, 0, sin(a) * r)
	world.add_child(node)
	germs.append({"node": node, "hp": 1 + wave, "speed": randf_range(1.5, 2.3) + wave * 0.35, "phase": randf() * TAU, "hit_cd": 0.0})

func shoot() -> void:
	var target: Node3D = null
	var best := 1e9
	for g in germs:
		var d: float = player_pos.distance_to(g["node"].position)
		if d < best:
			best = d
			target = g["node"]
	var dir := Vector3(0, 0, -1)
	if target:
		dir = (target.position + Vector3(0, 0.9, 0) - (player_pos + Vector3(0, 1.9, 0))).normalized()
		hero.look_at(Vector3(target.position.x, 0, target.position.z), Vector3.UP)
	var node := sphere(world, 0.20, player_pos + Vector3(0, 1.9, 0) + dir * 0.8, Color(0.45, 1.0, 0.55), 2.2)
	sphere(node, 0.11, Vector3(0.16, 0.14, 0), Color(1, 1, 1), 1.5)
	sphere(node, 0.11, Vector3(-0.16, 0.14, 0), Color(1, 1, 1), 1.5)
	shots.append({"node": node, "vel": dir * 26.0, "life": 1.4})
	beep(880.0, 0.06, 0.10)
	if online:
		net_send_input()

func burst(pos: Vector3, c: Color) -> void:
	for i in range(10):
		var n := sphere(world, 0.13, pos, c, 1.8)
		var v := Vector3(randf_range(-1, 1), randf_range(0.4, 1.6), randf_range(-1, 1)).normalized() * randf_range(3.0, 6.5)
		effects.append({"node": n, "vel": v, "life": randf_range(0.35, 0.65)})

func beep(freq: float, dur: float, vol: float) -> void:
	var stream := AudioStreamWAV.new()
	stream.format = AudioStreamWAV.FORMAT_8_BITS
	stream.mix_rate = 22050
	var frames := int(22050.0 * dur)
	var data := PackedByteArray()
	data.resize(frames)
	for i in range(frames):
		var env := 1.0 - float(i) / float(frames)
		data[i] = int(128.0 + sin(TAU * freq * float(i) / 22050.0) * 110.0 * vol * env * 4.0)
	stream.data = data
	audio.stream = stream
	audio.play()

func show_question() -> void:
	paused_q = true
	var q: Dictionary = QUESTIONS[wave - 1]
	var w := vw()
	var root := Control.new()
	root.set_anchors_preset(Control.PRESET_FULL_RECT)
	ui.add_child(root)
	var dim := ColorRect.new()
	dim.color = Color(0.01, 0.03, 0.10, 0.72)
	dim.set_anchors_preset(Control.PRESET_FULL_RECT)
	root.add_child(dim)
	var p := panel(root, Vector2(w * 0.07, vh() * 0.24), Vector2(w * 0.86, vh() * 0.46), Color(0.05, 0.14, 0.34, 0.97))
	label(p, t("⚡ POWER GATE", "⚡ بوابة القوة"), 40, Vector2(0, 22), p.size.x, Color(1.0, 0.85, 0.25))
	var ql := label(p, t(str(q["q_en"]), str(q["q_ar"])), 36, Vector2(24, 92), p.size.x - 48, Color.WHITE)
	ql.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	var opts: Array = q["opts_ar"] if lang == "ar" else q["opts_en"]
	for i in range(opts.size()):
		var b := button(p, str(opts[i]), Vector2(p.size.x * 0.10, 190 + i * 92), Vector2(p.size.x * 0.80, 76), Color(0.12, 0.38, 0.78), 32)
		var idx := i
		b.pressed.connect(func() -> void:
			if idx == int(q["correct"]):
				damage += 1
				rapid = true
				player_hp = mini(100, player_hp + 25)
				score += 150
				beep(1320.0, 0.18, 0.16)
			else:
				beep(220.0, 0.22, 0.16)
			root.queue_free()
			paused_q = false
			build_hud()
			if not br_mode:
				next_wave())

func finish_game(won: bool) -> void:
	if game_over:
		return
	game_over = true
	firing = false
	var reward := 100 + score / 10 if won else score / 20
	coins += reward
	profile["points"] = int(profile["points"]) + score
	profile["games"] = int(profile["games"]) + 1
	unlock_achievement("first_game")
	if won:
		unlock_achievement("first_win")
	if score >= 1000:
		unlock_achievement("score_1000")
	if int(profile["games"]) >= 10:
		unlock_achievement("games_10")
	if profile_level() >= 5:
		unlock_achievement("level_5")
	save_prefs()
	profile_sync()
	if online:
		net_submit_score()
	var w := vw()
	var root := Control.new()
	root.set_anchors_preset(Control.PRESET_FULL_RECT)
	ui.add_child(root)
	var dim := ColorRect.new()
	dim.color = Color(0.01, 0.03, 0.10, 0.66)
	dim.set_anchors_preset(Control.PRESET_FULL_RECT)
	root.add_child(dim)
	var p := panel(root, Vector2(w * 0.08, vh() * 0.26), Vector2(w * 0.84, vh() * 0.42), Color(0.05, 0.16, 0.36, 0.97))
	label(p, t("🏆 VICTORY!" if won else "💪 TRY AGAIN", "🏆 انتصار!" if won else "💪 حاول مجدداً"), 56, Vector2(0, 34), p.size.x, Color(1.0, 0.85, 0.25))
	label(p, t("Score ★ %d" % score, "النقاط ★ %d" % score), 40, Vector2(0, 128), p.size.x)
	label(p, t("Reward ● +%d coins" % reward, "المكافأة ● +%d عملة" % reward), 34, Vector2(0, 192), p.size.x, Color(0.65, 1.0, 0.70))
	var again := button(p, t("▶ PLAY AGAIN", "▶ العب مجدداً"), Vector2(p.size.x * 0.10, p.size.y - 210), Vector2(p.size.x * 0.80, 82), Color(0.08, 0.78, 0.35), 36)
	again.pressed.connect(func() -> void: start_game(online, br_mode))
	var lobby := button(p, t("🏠 LOBBY", "🏠 الردهة"), Vector2(p.size.x * 0.10, p.size.y - 112), Vector2(p.size.x * 0.80, 82), Color(0.12, 0.42, 0.90), 36)
	lobby.pressed.connect(end_to_lobby)

func end_to_lobby() -> void:
	firing = false
	clear_entities()
	net_close()
	show_lobby()

func _input(event: InputEvent) -> void:
	if screen != "game" or paused_q or game_over:
		return
	if event is InputEventScreenTouch:
		var e := event as InputEventScreenTouch
		if e.pressed and e.position.x < vw() * 0.55 and joy_id == -1:
			joy_id = e.index
			joy_origin = e.position
			joy_vec = Vector2.ZERO
		elif not e.pressed and e.index == joy_id:
			joy_id = -1
			joy_vec = Vector2.ZERO
	elif event is InputEventScreenDrag:
		var e2 := event as InputEventScreenDrag
		if e2.index == joy_id:
			joy_vec = (e2.position - joy_origin) / 90.0
			if joy_vec.length() > 1.0:
				joy_vec = joy_vec.normalized()

func _process(delta: float) -> void:
	time += delta
	for f in floaters:
		var n: Node3D = f["node"]
		n.position.y = float(f["base_y"]) + sin(time * float(f["speed"]) + float(f["phase"])) * 0.45
		n.rotate_y(delta * 0.7)
	if hero and is_instance_valid(hero):
		var bob := sin(time * 2.4) * 0.06
		if screen != "game":
			hero.position.y = bob
			hero.rotation.y = sin(time * 0.55) * 0.45
			camera.position = Vector3(sin(time * 0.18) * 1.6, 4.6, 11.5)
			camera.look_at(Vector3(0, 1.9, 2.5), Vector3.UP)
		if hero_parts.has("arm_l"):
			hero_parts["arm_l"].rotation.x = sin(time * 2.4) * 0.22
			hero_parts["arm_r"].rotation.x = -1.15 if screen == "game" else cos(time * 2.4) * 0.22
	net_poll()
	if screen != "game" or paused_q or game_over:
		return
	# Movement: joystick + keyboard
	var move := Vector2(joy_vec.x, joy_vec.y)
	if Input.is_key_pressed(KEY_A) or Input.is_key_pressed(KEY_LEFT):
		move.x -= 1.0
	if Input.is_key_pressed(KEY_D) or Input.is_key_pressed(KEY_RIGHT):
		move.x += 1.0
	if Input.is_key_pressed(KEY_W) or Input.is_key_pressed(KEY_UP):
		move.y -= 1.0
	if Input.is_key_pressed(KEY_S) or Input.is_key_pressed(KEY_DOWN):
		move.y += 1.0
	if move.length() > 1.0:
		move = move.normalized()
	player_pos += Vector3(move.x, 0, move.y) * 8.5 * delta
	var flat := Vector2(player_pos.x, player_pos.z)
	if flat.length() > 15.0:
		flat = flat.normalized() * 15.0
		player_pos.x = flat.x
		player_pos.z = flat.y
	hero.position = player_pos + Vector3(0, drop_y + (absf(sin(time * 9.0)) * 0.08 if move.length() > 0.1 else 0.0), 0)
	if move.length() > 0.15 and not firing:
		hero.rotation.y = atan2(-move.x, -move.y)
	camera.position = camera.position.lerp(player_pos + Vector3(0, 10.5, 11.0), delta * 4.0)
	camera.look_at(player_pos + Vector3(0, 1.2, -2.0), Vector3.UP)
	if remote_hero and is_instance_valid(remote_hero):
		remote_hero.position = remote_hero.position.lerp(remote_pos, delta * 6.0)
		remote_hero.position.y = absf(sin(time * 7.0)) * 0.07
	# Firing
	fire_cd -= delta
	if (firing or Input.is_key_pressed(KEY_SPACE)) and fire_cd <= 0.0:
		shoot()
		fire_cd = 0.16 if rapid else 0.28
	# Shots
	for s in shots.duplicate():
		s["life"] = float(s["life"]) - delta
		s["node"].position += s["vel"] * delta
		var dead := float(s["life"]) <= 0.0
		if not dead:
			for g in germs.duplicate():
				if s["node"].position.distance_to(g["node"].position + Vector3(0, 0.9, 0)) < 0.95:
					g["hp"] = int(g["hp"]) - damage
					burst(g["node"].position + Vector3(0, 0.9, 0), Color(0.55, 1.0, 0.45))
					beep(520.0, 0.07, 0.12)
					if int(g["hp"]) <= 0:
						score += 100
						burst(g["node"].position + Vector3(0, 0.9, 0), Color(1.0, 0.85, 0.25))
						g["node"].queue_free()
						germs.erase(g)
					dead = true
					break
		if not dead and br_mode and not bool(s.get("enemy", false)):
			for b in bots.duplicate():
				if s["node"].position.distance_to(b["node"].position + Vector3(0, 1.6, 0)) < 1.0:
					b["hp"] = int(b["hp"]) - damage * 34
					burst(b["node"].position + Vector3(0, 1.6, 0), Color(1.0, 0.55, 0.30))
					if int(b["hp"]) <= 0:
						score += 200
						alive_count -= 1
						burst(b["node"].position + Vector3(0, 1.6, 0), Color(1.0, 0.85, 0.25))
						spawn_loot(b["node"].position, 0)
						b["node"].queue_free()
						bots.erase(b)
						if bots.is_empty():
							finish_game(true)
					dead = true
					break
		if not dead and bool(s.get("enemy", false)):
			if s["node"].position.distance_to(player_pos + Vector3(0, 1.6, 0)) < 0.95:
				player_hp -= 7
				beep(180.0, 0.14, 0.16)
				if player_hp <= 0:
					finish_game(false)
				dead = true
		if dead:
			s["node"].queue_free()
			shots.erase(s)
	# Germs chase nearest player (you, or online partner)
	for g in germs:
		var node: Node3D = g["node"]
		var target := player_pos
		if online and remote_pos.distance_to(node.position) < player_pos.distance_to(node.position):
			target = remote_pos
		var to := target - node.position
		to.y = 0
		if to.length() > 1.25:
			node.position += to.normalized() * float(g["speed"]) * delta
			node.look_at(Vector3(target.x, 0, target.z), Vector3.UP)
		else:
			g["hit_cd"] = float(g["hit_cd"]) - delta
			if float(g["hit_cd"]) <= 0.0:
				g["hit_cd"] = 0.9
				if target == player_pos:
					player_hp -= 9
					beep(180.0, 0.16, 0.18)
					burst(player_pos + Vector3(0, 1.6, 0), Color(1.0, 0.35, 0.40))
					if player_hp <= 0:
						finish_game(false)
		node.position.y = absf(sin(time * 5.0 + float(g["phase"]))) * 0.22
		node.rotate_y(delta * 1.6)
	for e in effects.duplicate():
		e["life"] = float(e["life"]) - delta
		e["vel"] = e["vel"] + Vector3(0, -7.0, 0) * delta
		e["node"].position += e["vel"] * delta
		if float(e["life"]) <= 0.0:
			e["node"].queue_free()
			effects.erase(e)
	update_hud()
	if not br_mode and germs.is_empty() and not game_over and wave >= 1:
		if wave >= 3:
			finish_game(true)
		else:
			show_question()
	if br_mode:
		update_br(delta)
	if online:
		net_send_timer -= delta
		if net_send_timer <= 0.0:
			net_send_timer = 0.12
			net_send_input()

# ---------- Nakama online (free self-hosted server) ----------
# Server address comes from res://server_config.cfg [nakama] host/port/use_ssl/server_key.
# Until the free Oracle server is deployed, online mode shows a clear status and
# the same game remains fully playable offline. No paid service is used.
var net_ws: WebSocketPeer = null
var net_token := ""
var net_user_id := ""
var net_match_id := ""
var net_send_timer := 0.0
var net_cfg := {"host": "", "port": 7350, "use_ssl": false, "server_key": "defaultkey"}

func net_load_cfg() -> void:
	var cfg := ConfigFile.new()
	if cfg.load("res://server_config.cfg") == OK:
		net_cfg["host"] = str(cfg.get_value("nakama", "host", ""))
		net_cfg["port"] = int(cfg.get_value("nakama", "port", 7350))
		net_cfg["use_ssl"] = bool(cfg.get_value("nakama", "use_ssl", false))
		net_cfg["server_key"] = str(cfg.get_value("nakama", "server_key", "defaultkey"))

func net_connect() -> void:
	net_load_cfg()
	if str(net_cfg["host"]) == "":
		net_status = t("Online server not deployed yet — playing with AI partner. Offline is fully ready.", "خادم الأونلاين لم يُنشر بعد — تلعب مع شريك ذكاء. الأوفلاين جاهز كاملاً.")
		update_hud()
		return
	net_status = t("Connecting to Nakama…", "جارٍ الاتصال بناكاما…")
	var http := HTTPRequest.new()
	add_child(http)
	http.request_completed.connect(func(_r: int, code: int, _h: PackedStringArray, body: PackedByteArray) -> void:
		http.queue_free()
		if code != 200:
			net_status = t("Nakama login failed (%d). AI partner active." % code, "فشل دخول ناكاما (%d). الشريك الذكاء يعمل." % code)
			update_hud()
			return
		var data: Variant = JSON.parse_string(body.get_string_from_utf8())
		if typeof(data) == TYPE_DICTIONARY:
			net_token = str(data.get("token", ""))
			profile_pull()
			net_open_socket())
	var scheme := "https" if net_cfg["use_ssl"] else "http"
	var url := "%s://%s:%d/v2/account/authenticate/device?create=true" % [scheme, net_cfg["host"], int(net_cfg["port"])]
	var device_id := OS.get_unique_id()
	if device_id == "":
		device_id = "medarena-device-0001"
	var auth := Marshalls.utf8_to_base64(str(net_cfg["server_key"]) + ":")
	var headers := PackedStringArray(["Authorization: Basic " + auth, "Content-Type: application/json"])
	var payload := JSON.stringify({"id": device_id, "username": "player_" + device_id.substr(0, 8)})
	var err := http.request(url, headers, HTTPClient.METHOD_POST, payload)
	if err != OK:
		net_status = t("Cannot reach Nakama server. AI partner active.", "تعذر الوصول لخادم ناكاما. الشريك الذكاء يعمل.")
		update_hud()

func net_open_socket() -> void:
	net_ws = WebSocketPeer.new()
	var scheme := "wss" if net_cfg["use_ssl"] else "ws"
	var url := "%s://%s:%d/ws?lang=en&status=true&token=%s" % [scheme, net_cfg["host"], int(net_cfg["port"]), net_token.uri_encode()]
	if net_ws.connect_to_url(url) != OK:
		net_status = t("Nakama socket failed. AI partner active.", "فشل اتصال ناكاما. الشريك الذكاء يعمل.")
		update_hud()

func net_send(obj: Dictionary) -> void:
	if net_ws and net_ws.get_ready_state() == WebSocketPeer.STATE_OPEN:
		net_ws.send_text(JSON.stringify(obj))

func net_send_input() -> void:
	if net_match_id == "":
		return
	var payload := JSON.stringify({"x": player_pos.x, "z": player_pos.z, "char": char_idx, "score": score, "hp": player_hp})
	net_send({"match_data_send": {"match_id": net_match_id, "op_code": 1, "data": Marshalls.utf8_to_base64(payload), "reliable": false}})

func net_submit_score() -> void:
	if net_token == "" or str(net_cfg["host"]) == "":
		return
	var http := HTTPRequest.new()
	add_child(http)
	http.request_completed.connect(func(_r: int, _c: int, _h: PackedStringArray, _b: PackedByteArray) -> void: http.queue_free())
	var scheme := "https" if net_cfg["use_ssl"] else "http"
	var url := "%s://%s:%d/v2/leaderboard/cell_defender" % [scheme, net_cfg["host"], int(net_cfg["port"])]
	var headers := PackedStringArray(["Authorization: Bearer " + net_token, "Content-Type: application/json"])
	http.request(url, headers, HTTPClient.METHOD_POST, JSON.stringify({"score": score, "subscore": wave}))

func net_poll() -> void:
	if not net_ws:
		return
	net_ws.poll()
	var state := net_ws.get_ready_state()
	if state == WebSocketPeer.STATE_OPEN:
		if net_match_id == "" and not has_meta("net_mm_sent"):
			set_meta("net_mm_sent", true)
			net_status = t("Logged in to Nakama • searching for a partner…", "دخلت ناكاما • أبحث عن شريك…")
			update_hud()
			net_send({"matchmaker_add": {"min_count": 2, "max_count": 2, "query": "*", "string_properties": {"game": "cell_defender"}, "numeric_properties": {}}, "cid": "mm1"})
		while net_ws.get_available_packet_count() > 0:
			var pkt := net_ws.get_packet().get_string_from_utf8()
			var data: Variant = JSON.parse_string(pkt)
			if typeof(data) != TYPE_DICTIONARY:
				continue
			if data.has("matchmaker_matched"):
				var mm: Dictionary = data["matchmaker_matched"]
				var mid := str(mm.get("match_id", ""))
				if mid != "":
					net_send({"match_join": {"match_id": mid}, "cid": "join1"})
			elif data.has("match") and typeof(data["match"]) == TYPE_DICTIONARY:
				net_match_id = str(data["match"].get("match_id", ""))
				net_status = t("Online match live on Nakama ✓", "مباراة أونلاين حية على ناكاما ✓")
				update_hud()
			elif data.has("match_data") and typeof(data["match_data"]) == TYPE_DICTIONARY:
				var md: Dictionary = data["match_data"]
				var raw := Marshalls.base64_to_utf8(str(md.get("data", "")))
				var inner: Variant = JSON.parse_string(raw)
				if typeof(inner) == TYPE_DICTIONARY and inner.has("players"):
					for p in inner["players"]:
						if str(p.get("id", "")) != net_user_id:
							remote_pos = Vector3(float(p.get("x", -4.0)), 0, float(p.get("z", 6.0)))
	elif state == WebSocketPeer.STATE_CLOSED:
		net_ws = null
		remove_meta("net_mm_sent")

func net_close() -> void:
	if net_ws:
		net_ws.close()
		net_ws = null
	net_match_id = ""
	if has_meta("net_mm_sent"):
		remove_meta("net_mm_sent")

# ---------- BODY ROYALE: flagship battle royale inside the human body ----------
func start_br() -> void:
	zone_r = 17.0
	alive_count = 12
	drop_y = 26.0
	player_pos = Vector3(0, 0, 10)
	zone_node = torus(world, zone_r - 0.35, zone_r, Vector3(0, 2.2, 0), Color(0.65, 0.20, 1.0), 1.8)
	zone_node.rotation_degrees = Vector3(90, 0, 0)
	# Organ landmarks around the arena
	var organs := [Color(0.95,0.30,0.40), Color(0.85,0.45,0.25), Color(0.55,0.30,0.95), Color(0.20,0.80,0.70)]
	for i in range(8):
		var a := TAU * float(i) / 8.0 + 0.4
		var p := Vector3(cos(a) * 13.5, 0, sin(a) * 13.5)
		sphere(world, randf_range(1.6, 2.4), p + Vector3(0, 1.4, 0), organs[i % 4], 0.35, 0.82)
		box(world, Vector3(0.5, 2.6, 0.5), p + Vector3(0, 3.4, 0), organs[i % 4], 0.8)
	# 11 rival doctors / immune heroes drop in
	for i in range(11):
		var a := TAU * float(i) / 11.0
		var node := build_character(CHARS[i % CHARS.size()])
		node.scale = Vector3.ONE * 0.92
		node.position = Vector3(cos(a) * randf_range(6.0, 13.0), 0, sin(a) * randf_range(6.0, 13.0))
		world.add_child(node)
		var tag := Label3D.new()
		tag.text = t(str(CHARS[i % CHARS.size()]["name_en"]), str(CHARS[i % CHARS.size()]["name_ar"]))
		tag.font_size = 64
		tag.pixel_size = 0.012
		tag.position = Vector3(0, 3.9, 0)
		tag.billboard = BaseMaterial3D.BILLBOARD_ENABLED
		tag.modulate = Color(1, 0.92, 0.55)
		if font:
			tag.font = font
		node.add_child(tag)
		bots.append({"node": node, "hp": 100, "phase": randf() * TAU, "shoot_cd": randf_range(1.2, 3.0), "wander": Vector3(randf_range(-8, 8), 0, randf_range(-8, 8))})
	for i in range(14):
		spawn_loot(Vector3(randf_range(-13, 13), 0, randf_range(-13, 13)), i % 3)
	net_status = t("BODY ROYALE • 12 dropped in • last one standing wins!", "باتل رويال الجسم • 12 نزلوا • آخر ناجٍ يفوز!") if not online else net_status
	if not online and hud_labels.has("net"):
		pass
	update_hud()

func spawn_loot(pos: Vector3, kind: int) -> void:
	var node := Node3D.new()
	node.position = Vector3(pos.x, 0.55, pos.z)
	world.add_child(node)
	var cols := [Color(0.45, 1.0, 0.55), Color(1.0, 0.85, 0.20), Color(0.35, 0.90, 1.0)]
	box(node, Vector3(0.85, 0.6, 0.85), Vector3.ZERO, cols[kind % 3], 1.2)
	box(node, Vector3(0.55, 0.16, 0.16), Vector3(0, 0.38, 0), Color.WHITE, 0.9)
	box(node, Vector3(0.16, 0.16, 0.55), Vector3(0, 0.38, 0), Color.WHITE, 0.9)
	loot.append({"node": node, "kind": kind % 3, "phase": randf() * TAU})

func update_br(delta: float) -> void:
	if drop_y > 0.0:
		drop_y = maxf(0.0, drop_y - delta * 11.0)
		if drop_y == 0.0:
			burst(player_pos + Vector3(0, 0.6, 0), Color(0.45, 0.95, 1.0))
			beep(340.0, 0.22, 0.18)
	# Infection zone shrinks
	zone_r = maxf(4.5, zone_r - delta * 0.16)
	if zone_node and is_instance_valid(zone_node):
		var sc := zone_r / 17.0
		zone_node.scale = Vector3(sc, sc, 1.0)
		zone_node.position.y = 2.2 + sin(time * 2.0) * 0.25
	if Vector2(player_pos.x, player_pos.z).length() > zone_r and drop_y == 0.0:
		player_hp -= int(6.0 * delta) + (1 if randf() < 0.08 else 0)
		if player_hp <= 0:
			finish_game(false)
	# Loot pickup
	for l in loot.duplicate():
		l["node"].rotation.y += delta * 2.2
		l["node"].position.y = 0.55 + sin(time * 3.0 + float(l["phase"])) * 0.16
		if drop_y == 0.0 and player_pos.distance_to(l["node"].position) < 1.5:
			match int(l["kind"]):
				0:
					player_hp = mini(100, player_hp + 35)
				1:
					show_question()
				2:
					damage += 1
					rapid = true
			score += 50
			burst(l["node"].position, Color(1.0, 0.85, 0.25))
			beep(990.0, 0.14, 0.16)
			l["node"].queue_free()
			loot.erase(l)
	# Bots: wander inside zone, fight player and each other (simplified vs player)
	for b in bots:
		var node: Node3D = b["node"]
		var to_player := player_pos - node.position
		to_player.y = 0
		var dist := to_player.length()
		var target: Vector3 = b["wander"]
		if dist < 11.0:
			target = player_pos + Vector3(sin(time + float(b["phase"])) * 4.5, 0, cos(time * 0.8 + float(b["phase"])) * 4.5)
		if Vector2(node.position.x, node.position.z).length() > zone_r - 1.0:
			target = Vector3.ZERO
		var to := target - node.position
		to.y = 0
		if to.length() > 0.8:
			node.position += to.normalized() * 3.6 * delta
		node.position.y = absf(sin(time * 8.0 + float(b["phase"]))) * 0.08
		if dist < 13.0:
			node.look_at(Vector3(player_pos.x, 0, player_pos.z), Vector3.UP)
			b["shoot_cd"] = float(b["shoot_cd"]) - delta
			if float(b["shoot_cd"]) <= 0.0 and drop_y == 0.0:
				b["shoot_cd"] = randf_range(1.5, 2.8)
				var dir := (player_pos + Vector3(randf_range(-0.8, 0.8), 1.6, randf_range(-0.8, 0.8)) - (node.position + Vector3(0, 1.9, 0))).normalized()
				var sn := sphere(world, 0.18, node.position + Vector3(0, 1.9, 0) + dir * 0.8, Color(1.0, 0.40, 0.45), 2.0)
				shots.append({"node": sn, "vel": dir * 20.0, "life": 1.5, "enemy": true})
	update_hud()

# ---------- Account & profile (Nakama + offline guest) ----------
# Privacy: age/name/country/year/email are private (storage permission 1 =
# owner only). Other players only ever see nickname, character and level,
# which the server stores separately as public. No free chat anywhere.
var profile := {"name": "", "nickname": "", "age": 0, "country": "", "points": 0, "games": 0, "achievements": [], "account": "guest", "email": ""}
var profile_status := ""

func profile_level() -> int:
	return 1 + int(profile["points"]) / 500

func profile_public() -> Dictionary:
	return {"nickname": str(profile["nickname"]), "char": char_idx, "level": profile_level()}

func profile_private() -> Dictionary:
	return {"name": str(profile["name"]), "nickname": str(profile["nickname"]), "age": int(profile["age"]), "year": year, "country": str(profile["country"]), "lang": lang, "char": char_idx, "points": int(profile["points"]), "games": int(profile["games"]), "achievements": profile["achievements"]}

func unlock_achievement(id: String) -> void:
	var ach: Array = profile["achievements"]
	if not ach.has(id):
		ach.append(id)
		profile["achievements"] = ach

func achievement_names() -> String:
	var names := {"first_game": t("First match", "أول مباراة"), "first_win": t("First victory", "أول انتصار"), "score_1000": t("1000 points in a match", "1000 نقطة بمباراة"), "games_10": t("10 matches played", "10 مباريات"), "level_5": t("Reached level 5", "وصلت للمستوى 5")}
	var out: Array = []
	for id in profile["achievements"]:
		out.append(str(names.get(str(id), str(id))))
	return " • ".join(out) if out.size() > 0 else t("No achievements yet — play your first match!", "لا إنجازات بعد — العب أول مباراة!")

func field(parent: Node, placeholder: String, value: String, pos: Vector2, sz: Vector2, secret := false) -> LineEdit:
	var e := LineEdit.new()
	e.placeholder_text = placeholder
	e.text = value
	e.secret = secret
	e.position = pos
	e.size = sz
	e.add_theme_font_size_override("font_size", 28)
	if font:
		e.add_theme_font_override("font", font)
	e.add_theme_stylebox_override("normal", style_box(Color(0.06, 0.14, 0.30, 0.95), 16))
	e.add_theme_color_override("font_color", Color.WHITE)
	parent.add_child(e)
	return e

func show_profile() -> void:
	screen = "profile"
	clear_ui()
	save_prefs()
	var w := vw()
	var root := Control.new()
	root.set_anchors_preset(Control.PRESET_FULL_RECT)
	ui.add_child(root)
	var p := panel(root, Vector2(w * 0.05, vh() * 0.03), Vector2(w * 0.90, vh() * 0.94), Color(0.03, 0.10, 0.22, 0.94))
	label(p, t("👤 My Profile", "👤 ملفي الشخصي"), 44, Vector2(0, 14), p.size.x, Color(1.0, 0.85, 0.25))
	var d: Dictionary = CHARS[char_idx]
	label(p, t("Lv.%d • ★ %d points • %s" % [profile_level(), int(profile["points"]), t(str(d["name_en"]), str(d["name_ar"]))], "المستوى %d • ★ %d نقطة • %s" % [profile_level(), int(profile["points"]), t(str(d["name_en"]), str(d["name_ar"]))]), 27, Vector2(0, 76), p.size.x, Color(0.55, 0.95, 1.0))
	label(p, t("🏅 ", "🏅 ") + achievement_names(), 23, Vector2(16, 116), p.size.x - 32, Color(1.0, 0.92, 0.55))
	var fx := p.size.x * 0.06
	var fw := p.size.x * 0.88
	var y := 168.0
	var f_name := field(p, t("Your name (private)", "اسمك (خاص)"), str(profile["name"]), Vector2(fx, y), Vector2(fw, 60)); y += 72
	var f_nick := field(p, t("Nickname (shown to players)", "الاسم المستعار (يظهر للاعبين)"), str(profile["nickname"]), Vector2(fx, y), Vector2(fw, 60)); y += 72
	var f_age := field(p, t("Age (private, never shown)", "العمر (خاص، لا يظهر أبداً)"), str(int(profile["age"])) if int(profile["age"]) > 0 else "", Vector2(fx, y), Vector2(fw * 0.48, 60))
	var f_year := field(p, t("Year 1-5", "السنة 1-5"), str(year), Vector2(fx + fw * 0.52, y), Vector2(fw * 0.48, 60)); y += 72
	var f_country := field(p, t("Country (private)", "البلد (خاص)"), str(profile["country"]), Vector2(fx, y), Vector2(fw, 60)); y += 72
	var langb := button(p, t("Language: English — tap for العربية", "اللغة: العربية — اضغط للإنجليزية"), Vector2(fx, y), Vector2(fw, 58), Color(0.16, 0.30, 0.55), 26)
	langb.pressed.connect(func() -> void:
		lang = "ar" if lang == "en" else "en"
		save_prefs()
		show_profile())
	y += 70
	var saveb := button(p, t("💾 SAVE PROFILE", "💾 حفظ الملف"), Vector2(fx, y), Vector2(fw, 68), Color(0.08, 0.78, 0.35), 32)
	saveb.pressed.connect(func() -> void:
		profile["name"] = f_name.text.strip_edges()
		profile["nickname"] = f_nick.text.strip_edges()
		profile["age"] = clampi(int(f_age.text), 0, 120)
		year = clampi(int(f_year.text), 1, 5)
		profile["country"] = f_country.text.strip_edges()
		save_prefs()
		profile_sync()
		profile_status = t("Saved ✓", "تم الحفظ ✓")
		show_profile())
	y += 82
	label(p, t("Account: %s" % ("Guest (offline, progress saved on this phone)" if str(profile["account"]) == "guest" else str(profile["email"])), "الحساب: %s" % ("ضيف (أوفلاين، تقدمك محفوظ على هاتفك)" if str(profile["account"]) == "guest" else str(profile["email"]))), 24, Vector2(16, y), p.size.x - 32, Color(0.75, 0.92, 1.0))
	y += 40
	var f_email := field(p, t("Email", "البريد الإلكتروني"), str(profile["email"]), Vector2(fx, y), Vector2(fw, 58)); y += 68
	var f_pass := field(p, t("Password", "كلمة المرور"), "", Vector2(fx, y), Vector2(fw, 58), true); y += 70
	var loginb := button(p, t("🔐 LOG IN / CREATE ACCOUNT", "🔐 دخول / إنشاء حساب"), Vector2(fx, y), Vector2(fw * 0.64, 66), Color(0.55, 0.25, 0.95), 27)
	loginb.pressed.connect(func() -> void:
		profile["name"] = f_name.text.strip_edges()
		profile["nickname"] = f_nick.text.strip_edges()
		profile["age"] = clampi(int(f_age.text), 0, 120)
		year = clampi(int(f_year.text), 1, 5)
		profile["country"] = f_country.text.strip_edges()
		save_prefs()
		account_email_auth(f_email.text.strip_edges(), f_pass.text))
	var backb := button(p, t("◀ BACK", "◀ رجوع"), Vector2(fx + fw * 0.68, y), Vector2(fw * 0.32, 66), Color(0.12, 0.42, 0.90), 28)
	backb.pressed.connect(show_lobby)
	y += 78
	label(p, profile_status, 24, Vector2(16, y), p.size.x - 32, Color(0.65, 1.0, 0.70))

func account_email_auth(email: String, password: String) -> void:
	net_load_cfg()
	if str(net_cfg["host"]) == "":
		profile_status = t("Online server not deployed yet — you play as guest offline, progress is saved and will transfer later.", "خادم الأونلاين لم يُنشر بعد — تلعب ضيفاً أوفلاين، تقدمك محفوظ ويُحوَّل لاحقاً بلا ضياع.")
		show_profile()
		return
	if email == "" or password.length() < 8:
		profile_status = t("Enter an email and a password of 8+ characters.", "أدخل بريداً وكلمة مرور من 8 أحرف فأكثر.")
		show_profile()
		return
	profile_status = t("Connecting…", "جارٍ الاتصال…")
	show_profile()
	# If we already hold a guest session, link email to it so progress carries
	# over; otherwise authenticate (create=true registers a new account).
	var scheme := "https" if net_cfg["use_ssl"] else "http"
	var http := HTTPRequest.new()
	add_child(http)
	http.request_completed.connect(func(_r: int, code: int, _h: PackedStringArray, body: PackedByteArray) -> void:
		http.queue_free()
		if code == 200 or code == 201:
			var data: Variant = JSON.parse_string(body.get_string_from_utf8())
			if typeof(data) == TYPE_DICTIONARY and data.has("token"):
				net_token = str(data["token"])
			profile["account"] = "email"
			profile["email"] = email
			save_prefs()
			profile_status = t("Logged in ✓ progress synced", "تم الدخول ✓ تقدمك متزامن")
			profile_sync()
		else:
			profile_status = t("Login failed (%d). Check email/password." % code, "فشل الدخول (%d). تحقق من البريد وكلمة المرور." % code)
		show_profile())
	if net_token != "":
		var url := "%s://%s:%d/v2/account/link/email" % [scheme, net_cfg["host"], int(net_cfg["port"])]
		var headers := PackedStringArray(["Authorization: Bearer " + net_token, "Content-Type: application/json"])
		http.request(url, headers, HTTPClient.METHOD_POST, JSON.stringify({"email": email, "password": password}))
	else:
		var url2 := "%s://%s:%d/v2/account/authenticate/email?create=true" % [scheme, net_cfg["host"], int(net_cfg["port"])]
		var auth := Marshalls.utf8_to_base64(str(net_cfg["server_key"]) + ":")
		var headers2 := PackedStringArray(["Authorization: Basic " + auth, "Content-Type: application/json"])
		var uname := str(profile["nickname"]) if str(profile["nickname"]) != "" else email.split("@")[0]
		http.request(url2, headers2, HTTPClient.METHOD_POST, JSON.stringify({"email": email, "password": password, "username": uname}))

func profile_sync() -> void:
	# Push private+public profile to Nakama via server RPC (server splits
	# permissions). No-op offline; local save already holds everything.
	net_load_cfg()
	if net_token == "" or str(net_cfg["host"]) == "":
		return
	var scheme := "https" if net_cfg["use_ssl"] else "http"
	var http := HTTPRequest.new()
	add_child(http)
	http.request_completed.connect(func(_r: int, _c: int, _h: PackedStringArray, _b: PackedByteArray) -> void: http.queue_free())
	var url := "%s://%s:%d/v2/rpc/profile_set" % [scheme, net_cfg["host"], int(net_cfg["port"])]
	var headers := PackedStringArray(["Authorization: Bearer " + net_token, "Content-Type: application/json"])
	var payload := JSON.stringify({"private": profile_private(), "public": profile_public()})
	http.request(url, headers, HTTPClient.METHOD_POST, JSON.stringify(payload))

func profile_pull() -> void:
	net_load_cfg()
	if net_token == "" or str(net_cfg["host"]) == "":
		return
	var scheme := "https" if net_cfg["use_ssl"] else "http"
	var http := HTTPRequest.new()
	add_child(http)
	http.request_completed.connect(func(_r: int, code: int, _h: PackedStringArray, body: PackedByteArray) -> void:
		http.queue_free()
		if code != 200:
			return
		var data: Variant = JSON.parse_string(body.get_string_from_utf8())
		if typeof(data) != TYPE_DICTIONARY:
			return
		var inner: Variant = JSON.parse_string(str(data.get("payload", "{}")))
		if typeof(inner) != TYPE_DICTIONARY or inner.is_empty():
			profile_sync()
			return
		# Merge: keep the higher progress so nothing is ever lost.
		profile["name"] = str(inner.get("name", profile["name"]))
		profile["nickname"] = str(inner.get("nickname", profile["nickname"]))
		profile["age"] = int(inner.get("age", profile["age"]))
		profile["country"] = str(inner.get("country", profile["country"]))
		profile["points"] = maxi(int(profile["points"]), int(inner.get("points", 0)))
		profile["games"] = maxi(int(profile["games"]), int(inner.get("games", 0)))
		for id in inner.get("achievements", []):
			unlock_achievement(str(id))
		year = clampi(int(inner.get("year", year)), 1, 5)
		char_idx = clampi(int(inner.get("char", char_idx)), 0, CHARS.size() - 1)
		save_prefs())
	var url := "%s://%s:%d/v2/rpc/profile_get" % [scheme, net_cfg["host"], int(net_cfg["port"])]
	var headers := PackedStringArray(["Authorization: Bearer " + net_token, "Content-Type: application/json"])
	http.request(url, headers, HTTPClient.METHOD_POST, JSON.stringify("{}"))
