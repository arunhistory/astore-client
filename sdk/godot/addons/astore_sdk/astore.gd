extends Node

signal update_checked(result: Dictionary)

const Policy = preload("res://addons/astore_sdk/policy.gd")
const CONFIG_PATH: String = "user://astore_sdk.cfg"
const DEFAULT_BASE: String = "https://153.115.12.103"
var _in_flight: bool = false
var _dialog: ConfirmationDialog
var _result_key: String
var _slug: String
var _base: String
var _platform: String

func _ready() -> void:
	call_deferred("check_update")

func check_update() -> void:
	if _in_flight:
		return
	_slug = str(ProjectSettings.get_setting("astore/app_slug", ""))
	_base = str(ProjectSettings.get_setting("astore/base_url", DEFAULT_BASE)).trim_suffix("/")
	_platform = OS.get_name()
	if _platform not in ["Windows", "Android"]:
		update_checked.emit({"error": "非対応のOS"})
		return
	var regex := RegEx.new()
	regex.compile("^[a-z0-9][a-z0-9-]{0,40}$")
	var host_regex := RegEx.new()
	host_regex.compile("^https://[A-Za-z0-9][A-Za-z0-9.-]*$")
	if regex.search(_slug) == null or host_regex.search(_base) == null:
		update_checked.emit({"error": "SDK設定が不正です"})
		return
	var config := ConfigFile.new()
	config.load(CONFIG_PATH)
	var key: String = _base + "/" + _slug + "/" + _platform
	var version: String = str(ProjectSettings.get_setting("application/config/version", ""))
	if _platform == "Android":
		version = str(ProjectSettings.get_setting("astore/version_code", 1))
		if not version.is_valid_int() or version.to_int() <= 0:
			update_checked.emit({"error": "Androidの版コードが不正です"})
			return
	else:
		var version_regex := RegEx.new()
		version_regex.compile("^v?[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}$")
		if version_regex.search(version) == null:
			update_checked.emit({"error": "Windowsの版名が不正です"})
			return
	_result_key = key + "/" + version
	var now: int = int(Time.get_unix_time_from_system())
	var last: int = int(config.get_value("checks", key, 0))
	if not Policy.due(last, now):
		var cached: Variant = config.get_value("results", _result_key, {"skipped": true})
		update_checked.emit(cached if cached is Dictionary else {"skipped": true})
		return
	config.set_value("checks", key, now)
	if config.has_section_key("results", _result_key):
		config.erase_section_key("results", _result_key)
	if config.save(CONFIG_PATH) != OK:
		update_checked.emit({"error": "確認時刻を保存できません"})
		return
	_in_flight = true
	var request := HTTPRequest.new()
	request.timeout = Policy.TIMEOUT
	request.max_redirects = 0
	request.body_size_limit = 65536
	add_child(request)
	var url: String = _base + "/v1/sdk/update?app=" + _slug.uri_encode()
	url += "&platform=" + _platform.to_lower()
	if _platform == "Android":
		url += "&version_code=" + version.uri_encode()
	else:
		url += "&version_name=" + version.uri_encode()
	request.request_completed.connect(func(result: int, code: int, _headers: PackedStringArray,
			body: PackedByteArray) -> void:
		request.queue_free()
		_finish(Policy.response(result, code, body))
	)
	if request.request(url) != OK:
		request.queue_free()
		_finish({"error": "通信を開始できません"})

func _finish(result: Dictionary) -> void:
	_in_flight = false
	var config := ConfigFile.new()
	config.load(CONFIG_PATH)
	config.set_value("results", _result_key, result)
	config.save(CONFIG_PATH)
	update_checked.emit(result)

func show_update_dialog(result: Dictionary) -> void:
	if result.has("error") or result.has("skipped"):
		return
	if not result.get("update_available", false) and not result.get("required", false):
		return
	if is_instance_valid(_dialog):
		return
	var latest: Variant = result.get("latest")
	if not latest is Dictionary:
		return
	var required: bool = result.get("required", false)
	var dialog := ConfirmationDialog.new()
	_dialog = dialog
	dialog.title = "A Store"
	dialog.dialog_text = "新しい版があります（" + str(latest.get("version_name", "")) + "）\n\n" + str(result.get("changelog", ""))
	dialog.ok_button_text = "ストアを開く"
	dialog.cancel_button_text = "あとで"
	dialog.dialog_hide_on_ok = false
	dialog.dialog_close_on_escape = not required
	dialog.dialog_autowrap = true
	dialog.unresizable = true
	get_tree().root.add_child(dialog)
	if required:
		dialog.get_cancel_button().hide()
		dialog.close_requested.connect(func() -> void: dialog.call_deferred("show"))
		dialog.canceled.connect(func() -> void: dialog.call_deferred("show"))
	else:
		dialog.canceled.connect(dialog.queue_free)
	dialog.confirmed.connect(func() -> void:
		var opened: int = Policy.open_store(_platform, str(result.get("store_url", "")), _base, _slug, OS.shell_open)
		if opened != OK:
			dialog.dialog_text = "ストアを開けませんでした。\n" + str(result.get("changelog", ""))
			dialog.show()
		elif not required:
			dialog.queue_free()
	)
	dialog.popup_centered(Vector2i(480, 280))
