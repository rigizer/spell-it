# 음성 감정 분석 서버

콤보 턴에 플레이어가 외친 5초짜리 녹음을 받아 **분노** 확률을 돌려주는 작은 HTTP 서버입니다.
서버나 가중치가 없어도 게임은 추가 데미지 없이 그대로 진행됩니다.

## API

| 요청 | 응답 |
|---|---|
| `POST /voicetest` (multipart 필드 `blob`, 16비트 PCM WAV) | `{"emotion": "angry", "value": 0.72}` |
| `GET /health` | `{"status": "ok", "model": "ready"}` (`preparing`, `unavailable`이면 가중치가 아직 없음) |

- `emotion`은 `angry`, `neutral`, `sad`, `happy` 중 하나, `value`는 언제나 **분노 확률**(0~1)입니다.
- 오류는 `400`(WAV가 아님), `413`(2MB 초과), `503`(모델 준비 전이거나 요청이 많음)으로 답합니다.
- 최대 10초, 모노/스테레오, 8~96kHz를 받습니다. 한 번에 하나만 분석하고 3개까지만 기다리게 합니다.
- 녹음은 메모리에서만 처리하며 저장하거나 로그로 남기지 않습니다.
- 인증이 없으므로 인터넷에 직접 공개하지 말고, 로그인 확인과 요청 제한을 하는 nginx 뒤에 두세요.

## 모델

| 항목 | 내용 |
|---|---|
| 구조 | DenseNet121, 출력 4개 (`angry`, `neutral`, `sad`, `happy`) |
| 입력 | 16kHz 음성 → 64단계 멜 스펙트로그램 → magma 색상 그림(JPEG) → 224×224 |
| 파일 | `DenseNet121_img_aihub_pretrained.pth` (28,435,411바이트) |
| SHA-256 | `f391a085fd785d26711dc2ff0a73451141860aa6c82988946a598fa978ad0ae4` |
| 출처 | [cloor/Speech-Emotion-Recognition-ROS](https://github.com/cloor/Speech-Emotion-Recognition-ROS) 커밋 `6e4c855` |
| 학습 데이터 | 상류 README 기준 AI Hub 한국어 감정 음성 약 2,200개 (ImageNet 사전 학습 가중치에서 시작) |

### 라이선스

**상류 저장소에는 라이선스가 적혀 있지 않습니다.** 재배포가 허용됐다고 볼 근거가 없으므로 가중치와 그 변환본을
이 저장소나 Docker 이미지에 넣지 않습니다. 서버가 처음 시작할 때 상류의 고정된 커밋에서 원본을 한 번 받아
SHA-256을 확인하고 볼륨에 보관합니다. 계속 사용하려면 **작성자([@cloor](https://github.com/cloor))의 허락을 받는 것을 권장합니다.**
학습 데이터(AI Hub)의 이용 조건도 별도로 확인이 필요합니다.

`densenet121.onnx`에는 가중치 없이 계산 순서와, 원본 파일 안에서 각 가중치가 있는 위치만 들어 있습니다.
`trainer/`, `result/`도 같은 상류 저장소에서 온 자료입니다.

### 정확도

**감정을 믿을 만하게 구분하는 수준은 아닙니다.** 재미 요소로만 쓰고, 승패를 크게 좌우하게 만들지 마세요.

| 시험 | 결과 |
|---|---|
| 제작 당시 별도 녹음 88개 (`result/predict_result_img_sw_aihub_pretrained.csv`) | 정확도 40%, 분노 23개 중 12개 맞힘, 다른 감정의 23%를 분노로 오인 |
| [CREMA-D](https://github.com/CheyneyComputerScience/CREMA-D) 영어 연기 음성 400개 (감정별 100개) | 정확도 29% (무작위 25%), 분노 34% 맞힘, 다른 감정의 29%를 분노로 오인 |

- 모델은 가장 큰 소리를 0dB로 맞춰 들으므로 **음량을 구분하지 못합니다.** 작게 말해도 분노로 나올 수 있어서,
  25ms 구간의 RMS가 -30dBFS를 넘는 시간이 0.5초 이상일 때만 모델을 실행합니다. 그보다 조용하거나 짧으면 `neutral`, `0`입니다.
- 브라우저의 자동 음량 조절(`autoGainControl`)이 켜져 있으면 작은 목소리도 크게 녹음되어 이 기준이 무력해집니다. 녹음할 때 꺼야 합니다.
- 같은 외침도 녹음 처리나 앞뒤 간격이 조금 달라지면 확률이 크게 바뀝니다.

## 구성

| 파일 | 역할 |
|---|---|
| `app.py` | HTTP 서버(Flask, gunicorn), 요청 제한 |
| `weights.py` | 원본 가중치 내려받기와 확인 |
| `preprocess.py` | WAV → 입력 그림. librosa, matplotlib 없이 원본과 같은 그림을 만든다 |
| `emotion.py` | onnxruntime 추론 |
| `tools/build_graph.py` | `densenet121.onnx`를 다시 만드는 개발용 스크립트 |

원본 코드(librosa 0.10.0, matplotlib 3.3.4, torch 1.9.0)와 655개 음성을 비교했을 때 입력 그림은 테두리를 빼고
픽셀의 99.5% 이상이 완전히 같았고, 확률 차이는 최대 0.0017, 판정이 달라진 것은 없었습니다.

## 실행

```bash
docker build -t ghcr.io/rigizer/spell-it-ai:local .
docker run --rm -p 5000:5000 -v spell-it-models:/models ghcr.io/rigizer/spell-it-ai:local
curl -F "blob=@tests/record.wav" http://localhost:5000/voicetest
```

| 환경변수 | 기본값 | 설명 |
|---|---|---|
| `AI_LOUD_DB`, `AI_LOUD_SECONDS` | `-30`, `0.5` | 외침으로 인정할 음량(dBFS)과 길이(초) |
| `AI_THREADS` | `2` | 추론에 쓸 CPU 스레드 수 |
| `AI_MODEL_DIR` | `/models` | 가중치를 보관할 폴더 |

테스트는 Python 3.14에서 실행합니다. `AI_TEST_MODEL_DIR`에 폴더를 지정하면 원본 가중치를 받아 결과까지 비교합니다.

```bash
pip install --require-hashes -r requirements.txt -r requirements-dev.txt
AI_TEST_MODEL_DIR=/tmp python -m pytest
```
