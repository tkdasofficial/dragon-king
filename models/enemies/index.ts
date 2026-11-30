import {
  AnimationPlayer,
  BASE_POSE,
  CLIPS,
  CLIP_BY_ID,
  COMBAT_POSE,
  EnemyModel,
  LOWERED_POSE,
  Sword,
  WarriorScene,
  type Clip,
  type EnemyModelProps,
  type Pose,
  type SwordSocket,
} from "./basic-enemy";

export {
  EnemyModel,
  Sword,
  AnimationPlayer,
  CLIPS,
  CLIP_BY_ID,
  BASE_POSE,
  COMBAT_POSE,
  LOWERED_POSE,
  WarriorScene,
};
export type { Clip, EnemyModelProps, Pose, SwordSocket };

export type EnemyId = "basic-enemy";

export type EnemyModelEntry = {
  id: EnemyId;
  name: string;
  folder: string;
  component: typeof EnemyModel;
};

/** Multi-enemy registry — register additional enemies from ./models/enemies/<enemy-name> here. */
export const ENEMY_MODELS: readonly EnemyModelEntry[] = [
  {
    id: "basic-enemy",
    name: "Basic Enemy",
    folder: "./basic-enemy",
    component: EnemyModel,
  },
];

export const DEFAULT_ENEMY_ID: EnemyId = "basic-enemy";
