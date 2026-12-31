"""DenseNet121 감정 분류. 확인된 원본 .pth 를 변환 없이 onnxruntime 에 그대로 연결한다."""
import os
from pathlib import Path

import numpy as np

# onnxruntime 은 기본값으로 사용 정보를 Microsoft 에 보낸다. import 하기 전에 꺼야 한다.
os.environ["ORT_DISABLE_TELEMETRY"] = "1"
import onnxruntime as ort  # noqa: E402

import preprocess

LABELS = ("angry", "neutral", "sad", "happy")
GRAPH = Path(__file__).with_name("densenet121.onnx")


class EmotionModel:
    def __init__(self, weights, threads=2):
        options = ort.SessionOptions()
        options.intra_op_num_threads = threads
        # 게임 중 드물게만 호출된다. 쉬는 동안 CPU 와 메모리를 붙잡지 않게 한다.
        options.add_session_config_entry("session.intra_op.allow_spinning", "0")
        options.enable_cpu_mem_arena = False
        options.add_external_initializers_from_files_in_memory(
            ["weights.pth"], [weights], [len(weights)])
        self._session = ort.InferenceSession(
            GRAPH, options, providers=["CPUExecutionProvider"])

    def predict(self, samples, rate):
        """[angry, neutral, sad, happy] 확률"""
        decibel = preprocess.mel_spectrogram_db(preprocess.resample(samples, rate))
        image = preprocess.to_tensor(preprocess.draw(decibel))
        logits = self._session.run(None, {"image": image})[0][0].astype(np.float64)
        odds = np.exp(logits - logits.max())
        return odds / odds.sum()
