import { MathUtils, ShaderMaterial } from 'three';
import {
  AxisAngleGenerator,
  BatchedRenderer as BaseBatchedRenderer,
  ColorOverLife,
  ColorRange,
  ConeEmitter,
  Gradient,
  IntervalValue,
  OrbitOverLife,
  QuarksLoader as BaseQuarksLoader,
  RenderMode,
  Rotation3DOverLife,
  SphereEmitter,
  Vector3,
} from 'three.quarks';
import type { Behavior, Particle, ParticleEmitter, ParticleSystem, VFXBatch, VFXBatchSettings } from 'three.quarks';

// public/models/skilljson 의 스킬 이펙트는 three.quarks 0.10 으로 만든 파일이다.
// 이후 버전은 같은 값을 다르게 해석하는 항목이 있어, 여기서 원래 모습대로 재생되게 맞춘다.

/** 중심에서 가까운 입자일수록 느리게 퍼진다 (새 버전은 모두 같은 속도) */
class SkillSphereEmitter extends SphereEmitter {
  initialize(particle: Particle) {
    const theta = Math.random() * this.arc;
    const phi = Math.acos(2 * Math.random() - 1);
    const r = Math.cbrt(MathUtils.lerp(1 - this.thickness, 1, Math.random()));
    particle.position
      .set(Math.sin(phi) * Math.cos(theta), Math.sin(phi) * Math.sin(theta), Math.cos(phi))
      .multiplyScalar(r);
    particle.velocity.copy(particle.position).multiplyScalar(particle.startSpeed);
    particle.position.multiplyScalar(this.radius);
  }
}

/** 축의 길이가 1 이 아니면 그만큼 빨리 돌면서 바깥으로 퍼진다 */
class SkillOrbitOverLife extends OrbitOverLife {
  private unitAxis = this.axis.clone().normalize();
  private axisLength = this.axis.length();

  update(particle: Particle, delta: number) {
    const half = (this.orbitSpeed.genValue(particle.memory, particle.age / particle.life) * delta) / 2;
    const sin = Math.sin(half) * this.axisLength;
    const cos = Math.cos(half);
    this.temp.copy(particle.position).projectOnVector(this.unitAxis);
    particle.position
      .sub(this.temp)
      .applyAxisAngle(this.unitAxis, 2 * Math.atan2(sin, cos))
      .multiplyScalar(sin * sin + cos * cos)
      .add(this.temp);
  }
}

const convertBehavior = (behavior: Behavior): Behavior => {
  // ColorRange 는 수명에 따른 a → b 변화였으나 이제는 입자마다 고정된 임의의 색이다
  if (behavior instanceof ColorOverLife) {
    const color: unknown = behavior.color;
    if (color instanceof ColorRange) {
      const { a, b } = color;
      return new ColorOverLife(
        new Gradient(
          [[new Vector3(a.x, a.y, a.z), 0], [new Vector3(b.x, b.y, b.z), 1]],
          [[a.w, 0], [b.w, 1]]
        )
      );
    }
  }
  // 초당 회전은 반 바퀴를 넘지 않았다. 그대로 두면 매 프레임 무작위로 튄다
  if (behavior instanceof Rotation3DOverLife) {
    const rotation = behavior.angularVelocity;
    if (rotation instanceof AxisAngleGenerator && rotation.angle instanceof IntervalValue) {
      const { a, b } = rotation.angle;
      if (b - a > 2 * Math.PI) rotation.angle = new IntervalValue(-Math.PI, Math.PI);
    }
  }
  if (behavior instanceof OrbitOverLife && Math.abs(behavior.axis.length() - 1) > 1e-6) {
    return new SkillOrbitOverLife(behavior.orbitSpeed, behavior.axis);
  }
  return behavior;
};

export class QuarksLoader extends BaseQuarksLoader {
  parseObject(...args: Parameters<BaseQuarksLoader['parseObject']>) {
    const object = super.parseObject(...args);
    const [data] = args;
    if (data.type === 'ParticleEmitter' && data.ps.version === '1.0') {
      const system = (object as ParticleEmitter).system as ParticleSystem;
      const { type, radius, arc, thickness, angle } = data.ps.shape;
      if (type === 'sphere') {
        system.emitterShape = new SkillSphereEmitter({ radius, arc, thickness });
      } else if (type === 'donut') {
        // 예전 donut 은 가운데가 빈 cone 이고, 지금은 입체 도넛이다
        system.emitterShape = new ConeEmitter({ radius, arc, angle, thickness: 1 - thickness });
      }
      system.behaviors = system.behaviors.map(convertBehavior);
    }
    return object;
  }
}

const MAX_STEP = 0.1;
const MAX_DELTA = 5;

export class BatchedRenderer extends BaseBatchedRenderer {
  protected createBatch(settings: VFXBatchSettings): VFXBatch {
    const batch = super.createBatch(settings);
    if (settings.renderMode === RenderMode.StretchedBillBoard) {
      // 진행 방향으로 늘어나는 정도가 입자 크기와 무관하도록 되돌린다
      const material = batch.material as ShaderMaterial;
      material.defines.USE_SKEW = '';
      material.vertexShader = material.vertexShader.replace(
        '(speedFactor / avgSize + lengthFactor / vlength)',
        'speedFactor'
      );
    }
    return batch;
  }

  // 한 번에 0.1초까지만 진행되므로, 느린 기기에서도 이펙트가 실제 시간에 맞게 흐르도록 나눠서 진행한다
  update(delta: number) {
    for (let rest = Math.min(delta, MAX_DELTA); rest > 0; rest -= MAX_STEP) {
      super.update(Math.min(rest, MAX_STEP));
    }
  }
}
