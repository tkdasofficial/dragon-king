export type SwordSocket = "back" | "hand" | "ground";

export const NUM_KEYS = [
  "rootY",
  "rootRx",
  "hipsY",
  "hipsRx",
  "hipsRy",
  "headRx",
  "headRy",
  "armLRx",
  "armLRy",
  "armLRz",
  "elbowL", // elbow: negative bends the forearm forward
  "armRRx",
  "armRRy",
  "armRRz",
  "elbowR",
  "legLRx",
  "legRRx",
  "kneeL",
  "kneeR", // knee: positive bends the shin back
  "cape",
  // two-handed sword, authored directly in hips space (model pixels / radians); hands follow by IK
  "gripX",
  "gripY",
  "gripZ",
  "bladeP",
  "bladeY",
  "bladeR",
  "bladeT",
  "swordRx",
  "swordRz",
  "twoHand", // 0..1: off-hand reaches for the grip (IK in EnemyModel)
] as const;

export type NumKey = (typeof NUM_KEYS)[number];
export type Pose = Record<NumKey, number> & { socket: SwordSocket };

export type Ease = "smooth" | "in" | "out" | "linear";

/** t normalised 0..1; ease shapes the segment ending here. */
export interface Key {
  t: number;
  pose: Pose;
  ease: Ease;
}

export interface Clip {
  id: string;
  label: string;
  duration: number;
  loop: boolean;
  keys: Key[];
  /** Normalised window in which the clip can't be cut off (sword behind the head); a new request waits until it ends. */
  lock?: [number, number];
}
