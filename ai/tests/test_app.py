import io
import threading

import numpy as np
import pytest
from conftest import make_wav, noise

import app as server


class FakeModel:
    def __init__(self, probabilities=(0.7, 0.1, 0.1, 0.1)):
        self.probabilities = np.array(probabilities)
        self.calls = 0

    def predict(self, samples, rate):
        self.calls += 1
        return self.probabilities


@pytest.fixture
def holder():
    result = server.ModelHolder()
    result.model, result.state = FakeModel(), "ready"
    return result


def post(holder, data, field="blob", runner=None):
    client = server.create_app(holder, runner).test_client()
    return client.post("/voicetest", data={field: (io.BytesIO(data), "audio.wav")})


def test_angry(holder):
    response = post(holder, make_wav(noise(0.2)))
    assert response.status_code == 200
    assert response.json == {"emotion": "angry", "value": 0.7}


def test_value_is_always_the_angry_probability(holder):
    holder.model = FakeModel((0.2, 0.1, 0.1, 0.6))
    assert post(holder, make_wav(noise(0.2))).json == {"emotion": "happy", "value": 0.2}


@pytest.mark.parametrize("samples", [
    np.zeros(240000), noise(0.003), noise(0.2, seconds=0.2),
])
def test_quiet_or_short_sound_never_reaches_the_model(holder, samples):
    assert post(holder, make_wav(samples)).json == {"emotion": "neutral", "value": 0.0}
    assert holder.model.calls == 0


def test_bad_requests(holder):
    assert post(holder, b"").status_code == 400
    assert post(holder, b"not a wav").status_code == 400
    assert post(holder, make_wav(noise(0.2)), field="file").status_code == 400
    assert post(holder, bytes(server.MAX_BYTES + 1)).status_code == 413
    client = server.create_app(holder).test_client()
    assert client.post("/voicetest").status_code == 400
    assert client.get("/voicetest").status_code == 405
    assert client.get("/").json == {"message": "Not Found"}


def test_large_upload_stays_in_memory(holder, monkeypatch):
    def forbidden(*args, **kwargs):
        raise AssertionError("임시 파일을 만들었다")

    monkeypatch.setattr("tempfile.SpooledTemporaryFile", forbidden)
    monkeypatch.setattr("tempfile.TemporaryFile", forbidden)
    assert post(holder, make_wav(noise(0.2), channels=2)).status_code == 200


def test_without_model():
    holder = server.ModelHolder()
    assert post(holder, make_wav(noise(0.2))).status_code == 503
    health = server.create_app(holder).test_client().get("/health")
    assert health.status_code == 200
    assert health.json == {"status": "ok", "model": "preparing"}


def test_one_at_a_time_with_bounded_queue():
    runner = server.SingleRunner(waiting=1, timeout=10)
    started, release = threading.Event(), threading.Event()
    active, peak = [], []

    def work():
        active.append(1)
        peak.append(len(active))
        started.set()
        release.wait(10)
        active.pop()

    threads = [threading.Thread(target=runner.run, args=(work,)) for _ in range(2)]
    for thread in threads:
        thread.start()
    started.wait(10)
    while runner._slots._value:
        pass
    with pytest.raises(server.Busy):
        runner.run(work)
    release.set()
    for thread in threads:
        thread.join()
    assert peak == [1, 1]
    runner.run(lambda: None)  # 자리가 반납됐다


def test_waiting_too_long_gives_up():
    runner = server.SingleRunner(waiting=1, timeout=0.05)
    with runner._lock, pytest.raises(server.Busy):
        runner.run(lambda: None)
