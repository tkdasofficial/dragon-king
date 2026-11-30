import { gait } from "../poses";
import type { Clip } from "../types";

export const RUN_CLIP: Clip = {
  id: "run",
  label: "Run",
  duration: 0.62,
  loop: true,
  keys: gait(1.0, 0.9, 1.6, -1.3, { hipsRx: 0.28, headRx: -0.18, cape: 0.6 }, 0.1),
};
