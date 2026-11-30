import { BASE_POSE, K, P } from "../poses";
import type { Clip } from "../types";

export const IDLE_CLIP: Clip = {
  id: "idle",
  label: "Idle",
  duration: 3.0,
  loop: true,
  keys: [
    K(0, BASE_POSE),
    K(0.5, P({ hipsY: -0.015, armLRz: 0.06, armRRz: -0.06, elbowL: -0.22, elbowR: -0.22, headRx: 0.05, headRy: 0.06, cape: 0.08 })),
    K(1, BASE_POSE),
  ],
};
