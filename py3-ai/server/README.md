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
