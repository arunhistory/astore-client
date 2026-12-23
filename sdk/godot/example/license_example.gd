extends Control

# 15 §8.2：「ライセンスを確かめる」ボタンと結果の表示（30日王国本体には入れない）。
@onready var client: PenaceServicesClient = $Client
@onready var label: Label = $Result

func _ready() -> void:
	client.license_result.connect(func(result: Dictionary) -> void: label.text = JSON.stringify(result))
	$Check.pressed.connect(client.get_license)
