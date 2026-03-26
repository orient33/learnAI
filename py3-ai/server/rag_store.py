from __future__ import annotations

import os
import re
import uuid
from dataclasses import dataclass

import chromadb
from chromadb.config import Settings
from sentence_transformers import SentenceTransformer


def split_text(text: str, *, chunk_size: int, chunk_overlap: int) -> list[str]:
    if chunk_size <= 0:
        return []

    clean = re.sub(r"\r\n?", "\n", text).strip()
    if not clean:
        return []

    step = max(1, chunk_size - max(0, chunk_overlap))
    chunks: list[str] = []
    for start in range(0, len(clean), step):
        end = min(len(clean), start + chunk_size)
        chunk = clean[start:end].strip()
        if chunk:
            chunks.append(chunk)
        if end >= len(clean):
            break
    return chunks


@dataclass(frozen=True)
class RagStore:
    persist_dir: str
    embed_model_name: str = "sentence-transformers/all-MiniLM-L6-v2"

    def __post_init__(self) -> None:
        os.makedirs(self.persist_dir, exist_ok=True)

    def _client(self) -> chromadb.PersistentClient:
        return chromadb.PersistentClient(
            path=self.persist_dir,
            settings=Settings(anonymized_telemetry=False),
        )

    def _embedder(self) -> SentenceTransformer:
        # SentenceTransformer caches models under ~/.cache by default
        return SentenceTransformer(self.embed_model_name)

    def _collection(self, name: str):
        return self._client().get_or_create_collection(name=name)

    def list_collections(self) -> list[str]:
        client = self._client()
        cols = client.list_collections()

        # Chroma behavior differs across versions:
        # - v0.6.0: returns list[str] (names)
        # - older: returns list[Collection] with .name
        if not cols:
            return []

        first = cols[0]
        if isinstance(first, str):
            return list(cols)

        return [c.name for c in cols]

    def clear_collection(self, name: str) -> int:
        col = self._collection(name)

        # Chroma v0.6.0 does not accept "ids" in include for get(); ids are always present.
        res = col.get(include=["documents"])
        ids = res.get("ids") or []
        if ids:
            col.delete(ids=ids)
        return len(ids)

    def ingest(
        self,
        *,
        collection: str,
        source_id: str,
        content: str,
        chunk_size: int,
        chunk_overlap: int,
    ) -> int:
        col = self._collection(collection)

        # Dedup/overwrite: remove previous chunks for the same source_id.
        existing = col.get(where={"source_id": source_id}, include=["documents"])
        existing_ids = existing.get("ids") or []
        if existing_ids:
            col.delete(ids=existing_ids)

        chunks = split_text(content, chunk_size=chunk_size, chunk_overlap=chunk_overlap)
        if not chunks:
            return 0

        embedder = self._embedder()
        embeddings = embedder.encode(chunks, normalize_embeddings=True).tolist()

        ids: list[str] = []
        metadatas: list[dict] = []
        for i in range(len(chunks)):
            chunk_uuid = uuid.uuid4().hex
            ids.append(f"{source_id}::{i}::{chunk_uuid}")
            metadatas.append(
                {
                    "source_id": source_id,
                    "chunk_index": i,
                }
            )

        col.add(
            ids=ids,
            documents=chunks,
            embeddings=embeddings,
            metadatas=metadatas,
        )
        return len(chunks)

    def query(
        self,
        *,
        collection: str,
        query: str,
        top_k: int,
    ) -> list[dict]:
        col = self._collection(collection)

        embedder = self._embedder()
        q = embedder.encode([query], normalize_embeddings=True).tolist()

        res = col.query(
            query_embeddings=q,
            n_results=top_k,
            include=["documents", "metadatas", "distances"],
        )

        docs = res.get("documents") or [[]]
        metas = res.get("metadatas") or [[]]
        dists = res.get("distances") or [[]]

        out: list[dict] = []
        for i in range(min(top_k, len(docs[0]))):
            doc = docs[0][i]
            meta = metas[0][i] if i < len(metas[0]) else {}
            dist = float(dists[0][i]) if i < len(dists[0]) else 0.0

            out.append(
                {
                    "source_id": str(meta.get("source_id", "")),
                    "chunk_id": str(meta.get("chunk_index", i)),
                    "score": 1.0 / (1.0 + dist),
                    "content": str(doc or ""),
                }
            )

        return out
