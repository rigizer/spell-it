# amd64, arm64 공용. pip 은 빌드하는 쪽 CPU 에서 돌면서 대상 CPU 의 휠만 받아 오고,
# 최종 이미지에는 RUN 이 없으므로 에뮬레이션 없이 두 아키텍처를 함께 만들 수 있다.
FROM --platform=$BUILDPLATFORM python:3.14-slim-trixie AS packages
ARG TARGETARCH
COPY requirements.txt /
RUN case "$TARGETARCH" in \
      amd64) cpu=x86_64 ;; \
      arm64) cpu=aarch64 ;; \
      *) echo "지원하지 않는 아키텍처: $TARGETARCH" >&2; exit 1 ;; \
    esac; \
    pip install --no-cache-dir --no-compile --root-user-action=ignore --target /packages \
      --only-binary=:all: --python-version 3.14 --implementation cp --abi cp314 --abi abi3 --abi none \
      --platform "manylinux_2_28_$cpu" --platform "manylinux_2_27_$cpu" --platform "manylinux_2_26_$cpu" \
      --platform "manylinux_2_17_$cpu" --platform "manylinux2014_$cpu" \
      --require-hashes -r requirements.txt \
    && python -m compileall -q --invalidation-mode unchecked-hash /packages \
    && mkdir /models

FROM python:3.14-slim-trixie
ENV PYTHONPATH=/packages PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 \
    MALLOC_ARENA_MAX=2 AI_MODEL_DIR=/models
COPY --from=packages /packages /packages
# 이름 있는 볼륨은 처음 만들어질 때 이 디렉터리의 소유자를 물려받는다
COPY --from=packages --chown=10001:10001 /models /models
COPY *.py densenet121.onnx /app/
WORKDIR /app
USER 10001:10001
VOLUME /models
EXPOSE 5000

# 모델이 없어도 게임은 진행되므로 서버 응답만 확인한다
HEALTHCHECK --interval=60s --timeout=10s --start-period=60s --retries=3 \
  CMD ["python", "-c", "import urllib.request as r; r.urlopen('http://127.0.0.1:5000/health', timeout=5)"]

# 모델을 한 벌만 올리도록 worker 는 하나. 접속 로그는 남기지 않는다.
CMD ["python", "-m", "gunicorn", "--bind", "0.0.0.0:5000", "--workers", "1", "--threads", "8", \
     "--timeout", "60", "--graceful-timeout", "10", "--worker-tmp-dir", "/dev/shm", \
     "--no-control-socket", "app:serve()"]
