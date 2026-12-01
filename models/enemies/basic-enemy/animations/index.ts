export { NUM_KEYS } from "./types";
export type { Clip, Ease, Key, NumKey, Pose, SwordSocket } from "./types";
export { BASE_POSE, C, COMBAT_POSE, K, LOWERED_POSE, OVER_SHOULDER, P, SLASH_LOW, gait } from "./poses";
export { isLocked, lerpPose, sampleClip, smooth } from "./interpolation";
export {
  CLIPS,
  CLIP_BY_ID,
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
} from "./clips";
export { AnimationPlayer, BLEND_TIME } from "./AnimationPlayer";
