import { BASE_POSE, COMBAT_POSE, K, OVER_SHOULDER, P } from "../poses";
import type { Clip } from "../types";

export const SHEATH_CLIP: Clip = {
  id: "sheath",
  label: "Sheath Sword",
  duration: 1.2,
  loop: false,
  lock: [0.3, 0.85],
  keys: [
    K(0, COMBAT_POSE),
    K(0.25, P({ socket: "hand", armRRx: -1.8, armRRz: -0.2, elbowR: -0.5, swordRx: 2.2, armLRx: -0.3, armLRz: 0.1, elbowL: -0.3 })),
    K(0.45, P({ socket: "hand", armRRx: -2.9, armRRz: 0.4, elbowR: -0.4, swordRx: 1.8, hipsRy: 0.1, headRy: 0.15 })),
    K(0.62, P({ socket: "hand" }, OVER_SHOULDER), "in"),
    K(0.66, OVER_SHOULDER),
    K(1, BASE_POSE, "out"),
  ],
};
