import { C, COMBAT_POSE, K } from "../poses";
import type { Clip } from "../types";

export const HIT_CLIP: Clip = {
  id: "hit",
  label: "Hit Reaction",
  duration: 0.8,
  loop: false,
  keys: [
    K(0, COMBAT_POSE),
    K(0.12, C({ hipsRx: -0.45, headRx: -0.5, gripY: 10, gripZ: 6, bladeP: -0.05, legRRx: 0.4, kneeR: 0.45, hipsY: 0.02, cape: 0.45 }), "out"),
    K(0.4, C({ hipsRx: 0.15, headRx: 0.12, hipsY: -0.1, kneeL: 0.4, kneeR: 0.5, cape: 0.2 })),
    K(1, COMBAT_POSE, "out"),
  ],
};
