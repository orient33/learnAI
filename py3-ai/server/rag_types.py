from __future__ import annotations

from pydantic import BaseModel, Field


class IngestItem(BaseModel):
    source_id: str = Field(..., description="Unique id for this source (e.g. filename or URI)")
    content: str
    content_type: str = Field(default="text/plain", description="text/plain | text/markdown")


class IngestRequest(BaseModel):
    items: list[IngestItem]
    collection: str = Field(default="default")
    chunk_size: int = Field(default=900, ge=200, le=3000)
    chunk_overlap: int = Field(default=150, ge=0, le=1000)


class IngestResponse(BaseModel):
    collection: str
    chunks_added: int


class CollectionsListResponse(BaseModel):
    collections: list[str]


class CollectionsClearRequest(BaseModel):
    collection: str


class CollectionsClearResponse(BaseModel):
    collection: str
    deleted: int


class SourceChunk(BaseModel):
    source_id: str
    chunk_id: str
    score: float
    content: str


class QueryRequest(BaseModel):
    query: str
    collection: str = Field(default="default")
    top_k: int = Field(default=5, ge=1, le=20)
    model: str | None = None
    temperature: float | None = None
    top_p: float | None = None


class QueryResponse(BaseModel):
    answer: str
    model: str
    sources: list[SourceChunk]
