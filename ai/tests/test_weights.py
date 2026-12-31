import hashlib
import os
from pathlib import Path

import numpy as np
import pytest

import preprocess
import weights
from emotion import EmotionModel

DATA = b"weights" * 100


@pytest.fixture
def source(tmp_path, monkeypatch):
    monkeypatch.setattr(weights, "SHA256", hashlib.sha256(DATA).hexdigest())
    monkeypatch.setattr(weights, "SIZE", len(DATA))
    path = tmp_path / "upstream.pth"
    path.write_bytes(DATA)
    return path


def test_downloads_once(source, tmp_path):
    folder = tmp_path / "models"
    folder.mkdir()
    assert weights.load(folder, source.as_uri()) == DATA
    source.unlink()
    assert weights.load(folder, source.as_uri()) == DATA
    assert [item.name for item in folder.iterdir()] == [weights.FILE_NAME]


def test_rejects_changed_file(source, tmp_path):
    source.write_bytes(DATA[:-1] + b"?")
    with pytest.raises(ValueError):
        weights.load(tmp_path, source.as_uri())
    assert not (tmp_path / weights.FILE_NAME).exists()


def test_replaces_damaged_copy(source, tmp_path):
    (tmp_path / weights.FILE_NAME).write_bytes(b"broken")
    assert weights.load(tmp_path, source.as_uri()) == DATA
    assert (tmp_path / weights.FILE_NAME).read_bytes() == DATA


def test_works_without_writable_folder(source, tmp_path):
    assert weights.load(tmp_path / "missing", source.as_uri()) == DATA


@pytest.mark.skipif("AI_TEST_MODEL_DIR" not in os.environ, reason="원본 가중치가 있을 때만")
def test_original_model_output():
    """기대값은 원본 코드(torch 1.9.0)를 같은 파일에 돌린 결과"""
    model = EmotionModel(weights.load(os.environ["AI_TEST_MODEL_DIR"]))
    wav = (Path(__file__).parent / "record.wav").read_bytes()
    probabilities = model.predict(*preprocess.read_wav(wav, 10))
    np.testing.assert_allclose(probabilities, [0.1261, 0.6874, 0.1865, 0.0], atol=0.002)
