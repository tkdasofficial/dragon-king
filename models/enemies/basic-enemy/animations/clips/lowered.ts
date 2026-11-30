import { K, LOWERED_POSE, P } from "../poses";
import type { Clip } from "../types";

export const LOWERED_CLIP: Clip = {
  id: "lowered",
  label: "One-Hand Lowered",
  duration: 2.4,
  loop: true,
  keys: [
    K(0, LOWERED_POSE),
    K(0.5, P({ hipsY: -0.035, armRRx: -0.32, elbowR: -0.42, headRy: 0.2, cape: 0.1 }, LOWERED_POSE)),
    K(1, LOWERED_POSE),
  ],
};
