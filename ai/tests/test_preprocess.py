from pathlib import Path

import numpy as np
import pytest
from conftest import make_wav, noise
from PIL import Image

import preprocess

HERE = Path(__file__).parent


def test_matches_original_pipeline():
    """record_reference.jpg 는 원본 코드(librosa 0.10.0, matplotlib 3.3.4)가 그린 그림이다."""
    samples, rate = preprocess.read_wav((HERE / "record.wav").read_bytes(), 10)
    decibel = preprocess.mel_spectrogram_db(preprocess.resample(samples, rate))
    with Image.open(HERE / "record_reference.jpg") as reference:
        expected = preprocess.to_tensor(reference)
    np.testing.assert_allclose(
        preprocess.to_tensor(preprocess.draw(decibel)), expected, atol=0.05)


@pytest.mark.parametrize("rate", preprocess.INPUT_RATES)
def test_resample_keeps_tone(rate):
    time = np.arange(rate) / rate
    tone = np.sin(2 * np.pi * 440 * time).astype(np.float32)
    output = preprocess.resample(tone, rate)
    expected = np.sin(2 * np.pi * 440 * np.arange(16000) / 16000)
    assert len(output) == 16000
    np.testing.assert_allclose(output[500:-500], expected[500:-500], atol=0.02)


def test_very_short_and_silent_audio_can_be_drawn():
    for samples in (np.zeros(1, np.float32), np.zeros(80000, np.float32)):
        image = preprocess.draw(preprocess.mel_spectrogram_db(samples))
        assert preprocess.to_tensor(image).shape == (1, 3, 224, 224)


def test_stereo_is_averaged():
    samples, rate = preprocess.read_wav(make_wav(noise(0.1), channels=2), 10)
    assert samples.shape == (240000,) and rate == 48000


@pytest.mark.parametrize("data", [
    b"", b"RIFF", b"\x1aE\xdf\xa3 webm", make_wav(noise(0.1))[:30],
    make_wav(np.zeros(0)), make_wav(noise(0.1), width=1), make_wav(noise(0.1), width=3),
    make_wav(noise(0.1), rate=44101), make_wav(noise(0.1), channels=3),
    make_wav(noise(0.1, seconds=11)),
])
def test_rejects_unusable_audio(data):
    with pytest.raises(preprocess.InvalidAudio):
        preprocess.read_wav(data, 10)


def test_loud_seconds():
    loud = np.concatenate([noise(0.2, 1), noise(0.001, 4)]).astype(np.float32)
    assert preprocess.loud_seconds(loud, 48000, -30) == pytest.approx(1, abs=0.05)
    assert preprocess.loud_seconds(np.full(48000, 0.5, np.float32), 48000, -30) == 0
