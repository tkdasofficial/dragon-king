import { C, COMBAT_POSE, K } from "../poses";
import type { Clip } from "../types";

export const SLASH_2_CLIP: Clip = {
  id: "slash2",
  label: "Slash 2 (Diagonal)",
  duration: 1.0,
  loop: false,
  keys: [
    K(0, COMBAT_POSE),
    K(0.15, C({ gripX: 1.5, gripY: 12, gripZ: 6.5, bladeP: 0, bladeR: -0.3, hipsRy: 0.2, headRy: -0.1 })),
    // wind-up high on the sword side, tip leaning outward (away from the helmet)
    K(0.36, C({ gripX: 3, gripY: 14, gripZ: 5.5, bladeP: -0.1, bladeR: -0.6, hipsRy: 0.5, headRy: -0.2, legRRx: 0.35, kneeR: 0.3, cape: 0.2 }), "out"),
    K(0.44, C({ gripX: 3.2, gripY: 14.3, gripZ: 5.5, bladeP: -0.12, bladeR: -0.65, hipsRy: 0.55, headRy: -0.25, legRRx: 0.35, kneeR: 0.3, cape: 0.2 })),
    // cut down across the body to the opposite hip
    K(0.6, C({ gripX: 0, gripY: 6.8, gripZ: 6, bladeP: 1.45, bladeR: 0.6, hipsRy: -0.6, hipsRx: 0.22, headRy: 0.2, legLRx: -0.5, kneeL: 0.45, legRRx: 0.4, kneeR: 0.3, hipsY: -0.08, cape: 0.5 }), "in"),
    K(0.72, C({ gripX: 0.3, gripY: 6, gripZ: 5.2, bladeP: 1.75, bladeR: 0.7, hipsRy: -0.68, hipsRx: 0.26, headRy: 0.2, legLRx: -0.5, kneeL: 0.5, legRRx: 0.4, kneeR: 0.3, hipsY: -0.1, cape: 0.35 }), "out"),
    K(0.86, C({ gripX: 0.3, gripY: 6.2, gripZ: 5.2, bladeP: 1.7, bladeR: 0.68, hipsRy: -0.64, hipsRx: 0.24, headRy: 0.2, legLRx: -0.5, kneeL: 0.48, legRRx: 0.4, kneeR: 0.3, hipsY: -0.1, cape: 0.3 })),
    K(1, C({ gripX: 0.3, gripY: 6, gripZ: 5.2, bladeP: 1.75, bladeR: 0.7, hipsRy: -0.66, hipsRx: 0.25, headRy: 0.2, legLRx: -0.5, kneeL: 0.5, legRRx: 0.4, kneeR: 0.3, hipsY: -0.1, cape: 0.3 }), "out"),
  ],
};
