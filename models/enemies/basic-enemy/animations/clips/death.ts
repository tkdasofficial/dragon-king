import { C, COMBAT_POSE, K, P } from "../poses";
import type { Clip } from "../types";

export const DEATH_CLIP: Clip = {
  id: "death",
  label: "Death",
  duration: 2.2,
  loop: false,
  keys: [
    K(0, COMBAT_POSE),
    K(0.1, C({ hipsRx: -0.4, headRx: -0.5, gripY: 10, gripZ: 6, bladeP: -0.05, cape: 0.4 }), "out"),
    // sword falls, knees buckle
    K(0.28, P({ socket: "ground", hipsRx: 0.4, hipsY: -0.25, headRx: 0.4, armRRx: -0.3, armLRx: -0.3, armRRz: 0.3, armLRz: -0.3, elbowL: -0.25, elbowR: -0.25, legLRx: -0.6, legRRx: -0.6, kneeL: 0.95, kneeR: 0.95 })),
    K(0.42, P({ socket: "ground", hipsRx: 0.5, hipsY: -0.35, headRx: 0.5, armRRx: -0.2, armLRx: -0.2, armRRz: 0.25, armLRz: -0.25, elbowL: -0.2, elbowR: -0.2, legLRx: -0.9, legRRx: -0.9, kneeL: 1.3, kneeR: 1.3 }), "out"),
    // topples backward
    K(0.78, P({ socket: "ground", rootRx: -1.5, rootY: 0.25, armRRx: -2.7, armLRx: -2.7, armRRz: 0.6, armLRz: -0.6, elbowL: -0.3, elbowR: -0.3, headRx: -0.25, headRy: 0.4, legLRx: 0.2, kneeL: 0.25, kneeR: 0.1, cape: 0 }), "in"),
    K(0.87, P({ socket: "ground", rootRx: -1.42, rootY: 0.29, armRRx: -2.6, armLRx: -2.8, armRRz: 0.6, armLRz: -0.6, elbowL: -0.4, elbowR: -0.35, headRx: -0.2, headRy: 0.5, legLRx: 0.2, kneeL: 0.3, kneeR: 0.15, cape: 0 }), "out"),
    K(1, P({ socket: "ground", rootRx: -1.5, rootY: 0.25, armRRx: -2.7, armLRx: -2.8, armRRz: 0.65, armLRz: -0.6, elbowL: -0.3, elbowR: -0.3, headRx: -0.3, headRy: 0.55, legLRx: 0.2, kneeL: 0.25, kneeR: 0.1, cape: 0 }), "out"),
  ],
};
