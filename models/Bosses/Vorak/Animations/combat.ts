import { fireOnce, lerpNum, smooth, type AnimationEvaluator } from "./types";

/** E: Hammer Strike — central-axis two-handed overhead smash with full back arch & forward bend */
export const evalBasicAttack: AnimationEvaluator = ({
  rig,
  rt,
  vfx,
  pose,
  p,
  phaseBoost,
  strikeWorldPos,
}) => {
  pose.useCenterWeapon = p < 0.92;
  pose.centerX = 0;
  if (p < 0.34) {
    const k = smooth(p / 0.34);
    pose.pelvisY = lerpNum(2.42, 2.48, k);
    pose.torsoRx = lerpNum(0.04, -0.44, k);
    pose.centerY = lerpNum(1.28, 2.18, k);
    pose.centerZ = lerpNum(1.28, 1.18, k);
    pose.centerRx = lerpNum(0.25, -0.22, k);
    pose.coreIntensity = lerpNum(2.1, 3.8, k) * phaseBoost;
  } else if (p < 0.48) {
    const k = smooth((p - 0.34) / 0.14);
    pose.pelvisY = lerpNum(2.48, 1.94, k);
    pose.pelvisZ = lerpNum(0, 0.18, k);
    pose.torsoRx = lerpNum(-0.44, 0.88, k);
    pose.centerY = lerpNum(2.18, 0.92, k);
    pose.centerZ = lerpNum(1.18, 1.68, k);
    pose.centerRx = lerpNum(-0.22, 0.92, k);
    pose.lThighRx = lerpNum(-0.06, -0.58, k);
    pose.lShinRx = lerpNum(0.12, 1.02, k);
    pose.rThighRx = lerpNum(0.06, -0.4, k);
    pose.rShinRx = lerpNum(0.08, 0.82, k);
    pose.coreIntensity = 4.2 * phaseBoost;
  } else if (p < 0.7) {
    pose.pelvisY = 1.94;
    pose.pelvisZ = 0.18;
    pose.torsoRx = 0.88;
    pose.centerY = 0.92;
    pose.centerZ = 1.68;
    pose.centerRx = 0.92;
    pose.lThighRx = -0.58;
    pose.lShinRx = 1.02;
    pose.rThighRx = -0.4;
    pose.rShinRx = 0.82;
    pose.coreIntensity = 4.4 * phaseBoost;
    if (p > 0.49) {
      fireOnce(rt, "basic_hit", () => {
        rig.root.updateMatrixWorld(true);
        rig.strikeFaceAnchor.getWorldPosition(strikeWorldPos);
        vfx?.spawnShockwave(0, strikeWorldPos.z, 3.2, 0.55);
        vfx?.spawnImpactBurst(0, 0.08, strikeWorldPos.z, 16, 0xe61c2c, 2.9);
      });
    }
  } else {
    const k = smooth((p - 0.7) / 0.3);
    pose.pelvisY = lerpNum(1.94, 2.42, k);
    pose.pelvisZ = lerpNum(0.18, 0, k);
    pose.torsoRx = lerpNum(0.88, 0.04, k);
    pose.centerY = lerpNum(0.92, 1.28, k);
    pose.centerZ = lerpNum(1.68, 1.28, k);
    pose.centerRx = lerpNum(0.92, 0.25, k);
    pose.lThighRx = lerpNum(-0.58, -0.06, k);
    pose.lShinRx = lerpNum(1.02, 0.12, k);
    pose.rThighRx = lerpNum(-0.4, 0.06, k);
    pose.rShinRx = lerpNum(0.82, 0.08, k);
  }
};

/** F: Ground Slam — heavy earth-shattering two-handed slam with charge tremble & deep bend */
export const evalGroundSlam: AnimationEvaluator = ({
  rig,
  rt,
  vfx,
  pose,
  t,
  p,
  phaseBoost,
  strikeWorldPos,
}) => {
  pose.useCenterWeapon = p < 0.94;
  pose.centerX = 0;
  if (p < 0.32) {
    const k = smooth(p / 0.32);
    pose.pelvisY = lerpNum(2.42, 2.56, k);
    pose.torsoRx = lerpNum(0.04, -0.54, k);
    pose.centerY = lerpNum(1.28, 2.28, k);
    pose.centerZ = lerpNum(1.28, 1.16, k);
    pose.centerRx = lerpNum(0.25, -0.28, k);
    pose.coreIntensity = lerpNum(2.2, 4.6, k) * phaseBoost;
  } else if (p < 0.46) {
    pose.pelvisY = 2.56 + Math.sin(t * 32) * 0.025;
    pose.torsoRx = -0.54;
    pose.centerY = 2.28;
    pose.centerZ = 1.16;
    pose.centerRx = -0.28 + Math.sin(t * 28) * 0.03;
    pose.coreIntensity = 5.0 * phaseBoost;
  } else if (p < 0.58) {
    const k = smooth((p - 0.46) / 0.12);
    pose.pelvisY = lerpNum(2.56, 1.9, k);
    pose.pelvisZ = lerpNum(0, 0.22, k);
    pose.torsoRx = lerpNum(-0.54, 0.9, k);
    pose.centerY = lerpNum(2.28, 0.9, k);
    pose.centerZ = lerpNum(1.16, 1.68, k);
    pose.centerRx = lerpNum(-0.28, 0.9, k);
    pose.lThighRx = -0.62 * k;
    pose.lShinRx = 1.08 * k;
    pose.rThighRx = -0.44 * k;
    pose.rShinRx = 0.88 * k;
    pose.coreIntensity = 5.5 * phaseBoost;
  } else if (p < 0.78) {
    pose.pelvisY = 1.9;
    pose.pelvisZ = 0.22;
    pose.torsoRx = 0.9;
    pose.centerY = 0.9;
    pose.centerZ = 1.68;
    pose.centerRx = 0.9;
    pose.lThighRx = -0.62;
    pose.lShinRx = 1.08;
    pose.rThighRx = -0.44;
    pose.rShinRx = 0.88;
    pose.coreIntensity = 5.5 * phaseBoost;
    if (p > 0.59) {
      fireOnce(rt, "slam_impact", () => {
        rig.root.updateMatrixWorld(true);
        rig.strikeFaceAnchor.getWorldPosition(strikeWorldPos);
        vfx?.spawnShockwave(0, strikeWorldPos.z, 6.5, 0.85);
        vfx?.spawnImpactBurst(0, 0.08, strikeWorldPos.z, 26, 0xff1e2d, 4.5);
      });
    }
  } else {
    const k = smooth((p - 0.78) / 0.22);
    pose.pelvisY = lerpNum(1.9, 2.42, k);
    pose.pelvisZ = lerpNum(0.22, 0, k);
    pose.torsoRx = lerpNum(0.9, 0.04, k);
    pose.centerY = lerpNum(0.9, 1.28, k);
    pose.centerZ = lerpNum(1.68, 1.28, k);
    pose.centerRx = lerpNum(0.9, 0.25, k);
    pose.lThighRx = lerpNum(-0.62, -0.06, k);
    pose.lShinRx = lerpNum(1.08, 0.12, k);
    pose.rThighRx = lerpNum(-0.44, 0.06, k);
    pose.rShinRx = lerpNum(0.88, 0.08, k);
  }
};

/** G: Hammer Sweep — full-body two-handed horizontal cleave with forward back bend */
export const evalHorizontalSweep: AnimationEvaluator = ({
  rig,
  rt,
  vfx,
  pose,
  p,
  phaseBoost,
  strikeWorldPos,
}) => {
  pose.useCenterWeapon = p < 0.92;
  if (p < 0.34) {
    const k = smooth(p / 0.34);
    pose.pelvisY = lerpNum(2.42, 2.18, k);
    pose.pelvisZ = lerpNum(0, -0.1, k);
    pose.pelvisRy = lerpNum(0, 0.3, k);
    pose.torsoRy = lerpNum(0, 0.64, k);
    pose.torsoRx = lerpNum(0.04, 0.6, k);
    pose.headRy = lerpNum(0, -0.38, k);
    pose.centerX = lerpNum(0, 0.18, k);
    pose.centerY = lerpNum(1.28, 1.12, k);
    pose.centerZ = lerpNum(1.28, 1.64, k);
    pose.centerRx = lerpNum(0.25, 0.9, k);
    pose.centerRz = lerpNum(0, -0.68, k);
    pose.centerSpinY = lerpNum(0, -Math.PI / 2, k);
    pose.lThighRx = lerpNum(-0.06, -0.26, k);
    pose.lShinRx = lerpNum(0.12, 0.48, k);
    pose.rThighRx = lerpNum(0.06, 0.2, k);
    pose.rShinRx = lerpNum(0.08, 0.32, k);
    pose.coreIntensity = lerpNum(2.2, 4.0, k) * phaseBoost;
  } else if (p < 0.58) {
    const k = smooth((p - 0.34) / 0.24);
    pose.pelvisY = lerpNum(2.18, 2.12, k);
    pose.pelvisZ = lerpNum(-0.1, 0.24, k);
    pose.pelvisRy = lerpNum(0.3, -0.3, k);
    pose.torsoRy = lerpNum(0.64, -0.64, k);
    pose.torsoRx = lerpNum(0.6, 0.68, k);
    pose.headRy = lerpNum(-0.38, 0.48, k);
    pose.centerX = lerpNum(0.18, -0.14, k);
    pose.centerY = lerpNum(1.12, 1.08, k);
    pose.centerZ = 1.66;
    pose.centerRx = lerpNum(0.9, 0.86, k);
    pose.centerRz = lerpNum(-0.68, 0.68, k);
    pose.centerSpinY = -Math.PI / 2;
    pose.lThighRx = lerpNum(-0.26, -0.4, k);
    pose.lShinRx = lerpNum(0.48, 0.72, k);
    pose.rThighRx = lerpNum(0.2, 0.26, k);
    pose.rShinRx = lerpNum(0.32, 0.36, k);
    pose.coreIntensity = 4.9 * phaseBoost;
    const spawnSweepSpark = (key: string, count: number) => {
      fireOnce(rt, key, () => {
        rig.root.updateMatrixWorld(true);
        rig.strikeFaceAnchor.getWorldPosition(strikeWorldPos);
        vfx?.spawnImpactBurst(
          strikeWorldPos.x,
          strikeWorldPos.y,
          strikeWorldPos.z,
          count,
          0xe61c2c,
          3.0,
        );
      });
    };
    if (p > 0.41) spawnSweepSpark("sweep_arc_1", 8);
    if (p > 0.47) spawnSweepSpark("sweep_arc_2", 14);
    if (p > 0.53) spawnSweepSpark("sweep_arc_3", 10);
  } else if (p < 0.72) {
    const k = smooth((p - 0.58) / 0.14);
    pose.pelvisY = 2.12;
    pose.pelvisZ = 0.24;
    pose.pelvisRy = lerpNum(-0.3, -0.34, k);
    pose.torsoRy = lerpNum(-0.64, -0.68, k);
    pose.torsoRx = 0.68;
    pose.headRy = 0.52;
    pose.centerX = -0.14;
    pose.centerY = 1.08;
    pose.centerZ = 1.66;
    pose.centerRx = 0.86;
    pose.centerRz = lerpNum(0.68, 0.74, k);
    pose.centerSpinY = -Math.PI / 2;
    pose.lThighRx = -0.4;
    pose.lShinRx = 0.72;
    pose.rThighRx = 0.26;
    pose.rShinRx = 0.36;
    pose.coreIntensity = 4.2 * phaseBoost;
  } else {
    const k = smooth((p - 0.72) / 0.28);
    pose.pelvisY = lerpNum(2.12, 2.42, k);
    pose.pelvisZ = lerpNum(0.24, 0, k);
    pose.pelvisRy = lerpNum(-0.34, 0, k);
    pose.torsoRy = lerpNum(-0.68, 0, k);
    pose.torsoRx = lerpNum(0.68, 0.04, k);
    pose.headRy = lerpNum(0.52, 0, k);
    pose.centerX = lerpNum(-0.14, 0, k);
    pose.centerY = lerpNum(1.08, 1.28, k);
    pose.centerZ = lerpNum(1.66, 1.28, k);
    pose.centerRx = lerpNum(0.86, 0.25, k);
    pose.centerRz = lerpNum(0.74, 0, k);
    pose.centerSpinY = lerpNum(-Math.PI / 2, 0, k);
    pose.lThighRx = lerpNum(-0.4, -0.06, k);
    pose.lShinRx = lerpNum(0.72, 0.12, k);
    pose.rThighRx = lerpNum(0.26, 0.06, k);
    pose.rShinRx = lerpNum(0.36, 0.08, k);
  }
};

/** H: Stomp — crushing armored foot slam with shockwave */
export const evalStomp: AnimationEvaluator = ({ rt, vfx, pose, p, phaseBoost }) => {
  if (p < 0.42) {
    const k = smooth(p / 0.42);
    pose.pelvisY = lerpNum(2.42, 2.52, k);
    pose.pelvisRz = lerpNum(0, 0.12, k);
    pose.lThighRx = lerpNum(-0.06, -1.18, k);
    pose.lShinRx = lerpNum(0.12, 1.05, k);
    pose.torsoRx = -0.14 * k;
  } else if (p < 0.58) {
    const k = smooth((p - 0.42) / 0.16);
    pose.pelvisY = lerpNum(2.52, 2.24, k);
    pose.lThighRx = lerpNum(-1.18, 0.08, k);
    pose.lShinRx = lerpNum(1.05, 0.12, k);
    pose.torsoRx = lerpNum(-0.14, 0.24, k);
    pose.coreIntensity = 4.0 * phaseBoost;
    if (p > 0.54) {
      fireOnce(rt, "stomp_hit", () => {
        vfx?.spawnShockwave(-0.58, 0.3, 3.8, 0.65);
        vfx?.spawnImpactBurst(-0.58, 0.1, 0.3, 14, 0xe61c2c, 2.8);
      });
    }
  } else {
    const k = smooth((p - 0.58) / 0.42);
    pose.pelvisY = lerpNum(2.24, 2.42, k);
    pose.torsoRx = lerpNum(0.24, 0.04, k);
  }
};

/** I: Defend — two-handed diagonal warhammer guard brace */
export const evalDefend: AnimationEvaluator = ({ rt, vfx, pose, p }) => {
  const guardIn = smooth(p / 0.22);
  const guardOut = smooth((p - 0.78) / 0.22);
  const hold = guardIn * (1 - guardOut);
  pose.useCenterWeapon = hold > 0.08;
  pose.centerX = 0;
  pose.centerY = 1.06;
  pose.centerZ = 1.12;
  pose.centerRx = 0.24;
  pose.centerRz = 0.88 * hold;
  pose.pelvisY = 2.42 - 0.16 * hold;
  pose.torsoRx = 0.16 * hold;
  if (p > 0.42) {
    fireOnce(rt, "defend_spark_1", () => vfx?.spawnImpactBurst(0.1, 2.9, 1.2, 9, 0xd8d0cc, 2.2));
  }
  if (p > 0.64) {
    fireOnce(rt, "defend_spark_2", () => vfx?.spawnImpactBurst(-0.2, 2.7, 1.2, 7, 0xe61c2c, 1.9));
  }
};