import { fireOnce, lerpNum, smooth, type AnimationEvaluator } from "./types";

/** J: Hit Reaction — brief armored recoil with core flicker */
export const evalHit: AnimationEvaluator = ({ pose, t, p, phaseBoost }) => {
  const recoil = Math.sin(p * Math.PI);
  pose.pelvisZ = -0.26 * recoil;
  pose.torsoRx = -0.28 * recoil;
  pose.torsoRy = 0.26 * recoil;
  pose.headRx = -0.35 * recoil;
  pose.lArmRx = -0.18 - 0.45 * recoil;
  pose.rArmRx = -0.32 + 0.35 * recoil;
  pose.coreIntensity = (Math.sin(t * 48) > 0 ? 0.5 : 3.2) * phaseBoost;
};

/** K: Stagger — heavy balance break with unstable core surge */
export const evalStagger: AnimationEvaluator = ({ pose, t, p, phaseBoost }) => {
  const bend = Math.sin(p * Math.PI);
  const wobble = Math.sin(t * 14) * 0.08 * bend;
  pose.pelvisY = 2.42 - 0.32 * bend;
  pose.pelvisRz = wobble;
  pose.torsoRx = 0.46 * bend;
  pose.headRx = 0.42 * bend;
  pose.rArmRx = lerpNum(-0.32, 0.38, bend);
  pose.lArmRx = lerpNum(-0.18, 0.34, bend);
  pose.coreIntensity = (0.4 + Math.abs(Math.sin(t * 28)) * 2.8) * phaseBoost;
  pose.veinIntensity = 0.5 + Math.abs(Math.cos(t * 24)) * 1.4;
};

/** L: Phase II Transition — abyssal roar, shockwave eruption, expanded fragments */
export const evalPhaseTransition: AnimationEvaluator = ({ rt, vfx, pose, p }) => {
  rt.phase = 2;
  const chargeUp = smooth(p / 0.38);
  const roar = smooth((p - 0.38) / 0.25) * (1 - smooth((p - 0.78) / 0.22));
  pose.pelvisY = 2.42 - 0.16 * chargeUp + 0.2 * roar;
  pose.torsoRx = 0.26 * chargeUp - 0.52 * roar;
  pose.headRx = 0.28 * chargeUp - 0.62 * roar;
  pose.lArmRx = -0.2 - 0.9 * roar;
  pose.lArmRz = 0.14 + 0.95 * roar;
  pose.rArmRx = -0.3 - 1.1 * roar;
  pose.rArmRz = -0.14 - 0.85 * roar;
  pose.coreIntensity = 2.5 + chargeUp * 3.5 + roar * 2.5;
  pose.eyeIntensity = 3.2 + roar * 2.8;
  pose.veinIntensity = 1.6 + roar * 2.6;
  pose.fragSpread = 0.25 + roar * 0.75;
  if (p > 0.45) {
    fireOnce(rt, "phase_shockwave", () => {
      vfx?.spawnShockwave(0, 0, 7.2, 1.0);
      vfx?.spawnImpactBurst(0, 2.2, 0.5, 22, 0xff1a2a, 4.5);
    });
  }
};

/** M: Death — permanent defeat, drops warhammer, powers down and collapses */
export const evalDeath: AnimationEvaluator = ({ rig, rt, vfx, pose, t, p }) => {
  const kneel = smooth(p / 0.42);
  const collapse = smooth((p - 0.46) / 0.44);
  const powerDown = 1 - smooth((p - 0.3) / 0.55);
  const flicker = p > 0.25 && p < 0.75 && Math.sin(t * 36) > 0.5 ? 0.5 : 0;

  if (p > 0.24) {
    fireOnce(rt, "drop_hammer", () => rig.detachWeaponToRoot());
  }

  pose.pelvisY = lerpNum(2.42, 1.48, kneel) - collapse * 0.96;
  pose.pelvisRx = collapse * 1.42;
  pose.pelvisRz = kneel * 0.14 + collapse * 0.18;
  pose.torsoRx = kneel * 0.48 + collapse * 0.15;
  pose.headRx = kneel * 0.5 + collapse * 0.22;
  pose.lArmRx = kneel * 0.4 - collapse * 0.6;
  pose.lArmRz = 0.2 + collapse * 0.65;
  pose.rArmRx = kneel * 0.35 - collapse * 0.75;
  pose.rArmRz = -0.2 - collapse * 0.55;
  pose.lThighRx = -kneel * 0.9 + collapse * 0.45;
  pose.lShinRx = kneel * 1.6 - collapse * 1.1;
  pose.rThighRx = -kneel * 0.55 + collapse * 0.2;
  pose.rShinRx = kneel * 1.1 - collapse * 0.7;
  pose.coreIntensity = Math.max(0, powerDown * 2.2 + flicker);
  pose.eyeIntensity = Math.max(0, powerDown * 2.8 + flicker);
  pose.veinIntensity = Math.max(0, powerDown * 1.2);

  if (p > 0.85) {
    fireOnce(rt, "death_thud", () => vfx?.spawnImpactBurst(0, 0.2, 0.8, 14, 0x551218, 2.2));
  }
};