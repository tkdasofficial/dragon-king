import type { Ease, Key, Pose } from "./types";

export const BASE_POSE: Pose = {
  rootY: 0,
  rootRx: 0,
  hipsY: 0,
  hipsRx: 0,
  hipsRy: 0,
  headRx: 0,
  headRy: 0,
  armLRx: 0,
  armLRy: 0,
  armLRz: 0,
  elbowL: -0.15,
  armRRx: 0,
  armRRy: 0,
  armRRz: 0,
  elbowR: -0.15,
  legLRx: 0,
  legRRx: 0,
  kneeL: 0.03,
  kneeR: 0.03,
  cape: 0.05,
  gripX: 0,
  gripY: 8.5,
  gripZ: 6.5,
  bladeP: 0.3,
  bladeY: 0,
  bladeR: 0,
  bladeT: 0,
  swordRx: Math.PI / 2,
  swordRz: 0,
  twoHand: 0,
  socket: "back",
};

export const P = (p: Partial<Pose>, from: Pose = BASE_POSE): Pose => ({ ...from, ...p });

/** Both hands on the hilt, blade raised upward. */
export const COMBAT_POSE = P({
  socket: "hand",
  armRRx: -1.45,
  armRRz: -0.45,
  elbowR: -0.55,
  armLRx: -1.45,
  armLRz: 0.45,
  elbowL: -0.55,
  twoHand: 1,
  swordRx: 2.45,
  swordRz: 0.45,
  legLRx: -0.3,
  kneeL: 0.25,
  legRRx: 0.25,
  kneeR: 0.35,
  hipsY: -0.06,
  hipsRx: 0.05,
  cape: 0.1,
});

/** One hand, blade pointed down and forward. */
export const LOWERED_POSE = P({
  socket: "hand",
  armRRx: -0.25,
  armRRz: 0.05,
  elbowR: -0.35,
  swordRx: 2.75,
  armLRx: -0.1,
  armLRz: 0.1,
  elbowL: -0.3,
  hipsRx: 0.08,
  kneeL: 0.12,
  kneeR: 0.18,
  hipsY: -0.02,
});

/** Hand reaching behind the head to the hilt on the back. */
export const OVER_SHOULDER = P({
  armRRx: -2.7,
  armRRz: 0.35,
  elbowR: -1.6,
  headRy: 0.25,
  armLRx: -0.2,
  hipsRy: 0.15,
});

export const SLASH_LOW = P(
  {
    gripX: 1.2,
    gripY: 6,
    gripZ: 5.6,
    bladeP: 1.85,
    hipsRx: 0.3,
    legLRx: -0.55,
    kneeL: 0.5,
    legRRx: 0.4,
    kneeR: 0.3,
    hipsY: -0.12,
    cape: 0.35,
  },
  COMBAT_POSE,
);

export const K = (t: number, pose: Pose, ease: Ease = "smooth"): Key => ({ t, pose, ease });

export const C = (p: Partial<Pose>): Pose => P(p, COMBAT_POSE);

/** Gait cycle: contact -> passing (swing knee bends) -> contact -> passing. */
export const gait = (
  leg: number,
  arm: number,
  knee: number,
  elbow: number,
  extra: Partial<Pose>,
  bob: number,
): Key[] => {
  const a = (l: number) => ({
    legLRx: l * leg,
    legRRx: -l * leg,
    armLRx: -l * arm,
    armRRx: l * arm,
    elbowL: elbow,
    elbowR: elbow,
    kneeL: 0.08,
    kneeR: 0.08,
    ...extra,
  });
  return [
    K(0, P({ ...a(1), hipsY: -bob * 0.4 })),
    K(0.25, P({ legLRx: -0.1, legRRx: 0.1, kneeL: knee, kneeR: 0.1, armLRx: 0, armRRx: 0, elbowL: elbow, elbowR: elbow, ...extra, hipsY: bob })),
    K(0.5, P({ ...a(-1), hipsY: -bob * 0.4 })),
    K(0.75, P({ legLRx: 0.1, legRRx: -0.1, kneeL: 0.1, kneeR: knee, armLRx: 0, armRRx: 0, elbowL: elbow, elbowR: elbow, ...extra, hipsY: bob })),
    K(1, P({ ...a(1), hipsY: -bob * 0.4 })),
  ];
};
