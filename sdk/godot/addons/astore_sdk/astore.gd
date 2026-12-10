extends Node

signal update_checked(result: Dictionary)

const Policy = preload("res://addons/astore_sdk/policy.gd")
const CONFIG_PATH: String = "user://astore_sdk.cfg"
const DEFAULT_BASE: String = "https://153.115.12.103"
var _in_flight: bool = false
var _dialog: ConfirmationDialog
var _last_result: Dictionary = {}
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
	if regex.search(_slug) == null or not _base.begins_with("https://") or 			_base.substr(8).contains("/") or _base.contains("@") or _base.contains("?"):
		update_checked.emit({"error": "SDK設定が不正です"})
		return
	var config := ConfigFile.new()
	config.load(CONFIG_PATH)
	var key: String = _base + "/" + _slug + "/" + _platform
	var now: int = int(Time.get_unix_time_from_system())
	var last: int = int(config.get_value("checks", key, 0))
	if not Policy.due(last, now):
		update_checked.emit(_last_result.duplicate(true) if not _last_result.is_empty() else {"skipped": true})
		return
	config.set_value("checks", key, now)
	if config.save(CONFIG_PATH) != OK:
		update_checked.emit({"error": "確認時刻を保存できません"})
		return
	_in_flight = true
	var request := HTTPRequest.new()
	request.timeout = 10.0
	request.max_redirects = 0
	request.body_size_limit = 65536
	add_child(request)
	var url: String = _base + "/v1/sdk/update?app=" + _slug.uri_encode()
	url += "&platform=" + _platform.to_lower()
	url += "&version_name=" + str(ProjectSettings.get_setting("application/config/version", "")).uri_encode()
	if _platform == "Android":
		url += "&version_code=" + str(ProjectSettings.get_setting("astore/version_code", 1))
	request.request_completed.connect(func(result: int, code: int, _headers: PackedStringArray,
			body: PackedByteArray) -> void:
		request.queue_free()
		if result != HTTPRequest.RESULT_SUCCESS:
			_finish({"error": "通信に失敗しました" if result != HTTPRequest.RESULT_TIMEOUT else "タイムアウト"})
		else:
			_finish(Policy.decode(code, body))
	)
	if request.request(url) != OK:
		request.queue_free()
		_finish({"error": "通信を開始できません"})

func _finish(result: Dictionary) -> void:
	_in_flight = false
	_last_result = result.duplicate(true)
	update_checked.emit(result)

func show_update_dialog(result: Dictionary) -> void:
	if result.has("error") or result.has("skipped"):
		return
	if not result.get("update_available", false) and not result.get("required", false):
		return
	if is_instance_valid(_dialog):
		return
	var latest: Dictionary = result.get("latest", {})
	var required: bool = result.get("required", false)
	var dialog := ConfirmationDialog.new()
	_dialog = dialog
	dialog.title = "A Store"
	dialog.dialog_text = "新しい版があります（" + str(latest.get("version_name", "")) + "）\n\n" + str(result.get("changelog", ""))
	dialog.ok_button_text = "ストアを開く"
	dialog.cancel_button_text = "あとで"
	dialog.dialog_hide_on_ok = not required
	dialog.unresizable = true
	get_tree().root.add_child(dialog)
	if required:
		dialog.get_cancel_button().hide()
		dialog.close_requested.connect(func() -> void: dialog.show())
		dialog.canceled.connect(func() -> void: dialog.show())
	else:
		dialog.canceled.connect(dialog.queue_free)
	dialog.confirmed.connect(func() -> void:
		var opened: int = Policy.open_store(_platform, str(result.get("store_url", "")), _base, _slug, OS.shell_open)
		if opened != OK:
			dialog.dialog_text += "\nストアを開けませんでした。"
			dialog.show()
		elif not required:
			dialog.queue_free()
	)
	dialog.popup_centered(Vector2i(480, 280))
