@tool
extends EditorPlugin

# 15 §8.2：Android の書き出しに PenaceServices の AAR を加える。
var export_plugin: AndroidExportPlugin

func _enter_tree() -> void:
	export_plugin = AndroidExportPlugin.new()
	add_export_plugin(export_plugin)

func _exit_tree() -> void:
	remove_export_plugin(export_plugin)
	export_plugin = null

class AndroidExportPlugin extends EditorExportPlugin:
	func _supports_platform(platform: EditorExportPlatform) -> bool:
		return platform is EditorExportPlatformAndroid

	func _get_android_libraries(platform: EditorExportPlatform, debug: bool) -> PackedStringArray:
		return PackedStringArray(["penace_services/bin/penace-services-release.aar"])

	func _get_android_dependencies(platform: EditorExportPlatform, debug: bool) -> PackedStringArray:
		return PackedStringArray(["org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0", "org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3", "com.squareup.okhttp3:okhttp:4.12.0"])

	func _get_name() -> String:
		return "PenaceServices"
