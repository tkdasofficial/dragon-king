import { C, COMBAT_POSE, K, SLASH_LOW } from "../poses";
import type { Clip } from "../types";

export const RECOVER_CLIP: Clip = {
  id: "recover",
  label: "Attack Recovery",
  duration: 0.9,
  loop: false,
  keys: [
    K(0, SLASH_LOW),
    K(0.45, C({ gripX: 0.8, gripY: 7.5, gripZ: 6.2, bladeP: 0.9, hipsRx: 0.12, hipsY: -0.08, kneeL: 0.35 })),
    K(0.8, C({ hipsY: -0.07 }), "out"),
    K(1, COMBAT_POSE),
  ],
};
