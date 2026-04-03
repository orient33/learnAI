import json


def test_export_shape_and_labels():
    with open("androidApp/app/src/main/assets/notification_model.json", "r", encoding="utf-8") as f:
        o = json.load(f)

    assert o["labels"] == ["新闻", "广告", "社交", "系统", "其他"]
    assert o["num_buckets"] == 2048
    assert o["char_ngrams"] == [2, 3]

    weights = o["weights"]
    assert len(weights) == 5
    assert all(len(row) == 2048 for row in weights)

    bias = o["bias"]
    assert len(bias) == 5
