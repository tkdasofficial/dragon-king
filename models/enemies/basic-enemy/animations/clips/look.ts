import { BASE_POSE, K, P } from "../poses";
import type { Clip } from "../types";

export const LOOK_CLIP: Clip = {
  id: "look",
  label: "Look Around",
  duration: 4.0,
  loop: true,
  keys: [
    K(0, BASE_POSE),
    K(0.12, P({ headRy: 0.1 })),
    K(0.25, P({ headRy: 0.95, hipsRy: 0.18, headRx: 0.1, elbowR: -0.3 }), "out"),
    K(0.42, P({ headRy: 0.9, hipsRy: 0.16, headRx: -0.18, elbowR: -0.3 })),
    K(0.5, P({ headRy: 0.3, hipsRy: 0.05 })),
    K(0.68, P({ headRy: -0.95, hipsRy: -0.18, headRx: 0.05, elbowL: -0.3 }), "out"),
    K(0.86, P({ headRy: -0.9, hipsRy: -0.16, headRx: 0.22, elbowL: -0.3 })),
    K(1, BASE_POSE),
  ],
};
