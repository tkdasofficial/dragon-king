import type { Clip } from "../types";
import { DEATH_CLIP } from "./death";
import { DRAW_CLIP } from "./draw";
import { HIT_CLIP } from "./hit";
import { IDLE_CLIP } from "./idle";
import { LOOK_CLIP } from "./look";
import { LOWERED_CLIP } from "./lowered";
import { RECOVER_CLIP } from "./recover";
import { RUN_CLIP } from "./run";
import { SHEATH_CLIP } from "./sheath";
import { SLASH_1_CLIP } from "./slash1";
import { SLASH_2_CLIP } from "./slash2";
import { SLASH_3_CLIP } from "./slash3";
import { WALK_CLIP } from "./walk";

export {
  IDLE_CLIP,
  WALK_CLIP,
  RUN_CLIP,
  DRAW_CLIP,
  SLASH_1_CLIP,
  SLASH_2_CLIP,
  SLASH_3_CLIP,
  RECOVER_CLIP,
  LOOK_CLIP,
  LOWERED_CLIP,
  SHEATH_CLIP,
  HIT_CLIP,
  DEATH_CLIP,
};

export const CLIPS: Clip[] = [
  IDLE_CLIP,
  WALK_CLIP,
  RUN_CLIP,
  DRAW_CLIP,
  SLASH_1_CLIP,
  SLASH_2_CLIP,
  SLASH_3_CLIP,
  RECOVER_CLIP,
  LOOK_CLIP,
  LOWERED_CLIP,
  SHEATH_CLIP,
  HIT_CLIP,
  DEATH_CLIP,
];

export const CLIP_BY_ID = Object.fromEntries(CLIPS.map((c) => [c.id, c])) as Record<string, Clip>;
