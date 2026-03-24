import json
import os
from collections.abc import Iterable

import httpx
from fastapi import FastAPI, HTTPException
from openai import OpenAI
from pydantic import BaseModel, Field
from starlette.responses import StreamingResponse

APP_TITLE = "py3-ai chat server"

DEFAULT_MODEL = "xiaomi/mimo-v2-flash"
MAX_COMPLETION_TOKENS = 2048
REQUEST_TIMEOUT_SECONDS = 120.0

ENV_API_KEY = "MIFY1"
ENV_BASE_URL = "MIFY_URL"

app = FastAPI(title=APP_TITLE)


class ChatMessage(BaseModel):
    role: str = Field(..., description="system | user | assistant")
    content: str


class ChatRequest(BaseModel):
    messages: list[ChatMessage]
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


@app.get("/health")
def health() -> dict:
    return {"ok": True}


@app.post("/chat", response_model=ChatResponse)
def chat(req: ChatRequest) -> ChatResponse:
    try:
        client = _get_client()
    except RuntimeError as e:
        raise HTTPException(status_code=500, detail=str(e))

    model = req.model or DEFAULT_MODEL

    try:
        completion = client.chat.completions.create(
            model=model,
            messages=[m.model_dump() for m in req.messages],
            max_completion_tokens=MAX_COMPLETION_TOKENS,
            temperature=req.temperature,
            top_p=req.top_p,
        )
    except Exception as e:
        raise HTTPException(status_code=502, detail=f"Upstream error: {e}")

    content = ""
    if completion.choices and completion.choices[0].message:
        content = completion.choices[0].message.content or ""

    return ChatResponse(content=content, model=model)


@app.post("/chat/stream")
def chat_stream(req: ChatRequest) -> StreamingResponse:
    try:
        client = _get_client()
    except RuntimeError as e:
        raise HTTPException(status_code=500, detail=str(e))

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
        raise HTTPException(status_code=500, detail=str(e))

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
        raise HTTPException(status_code=500, detail=str(e))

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
        except Exception:
            # v3 is plain text; keep errors plain text too.
            yield "[error] upstream error"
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
