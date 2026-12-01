import type { VorakAnimationId } from "../types";
import {
  evalBasicAttack,
  evalDefend,
  evalGroundSlam,
  evalHorizontalSweep,
  evalStomp,
} from "./combat";
import { evalAwakening, evalCharge, evalIdle, evalWalk } from "./movement";
import { evalDeath, evalHit, evalPhaseTransition, evalStagger } from "./reactions";
import type { AnimationEvaluator } from "./types";

export {
  BASE_POSE,
  fireOnce,
  lerpNum,
  smooth,
  type AnimationEvaluator,
  type AnimationRuntime,
  type AnimationStepContext,
  type Pose,
} from "./types";

export { evalAwakening, evalCharge, evalIdle, evalWalk } from "./movement";
export {
  evalBasicAttack,
  evalDefend,
  evalGroundSlam,
  evalHorizontalSweep,
  evalStomp,
} from "./combat";
export { evalDeath, evalHit, evalPhaseTransition, evalStagger } from "./reactions";

export const VORAK_ANIMATION_EVALUATORS: Record<VorakAnimationId, AnimationEvaluator> = {
  idle: evalIdle,
  awakening: evalAwakening,
  walk: evalWalk,
  charge: evalCharge,
  basicAttack: evalBasicAttack,
  groundSlam: evalGroundSlam,
  horizontalSweep: evalHorizontalSweep,
  stomp: evalStomp,
  defend: evalDefend,
  hit: evalHit,
  stagger: evalStagger,
  phaseTransition: evalPhaseTransition,
  death: evalDeath,
};