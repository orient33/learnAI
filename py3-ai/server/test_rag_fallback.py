from __future__ import annotations

import os

from fastapi.testclient import TestClient


def _install_fake_client(monkeypatch) -> None:  # noqa: ANN001
    class _Msg:
        def __init__(self, content: str):
            self.content = content

    class _Choice:
        def __init__(self, content: str):
            self.message = _Msg(content)

    class _Resp:
        def __init__(self, content: str):
            self.choices = [_Choice(content)]

    class _ChatCompletions:
        def create(self, **kwargs):  # noqa: ANN003
            return _Resp("fallback-ok")

    class _Chat:
        def __init__(self):
            self.completions = _ChatCompletions()

    class _Client:
        def __init__(self):
            self.chat = _Chat()

    import server.main as main

    monkeypatch.setattr(main, "_get_client", lambda: _Client())


def test_query_falls_back_when_no_sources(monkeypatch, tmp_path) -> None:
    os.environ["CHROMA_DIR"] = str(tmp_path / "chroma")
    _install_fake_client(monkeypatch)

    from server.main import app

    c = TestClient(app)

    r = c.post(
        "/query",
        json={
            "collection": "default",
            "query": "ping",
            "top_k": 3,
        },
    )
    assert r.status_code == 200
    data = r.json()
    assert data["answer"] == "fallback-ok"
    assert data["sources"] == []
