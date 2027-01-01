extends SceneTree

# 15 §11.2・20 §15.2・24 §16.2 の Godot の試験。godot --headless --path sdk/godot -s tests/services.gd
const Client = preload("res://addons/penace_services/penace_services_client.gd")
var failures := 0
var count := 0

func verify(ok: bool, label: String) -> void:
	count += 1
	if not ok:
		failures += 1
		push_error(label)

func _wait(client: Node, name: String) -> Dictionary:
	var got: Array = []
	var catch := func(result: Dictionary) -> void: got.append(result)
	client.connect(name, catch)
	for i in 300:
		await process_frame
		if not got.is_empty():
			break
	client.disconnect(name, catch)
	return got[0] if not got.is_empty() else {}

# 偽のランチャー：1 回ずつ受けて、本文を覚え、ストアの形で答える。
var server := TCPServer.new()
var seen: Array[String] = []

func _serve() -> void:
	while true:
		await process_frame
		if not server.is_connection_available():
			continue
		var peer := server.take_connection()
		var text := ""
		for i in 200:
			await process_frame
			peer.poll()
			if peer.get_available_bytes() > 0:
				text += peer.get_utf8_string(peer.get_available_bytes())
			if text.contains("\r\n\r\n"):
				var length := 0
				for line in text.split("\r\n"):
					if line.to_lower().begins_with("content-length:"):
						length = int(line.split(":")[1].strip_edges())
				if text.get_slice("\r\n\r\n", 1).to_utf8_buffer().size() >= length:
					break
		seen.append(text)
		var body := JSON.stringify({"code": 0, "json": {"lic": "free", "expires_at": 1797604800, "from_cache": false}, "resolution": null})
		peer.put_data(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: %d\r\nConnection: close\r\n\r\n%s" % [body.to_utf8_buffer().size(), body]).to_utf8_buffer())
		await process_frame
		peer.disconnect_from_host()

func _initialize() -> void:
	_run()

func _run() -> void:
	var client: Node = Client.new()
	root.add_child(client)
	await process_frame
	# Android 以外で 3 つの関数が {"code": "unsupported"} を出す。
	client.get_license()
	var a: Dictionary = await _wait(client, "license_result")
	client.get_account_token()
	var b: Dictionary = await _wait(client, "account_token_result")
	client.check_update()
	var c: Dictionary = await _wait(client, "update_result")
	verify(a == {"code": "unsupported"} and b == {"code": "unsupported"} and c == {"code": "unsupported"}, "G01 Android 以外は unsupported")
	# result の Dictionary の形。
	verify(Client.to_result(0, "{\"lic\":\"paid\",\"expires_at\":1,\"from_cache\":true}") == {"code": "ok", "lic": "paid", "expires_at": 1, "from_cache": true}, "G02 ok の形")
	verify(Client.to_result(6, "{\"retry_after_sec\":9}") == {"code": "rate_limited", "retry_after_sec": 9}, "G02 rate_limited の形")
	verify(Client.to_result(7, "{\"reason\":\"x\"}") == {"code": "failed", "reason": "x"}, "G02 failed の形")
	verify(Client.to_result(100, "{}")["code"] == "store_missing" and Client.to_result(4, "{}", "store")["resolution"] == "store", "G02 そのほかの形")
	# 例のシーンが読み込める。
	var scene := load("res://example/license_example.tscn") as PackedScene
	var instance: Node = scene.instantiate() if scene != null else null
	verify(instance != null and instance.get_node_or_null("Client") != null, "G03 例のシーン")
	if instance:
		instance.free()
	# purchase_result の信号（環境が無ければ unsupported）。
	client.purchase("gold")
	verify((await _wait(client, "purchase_result")) == {"code": "unsupported"}, "G04 purchase_result")
	client.subscribe("utamita.pro")
	verify((await _wait(client, "subscribe_result")) == {"code": "unsupported"}, "G05 subscribe_result")
	client.get_subscriptions()
	verify((await _wait(client, "subscriptions_result")) == {"code": "unsupported"}, "G06 subscriptions_result")
	# 環境変数が無ければ unsupported（Windows の形）。
	client.use_launcher("", "")
	client.get_license()
	verify((await _wait(client, "license_result")) == {"code": "unsupported"}, "G05 受け口が無ければ unsupported")
	# 環境変数があれば HTTP を呼ぶ（偽のサーバー）。spend は同じ request_id をそのまま送る。
	var port := 0
	for p in range(43100, 43200):
		if server.listen(p, "127.0.0.1") == OK:
			port = p
			break
	_serve()
	client.use_launcher("http://127.0.0.1:%d" % port, "launch-token-test")
	client.get_license()
	var http: Dictionary = await _wait(client, "license_result")
	verify(http.get("code") == "ok" and http.get("lic") == "free", "G06 HTTP で ok")
	verify(seen.size() == 1 and seen[0].begins_with("POST /services/v1/license") and seen[0].contains("Authorization: Penace launch-token-test"), "G06 券つきで呼ぶ")
	client.spend("coin", 5, "req-0001-same")
	await _wait(client, "spend_result")
	client.spend("coin", 5, "req-0001-same")
	await _wait(client, "spend_result")
	verify(seen.size() == 3 and seen[1].get_slice("\r\n\r\n", 1) == seen[2].get_slice("\r\n\r\n", 1) and seen[2].contains("\"request_id\":\"req-0001-same\""), "G07 spend の同じ request_id")
	# クラッシュの印：ERROR の行と at: の行を組にし、最後の 20 組まで。
	var log := "x\nERROR: a\n   at: f (res://a.gd:1)\nSCRIPT ERROR: b\n"
	for i in 30:
		log += "ERROR: n%d\n" % i
	var stack: String = Client.crash_stack(log)
	verify(stack.split("\n")[0] == "ERROR: n10" and stack.split("\n").size() == 20, "G08 クラッシュの印（最後の 20 組）")
	verify(Client.crash_stack("ERROR: a\n  at: f\n") == "ERROR: a\nat: f", "G08 at: の行を付ける")
	verify(FileAccess.file_exists(Client.CRASH_MARK), "G08 起動中の印がある")
	client.notification(Node.NOTIFICATION_WM_CLOSE_REQUEST)
	verify(not FileAccess.file_exists(Client.CRASH_MARK), "G08 終わると印が消える")
	server.stop()
	print("services: %d/%d" % [count - failures, count])
	quit(1 if failures > 0 else 0)
