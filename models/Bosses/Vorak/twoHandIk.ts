import * as THREE from "three";

const _targetLocal = new THREE.Vector3();
const _dir = new THREE.Vector3();
const _pole = new THREE.Vector3();
const _bendAxis = new THREE.Vector3();
const _elbowDir = new THREE.Vector3();
const _upperDir = new THREE.Vector3();
const _xAxis = new THREE.Vector3();
const _yAxis = new THREE.Vector3();
const _zAxis = new THREE.Vector3();
const _rotMat = new THREE.Matrix4();
const _ikQuat = new THREE.Quaternion();
const _fkQuat = new THREE.Quaternion();

/**
 * Zero-allocation symmetric analytic 2-bone IK for Vorak's left (-1) or right (+1) arm.
 * Locks both clawed hands onto the Abyssal Warhammer shaft grips during two-handed attacks.
 */
export function solveArmToGripIK(
  side: -1 | 1,
  shoulder: THREE.Object3D,
  upperArm: THREE.Object3D,
  forearm: THREE.Object3D,
  targetWorldPos: THREE.Vector3,
  weight: number,
): void {
  if (weight <= 0.001) return;

  const L1 = 0.9;
  const L2 = 1.34;

  shoulder.updateMatrixWorld(true);
  _targetLocal.copy(targetWorldPos);
  shoulder.worldToLocal(_targetLocal);
  _targetLocal.sub(upperArm.position);

  const rawDist = _targetLocal.length();
  if (rawDist < 0.001) return;

  const minDist = Math.abs(L1 - L2) + 0.05;
  const maxDist = L1 + L2 - 0.02;
  const d = Math.max(minDist, Math.min(maxDist, rawDist));

  _dir.copy(_targetLocal).divideScalar(rawDist);

  const cosAlpha = Math.max(-1, Math.min(1, (L1 * L1 + d * d - L2 * L2) / (2 * L1 * d)));
  const cosBeta = Math.max(-1, Math.min(1, (L1 * L1 + L2 * L2 - d * d) / (2 * L1 * L2)));
  const alpha = Math.acos(cosAlpha);
  const bendAngle = Math.PI - Math.acos(cosBeta);

  _pole.set(side * 0.92, -0.25, -0.32).normalize();
  _elbowDir.copy(_pole).addScaledVector(_dir, -_pole.dot(_dir));
  if (_elbowDir.lengthSq() < 1e-4) {
    _elbowDir.set(side, 0, 0);
  } else {
    _elbowDir.normalize();
  }

  _upperDir
    .copy(_dir)
    .multiplyScalar(Math.cos(alpha))
    .addScaledVector(_elbowDir, Math.sin(alpha))
    .normalize();

  _yAxis.copy(_upperDir).negate();
  _zAxis.copy(_dir).addScaledVector(_upperDir, -_dir.dot(_upperDir));
  if (_zAxis.lengthSq() < 1e-4) {
    _zAxis.copy(_elbowDir).negate();
  } else {
    _zAxis.normalize();
  }
  _xAxis.crossVectors(_yAxis, _zAxis).normalize();
  _zAxis.crossVectors(_xAxis, _yAxis).normalize();

  _bendAxis.copy(_xAxis);
  _rotMat.makeBasis(_bendAxis, _yAxis, _zAxis);
  _ikQuat.setFromRotationMatrix(_rotMat);

  const w = Math.max(0, Math.min(1, weight));
  _fkQuat.copy(upperArm.quaternion);
  upperArm.quaternion.copy(_fkQuat).slerp(_ikQuat, w);

  const fkForeX = forearm.rotation.x;
  const ikForeX = -bendAngle;
  forearm.rotation.x = fkForeX + (ikForeX - fkForeX) * w;
}

export function solveLeftArmTwoHandIK(
  leftShoulder: THREE.Object3D,
  leftUpperArm: THREE.Object3D,
  leftForearm: THREE.Object3D,
  targetWorldPos: THREE.Vector3,
  weight: number,
): void {
  solveArmToGripIK(-1, leftShoulder, leftUpperArm, leftForearm, targetWorldPos, weight);
}