import os

import pytest


def test_chat_missing_env_returns_structured_error() -> None:
    os.environ.pop("MIFY1", None)
    os.environ.pop("MIFY_URL", None)

    from server.main import chat, ChatRequest, ChatMessage  # noqa: E402

    req = ChatRequest(messages=[ChatMessage(role="user", content="hi")])

    with pytest.raises(Exception) as ei:
        chat(req)

    e = ei.value
    assert getattr(e, "status_code", None) == 500
    detail = getattr(e, "detail", None)
    assert isinstance(detail, dict)
    assert detail["error"]["code"] == "CONFIG_MISSING"
