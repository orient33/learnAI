import argparse
import base64
import mimetypes
import os

import httpx
from openai import OpenAI

REQUEST_TIMEOUT_SECONDS = 120.0

ENV_API_KEY = "MIFY1"
ENV_BASE_URL = "MIFY_URL"

DEFAULT_MODEL = "xiaomi/mimo-v2-omni"

# 验证 mimo-v2-omni 模型的视觉输入功能是否正常工作。(即图片理解) 验证支持的。
def _data_url_for_image(path: str) -> tuple[str, str]:
    mime, _ = mimetypes.guess_type(path)
    if not mime:
        # Fallback; most of our smoke images are jpg.
        mime = "image/jpeg"

    with open(path, "rb") as f:
        b64 = base64.b64encode(f.read()).decode("ascii")

    return f"data:{mime};base64,{b64}", mime


def main() -> int:
    parser = argparse.ArgumentParser(description="Smoke-test vision streaming via OpenAI SDK")
    parser.add_argument("--image", required=True, help="Path to an image (jpg/png)")
    parser.add_argument("--model", default=DEFAULT_MODEL)
    parser.add_argument(
        "--prompt",
        default=(
            "Describe this image in one sentence. "
            "Then list 3 distinct objects you see as bullet points."
        ),
    )

    args = parser.parse_args()

    api_key = os.environ.get(ENV_API_KEY)
    base_url = os.environ.get(ENV_BASE_URL)

    if not api_key:
        raise RuntimeError(f"Missing env var: {ENV_API_KEY}")
    if not base_url:
        raise RuntimeError(f"Missing env var: {ENV_BASE_URL}")

    image_url, mime = _data_url_for_image(args.image)

    http_client = httpx.Client(timeout=httpx.Timeout(REQUEST_TIMEOUT_SECONDS))
    client = OpenAI(api_key=api_key, base_url=base_url, http_client=http_client)

    # OpenAI-style multimodal message format.
    messages = [
        {
            "role": "user",
            "content": [
                {"type": "text", "text": args.prompt},
                {"type": "image_url", "image_url": {"url": image_url}},
            ],
        }
    ]

    print(f"model={args.model}")
    print(f"image={args.image} ({mime})")
    print("--- stream start ---")

    stream = client.chat.completions.create(
        model=args.model,
        messages=messages,
        stream=True,
    )

    for chunk in stream:
        delta = chunk.choices[0].delta if chunk.choices else None
        text = delta.content if delta else None
        if text:
            print(text, end="", flush=True)

    print("\n--- stream end ---")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
