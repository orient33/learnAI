from __future__ import annotations

from server.rag_store import RagStore


class _FakeCollection:
    def __init__(self) -> None:
        self.deleted_ids: list[str] = []
        self.add_calls: int = 0
        self._get_ids: list[str] = ["a", "b"]

    def get(self, where: dict, include: list[str]):  # noqa: ANN001
        assert where == {"source_id": "demo"}
        assert include == ["documents"]
        return {"ids": list(self._get_ids)}

    def delete(self, ids: list[str]):  # noqa: ANN001
        self.deleted_ids.extend(ids)

    def add(self, **kwargs):  # noqa: ANN003
        self.add_calls += 1


class _TestRagStore(RagStore):
    def __init__(self, fake_col: _FakeCollection):
        object.__setattr__(self, "persist_dir", "/tmp")
        object.__setattr__(self, "embed_model_name", "fake")
        self._fake_col = fake_col

    def _collection(self, name: str):  # type: ignore[override]
        return self._fake_col

    def _embedder(self):  # type: ignore[override]
        class _Enc:
            def __init__(self, data):  # noqa: ANN001
                self._data = data

            def tolist(self):
                return self._data

        class _E:
            def encode(self, chunks, normalize_embeddings=True):  # noqa: ANN001
                return _Enc([[0.0] * 3 for _ in chunks])

        return _E()


def test_ingest_deletes_existing_source_chunks() -> None:
    col = _FakeCollection()
    store = _TestRagStore(col)

    added = store.ingest(
        collection="default",
        source_id="demo",
        content="hello world",
        chunk_size=5,
        chunk_overlap=0,
    )

    assert added > 0
    assert col.deleted_ids == ["a", "b"]
    assert col.add_calls == 1
