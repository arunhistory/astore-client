@tool
extends EditorPlugin

func _enter_tree() -> void:
	if not ProjectSettings.has_setting("astore/app_slug"):
		ProjectSettings.set_setting("astore/app_slug", "")
	if not ProjectSettings.has_setting("astore/base_url"):
		ProjectSettings.set_setting("astore/base_url", "https://153.115.12.103")
	if not ProjectSettings.has_setting("astore/version_code"):
		ProjectSettings.set_setting("astore/version_code", 1)
	add_autoload_singleton("AStore", "res://addons/astore_sdk/astore.gd")
	ProjectSettings.save()

func _exit_tree() -> void:
	remove_autoload_singleton("AStore")
