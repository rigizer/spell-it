"""원본 가중치 파일을 상류 저장소에서 한 번만 받아 확인하고 보관한다.

상류 저장소에 라이선스가 적혀 있지 않아 저장소나 이미지에 넣어 재배포하지 않는다(README 참고).
"""
import hashlib
import logging
import os
import urllib.request
from pathlib import Path

COMMIT = "6e4c855681ef07100ff9336ae63da9ade2278fc7"
FILE_NAME = "DenseNet121_img_aihub_pretrained.pth"
URL = ("https://raw.githubusercontent.com/cloor/Speech-Emotion-Recognition-ROS/"
       f"{COMMIT}/saved_models/{FILE_NAME}")
SHA256 = "f391a085fd785d26711dc2ff0a73451141860aa6c82988946a598fa978ad0ae4"
SIZE = 28435411

log = logging.getLogger("ai")


def _is_original(data):
    return len(data) == SIZE and hashlib.sha256(data).hexdigest() == SHA256


def _download(url):
    with urllib.request.urlopen(url, timeout=30) as response:
        # 다른 파일이 내려와도 메모리를 다 쓰지 않도록 예상 크기까지만 읽는다
        data = response.read(SIZE + 1)
    if not _is_original(data):
        raise ValueError("내려받은 가중치의 SHA-256 이 원본과 다릅니다")
    return data


def load(directory, url=URL):
    """확인된 가중치를 bytes 로 돌려준다. 받을 수 없으면 OSError 또는 ValueError."""
    path = Path(directory) / FILE_NAME
    try:
        data = path.read_bytes()
        if _is_original(data):
            return data
        log.warning("보관된 가중치가 손상되어 다시 받습니다")
    except FileNotFoundError:
        log.info("가중치를 내려받습니다: %s", url)
    data = _download(url)
    temporary = path.with_suffix(".tmp")
    try:
        temporary.write_bytes(data)
        os.replace(temporary, path)
    except OSError as error:
        log.warning("가중치를 보관하지 못했습니다. 다음 시작 때 다시 받습니다: %s", error)
    return data
