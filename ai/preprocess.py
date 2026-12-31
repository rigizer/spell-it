"""WAV → 모델 입력 이미지. 학습 때 쓴 전처리를 numpy 와 Pillow 만으로 재현한다.

원본은 librosa 로 멜 스펙트로그램을 만들고 matplotlib 으로 그린 JPEG 을 다시 읽어 모델에 넣는다.
그림의 크기, 색상표, JPEG 압축까지 결과에 영향을 주므로 같은 순서를 그대로 따른다.
기준: librosa 0.10.0(resampy 0.4.2), matplotlib 3.3.4, torchvision 0.10.0
"""
import functools
import io
import math
import wave

import numpy as np
from PIL import Image

SAMPLE_RATE = 16000
# 원본 코드는 librosa.feature.melspectrogram 에 sr 을 넘기지 않아 16kHz 소리에 22050Hz 용 필터가
# 쓰인다. 학습도 같은 방식으로 했으므로 "고치면" 오히려 결과가 달라진다.
MEL_SAMPLE_RATE = 22050
# 브라우저가 실제로 쓰는 값만 받는다. 임의의 값은 리샘플 필터 계산이 지나치게 커질 수 있다.
INPUT_RATES = (8000, 16000, 22050, 24000, 32000, 44100, 48000, 88200, 96000)
N_FFT, HOP, N_MELS = 400, 160, 64
IMAGE_WIDTH, IMAGE_HEIGHT = 496, 369  # matplotlib 기본 figure 의 축 영역(px)

MAGMA = np.frombuffer(bytes.fromhex(
    "00000401000501010601010802010902020b02020d03030f03031204041405041606051806051a07061c08071e"
    "0907200a08220b09240c09260d0a290e0b2b100b2d110c2f120d31130d34140e36150e38160f3b180f3d19103f"
    "1a10421c10441d11471e114920114b21114e22115024125325125527125829115a2a115c2c115f2d11612f1163"
    "31116533106734106936106b38106c390f6e3b0f703d0f713f0f72400f74420f75440f76451077471078491078"
    "4a10794c117a4e117b4f127b51127c52137c54137d56147d57157e59157e5a167e5c167f5d177f5f187f601880"
    "621980641a80651a80671b80681c816a1c816b1d816d1d816e1e81701f81721f81732081752181762181782281"
    "7922827b23827c23827e24828025828125818326818426818627818827818928818b29818c29818e2a81902a81"
    "912b81932b80942c80962c80982d80992d809b2e7f9c2e7f9e2f7fa02f7fa1307ea3307ea5317ea6317da8327d"
    "aa337dab337cad347cae347bb0357bb2357bb3367ab5367ab73779b83779ba3878bc3978bd3977bf3a77c03a76"
    "c23b75c43c75c53c74c73d73c83e73ca3e72cc3f71cd4071cf4070d0416fd2426fd3436ed5446dd6456cd8456c"
    "d9466bdb476adc4869de4968df4a68e04c67e24d66e34e65e44f64e55064e75263e85362e95462ea5661eb5760"
    "ec5860ed5a5fee5b5eef5d5ef05f5ef1605df2625df2645cf3655cf4675cf4695cf56b5cf66c5cf66e5cf7705c"
    "f7725cf8745cf8765cf9785df9795df97b5dfa7d5efa7f5efa815ffb835ffb8560fb8761fc8961fc8a62fc8c63"
    "fc8e64fc9065fd9266fd9467fd9668fd9869fd9a6afd9b6bfe9d6cfe9f6dfea16efea36ffea571fea772fea973"
    "feaa74feac76feae77feb078feb27afeb47bfeb67cfeb77efeb97ffebb81febd82febf84fec185fec287fec488"
    "fec68afec88cfeca8dfecc8ffecd90fecf92fed194fed395fed597fed799fed89afdda9cfddc9efddea0fde0a1"
    "fde2a3fde3a5fde5a7fde7a9fde9aafdebacfcecaefceeb0fcf0b2fcf2b4fcf4b6fcf6b8fcf7b9fcf9bbfcfbbd"
    "fcfdbf"
), np.uint8).reshape(256, 3)


class InvalidAudio(ValueError):
    """클라이언트가 보낸 데이터가 처리할 수 있는 WAV 가 아님"""


def read_wav(data, max_seconds):
    """16비트 PCM WAV 를 (-1~1 모노 float32, 샘플레이트) 로 읽는다."""
    try:
        with wave.open(io.BytesIO(data)) as wav:
            channels, width, rate = wav.getnchannels(), wav.getsampwidth(), wav.getframerate()
            if width != 2 or channels not in (1, 2) or rate not in INPUT_RATES:
                raise InvalidAudio("16비트 모노/스테레오 PCM WAV 만 지원합니다")
            frames = wav.readframes(int(rate * max_seconds) + 1)
    except (wave.Error, EOFError, ValueError) as error:
        if isinstance(error, InvalidAudio):
            raise
        raise InvalidAudio("올바른 WAV 파일이 아닙니다") from error
    frames = frames[:len(frames) // (2 * channels) * (2 * channels)]
    samples = np.frombuffer(frames, "<i2").astype(np.float32) / 32768
    if samples.size == 0:
        raise InvalidAudio("소리가 들어 있지 않습니다")
    if samples.size > rate * max_seconds * channels:
        raise InvalidAudio("녹음이 너무 깁니다")
    return samples.reshape(-1, channels).mean(axis=1), rate


def loud_seconds(samples, rate, threshold_db):
    """25ms 구간별 RMS 가 기준(dBFS)을 넘는 시간의 합(초)"""
    size = rate // 40
    frames = samples[:len(samples) // size * size].reshape(-1, size)
    power = np.square(frames - samples.mean()).mean(axis=1)
    return np.count_nonzero(power >= 10 ** (threshold_db / 10)) * size / rate


@functools.cache
def _resample_window():
    """resampy 의 kaiser_fast 필터(오른쪽 절반)"""
    zeros, precision, beta, rolloff = 24, 512, 9.903224388, 0.8682120388
    size = zeros * precision
    sinc = rolloff * np.sinc(rolloff * np.linspace(0, zeros, size + 1))
    return np.kaiser(2 * size + 1, beta)[size:] * sinc, precision


def resample(samples, rate):
    """resampy.resample(filter='kaiser_fast') 와 같은 계산을 위상별 합성곱으로 한다."""
    if rate == SAMPLE_RATE:
        return samples
    window, precision = _resample_window()
    ratio = SAMPLE_RATE / rate
    scale = min(1.0, ratio)
    window = window * scale
    delta = np.diff(window, append=window[-1])
    step = int(scale * precision)

    def wing(fraction):
        position = fraction * precision
        offset = int(position)
        index = offset + np.arange((len(window) - offset) // step) * step
        return window[index] + (position - offset) * delta[index]

    divisor = math.gcd(rate, SAMPLE_RATE)
    phases, stride = SAMPLE_RATE // divisor, rate // divisor
    padding = len(window) // step + 2
    padded = np.pad(samples.astype(np.float64), padding)
    output = np.zeros(math.ceil(len(samples) * ratio), np.float32)
    count = int(len(samples) * ratio)
    for phase in range(min(phases, count)):
        start, remainder = divmod(phase * stride, phases)
        fraction = scale * remainder / phases
        left, right = wing(fraction), wing(scale - fraction)
        kernel = np.concatenate([left[::-1], right])
        view = np.lib.stride_tricks.sliding_window_view(padded, len(kernel))
        first = start + padding - len(left) + 1
        rows = len(range(phase, count, phases))
        output[phase:count:phases] = view[first::stride][:rows] @ kernel
    return output


@functools.cache
def _mel_filters():
    """librosa.filters.mel(sr=22050, n_fft=400, n_mels=64) (Slaney 방식)"""
    log_step = math.log(6.4) / 27

    def mel_to_hz(mel):
        return np.where(mel < 15, mel * 200 / 3, 1000 * np.exp(log_step * (mel - 15)))

    top = 15 + math.log(MEL_SAMPLE_RATE / 2 / 1000) / log_step
    edges = mel_to_hz(np.linspace(0, top, N_MELS + 2))
    bins = np.fft.rfftfreq(N_FFT, 1 / MEL_SAMPLE_RATE)
    ramps = edges[:, None] - bins
    width = np.diff(edges)[:, None]
    lower, upper = -ramps[:-2] / width[:-1], ramps[2:] / width[1:]
    norm = 2 / (edges[2:] - edges[:-2])
    return (np.maximum(0, np.minimum(lower, upper)) * norm[:, None]).astype(np.float32)


def mel_spectrogram_db(samples):
    window = 0.5 - 0.5 * np.cos(2 * np.pi * np.arange(N_FFT) / N_FFT)
    padded = np.pad(samples, N_FFT // 2)
    frames = np.lib.stride_tricks.sliding_window_view(padded, N_FFT)[::HOP]
    power = np.abs(np.fft.rfft(frames * window, axis=1).astype(np.complex64)) ** 2
    # float32 행렬곱(@)은 일부 arm64 CPU 용 BLAS 커널에서 NaN 이 나와 BLAS 를 거치지 않게 한다
    mel = np.einsum("mf,tf->mt", _mel_filters(), power)
    # 가장 큰 값을 0dB 로 맞추므로 절대 음량 정보는 여기서 사라진다
    decibel = 10 * np.log10(np.maximum(1e-10, mel)) - 10 * np.log10(max(1e-10, mel.max()))
    return np.maximum(decibel, decibel.max() - 80)


def _cell_of_pixel(cells, length, pixels, offset=0.0):
    """길이 length 에 cells 개의 칸을 고르게 그렸을 때 각 픽셀이 속한 칸"""
    edges = np.floor(np.arange(cells + 1) * length / cells + offset)
    return np.clip(np.searchsorted(edges, np.arange(pixels), side="right") - 1, 0, cells - 1)


def draw(decibel):
    """librosa.display.specshow → savefig('.jpg') 결과를 재현한다.

    테두리 선은 그리지 않는다. to_tensor 에서 잘려 나가는 가장자리에만 있기 때문이다.
    """
    span = float(decibel.max() - decibel.min()) or 1.0
    color = np.minimum((decibel - decibel.min()) / span * 256, 255).astype(np.uint8)
    # 세로는 축 위치(57.6px)가 정수가 아니라서 생기는 어긋남까지 실제 출력과 맞춘 값
    rows = _cell_of_pixel(N_MELS, 369.6, IMAGE_HEIGHT, offset=0.385)
    columns = _cell_of_pixel(decibel.shape[1], IMAGE_WIDTH, IMAGE_WIDTH)
    pixels = MAGMA[color[::-1][rows][:, columns]]
    encoded = io.BytesIO()
    Image.fromarray(pixels).save(encoded, "JPEG", quality=95)
    return Image.open(encoded)


def to_tensor(image):
    """torchvision: Resize(255) → CenterCrop(224) → ToTensor → Normalize"""
    width, height = image.size
    image = image.resize((255 * width // height, 255), Image.Resampling.BILINEAR)
    left, top = round((image.width - 224) / 2), round((image.height - 224) / 2)
    pixels = np.asarray(image.crop((left, top, left + 224, top + 224)), np.float32) / 255
    pixels = (pixels - np.float32([0.485, 0.456, 0.406])) / np.float32([0.229, 0.224, 0.225])
    return pixels.transpose(2, 0, 1)[None]
