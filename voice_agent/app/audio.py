"""G.711 mu-law, the audio format of phone lines (Python 3.13 dropped audioop)."""
import numpy as np


def _decode_table():
    u = ~np.arange(256, dtype=np.uint8)
    t = (((u & 0x0F).astype(np.int32) << 3) + 0x84) << ((u & 0x70) >> 4)
    return np.where(u & 0x80, 0x84 - t, t - 0x84).astype(np.float32) / 32768.0


_DECODE = _decode_table()


def ulaw_decode(data: bytes) -> np.ndarray:
    """mu-law bytes -> float32 in [-1, 1]."""
    return _DECODE[np.frombuffer(data, dtype=np.uint8)]


def ulaw_encode(x: np.ndarray) -> bytes:
    """float32 in [-1, 1] -> mu-law bytes."""
    pcm = (np.clip(x, -1, 1) * 32767).astype(np.int32)
    sign = np.where(pcm < 0, 0x80, 0)
    mag = np.minimum(np.abs(pcm), 32635) + 0x84
    exp = np.floor(np.log2(mag)).astype(np.int32) - 7
    mant = (mag >> (exp + 3)) & 0x0F
    return (~(sign | (exp << 4) | mant) & 0xFF).astype(np.uint8).tobytes()
