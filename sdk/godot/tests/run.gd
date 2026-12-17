extends SceneTree

# tests/ をコピーする必要はない。--path sdk/godot で実行する。
const Policy = preload("res://addons/astore_sdk/policy.gd")
const Store = preload("res://addons/astore_sdk/astore.gd")
const Plugin = preload("res://addons/astore_sdk/plugin.gd")
var failures: int = 0
var count: int = 0
var opened: Array[String] = []

func verify(ok: bool, label: String) -> void:
	count += 1
	if not ok:
		failures += 1
		push_error(label)

func payload(available: bool, required: bool) -> PackedByteArray:
	return JSON.stringify({
		"latest": {"version_name": "2.0.0", "version_code": 2},
		"update_available": available, "required": required,
		"changelog": "更新", "store_url": "astore://app/kingdom", "notice": null
	}).to_utf8_buffer()

func _initialize() -> void:
	verify(Store.DEFAULT_BASE == "https://penaceoc.com" and Plugin.DEFAULT_BASE == Store.DEFAULT_BASE, "WP17C-S02 既定URL")
	verify(Policy.decode(200, payload(true, false)).get("update_available") == true, "WP10-G01 更新あり")
	verify(Policy.decode(200, payload(false, false)).get("update_available") == false and Policy.decode(200, payload(false, false)).get("required") == false, "WP10-G02 更新なし")
	verify(Policy.decode(200, payload(true, true)).get("required") == true, "WP10-G03 必須更新")
	verify(Policy.response(HTTPRequest.RESULT_CANT_CONNECT, 0, PackedByteArray()).has("error"), "WP10-G04 通信失敗")
	verify(Policy.TIMEOUT == 10.0 and Policy.response(HTTPRequest.RESULT_TIMEOUT, 0, PackedByteArray()).get("error") == "タイムアウト", "WP10-G05 タイムアウト")
	verify(not Policy.due(100, 86499) and Policy.due(100, 86500), "WP10-G06 24時間")
	var base := "https://penaceoc.com"
	var win := base + "/apps/kingdom"
	opened.clear()
	var result: int = Policy.open_store("Windows", win, base, "kingdom", func(url: String) -> int:
		opened.append(url)
		return OK
	)
	verify(result == OK and opened == [win], "WP10-G07 Windows")
	opened.clear()
	result = Policy.open_store("Android", "astore://app/kingdom", base, "kingdom", func(url: String) -> int:
		opened.append(url)
		return ERR_CANT_OPEN if url.begins_with("astore:") else OK
	)
	verify(result == OK and opened == ["astore://app/kingdom", base + "/get-app"], "WP10-G08 Android")
	print("WP10 Godot: ", count - failures, "/", count)
	quit(1 if failures else 0)
