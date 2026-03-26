from __future__ import annotations

from server.rag_store import RagStore


class _FakeCollection:
    def __init__(self, ids: list[str]):
        self._ids = ids
        self.deleted: list[str] = []

    def get(self, include: list[str]):  # noqa: ANN001
        assert include == ["documents"]
        return {"ids": list(self._ids)}

    def delete(self, ids: list[str]):  # noqa: ANN001
        self.deleted.extend(ids)


class _FakeClientObjs:
    def __init__(self, names: list[str]):
        self._names = names

    def list_collections(self):  # noqa: ANN001
        class _C:
            def __init__(self, name: str):
                self.name = name

        return [_C(n) for n in self._names]


class _FakeClientNames:
    def __init__(self, names: list[str]):
        self._names = names

    def list_collections(self):  # noqa: ANN001
        return list(self._names)


class _TestRagStore(RagStore):
    def __init__(self, client, col: _FakeCollection):  # noqa: ANN001
        object.__setattr__(self, "persist_dir", "/tmp")
        object.__setattr__(self, "embed_model_name", "fake")
        self._fake_client = client
        self._fake_col = col

    def _client(self):  # type: ignore[override]
        return self._fake_client

    def _collection(self, name: str):  # type: ignore[override]
        return self._fake_col


def test_list_collections_objects() -> None:
    store = _TestRagStore(_FakeClientObjs(["default", "work"]), col=_FakeCollection(ids=[]))
    assert store.list_collections() == ["default", "work"]


def test_list_collections_names() -> None:
    store = _TestRagStore(_FakeClientNames(["default", "work"]), col=_FakeCollection(ids=[]))
    assert store.list_collections() == ["default", "work"]


def test_clear_collection_deletes_all_ids() -> None:
    col = _FakeCollection(ids=["1", "2", "3"])
    store = _TestRagStore(_FakeClientNames(["default"]), col=col)

    deleted = store.clear_collection("default")

    assert deleted == 3
    assert col.deleted == ["1", "2", "3"]
