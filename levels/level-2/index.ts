import type { InitializedLevel } from "../level-1";
import { LEVEL_2_CONFIG } from "./config";
import { createLevel2Layout, LEVEL_2_ENEMIES, LEVEL_2_MOVING_PLATFORMS, LEVEL_2_ROWS } from "./layout";

export { LEVEL_2_CONFIG, LEVEL_2_ROWS, LEVEL_2_ENEMIES, LEVEL_2_MOVING_PLATFORMS, createLevel2Layout };

export function initLevel2(): InitializedLevel {
  return {
    config: LEVEL_2_CONFIG,
    layout: createLevel2Layout(),
  };
}
