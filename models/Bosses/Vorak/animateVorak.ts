import * as THREE from "three";
import {
  BASE_POSE,
  lerpNum,
  VORAK_ANIMATION_EVALUATORS,
  type AnimationRuntime,
  type Pose,
} from "./animations";
import type { VorakRig } from "./buildVorakRig";
import type { VorakMaterials } from "./materials";
import { solveArmToGripIK } from "./twoHandIk";
import { getAnimationMeta, type VorakAnimationId } from "./types";
import type { VorakVfx } from "./vfx";

export type { AnimationRuntime, Pose };

export function createAnimationRuntime(initial: VorakAnimationId): AnimationRuntime {
  return {
    current: initial,
    elapsed: 0,
    totalTime: 0,
    phase: 1,
    firedEvents: new Set(),
    stepIndex: -1,
    twoHandBlend: 0,
  };
}

// Zero-allocation scratch vectors & pose buffer for smooth 60fps on mobile (Android/iOS/Web)
const _leftGripPos = new THREE.Vector3();
const _rightGripPos = new THREE.Vector3();
const _strikeWorldPos = new THREE.Vector3();
const _pose: Pose = { ...BASE_POSE };

export function stepVorakAnimation(
  rig: VorakRig,
  mats: VorakMaterials,
  vfx: VorakVfx | null | undefined,
  rt: AnimationRuntime,
  dt: number,
  onOneShotComplete?: () => void,
): void {
  const meta = getAnimationMeta(rt.current);
  rt.elapsed += dt;
  rt.totalTime += dt;

  const t = rt.elapsed;
  const p = Math.min(1, t / meta.duration);
  const phaseBoost = rt.phase === 2 ? 1.45 : 1.0;

  Object.assign(_pose, BASE_POSE);
  _pose.coreIntensity *= phaseBoost;
  _pose.veinIntensity *= phaseBoost;

  VORAK_ANIMATION_EVALUATORS[rt.current]({
    rig,
    vfx,
    rt,
    pose: _pose,
    t,
    p,
    duration: meta.duration,
    phaseBoost,
    strikeWorldPos: _strikeWorldPos,
  });

  const isActiveStrike =
    rt.current === "basicAttack" ||
    rt.current === "groundSlam" ||
    rt.current === "horizontalSweep" ||
    rt.current === "stomp";
  const damp = 1 - Math.exp(-dt * (isActiveStrike ? 22 : 12));

  rig.pelvis.position.y = lerpNum(rig.pelvis.position.y, _pose.pelvisY, damp);
  rig.pelvis.position.z = lerpNum(rig.pelvis.position.z, _pose.pelvisZ, damp);
  rig.pelvis.rotation.x = lerpNum(rig.pelvis.rotation.x, _pose.pelvisRx, damp);
  rig.pelvis.rotation.y = lerpNum(rig.pelvis.rotation.y, _pose.pelvisRy, damp);
  rig.pelvis.rotation.z = lerpNum(rig.pelvis.rotation.z, _pose.pelvisRz, damp);

  rig.torso.rotation.x = lerpNum(rig.torso.rotation.x, _pose.torsoRx, damp);
  rig.torso.rotation.y = lerpNum(rig.torso.rotation.y, _pose.torsoRy, damp);
  rig.torso.rotation.z = lerpNum(rig.torso.rotation.z, _pose.torsoRz, damp);
  rig.head.rotation.x = lerpNum(rig.head.rotation.x, _pose.headRx, damp);
  rig.head.rotation.y = lerpNum(rig.head.rotation.y, _pose.headRy, damp);

  rig.leftUpperArm.rotation.x = lerpNum(rig.leftUpperArm.rotation.x, _pose.lArmRx, damp);
  rig.leftUpperArm.rotation.z = lerpNum(rig.leftUpperArm.rotation.z, _pose.lArmRz, damp);
  rig.leftForearm.rotation.x = lerpNum(rig.leftForearm.rotation.x, _pose.lForeRx, damp);

  rig.rightUpperArm.rotation.x = lerpNum(rig.rightUpperArm.rotation.x, _pose.rArmRx, damp);
  rig.rightUpperArm.rotation.z = lerpNum(rig.rightUpperArm.rotation.z, _pose.rArmRz, damp);
  rig.rightForearm.rotation.x = lerpNum(rig.rightForearm.rotation.x, _pose.rForeRx, damp);
  rig.rightHand.rotation.x = lerpNum(rig.rightHand.rotation.x, _pose.rHandRx, damp);
  rig.weaponMount.rotation.y = lerpNum(rig.weaponMount.rotation.y, _pose.weaponMountRy, damp);
  rig.weaponMount.rotation.z = lerpNum(rig.weaponMount.rotation.z, _pose.weaponMountRz, damp);

  if (!rig.weaponDetached) {
    if (_pose.useCenterWeapon) {
      rig.attachWeaponToCenter();
      rig.centerWeaponPivot.position.set(
        lerpNum(rig.centerWeaponPivot.position.x, _pose.centerX, damp),
        lerpNum(rig.centerWeaponPivot.position.y, _pose.centerY, damp),
        lerpNum(rig.centerWeaponPivot.position.z, _pose.centerZ, damp),
      );
      rig.centerWeaponPivot.rotation.set(
        lerpNum(rig.centerWeaponPivot.rotation.x, _pose.centerRx, damp),
        lerpNum(rig.centerWeaponPivot.rotation.y, _pose.centerRy, damp),
        lerpNum(rig.centerWeaponPivot.rotation.z, _pose.centerRz, damp),
      );
      rig.warhammer.rotation.y = lerpNum(rig.warhammer.rotation.y, _pose.centerSpinY, damp);
    } else if (rig.weaponInCenter) {
      rig.attachWeaponToHand();
    }
  }

  rt.twoHandBlend = lerpNum(rt.twoHandBlend, _pose.useCenterWeapon && !rig.weaponDetached ? 1 : 0, damp);
  if (rt.twoHandBlend > 0.01 && !rig.weaponDetached) {
    rig.root.updateMatrixWorld(true);
    rig.leftGripAnchor.getWorldPosition(_leftGripPos);
    rig.rightGripAnchor.getWorldPosition(_rightGripPos);
    solveArmToGripIK(
      -1,
      rig.leftShoulder,
      rig.leftUpperArm,
      rig.leftForearm,
      _leftGripPos,
      rt.twoHandBlend,
    );
    solveArmToGripIK(
      1,
      rig.rightShoulder,
      rig.rightUpperArm,
      rig.rightForearm,
      _rightGripPos,
      rt.twoHandBlend,
    );
  }

  rig.leftThigh.rotation.x = lerpNum(rig.leftThigh.rotation.x, _pose.lThighRx, damp);
  rig.leftShin.rotation.x = lerpNum(rig.leftShin.rotation.x, _pose.lShinRx, damp);
  rig.rightThigh.rotation.x = lerpNum(rig.rightThigh.rotation.x, _pose.rThighRx, damp);
  rig.rightShin.rotation.x = lerpNum(rig.rightShin.rotation.x, _pose.rShinRx, damp);

  mats.crimsonCore.emissiveIntensity = lerpNum(mats.crimsonCore.emissiveIntensity, _pose.coreIntensity, damp);
  mats.crimsonEyes.emissiveIntensity = lerpNum(mats.crimsonEyes.emissiveIntensity, _pose.eyeIntensity, damp);
  mats.crimsonVein.emissiveIntensity = lerpNum(mats.crimsonVein.emissiveIntensity, _pose.veinIntensity, damp);
  rig.coreLight.intensity = mats.crimsonCore.emissiveIntensity * 1.45;
  rig.hammerLight.intensity = mats.crimsonCore.emissiveIntensity * 0.72;

  const fragAlive = rt.current === "death" ? Math.max(0, 1 - p * 1.4) : 1;
  for (const f of rig.floatingFragments) {
    const hoverY = Math.sin(rt.totalTime * f.speed + f.phaseOffset) * 0.14 * fragAlive;
    const spread = 1 + _pose.fragSpread;
    f.mesh.position.set(
      f.basePos.x * spread,
      f.basePos.y * fragAlive + hoverY + (1 - fragAlive) * 0.35,
      f.basePos.z * spread,
    );
    f.mesh.rotation.y += dt * 0.45 * fragAlive;
  }

  if (rig.weaponDetached) {
    if (rig.warhammer.position.y > 0.55) {
      rig.weaponDropVelocity.y -= 14 * dt;
      rig.warhammer.position.addScaledVector(rig.weaponDropVelocity, dt);
      rig.warhammer.rotation.x = lerpNum(rig.warhammer.rotation.x, Math.PI * 0.5, dt * 4);
      rig.warhammer.rotation.z = lerpNum(rig.warhammer.rotation.z, 0.35, dt * 4);
    } else {
      rig.warhammer.position.y = 0.55;
    }
  }

  vfx?.update(dt, mats.crimsonCore.emissiveIntensity * 0.35);

  if (!meta.loop && rt.elapsed >= meta.duration && rt.current !== "death") {
    onOneShotComplete?.();
  }
}