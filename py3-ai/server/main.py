import json
import os
from collections.abc import Iterable

import httpx
from fastapi import FastAPI, HTTPException

from .errors import http_error, stream_error
from openai import OpenAI
from pydantic import BaseModel, Field
from starlette.responses import StreamingResponse

from .rag_store import RagStore
from .rag_types import (
    CollectionsListResponse,
    CollectionsClearRequest,
    CollectionsClearResponse,
    IngestRequest,
    IngestResponse,
    QueryRequest,
    QueryResponse,
    SourceChunk,
)

APP_TITLE = "py3-ai chat server"

DEFAULT_MODEL = "xiaomi/mimo-v2-flash"
MAX_COMPLETION_TOKENS = 2048
REQUEST_TIMEOUT_SECONDS = 120.0

ENV_API_KEY = "MIFY1"
ENV_BASE_URL = "MIFY_URL"

RAG_PERSIST_DIR = os.environ.get("RAG_PERSIST_DIR", os.path.join(os.path.dirname(__file__), ".chroma"))
RAG_EMBED_MODEL = os.environ.get("RAG_EMBED_MODEL", "sentence-transformers/all-MiniLM-L6-v2")

app = FastAPI(title=APP_TITLE)

rag_store = RagStore(persist_dir=RAG_PERSIST_DIR, embed_model_name=RAG_EMBED_MODEL)


class ChatMessage(BaseModel):
    role: str = Field(..., description="system | user | assistant")
    content: str


class ChatRequest(BaseModel):
    messages: list[ChatMessage]
    model: str | None = Field(default=None, description="Override model name")
    temperature: float | None = Field(default=None)
    top_p: float | None = Field(default=None)


class ChatRagRequest(ChatRequest):
    collection: str = Field(default="default")
    top_k: int = Field(default=5, ge=1, le=20)


class VisionStreamRequest(BaseModel):
    messages: list[ChatMessage]
    image_base64: str
    image_mime: str | None = Field(default=None, description="image/jpeg | image/png")
    model: str | None = Field(default=None, description="Override model name")
    temperature: float | None = Field(default=None)
    top_p: float | None = Field(default=None)


class ChatResponse(BaseModel):
    content: str
    model: str


def _get_client() -> OpenAI:
    api_key = os.environ.get(ENV_API_KEY)
    base_url = os.environ.get(ENV_BASE_URL)

    if not api_key:
        raise RuntimeError(f"Missing env var: {ENV_API_KEY}")
    if not base_url:
        raise RuntimeError(f"Missing env var: {ENV_BASE_URL}")

    http_client = httpx.Client(timeout=httpx.Timeout(REQUEST_TIMEOUT_SECONDS))
    return OpenAI(api_key=api_key, base_url=base_url, http_client=http_client)


def _sse(data: object) -> str:
    return f"data: {json.dumps(data, ensure_ascii=False)}\n\n"


def _sse_event(event: str, data: str) -> str:
    safe_data = data.replace("\r", "").split("\n")
    lines = "".join([f"data: {line}\n" for line in safe_data])
    return f"event: {event}\n{lines}\n"


def _data_url_from_base64(image_base64: str, image_mime: str | None) -> tuple[str, str]:
    raw = image_base64.strip()

    # Allow passing a full data URL to simplify callers.
    if raw.startswith("data:"):
        return raw, image_mime or ""

    # Some clients may send only the base64 part; build a data URL.
    mime = image_mime or "image/jpeg"

    # Strip accidental prefixes like "data:image/jpeg;base64," if caller provided both.
    if "," in raw and raw.split(",", 1)[0].endswith(";base64"):
        raw = raw.split(",", 1)[1]

    return f"data:{mime};base64,{raw}", mime


@app.get("/health")
def health() -> dict:
    return {"ok": True}


@app.post("/chat", response_model=ChatResponse)
def chat(req: ChatRequest) -> ChatResponse:
    try:
        client = _get_client()
    except RuntimeError as e:
        raise http_error("CONFIG_MISSING", str(e), 500)

    model = req.model or DEFAULT_MODEL

    try:
        completion = client.chat.completions.create(
            model=model,
            messages=[m.model_dump() for m in req.messages],
            max_completion_tokens=MAX_COMPLETION_TOKENS,
            temperature=req.temperature,
            top_p=req.top_p,
        )
    except httpx.TimeoutException:
        raise http_error("UPSTREAM_TIMEOUT", "upstream timeout", 504)
    except Exception as e:
        raise http_error("UPSTREAM_ERROR", f"Upstream error: {e}", 502)

    content = ""
    if completion.choices and completion.choices[0].message:
        content = completion.choices[0].message.content or ""

    return ChatResponse(content=content, model=model)


@app.post("/chat/stream")
def chat_stream(req: ChatRequest) -> StreamingResponse:
    try:
        client = _get_client()
    except RuntimeError as e:
        raise http_error("CONFIG_MISSING", str(e), 500)

    model = req.model or DEFAULT_MODEL

    def _gen() -> Iterable[str]:
        try:
            stream = client.chat.completions.create(
                model=model,
                messages=[m.model_dump() for m in req.messages],
                max_completion_tokens=MAX_COMPLETION_TOKENS,
                temperature=req.temperature,
                top_p=req.top_p,
                stream=True,
            )
        except Exception as e:
            yield _sse({"type": "error", "message": f"Upstream error: {e}"})
            yield _sse({"type": "done"})
            return

        for chunk in stream:
            delta = chunk.choices[0].delta if chunk.choices else None
            content = delta.content if delta else None
            if content:
                yield _sse({"type": "delta", "content": content})

        yield _sse({"type": "done"})

    return StreamingResponse(
        _gen(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "X-Accel-Buffering": "no",
        },
    )


@app.post("/chat/stream/v2")
def chat_stream_v2(req: ChatRequest) -> StreamingResponse:
    try:
        client = _get_client()
    except RuntimeError as e:
        raise http_error("CONFIG_MISSING", str(e), 500)

    model = req.model or DEFAULT_MODEL

    def _gen() -> Iterable[str]:
        try:
            stream = client.chat.completions.create(
                model=model,
                messages=[m.model_dump() for m in req.messages],
                max_completion_tokens=MAX_COMPLETION_TOKENS,
                temperature=req.temperature,
                top_p=req.top_p,
                stream=True,
            )
        except Exception as e:
            yield _sse_event("error", f"Upstream error: {e}")
            yield _sse_event("done", "")
            return

        for chunk in stream:
            delta = chunk.choices[0].delta if chunk.choices else None
            content = delta.content if delta else None
            if content:
                yield _sse_event("delta", content)

        yield _sse_event("done", "")

    return StreamingResponse(
        _gen(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "X-Accel-Buffering": "no",
        },
    )


@app.post("/chat/stream/v3")
def chat_stream_v3(req: ChatRequest) -> StreamingResponse:
    try:
        client = _get_client()
    except RuntimeError as e:
        raise http_error("CONFIG_MISSING", str(e), 500)

    model = req.model or DEFAULT_MODEL

    def _gen() -> Iterable[str]:
        try:
            stream = client.chat.completions.create(
                model=model,
                messages=[m.model_dump() for m in req.messages],
                max_completion_tokens=MAX_COMPLETION_TOKENS,
                temperature=req.temperature,
                top_p=req.top_p,
                stream=True,
            )
        except httpx.TimeoutException:
            yield stream_error("UPSTREAM_TIMEOUT", "upstream timeout")
            return
        except Exception:
            # v3 is plain text; keep errors plain text too.
            yield stream_error("UPSTREAM_ERROR", "upstream error")
            return

        for chunk in stream:
            delta = chunk.choices[0].delta if chunk.choices else None
            content = delta.content if delta else None
            if content:
                yield content

    return StreamingResponse(
        _gen(),
        media_type="text/plain; charset=utf-8",
        headers={
            "Cache-Control": "no-cache",
            "X-Accel-Buffering": "no",
        },
    )


@app.get("/collections", response_model=CollectionsListResponse)
def collections_list() -> CollectionsListResponse:
    try:
        return CollectionsListResponse(collections=rag_store.list_collections())
    except Exception as e:
        raise http_error("VECTOR_STORE_ERROR", f"vector store error: {e}", 500)


@app.post("/collections/clear", response_model=CollectionsClearResponse)
def collections_clear(req: CollectionsClearRequest) -> CollectionsClearResponse:
    try:
        deleted = rag_store.clear_collection(req.collection)
    except Exception as e:
        raise http_error("VECTOR_STORE_ERROR", f"vector store error: {e}", 500)

    return CollectionsClearResponse(collection=req.collection, deleted=deleted)


@app.post("/ingest", response_model=IngestResponse)
def ingest(req: IngestRequest) -> IngestResponse:
    chunks_added = 0
    try:
        for item in req.items:
            chunks_added += rag_store.ingest(
                collection=req.collection,
                source_id=item.source_id,
                content=item.content,
                chunk_size=req.chunk_size,
                chunk_overlap=req.chunk_overlap,
            )
    except Exception as e:
        raise http_error("VECTOR_STORE_ERROR", f"vector store error: {e}", 500)

    return IngestResponse(collection=req.collection, chunks_added=chunks_added)


@app.post("/query", response_model=QueryResponse)
def query(req: QueryRequest) -> QueryResponse:
    try:
        client = _get_client()
    except RuntimeError as e:
        raise http_error("CONFIG_MISSING", str(e), 500)

    model = req.model or DEFAULT_MODEL

    try:
        sources_raw = rag_store.query(collection=req.collection, query=req.query, top_k=req.top_k)
    except Exception as e:
        raise http_error("VECTOR_STORE_ERROR", f"vector store error: {e}", 500)
    sources = [SourceChunk(**s) for s in sources_raw]

    context = "\n\n".join(
        [
            f"[source {i + 1}] ({s.source_id}#{s.chunk_id})\n{s.content}"
            for i, s in enumerate(sources)
        ]
    )

    if sources:
        system_content = (
            "You are a helpful assistant. Answer using ONLY the provided sources when possible. "
            "If the sources are insufficient, say you don't know.\n\n"
            "SOURCES:\n" + context
        )
    else:
        # Fallback: allow general answering when the knowledge base has no hits.
        system_content = "You are a helpful assistant."

    messages = [
        {
            "role": "system",
            "content": system_content,
        },
        {"role": "user", "content": req.query},
    ]

    preview = [
        {"role": m["role"], "content_preview": (m["content"][:300] + "…") if len(m["content"]) > 300 else m["content"]}
        for m in messages
    ]
    print("[debug][rag][query] messages=", preview)

    try:
        completion = client.chat.completions.create(
            model=model,
            messages=messages,
            max_completion_tokens=MAX_COMPLETION_TOKENS,
            temperature=req.temperature,
            top_p=req.top_p,
        )
    except httpx.TimeoutException:
        raise http_error("UPSTREAM_TIMEOUT", "upstream timeout", 504)
    except Exception as e:
        raise http_error("UPSTREAM_ERROR", f"Upstream error: {e}", 502)

    answer = ""
    if completion.choices and completion.choices[0].message:
        answer = completion.choices[0].message.content or ""

    return QueryResponse(answer=answer, model=model, sources=sources)


@app.post("/chat/stream/v3_vision")
def chat_stream_v3_vision(req: VisionStreamRequest) -> StreamingResponse:
    try:
        client = _get_client()
    except RuntimeError as e:
        raise http_error("CONFIG_MISSING", str(e), 500)

    model = req.model or "xiaomi/mimo-v2-omni"

    try:
        image_url, mime = _data_url_from_base64(req.image_base64, req.image_mime)
    except Exception:
        return StreamingResponse(
            iter([stream_error("BAD_REQUEST", "invalid image_base64")]),
            media_type="text/plain; charset=utf-8",
            headers={
                "Cache-Control": "no-cache",
                "X-Accel-Buffering": "no",
            },
        )

    def _gen() -> Iterable[str]:
        try:
            stream = client.chat.completions.create(
                model=model,
                messages=[
                    {
                        "role": "user",
                        "content": [
                            {"type": "text", "text": req.messages[-1].content if req.messages else ""},
                            {"type": "image_url", "image_url": {"url": image_url}},
                        ],
                    }
                ],
                max_completion_tokens=MAX_COMPLETION_TOKENS,
                temperature=req.temperature,
                top_p=req.top_p,
                stream=True,
            )
        except httpx.TimeoutException:
            yield stream_error("UPSTREAM_TIMEOUT", "upstream timeout")
            return
        except Exception:
            yield stream_error("UPSTREAM_ERROR", "upstream error")
            return

        for chunk in stream:
            delta = chunk.choices[0].delta if chunk.choices else None
            content = delta.content if delta else None
            if content:
                yield content

        trailer = {
            "model": model,
            "image": {
                "mime": mime or req.image_mime,
            },
        }
        yield "\n\n[[VISION_JSON]]\n"
        yield json.dumps(trailer, ensure_ascii=False)
        yield "\n[[/VISION_JSON]]\n"

    return StreamingResponse(
        _gen(),
        media_type="text/plain; charset=utf-8",
        headers={
            "Cache-Control": "no-cache",
            "X-Accel-Buffering": "no",
        },
    )


@app.post("/chat/stream/v3_rag")
def chat_stream_v3_rag(req: ChatRagRequest) -> StreamingResponse:
    try:
        client = _get_client()
    except RuntimeError as e:
        raise http_error("CONFIG_MISSING", str(e), 500)

    model = req.model or DEFAULT_MODEL

    try:
        sources_raw = rag_store.query(collection=req.collection, query=req.messages[-1].content, top_k=req.top_k)
    except Exception:
        # v3 is plain text; keep errors plain text too.
        return StreamingResponse(
            iter([stream_error("VECTOR_STORE_ERROR", "vector store error")]),
            media_type="text/plain; charset=utf-8",
            headers={
                "Cache-Control": "no-cache",
                "X-Accel-Buffering": "no",
            },
        )
    sources = [SourceChunk(**s) for s in sources_raw]

    context = "\n\n".join(
        [
            f"[source {i + 1}] ({s.source_id}#{s.chunk_id})\n{s.content}"
            for i, s in enumerate(sources)
        ]
    )

    if sources:
        system_content = (
            "You are a helpful assistant. Answer using ONLY the provided sources when possible. "
            "If the sources are insufficient, say you don't know.\n\n"
            "SOURCES:\n" + context
        )
    else:
        # Fallback: allow general answering when the knowledge base has no hits.
        system_content = "You are a helpful assistant."

    system = {
        "role": "system",
        "content": system_content,
    }

    preview = [
        {"role": system["role"], "content_preview": (system["content"][:300] + "…") if len(system["content"]) > 300 else system["content"]}
    ] + [
        {"role": m.role, "content_preview": (m.content[:300] + "…") if len(m.content) > 300 else m.content}
        for m in req.messages
    ]
    print("[debug][rag][v3_rag] messages=", preview)

    def _gen() -> Iterable[str]:
        try:
            stream = client.chat.completions.create(
                model=model,
                messages=[system] + [m.model_dump() for m in req.messages],
                max_completion_tokens=MAX_COMPLETION_TOKENS,
                temperature=req.temperature,
                top_p=req.top_p,
                stream=True,
            )
        except httpx.TimeoutException:
            yield stream_error("UPSTREAM_TIMEOUT", "upstream timeout")
            return
        except Exception:
            yield stream_error("UPSTREAM_ERROR", "upstream error")
            return

        for chunk in stream:
            delta = chunk.choices[0].delta if chunk.choices else None
            content = delta.content if delta else None
            if content:
                yield content

        trailer = {
            "sources": [s.model_dump() for s in sources],
        }
        yield "\n\n[[SOURCES_JSON]]\n"
        yield json.dumps(trailer, ensure_ascii=False)
        yield "\n[[/SOURCES_JSON]]\n"

    return StreamingResponse(
        _gen(),
        media_type="text/plain; charset=utf-8",
        headers={
            "Cache-Control": "no-cache",
            "X-Accel-Buffering": "no",
        },
    )
