extends RefCounted

const INTERVAL: int = 86400
const TIMEOUT: float = 10.0

static func response(result: int, status: int, body: PackedByteArray) -> Dictionary:
	if result == HTTPRequest.RESULT_TIMEOUT:
		return {"error": "タイムアウト"}
	if result != HTTPRequest.RESULT_SUCCESS:
		return {"error": "通信に失敗しました"}
	return decode(status, body)

static func due(last: int, now: int) -> bool:
	return last <= 0 or now - last >= INTERVAL

static func decode(status: int, body: PackedByteArray) -> Dictionary:
	if status != 200:
		return {"error": "HTTP " + str(status)}
	var parsed: Variant = JSON.parse_string(body.get_string_from_utf8())
	if not parsed is Dictionary:
		return {"error": "応答を解析できません"}
	var value: Dictionary = parsed
	if not value.get("update_available") is bool or not value.get("required") is bool:
		return {"error": "応答を解析できません"}
	if not value.get("store_url") is String or not value.get("changelog") is String:
		return {"error": "応答を解析できません"}
	if value.get("update_available") or value.get("required"):
		var latest: Variant = value.get("latest")
		if not latest is Dictionary or not latest.get("version_name") is String or latest.get("version_name").is_empty():
			return {"error": "最新版の情報がありません"}
	return value

static func open_store(platform: String, store_url: String, base: String,
		slug: String, opener: Callable) -> int:
	var web: String = base.trim_suffix("/") + "/apps/" + slug.uri_encode()
	if platform == "Windows" and store_url == web:
		return int(opener.call(store_url))
	if platform == "Android" and store_url == "astore://app/" + slug.uri_encode():
		var result: int = int(opener.call(store_url))
		if result == OK:
			return result
		return int(opener.call(base.trim_suffix("/") + "/get-app"))
	return ERR_INVALID_PARAMETER
