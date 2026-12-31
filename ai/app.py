"""콤보 턴의 외침에서 분노를 찾는 HTTP 서버. 녹음은 메모리에서만 처리하고 남기지 않는다."""
import io
import logging
import os
import threading
import time

from flask import Flask, Request, jsonify, request
from werkzeug.exceptions import HTTPException

import preprocess
import weights
from emotion import LABELS, EmotionModel

MAX_BYTES = 2 * 1024 * 1024
MAX_SECONDS = 10
# 모델은 가장 큰 소리를 0dB 로 맞춰서 듣기 때문에 음량을 구분하지 못하고, 조용한 잡음도 '분노'로
# 판단할 수 있다. 외침이라고 볼 만큼 크고 긴 소리가 있을 때만 모델에 맡긴다.
LOUD_DB = float(os.environ.get("AI_LOUD_DB", "-30"))
LOUD_SECONDS = float(os.environ.get("AI_LOUD_SECONDS", "0.5"))
MAX_WAITING = 3
# 클라이언트(MyCombo)는 10초 뒤에 포기한다
WAIT_SECONDS = 6

logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
log = logging.getLogger("ai")


class InMemoryRequest(Request):
    """기본 동작은 500KB 가 넘는 업로드를 임시 파일로 쓴다. 녹음이 디스크에 닿지 않게 한다."""

    max_form_parts = 4

    def _get_file_stream(self, *_args, **_kwargs):
        return io.BytesIO()


class ModelHolder:
    def __init__(self):
        self.model = None
        self.state = "preparing"

    def prepare(self, directory, url=weights.URL, retry_seconds=60):
        """준비될 때까지 간격을 늘려 가며 다시 시도한다. 그동안 게임은 보너스 없이 진행된다."""
        while self.model is None:
            try:
                threads = int(os.environ.get("AI_THREADS", "2"))
                self.model = EmotionModel(weights.load(directory, url), threads)
                self.state = "ready"
                log.info("모델 준비 완료")
            except Exception as error:
                self.state = "unavailable"
                log.warning("모델을 준비하지 못했습니다. %d초 뒤 다시 시도합니다: %s",
                            retry_seconds, error)
                time.sleep(retry_seconds)
                retry_seconds = min(retry_seconds * 2, 3600)


class Busy(Exception):
    pass


class SingleRunner:
    """한 번에 하나만 실행하고, 정해진 수까지만 줄을 세운다."""

    def __init__(self, waiting=MAX_WAITING, timeout=WAIT_SECONDS):
        self._slots = threading.BoundedSemaphore(1 + waiting)
        self._lock = threading.Lock()
        self._timeout = timeout

    def run(self, function, *args):
        if not self._slots.acquire(blocking=False):
            raise Busy
        try:
            if not self._lock.acquire(timeout=self._timeout):
                raise Busy
            try:
                return function(*args)
            finally:
                self._lock.release()
        finally:
            self._slots.release()


def _error(message, status):
    response = jsonify(message=message)
    response.status_code = status
    if status == 503:
        response.headers["Retry-After"] = "5"
    return response


def create_app(holder, runner=None):
    app = Flask(__name__)
    app.request_class = InMemoryRequest
    app.config["MAX_CONTENT_LENGTH"] = MAX_BYTES
    runner = runner or SingleRunner()

    @app.errorhandler(HTTPException)
    def http_error(error):
        return _error(error.name, error.code)

    @app.get("/health")
    def health():
        # 모델이 없어도 서버는 정상이다. 상태는 model 값으로 구분한다.
        return jsonify(status="ok", model=holder.state)

    @app.post("/voicetest")
    def voicetest():
        model = holder.model
        if model is None:
            return _error("감정 분석 모델이 준비되지 않았습니다", 503)
        upload = request.files.get("blob")
        if upload is None:
            return _error("blob 필드에 WAV 파일이 필요합니다", 400)
        data = upload.stream.getvalue()

        def analyze():
            samples, rate = preprocess.read_wav(data, MAX_SECONDS)
            if preprocess.loud_seconds(samples, rate, LOUD_DB) < LOUD_SECONDS:
                return "neutral", 0.0
            probabilities = model.predict(samples, rate)
            return LABELS[int(probabilities.argmax())], float(probabilities[0])

        try:
            emotion, value = runner.run(analyze)
        except preprocess.InvalidAudio as error:
            return _error(str(error), 400)
        except Busy:
            return _error("요청이 많습니다", 503)
        # value 는 언제나 '분노' 확률이다
        return jsonify(emotion=emotion, value=round(value, 4))

    return app


def serve():
    holder = ModelHolder()
    directory = os.environ.get("AI_MODEL_DIR", "models")
    threading.Thread(target=holder.prepare, args=(directory,), daemon=True).start()
    return create_app(holder)
