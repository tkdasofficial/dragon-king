import { gait } from "../poses";
import type { Clip } from "../types";

export const WALK_CLIP: Clip = {
  id: "walk",
  label: "Walk",
  duration: 1.0,
  loop: true,
  keys: gait(0.55, 0.45, 0.75, -0.3, { cape: 0.2, hipsRx: 0.04 }, 0.04),
};
