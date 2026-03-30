# py3-ai server

Minimal FastAPI chat proxy for mobile clients.

## Env

- `MIFY1`: API key
- `MIFY_URL`: base url

## Install

```bash
cd ~/learnAI/py3-ai
python -m venv venv
. venv/bin/activate
pip install -r requirements.txt
```

## Run

```bash
cd ~/learnAI/py3-ai
. venv/bin/activate
uvicorn server.main:app --host 0.0.0.0 --port 8000 --reload
```

## Smoke test

```bash
curl -sS http://127.0.0.1:8000/health
```

### Non-stream

```bash
curl -sS http://127.0.0.1:8000/chat \
  -H 'Content-Type: application/json' \
  -d '{
    "messages": [
      {"role": "user", "content": "介绍下自己"}
    ]
  }'
```

### Stream (SSE) v1

Each event is a JSON payload.

```bash
curl -N http://127.0.0.1:8000/chat/stream \
  -H 'Content-Type: application/json' \
  -d '{
    "messages": [
      {"role": "user", "content": "介绍下自己"}
    ]
  }'
```

### Stream (SSE) v2 (frontend-friendly)

- Uses SSE `event:` for routing: `delta | done | error`
- Uses SSE `data:` as plain text (no JSON)

```bash
curl -N http://127.0.0.1:8000/chat/stream/v2 \
  -H 'Content-Type: application/json' \
  -d '{
    "messages": [
      {"role": "user", "content": "介绍下自己"}
    ]
  }'
```

### Stream v3 (plain text, no SSE)

- Response is `text/plain` and streams raw text chunks.
- Client just reads the response body as it arrives (no framing).

```bash
curl -N http://127.0.0.1:8000/chat/stream/v3 \
  -H 'Content-Type: application/json' \
  -d '{
    "messages": [
      {"role": "user", "content": "介绍下自己"}
    ]
  }'
```

## Errors

### JSON endpoints

JSON endpoints (e.g. `/chat`, `/query`, `/ingest`, `/collections`) return structured errors:

```json
{
  "error": {
    "code": "CONFIG_MISSING",
    "message": "Missing env var: MIFY1",
    "details": {
      "...": "..."
    }
  }
}
```

Common codes:

- `CONFIG_MISSING` (500): missing required env vars
- `UPSTREAM_ERROR` (502): LLM provider call failed
- `UPSTREAM_TIMEOUT` (504): LLM provider timed out
- `VECTOR_STORE_ERROR` (500): Chroma/embedding errors

### Plain-text streaming (v3 / v3_rag / v3_vision)

Streaming endpoints keep plain text. Errors use a fixed prefix:

```
[error][CODE] message
```

## Vision stream (v3_vision)

`POST /chat/stream/v3_vision`

- Request is JSON: last user message text + an image in base64.
- Response streams raw text chunks (`text/plain`).
- When the stream ends, a trailer block is appended:

```
\n\n[[VISION_JSON]]\n
{...json...}
\n[[/VISION_JSON]]\n
```

### Example

```bash
# Create base64 (no line wraps)
B64=$(base64 -w 0 /path/to/image.jpg)

curl -N http://127.0.0.1:8000/chat/stream/v3_vision \
  -H 'Content-Type: application/json' \
  -d '{
    "messages": [{"role": "user", "content": "Describe this image."}],
    "image_base64": "'"$B64"'",
    "image_mime": "image/jpeg",
    "model": "xiaomi/mimo-v2-omni"
  }'
```

Examples:

- `[error][UPSTREAM_TIMEOUT] upstream timeout`
- `[error][UPSTREAM_ERROR] upstream error`
- `[error][VECTOR_STORE_ERROR] vector store error`

## Tests

All tests live under `server/test_*.py` and can be run with:

```bash
cd ~/learnAI/py3-ai
. venv/bin/activate
python -m pytest
```

What each test file covers:

- `test_smoke_api.py`
  - End-to-end API smoke: `/collections -> /ingest -> /query -> /collections/clear -> /query`.
  - Uses `fastapi.testclient.TestClient`.
  - Monkeypatches the LLM client so tests do not require real `MIFY1/MIFY_URL` or network access.
  - Uses a per-test `CHROMA_DIR` under `tmp_path` to avoid polluting local data.

- `test_rag_store.py`
  - Unit tests for text chunking (`split_text`).

- `test_ingest_dedup.py`
  - Unit test for ingest overwrite/dedup: same `source_id` replaces previous chunks.

- `test_collections.py`
  - Unit tests for collection management helpers:
    - `list_collections()` (supports both Chroma return shapes)
    - `clear_collection()` deletes all ids

- `test_errors.py`
  - Verifies structured JSON error payload for missing env (`CONFIG_MISSING`).

### Stream v3_rag (plain text + trailing sources)

- Same as v3, but appends a *trailing* sources payload after the model stream ends.
- The trailer is delimited so clients that don't support sources can ignore it.

Request body: v3 fields + optional RAG params:

- `collection` (default: `default`)
- `top_k` (default: `5`)

Streaming format:

- Answer: raw plain text chunks.
- Trailer:

```
\n\n[[SOURCES_JSON]]\n
{"sources":[{"source_id":"...","chunk_id":"...","score":0.123,"content":"..."}]}
\n[[/SOURCES_JSON]]\n
```
