import { C, COMBAT_POSE, K, P, SLASH_LOW } from "../poses";
import type { Clip } from "../types";

// Two-handed clips author the SWORD (grip centre + blade angles); both arms solve to it with IK,
// so the elbows bend naturally and both fists stay on the hilt.
export const SLASH_1_CLIP: Clip = {
  id: "slash1",
  label: "Slash 1 (Overhead)",
  duration: 1.0,
  loop: false,
  keys: [
    K(0, COMBAT_POSE),
    K(0.15, C({ gripX: 0.5, gripY: 12, gripZ: 6.5, bladeP: 0.05, hipsRy: 0.1, headRx: -0.05 })),
    // wind-up: hands above the brow, blade upright in front of the helmet, torso leaning back
    K(0.36, C({ gripX: 0.8, gripY: 14.5, gripZ: 6.6, bladeP: -0.02, hipsRx: -0.16, hipsRy: 0.15, headRx: 0.1, legLRx: -0.2, legRRx: 0.3, kneeR: 0.2, cape: 0.2 }), "out"),
    K(0.44, C({ gripX: 0.8, gripY: 14.8, gripZ: 6.6, bladeP: -0.04, hipsRx: -0.18, hipsRy: 0.16, headRx: 0.12, legLRx: -0.2, legRRx: 0.3, kneeR: 0.2, cape: 0.2 })),
    // explosive chop: elbows extend, blade arcs forward
    K(0.58, C({ gripX: 1, gripY: 7, gripZ: 6.5, bladeP: 1.5, hipsRx: 0.25, legLRx: -0.55, kneeL: 0.5, legRRx: 0.4, kneeR: 0.3, hipsY: -0.1, cape: 0.5 }), "in"),
    K(0.7, SLASH_LOW, "out"),
    K(0.84, P({ hipsRx: 0.27, hipsY: -0.11, gripY: 6.2, bladeP: 1.8 }, SLASH_LOW)),
    K(1, SLASH_LOW, "out"),
  ],
};
