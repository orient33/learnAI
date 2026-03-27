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
            return _Resp("ok")

    class _Chat:
        def __init__(self):
            self.completions = _ChatCompletions()

    class _Client:
        def __init__(self):
            self.chat = _Chat()

    import server.main as main

    monkeypatch.setattr(main, "_get_client", lambda: _Client())


def test_smoke_collections_ingest_query_clear_query(monkeypatch, tmp_path) -> None:
    # Isolate chroma persistence per test
    os.environ["CHROMA_DIR"] = str(tmp_path / "chroma")

    _install_fake_client(monkeypatch)

    from server.main import app

    c = TestClient(app)

    # list collections (should work even if empty)
    r = c.get("/collections")
    assert r.status_code == 200

    # ingest
    r = c.post(
        "/ingest",
        json={
            "collection": "default",
            "chunk_size": 200,
            "chunk_overlap": 0,
            "items": [
                {
                    "source_id": "demo.md",
                    "content_type": "text/markdown",
                    "content": "# Title\n\nHello RAG.",
                }
            ],
        },
    )
    assert r.status_code == 200
    assert r.json()["chunks_added"] >= 1

    # query
    r = c.post(
        "/query",
        json={
            "collection": "default",
            "query": "What is the title?",
            "top_k": 3,
        },
    )
    assert r.status_code == 200
    data = r.json()
    assert data["answer"] == "ok"
    assert len(data["sources"]) >= 1

    # clear
    r = c.post("/collections/clear", json={"collection": "default"})
    assert r.status_code == 200
    assert r.json()["deleted"] >= 1

    # query again (should return empty sources; still returns an answer via fallback)
    r = c.post(
        "/query",
        json={
            "collection": "default",
            "query": "What is the title?",
            "top_k": 3,
        },
    )
    assert r.status_code == 200
    data = r.json()
    assert data["answer"] == "ok"
    assert data["sources"] == []
