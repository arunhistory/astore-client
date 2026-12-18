extends RefCounted
## 直前のエラーと直後の at: 行だけを抽出する。一般ログを送らない。

static func stack_from_log(log_text: String) -> String:
	var groups: Array[String] = []
	var current: Array[String] = []
	for line in log_text.split("\n"):
		var clean: String = line.trim_suffix("\r")
		if clean.begins_with("ERROR:") or clean.begins_with("SCRIPT ERROR:"):
			if not current.is_empty():
				groups.append("\n".join(current))
			current = [clean]
		elif not current.is_empty() and clean.strip_edges().begins_with("at:"):
			current.append(clean)
		elif not current.is_empty():
			groups.append("\n".join(current))
			current = []
	if not current.is_empty():
		groups.append("\n".join(current))
	while groups.size() > 20:
		groups.pop_front()
	return redact("\n".join(groups)).left(20000)


static func redact(value: String) -> String:
	var result := value
	var replacements := [
		["(?i)([a-z]:[/\\\\]users[/\\\\])[^/\\\\\\r\\n]+([/\\\\])", "$1［省略］$2"],
		["(/storage/emulated/[0-9]+/)[^\\r\\n]*", "$1［省略］"],
		["\\?[^\\s\"<>']+", "［省略］"],
		["[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+", "［省略］"],
		["[0-9]{7,}", "［省略］"],
	]
	for pair in replacements:
		var regex := RegEx.new()
		if regex.compile(pair[0]) != OK:
			return ""
		result = regex.sub(result, pair[1], true)
	return result
