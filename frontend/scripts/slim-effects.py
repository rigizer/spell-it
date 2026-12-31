"""스킬 이펙트 원본에서 게임이 읽는 가벼운 사본을 만든다. 원본은 고치지 않는다.

원본(public/models/skilljson/*.json)에는 화면에 나오지 않는 에디터의 작업 기록(이전 설정과 그때 쓴 그림)이
같이 들어 있어 최대 84MB 다. 사본(public/models/skilljson/game)에는 입자를 내보내는 설정과 그 설정이 쓰는
그림만 남기고, 그림은 여러 이펙트가 함께 쓰도록 WebP 파일로 뺀다.

    pip install pillow
    python3 scripts/slim-effects.py                 # 원본 전체
    python3 scripts/slim-effects.py <파일.json> ...  # 지정한 파일만
"""
import base64
import io
import json
import re
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageStat

SOURCE = Path(__file__).resolve().parent.parent / 'public/models/skilljson'
TARGET = SOURCE / 'game'
QUALITY = {'rock': 85}  # 무손실이면 7MB 인 사진. 나머지 그림은 무손실로 바꾼다


def keep_emitters(node):
    if node['type'] == 'ParticleEmitter':
        return True
    node['children'] = [child for child in node.get('children', []) if keep_emitters(child)]
    return bool(node['children'])


def used(items, text):
    return [item for item in items if item['uuid'] in text]


def save_image(url, name):
    image = Image.open(io.BytesIO(base64.b64decode(url.split(',', 1)[1]))).convert('RGBA')
    path = TARGET / f'{name}.webp'
    if name in QUALITY:
        image.save(path, quality=QUALITY[name], method=6)
        return path.name
    if path.exists():
        saved = Image.open(path).convert('RGBA')
        # 다시 저장하며 생긴 반올림 차이(1단계)만 있으면 같은 그림이다
        if saved.size != image.size or any(high > 1 for _, high in ImageStat.Stat(ImageChops.difference(saved, image)).extrema):
            raise SystemExit(f'{path.name} 과 이름은 같지만 그림이 다릅니다')
    else:
        image.save(path, lossless=True, exact=True, method=6)
    return path.name


def slim(path):
    effect = json.loads(path.read_text())
    keep_emitters(effect['object'])
    emitters = json.dumps(effect['object'])
    for key in ('geometries', 'materials'):
        effect[key] = used(effect.get(key, []), emitters)
    effect['textures'] = used(effect['textures'], emitters + json.dumps(effect['materials']))
    effect['images'] = used(effect['images'], json.dumps(effect['textures']))
    names = {texture['image']: Path(texture['name']).stem for texture in effect['textures']}
    for image in effect['images']:
        # Rock.H03.2k -> rock, ssafy-removebg-preview -> ssafy
        name = re.split(r'[^a-z0-9_]', names[image['uuid']].lower())[0]
        image['url'] = save_image(image['url'], name)
    target = TARGET / path.name
    target.write_text(json.dumps(effect, separators=(',', ':'), ensure_ascii=False))
    print(f'{path.name}: {path.stat().st_size:,} -> {target.stat().st_size:,}')


TARGET.mkdir(exist_ok=True)
for file in [Path(arg) for arg in sys.argv[1:]] or sorted(SOURCE.glob('*.json')):
    slim(file)
