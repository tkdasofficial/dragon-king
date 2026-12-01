import * as THREE from "three";
import type { VorakRig } from "../buildVorakRig";
import type { VorakAnimationId } from "../types";
import type { VorakVfx } from "../vfx";

export interface Pose {
  pelvisY: number;
  pelvisZ: number;
  pelvisRx: number;
  pelvisRy: number;
  pelvisRz: number;
  torsoRx: number;
  torsoRy: number;
  torsoRz: number;
  headRx: number;
  headRy: number;
  lArmRx: number;
  lArmRz: number;
  lForeRx: number;
  rArmRx: number;
  rArmRz: number;
  rForeRx: number;
  rHandRx: number;
  weaponMountRy: number;
  weaponMountRz: number;
  useCenterWeapon: boolean;
  centerX: number;
  centerY: number;
  centerZ: number;
  centerRx: number;
  centerRy: number;
  centerRz: number;
  centerSpinY: number;
  lThighRx: number;
  lShinRx: number;
  rThighRx: number;
  rShinRx: number;
  coreIntensity: number;
  eyeIntensity: number;
  veinIntensity: number;
  fragSpread: number;
}

export const BASE_POSE: Pose = {
  pelvisY: 2.42,
  pelvisZ: 0,
  pelvisRx: 0,
  pelvisRy: 0,
  pelvisRz: 0,
  torsoRx: 0.04,
  torsoRy: 0,
  torsoRz: 0,
  headRx: 0.04,
  headRy: 0,
  lArmRx: -0.18,
  lArmRz: 0.14,
  lForeRx: -0.32,
  rArmRx: 0.06,
  rArmRz: 0.12,
  rForeRx: -0.24,
  rHandRx: 0.18,
  weaponMountRy: 0,
  weaponMountRz: 0,
  useCenterWeapon: false,
  centerX: 0,
  centerY: 1.28,
  centerZ: 1.28,
  centerRx: 0.25,
  centerRy: 0,
  centerRz: 0,
  centerSpinY: 0,
  lThighRx: -0.06,
  lShinRx: 0.12,
  rThighRx: 0.06,
  rShinRx: 0.08,
  coreIntensity: 2.1,
  eyeIntensity: 2.9,
  veinIntensity: 1.35,
  fragSpread: 0,
};

export interface AnimationRuntime {
  current: VorakAnimationId;
  elapsed: number;
  totalTime: number;
  phase: 1 | 2;
  firedEvents: Set<string>;
  stepIndex: number;
  twoHandBlend: number;
}

export interface AnimationStepContext {
  rig: VorakRig;
  vfx: VorakVfx | null | undefined;
  rt: AnimationRuntime;
  pose: Pose;
  t: number;
  p: number;
  duration: number;
  phaseBoost: number;
  strikeWorldPos: THREE.Vector3;
}

export type AnimationEvaluator = (ctx: AnimationStepContext) => void;

export function lerpNum(a: number, b: number, t: number): number {
  return a + (b - a) * t;
}

export function smooth(t: number): number {
  const c = Math.max(0, Math.min(1, t));
  return c * c * (3 - 2 * c);
}

export function fireOnce(rt: AnimationRuntime, key: string, fn: () => void): void {
  if (!rt.firedEvents.has(key)) {
    rt.firedEvents.add(key);
    fn();
  }
}