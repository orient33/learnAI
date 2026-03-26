from __future__ import annotations

from dataclasses import dataclass

from fastapi import HTTPException


@dataclass(frozen=True)
class ApiError:
    code: str
    message: str
    status_code: int
    details: dict | None = None


def http_error(code: str, message: str, status_code: int, details: dict | None = None) -> HTTPException:
    payload: dict = {"error": {"code": code, "message": message}}
    if details:
        payload["error"]["details"] = details
    return HTTPException(status_code=status_code, detail=payload)


def stream_error(code: str, message: str) -> str:
    return f"[error][{code}] {message}"
