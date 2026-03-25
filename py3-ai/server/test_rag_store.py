from server.rag_store import split_text


def test_split_text_empty() -> None:
    assert split_text("", chunk_size=10, chunk_overlap=0) == []


def test_split_text_basic() -> None:
    text = "a" * 25
    chunks = split_text(text, chunk_size=10, chunk_overlap=2)
    assert chunks
    assert all(1 <= len(c) <= 10 for c in chunks)
    assert "".join([chunks[0], chunks[-1]])
