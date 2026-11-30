import { C, COMBAT_POSE, K } from "../poses";
import type { Clip } from "../types";

export const SLASH_3_CLIP: Clip = {
  id: "slash3",
  label: "Slash 3 (Sweep)",
  duration: 1.1,
  loop: false,
  keys: [
    K(0, COMBAT_POSE),
    // coil: blade level, pointing out to the sword side, edge leading
    K(0.3, C({ gripX: 4, gripY: 9, gripZ: 5, bladeP: 1.45, bladeY: 1.0, bladeT: 1.57, hipsRy: 0.9, headRy: -0.5, hipsY: -0.1, legRRx: 0.35, kneeR: 0.3, kneeL: 0.2, cape: 0.15 }), "out"),
    K(0.4, C({ gripX: 4.2, gripY: 9, gripZ: 4.8, bladeP: 1.45, bladeY: 1.1, bladeT: 1.57, hipsRy: 0.95, headRy: -0.55, hipsY: -0.1, legRRx: 0.35, kneeR: 0.3, kneeL: 0.2, cape: 0.15 })),
    // uncoil: level sweep through the front
    K(0.62, C({ gripX: -1.2, gripY: 9, gripZ: 5, bladeP: 1.5, bladeY: -1.0, bladeT: 1.57, hipsRy: -0.95, headRy: 0.4, hipsY: -0.12, legLRx: -0.5, kneeL: 0.45, legRRx: 0.2, kneeR: 0.2, cape: 0.5 }), "in"),
    K(0.75, C({ gripX: -1.8, gripY: 9, gripZ: 4.4, bladeP: 1.5, bladeY: -1.2, bladeT: 1.57, hipsRy: -1.05, headRy: 0.45, hipsY: -0.12, legLRx: -0.5, kneeL: 0.5, legRRx: 0.2, kneeR: 0.2, cape: 0.4 }), "out"),
    K(0.88, C({ gripX: -1.6, gripY: 9, gripZ: 4.5, bladeP: 1.5, bladeY: -1.15, bladeT: 1.57, hipsRy: -1.0, headRy: 0.45, hipsY: -0.11, legLRx: -0.5, kneeL: 0.48, legRRx: 0.2, kneeR: 0.2, cape: 0.3 })),
    K(1, C({ gripX: -1.8, gripY: 9, gripZ: 4.4, bladeP: 1.5, bladeY: -1.2, bladeT: 1.57, hipsRy: -1.02, headRy: 0.45, hipsY: -0.12, legLRx: -0.5, kneeL: 0.5, legRRx: 0.2, kneeR: 0.2, cape: 0.3 }), "out"),
  ],
};
