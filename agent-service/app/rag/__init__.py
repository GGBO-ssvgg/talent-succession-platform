"""RAG 包：文档切分、向量索引、知识库检索。"""

from .chunking import Chunk, split_text

__all__ = ["Chunk", "split_text"]
