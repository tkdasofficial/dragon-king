import { fireOnce, lerpNum, smooth, type AnimationEvaluator } from "./types";

/** A: Idle — slow ominous breathing, pulsing crimson core, grounded stance */
export const evalIdle: AnimationEvaluator = ({ rt, pose, t, phaseBoost }) => {
  const breath = Math.sin(t * 2.0);
  pose.pelvisY = 2.42 + breath * 0.04;
  pose.torsoRx = 0.05 + breath * 0.03;
  pose.headRx = 0.03 - breath * 0.02;
  pose.headRy = Math.sin(t * 0.7) * 0.14;
  pose.lArmRx = -0.18 + breath * 0.04;
  pose.rArmRx = 0.06 - breath * 0.03;
  pose.rArmRz = 0.12;
  pose.rForeRx = -0.24;
  pose.rHandRx = 0.18;
  const flicker = Math.sin(t * 17) > 0.96 ? 0.55 : 0;
  pose.coreIntensity = (1.7 + (breath * 0.5 + 0.5) * 1.1 + flicker) * phaseBoost;
  pose.fragSpread = rt.phase === 2 ? 0.25 : 0;
};

/** B: Awakening — dormant kneel -> head lift -> eyes & core ignite -> rise with hammer */
export const evalAwakening: AnimationEvaluator = ({ rt, vfx, pose, p }) => {
  const headLift = smooth((p - 0.12) / 0.35);
  const coreIgnite = smooth((p - 0.35) / 0.32);
  const hammerLift = smooth((p - 0.55) / 0.42);
  pose.pelvisY = lerpNum(2.14, 2.42, hammerLift);
  pose.torsoRx = lerpNum(0.38, 0.04, hammerLift);
  pose.headRx = lerpNum(0.58, 0.02, headLift);
  pose.lArmRx = lerpNum(0.14, -0.18, hammerLift);
  pose.rArmRx = lerpNum(0.34, 0.06, hammerLift);
  pose.rArmRz = lerpNum(-0.15, 0.12, hammerLift);
  pose.rForeRx = lerpNum(-0.08, -0.24, hammerLift);
  pose.rHandRx = lerpNum(0.45, 0.18, hammerLift);
  pose.lThighRx = lerpNum(-0.28, -0.06, hammerLift);
  pose.lShinRx = lerpNum(0.52, 0.12, hammerLift);
  pose.eyeIntensity = smooth((p - 0.24) / 0.22) * 3.4;
  pose.coreIntensity = coreIgnite * 3.6;
  pose.veinIntensity = coreIgnite * 1.6;
  if (p > 0.46) {
    fireOnce(rt, "awaken_pulse", () => vfx?.spawnShockwave(0, 0, 3.2, 0.7));
  }
};

/** C: Walk — heavy intimidating armored stride with ground impact dust */
export const evalWalk: AnimationEvaluator = ({ rt, vfx, pose, t, duration }) => {
  const cyc = (t / duration) * Math.PI * 2;
  const s = Math.sin(cyc);
  const c = Math.cos(cyc);
  pose.pelvisY = 2.42 - Math.abs(s) * 0.1;
  pose.pelvisRz = s * 0.06;
  pose.torsoRy = -s * 0.1;
  pose.torsoRx = 0.1;
  pose.lThighRx = s * 0.46;
  pose.lShinRx = Math.max(0.06, -c * 0.48);
  pose.rThighRx = -s * 0.46;
  pose.rShinRx = Math.max(0.06, c * 0.48);
  pose.lArmRx = -s * 0.32 - 0.12;
  pose.rArmRx = s * 0.22 + 0.06;
  pose.rArmRz = 0.12;
  const stepIdx = Math.floor((t / duration) * 2);
  if (stepIdx !== rt.stepIndex) {
    rt.stepIndex = stepIdx;
    const footX = stepIdx % 2 === 0 ? -0.58 : 0.58;
    vfx?.spawnImpactBurst(footX, 0.08, 0.15, 6, 0x8a141c, 1.4);
  }
};

/** D: Charge — forward-leaning unstoppable juggernaut rush */
export const evalCharge: AnimationEvaluator = ({ rt, vfx, pose, t, p, phaseBoost }) => {
  const recover = smooth((p - 0.78) / 0.22);
  const run = 1 - recover;
  const cyc = t * 8.5;
  const s = Math.sin(cyc);
  pose.torsoRx = lerpNum(0.42, 0.05, recover);
  pose.pelvisY = 2.28 + Math.abs(s) * 0.12 * run + recover * 0.14;
  pose.pelvisZ = Math.sin(p * Math.PI) * 0.55;
  pose.lThighRx = s * 0.72 * run;
  pose.rThighRx = -s * 0.72 * run;
  pose.lShinRx = Math.max(0.12, -Math.cos(cyc) * 0.65) * run;
  pose.rShinRx = Math.max(0.12, Math.cos(cyc) * 0.65) * run;
  pose.lArmRx = (-0.5 - s * 0.45) * run - 0.18 * recover;
  pose.rArmRx = (-0.55 + s * 0.25) * run + 0.06 * recover;
  pose.rArmRz = 0.12;
  pose.coreIntensity = (3.4 * run + 2.0 * recover) * phaseBoost;
  if (p > 0.22 && p < 0.75) {
    const stepIdx = Math.floor(t * 4.2);
    if (stepIdx !== rt.stepIndex) {
      rt.stepIndex = stepIdx;
      vfx?.spawnImpactBurst(stepIdx % 2 === 0 ? -0.6 : 0.6, 0.08, pose.pelvisZ, 8, 0xd91a28, 2.0);
    }
  }
};