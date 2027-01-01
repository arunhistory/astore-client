class_name PenaceServicesClient
extends Node

# 15 §8.2・20 §10.2・24 §6.2：GDScript から使う窓口。
# Android は PenaceServices プラグイン、Windows はランチャーのローカル HTTP（20 §9.3）。
# どちらも無ければ、次のフレームで {"code": "unsupported"} を出す（落ちない）。

signal license_result(result: Dictionary)
signal account_token_result(result: Dictionary)
signal update_result(result: Dictionary)
signal achievement_result(result: Dictionary)
signal leaderboard_result(result: Dictionary)
signal products_result(result: Dictionary)
signal owned_result(result: Dictionary)
signal balance_result(result: Dictionary)
signal spend_result(result: Dictionary)
signal purchase_result(result: Dictionary)
signal plans_result(result: Dictionary)
signal subscriptions_result(result: Dictionary)
signal subscribe_result(result: Dictionary)

const CODES := {
	0: "ok", 1: "not_signed_in", 2: "not_penace_app", 3: "offline", 4: "not_entitled",
	5: "disabled", 6: "rate_limited", 7: "failed", 10: "not_found", 11: "out_of_range",
	100: "store_missing", 101: "store_too_old", 102: "unsupported",
}
const CRASH_MARK := "user://penace_running.mark"
const LOG_FILE := "user://logs/godot.log"

var _plugin: Object = null
var _base := ""
var _token := ""
var _last_resolution := ""
var _signals := {}

func _init() -> void:
	if OS.get_name() == "Android" and Engine.has_singleton("PenaceServices"):
		_plugin = Engine.get_singleton("PenaceServices")
		_plugin.connect("penace_result", _on_plugin_result)
	elif OS.get_name() == "Windows":
		use_launcher(OS.get_environment("PENACE_SERVICES_URL"), OS.get_environment("PENACE_LAUNCH_TOKEN"))

## ランチャーの受け口（Windows は環境変数から。試験では偽のサーバーを渡す）。
func use_launcher(base: String, token: String) -> void:
	_base = base
	_token = token

func _ready() -> void:
	_send_crash_if_marked()
	var mark := FileAccess.open(CRASH_MARK, FileAccess.WRITE)
	if mark:
		mark.store_string(str(Time.get_unix_time_from_system()))

func _notification(what: int) -> void:
	if what == NOTIFICATION_WM_CLOSE_REQUEST and FileAccess.file_exists(CRASH_MARK):
		DirAccess.remove_absolute(CRASH_MARK)

## ストアの code と json から、シグナルで渡す Dictionary を作る。
static func to_result(code: int, json: String, resolution: String = "") -> Dictionary:
	var out := {"code": CODES.get(code, "failed")}
	var parsed: Variant = JSON.parse_string(json) if json != "" else {}
	if typeof(parsed) == TYPE_DICTIONARY:
		if code == 0:
			for key in parsed:
				var value: Variant = parsed[key]
				# JSON の数は float になるので、整数の値は int に戻す（expires_at・version_code など）。
				if typeof(value) == TYPE_FLOAT and value == floor(value) and abs(value) < 9.0e15:
					value = int(value)
				out[key] = value
		elif code == 6:
			out["retry_after_sec"] = int(parsed.get("retry_after_sec", 60))
		elif code == 7:
			out["reason"] = str(parsed.get("reason", "failed"))
	if resolution != "":
		out["resolution"] = resolution
	return out

func _unsupported(name: String) -> void:
	emit_signal.call_deferred(name, {"code": "unsupported"})

func _http_ready() -> bool:
	return _base.begins_with("http://127.0.0.1:") and _token != ""

func _request(signal_name: String, method: int, path: String, body: Dictionary = {}) -> void:
	if _plugin != null:
		var id := str(randi()) + str(Time.get_ticks_usec())
		_signals[id] = signal_name
		_plugin.call("request", id, path, JSON.stringify(body))
		return
	if not _http_ready():
		_unsupported(signal_name)
		return
	var http := HTTPRequest.new()
	http.timeout = 20.0
	add_child(http)
	http.request_completed.connect(func(result: int, status: int, _headers: PackedStringArray, data: PackedByteArray) -> void:
		http.queue_free()
		emit_signal(signal_name, _from_http(result, status, data))
	)
	var headers := PackedStringArray(["Authorization: Penace " + _token, "Content-Type: application/json"])
	var err := http.request(_base + path, headers, method, "" if method == HTTPClient.METHOD_GET else JSON.stringify(body))
	if err != OK:
		http.queue_free()
		emit_signal.call_deferred(signal_name, {"code": "offline"})

func _from_http(result: int, status: int, data: PackedByteArray) -> Dictionary:
	if result != HTTPRequest.RESULT_SUCCESS or status != 200:
		return {"code": "offline"}
	var parsed: Variant = JSON.parse_string(data.get_string_from_utf8())
	if typeof(parsed) != TYPE_DICTIONARY:
		return {"code": "failed", "reason": "bad_response"}
	var res: Variant = parsed.get("resolution")
	_last_resolution = res if typeof(res) == TYPE_STRING else ""
	return to_result(int(parsed.get("code", 7)), JSON.stringify(parsed.get("json", {})), _last_resolution)

func _on_plugin_result(id: String, code: int, json: String, has_resolution: bool) -> void:
	var name: String = _signals.get(id, "")
	_signals.erase(id)
	if name == "":
		return
	_last_resolution = id if has_resolution else ""
	emit_signal(name, to_result(code, json, "store" if has_resolution else ""))

func get_license() -> void:
	_request("license_result", HTTPClient.METHOD_POST, "/services/v1/license")

func get_account_token(scope: String = "id") -> void:
	_request("account_token_result", HTTPClient.METHOD_POST, "/services/v1/account-token", {"scope": scope})

func check_update() -> void:
	_request("update_result", HTTPClient.METHOD_POST, "/services/v1/check-update")

func unlock_achievement(key: String) -> void:
	_request("achievement_result", HTTPClient.METHOD_POST, "/services/v1/achievements/%s/unlock" % key.uri_encode())

func list_achievements() -> void:
	_request("achievement_result", HTTPClient.METHOD_GET, "/services/v1/achievements")

func submit_score(board: String, score: int) -> void:
	_request("leaderboard_result", HTTPClient.METHOD_POST, "/services/v1/leaderboards/%s/scores" % board.uri_encode(), {"score": score})

func get_leaderboard(board: String, scope: String = "top") -> void:
	_request("leaderboard_result", HTTPClient.METHOD_GET, "/services/v1/leaderboards/%s?scope=%s" % [board.uri_encode(), scope.uri_encode()])

func get_products(skus: PackedStringArray) -> void:
	_request("products_result", HTTPClient.METHOD_GET, "/services/v1/iap/products?skus=%s" % ",".join(skus).uri_encode())

func get_owned() -> void:
	_request("owned_result", HTTPClient.METHOD_GET, "/services/v1/iap/owned")

func get_balance(currency: String) -> void:
	_request("balance_result", HTTPClient.METHOD_GET, "/services/v1/iap/wallet?currency=%s" % currency.uri_encode())

## request_id は呼ぶ側が 1 回作って、つなぎ直しでも同じ値を渡す（二重に減らない）。
func spend(currency: String, amount: int, request_id: String) -> void:
	_request("spend_result", HTTPClient.METHOD_POST, "/services/v1/iap/spend", {"currency": currency, "amount": amount, "request_id": request_id})

func purchase(sku: String) -> void:
	_request("purchase_result", HTTPClient.METHOD_POST, "/services/v1/iap/purchase", {"sku": sku})

## サブスク（29 §6）。ランチャー（Windows）からの契約はまだ無いので、Android だけ。
func get_plans() -> void:
	_android_only("plans_result", HTTPClient.METHOD_GET, "/services/v1/subscriptions/plans")

## 今使える機能（items の feature）。つながらないときは前の分が期限まで返る（from_cache）。
func get_subscriptions() -> void:
	_android_only("subscriptions_result", HTTPClient.METHOD_GET, "/services/v1/subscriptions")

func subscribe(sku: String) -> void:
	_android_only("subscribe_result", HTTPClient.METHOD_POST, "/services/v1/subscriptions/subscribe", {"sku": sku})

func _android_only(signal_name: String, method: int, path: String, body: Dictionary = {}) -> void:
	if _plugin == null:
		_unsupported(signal_name)
		return
	_request(signal_name, method, path, body)

## 直前の結果の resolution（ログイン・詳細・購入の画面）を開く。無ければ何もしない。
func open_resolution() -> void:
	if _last_resolution == "":
		return
	if _plugin != null:
		_plugin.call("openResolution", _last_resolution)
	elif _last_resolution.begins_with("penaceoc://"):
		OS.shell_open(_last_resolution)

func open_inquiry() -> void:
	if _plugin != null:
		_plugin.call("openInquiry", str(ProjectSettings.get_setting("penace_services/slug", "")), str(ProjectSettings.get_setting("application/config/version", "0")))
	elif _http_ready():
		OS.shell_open("penaceoc://support/" + OS.get_environment("PENACE_APP_SLUG").uri_encode())

## 前回正常に終われなかったら、godot.log の ERROR の行と直後の at: の行（最後の 20 組）を送る。
static func crash_stack(log_text: String) -> String:
	var pairs: Array[String] = []
	var lines := log_text.split("\n")
	for i in lines.size():
		var line := lines[i].strip_edges()
		if line.begins_with("ERROR:") or line.begins_with("SCRIPT ERROR:"):
			var pair := line
			if i + 1 < lines.size() and lines[i + 1].strip_edges().begins_with("at:"):
				pair += "\n" + lines[i + 1].strip_edges()
			pairs.append(pair)
	return "\n".join(pairs.slice(max(0, pairs.size() - 20))).left(20000)

func _send_crash_if_marked() -> void:
	if not FileAccess.file_exists(CRASH_MARK):
		return
	DirAccess.remove_absolute(CRASH_MARK)
	var stack := crash_stack(FileAccess.get_file_as_string(LOG_FILE)) if FileAccess.file_exists(LOG_FILE) else ""
	if stack == "":
		return
	var report := {
		"version_code": int(ProjectSettings.get_setting("application/config/version_code", 1)),
		"os": ("android " if OS.get_name() == "Android" else "windows ") + OS.get_version(),
		"message": stack.get_slice("\n", 0).left(200),
		"stack": stack,
		"occurred_at": Time.get_datetime_string_from_system(true) + "Z",
	}
	_send_crash(report)

func _send_crash(report: Dictionary) -> void:
	if _plugin != null:
		_plugin.call("reportCrash", JSON.stringify(report))
	elif _http_ready():
		var http := HTTPRequest.new()
		add_child(http)
		http.request_completed.connect(func(_r: int, _s: int, _h: PackedStringArray, _d: PackedByteArray) -> void: http.queue_free())
		http.request(_base + "/services/v1/crash", PackedStringArray(["Authorization: Penace " + _token, "Content-Type: application/json"]), HTTPClient.METHOD_POST, JSON.stringify(report))
