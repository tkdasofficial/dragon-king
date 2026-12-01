// Pure rig math for the Basic Enemy (three.js math only, no scene graph / React).
// Shared by EnemyModel and the tests, so what is tested is what is drawn.
import * as THREE from "three";
import type { Pose } from "../animations/types";
import {
  FOREARM,
  GRIP_LOW,
  GRIP_TOP,
  HEAD_PIVOT_Y,
  REACH,
  SHOULDER_Y,
  UPPER_ARM,
  u,
} from "./constants";
import type { ArmSolve, RigSolve, SwordXf } from "./types";

const SHOULDER = {
  R: new THREE.Vector3(6 * u, SHOULDER_Y, 0),
  L: new THREE.Vector3(-6 * u, SHOULDER_Y, 0),
};
// elbows point out, down and slightly back
const POLE = {
  R: new THREE.Vector3(1, -0.7, -0.4).normalize(),
  L: new THREE.Vector3(-1, -0.7, -0.4).normalize(),
};
const DOWN = new THREE.Vector3(0, -1, 0);

function fkArm(rx: number, ry: number, rz: number, elbow: number, side: "R" | "L"): ArmSolve {
  const upper = new THREE.Quaternion().setFromEuler(new THREE.Euler(rx, ry, rz));
  const fore = new THREE.Quaternion().setFromEuler(new THREE.Euler(elbow, 0, 0));
  const fist = new THREE.Vector3(0, -FOREARM, 0)
    .applyQuaternion(fore)
    .add(new THREE.Vector3(0, -UPPER_ARM, 0))
    .applyQuaternion(upper)
    .add(SHOULDER[side]);
  return { upper, fore, fist };
}

/** Analytic two-bone IK in hips space. */
export function solveArm(side: "R" | "L", target: THREE.Vector3): ArmSolve {
  const s = SHOULDER[side];
  const dir = target.clone().sub(s);
  const d = Math.min(Math.max(dir.length(), 0.2 * u), REACH * 0.999);
  dir.normalize();
  const along = (d * d + UPPER_ARM * UPPER_ARM - FOREARM * FOREARM) / (2 * d);
  const h = Math.sqrt(Math.max(UPPER_ARM * UPPER_ARM - along * along, 0));
  const pole = POLE[side].clone().addScaledVector(dir, -POLE[side].dot(dir));
  if (pole.lengthSq() < 1e-6) pole.set(0, 0, -1);
  pole.normalize();
  const elbow = s.clone().addScaledVector(dir, along).addScaledVector(pole, h);
  const upper = new THREE.Quaternion().setFromUnitVectors(DOWN, elbow.clone().sub(s).normalize());
  const fist = s.clone().addScaledVector(dir, d);
  const foreDir = fist.clone().sub(elbow).normalize().applyQuaternion(upper.clone().invert());
  const fore = new THREE.Quaternion().setFromUnitVectors(DOWN, foreDir);
  return { upper, fore, fist };
}

/** Sword held in the right fist by forward kinematics (one-handed clips). */
function swordFK(arm: ArmSolve, p: Pose): SwordXf {
  const q = arm.upper
    .clone()
    .multiply(arm.fore)
    .multiply(new THREE.Quaternion().setFromEuler(new THREE.Euler(p.swordRx, 0, p.swordRz)));
  const pos = new THREE.Vector3(0, -GRIP_TOP, 0).applyQuaternion(q).add(arm.fist);
  return { pos, quat: q };
}

/** Sword authored directly (two-handed clips): grip centre + blade angles, hips space. */
export function swordAuthored(p: Pose): SwordXf {
  return {
    pos: new THREE.Vector3(p.gripX, p.gripY, p.gripZ).multiplyScalar(u),
    // yaw (Y) -> pitch (X, + tips forward) -> lean (Z, - tips toward sword side), then twist about the blade
    quat: new THREE.Quaternion()
      .setFromEuler(new THREE.Euler(p.bladeP, p.bladeY, p.bladeR, "YXZ"))
      .multiply(new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 1, 0), p.bladeT)),
  };
}

export function solveRig(p: Pose): RigSolve {
  const fkR = fkArm(p.armRRx, p.armRRy, p.armRRz, p.elbowR, "R");
  const fkL = fkArm(p.armLRx, p.armLRy, p.armLRz, p.elbowL, "L");
  if (p.socket !== "hand") return { armR: fkR, armL: fkL, sword: null, targets: null };
  const fk = swordFK(fkR, p);
  const w = Math.min(Math.max(p.twoHand, 0), 1);
  if (w <= 0.001) return { armR: fkR, armL: fkL, sword: fk, targets: null };
  const au = swordAuthored(p);
  const sword = { pos: fk.pos.clone().lerp(au.pos, w), quat: fk.quat.clone().slerp(au.quat, w) };
  const R = new THREE.Vector3(0, GRIP_TOP, 0).applyQuaternion(sword.quat).add(sword.pos);
  const L = new THREE.Vector3(0, GRIP_LOW, 0).applyQuaternion(sword.quat).add(sword.pos);
  const ikR = solveArm("R", R);
  const ikL = solveArm("L", L);
  const mix = (a: ArmSolve, b: ArmSolve): ArmSolve => ({
    upper: a.upper.clone().slerp(b.upper, w),
    fore: a.fore.clone().slerp(b.fore, w),
    fist: a.fist.clone().lerp(b.fist, w),
  });
  return { armR: mix(fkR, ikR), armL: mix(fkL, ikL), sword, targets: { R, L } };
}

/** Blade sample points (hips space), guard to tip. */
export function bladePoints(s: SwordXf, step = 0.5): THREE.Vector3[] {
  const out: THREE.Vector3[] = [];
  for (let y = 4.6; y <= 22; y += step) {
    out.push(new THREE.Vector3(0, y * u, 0).applyQuaternion(s.quat).add(s.pos));
  }
  return out;
}

/** True when a hips-space point is inside the helmet (with a small visual margin). */
export function insideHelmet(pt: THREE.Vector3, p: Pose, margin = 0.8 * u): boolean {
  const q = new THREE.Quaternion().setFromEuler(new THREE.Euler(p.headRx, p.headRy, 0)).invert();
  const v = pt.clone().sub(new THREE.Vector3(0, HEAD_PIVOT_Y, 0)).applyQuaternion(q);
  const m = 4 * u + margin;
  return Math.abs(v.x) < m && Math.abs(v.z) < m && v.y > -margin && v.y < 8 * u + margin;
}
