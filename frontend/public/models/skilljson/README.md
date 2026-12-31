# 스킬 이펙트 파일

- `*.json` : 이펙트 편집기에서 내보낸 **원본**. 고치거나 지우지 않는다.
- `game/` : 게임이 실제로 내려받는 파일.
  - 원본과 이름이 같은 `*.json` 은 원본의 **사본**이다. 파티클은 그대로 두고, 화면에 쓰이지 않는 편집기 기록만 빼고 그림을 `*.webp` 로 나눠 담았다. 직접 고치지 말고 원본에서 다시 만든다.
  - 원본이 없는 `sword`, `storm`, `permafrost`, `icespike`, `lightless`, `gluttony`, `boulder` 는 카드에 맞춰 새로 만든 이펙트라 여기 있는 파일이 원본이다.

사본 만들기 (Python 3, Pillow 필요):

```bash
cd frontend
python3 scripts/slim-effects.py                                        # 전체
python3 scripts/slim-effects.py public/models/skilljson/abyss.json     # 하나만
```
