import io
import sys
import wave
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parents[1]))


def make_wav(samples, rate=48000, channels=1, width=2):
    buffer = io.BytesIO()
    with wave.open(buffer, "wb") as wav:
        wav.setnchannels(channels)
        wav.setsampwidth(width)
        wav.setframerate(rate)
        data = (np.clip(samples, -1, 1) * 32767).astype("<i2")
        wav.writeframes(np.repeat(data, channels).tobytes())
    return buffer.getvalue()


def noise(level, seconds=5, rate=48000):
    return np.random.default_rng(0).normal(0, level, int(seconds * rate))
