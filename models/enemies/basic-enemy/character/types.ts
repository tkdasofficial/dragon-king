import type { RefObject } from "react";
import type * as THREE from "three";
import type { Pose } from "../animations/types";

export interface ArmSolve {
  upper: THREE.Quaternion;
  fore: THREE.Quaternion;
  fist: THREE.Vector3;
}

export interface SwordXf {
  pos: THREE.Vector3;
  quat: THREE.Quaternion;
}

export interface RigSolve {
  armR: ArmSolve;
  armL: ArmSolve;
  sword: SwordXf | null;
  targets: { R: THREE.Vector3; L: THREE.Vector3 } | null;
}

export interface EnemyMaterials {
  silver: THREE.MeshStandardMaterial;
  dark: THREE.MeshStandardMaterial;
  visor: THREE.MeshStandardMaterial;
  blade: THREE.MeshStandardMaterial;
  edge: THREE.MeshStandardMaterial;
  gold: THREE.MeshStandardMaterial;
  grip: THREE.MeshStandardMaterial;
  cloth: THREE.MeshStandardMaterial;
  gem: THREE.MeshStandardMaterial;
}

export interface BoxProps {
  p: [number, number, number];
  s: [number, number, number];
  m: THREE.Material;
}

export interface SwordProps {
  m: EnemyMaterials;
}

export interface EnemyModelProps {
  poseRef: RefObject<Pose>;
}
