import { BASE_POSE, C, K, OVER_SHOULDER, P } from "../poses";
import type { Clip } from "../types";

export const DRAW_CLIP: Clip = {
  id: "draw",
  label: "Draw Sword",
  duration: 1.2,
  loop: false,
  lock: [0.05, 0.75],
  keys: [
    K(0, BASE_POSE),
    K(0.32, OVER_SHOULDER, "out"),
    K(0.38, P({ socket: "hand", swordRx: Math.PI / 2 }, OVER_SHOULDER)),
    K(0.55, P({ socket: "hand", armRRx: -2.9, armRRz: 0.4, elbowR: -0.4, swordRx: 1.8, hipsRy: 0.1, headRy: 0.15 }), "in"),
    K(0.75, P({ socket: "hand", armRRx: -1.8, armRRz: -0.2, elbowR: -0.5, swordRx: 2.2, armLRx: -0.8, armLRz: 0.3, elbowL: -0.5, twoHand: 0.5, cape: 0.2 })),
    K(0.9, C({ hipsY: -0.08, kneeL: 0.32, kneeR: 0.42 }), "out"),
    K(1, C({})),
  ],
};
