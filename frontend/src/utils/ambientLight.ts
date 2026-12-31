import { ShaderChunk } from "three";

/**
 * 최신 three 는 AmbientLight 도 표면에 반사광(specular)으로 더해서 어두운 색이 뿌옇게 뜬다.
 * 기존 화면과 같은 색이 나오도록 이전처럼 확산광으로만 쓰이게 한다. (환경맵 반사는 그대로)
 */
const AMBIENT_RADIANCE =
  "vec3 radiance = getIndirectLightRadiance( reflect( - geometryViewDir, radianceNormal ), radianceNormal, material.roughness );";

if (!ShaderChunk.lights_fragment_begin.includes(AMBIENT_RADIANCE)) {
  console.warn("three 의 조명 셰이더가 바뀌어 ambientLight 보정을 적용하지 못했습니다.");
}

ShaderChunk.lights_fragment_begin = ShaderChunk.lights_fragment_begin.replace(
  AMBIENT_RADIANCE,
  "vec3 radiance = vec3( 0.0 );"
);
