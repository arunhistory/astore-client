extends Node

# 30日王国の起動場面に追加する例。ゲーム本体には変更を加えない。
func _ready() -> void:
	AStore.update_checked.connect(_on_update_checked)
	AStore.check_update()

func _on_update_checked(result: Dictionary) -> void:
	if result.has("error") or result.has("skipped"):
		return
	AStore.show_update_dialog(result)
