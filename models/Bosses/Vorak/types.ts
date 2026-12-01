export type VorakAnimationId =
  | "idle"
  | "awakening"
  | "walk"
  | "charge"
  | "basicAttack"
  | "groundSlam"
  | "horizontalSweep"
  | "stomp"
  | "defend"
  | "hit"
  | "stagger"
  | "phaseTransition"
  | "death";

export type CameraViewMode = "orbit" | "side25d";

export interface VorakAnimationMeta {
  id: VorakAnimationId;
  code: string;
  label: string;
  loop: boolean;
  duration: number;
}

export const VORAK_ANIMATIONS: readonly VorakAnimationMeta[] = [
  { id: "idle", code: "A", label: "Idle", loop: true, duration: 3.2 },
  { id: "awakening", code: "B", label: "Awakening", loop: false, duration: 3.0 },
  { id: "walk", code: "C", label: "Walk", loop: true, duration: 1.5 },
  { id: "charge", code: "D", label: "Charge", loop: false, duration: 2.0 },
  { id: "basicAttack", code: "E", label: "Hammer Strike", loop: false, duration: 1.25 },
  { id: "groundSlam", code: "F", label: "Ground Slam", loop: false, duration: 1.85 },
  { id: "horizontalSweep", code: "G", label: "Hammer Sweep", loop: false, duration: 1.45 },
  { id: "stomp", code: "H", label: "Stomp", loop: false, duration: 1.25 },
  { id: "defend", code: "I", label: "Defend", loop: false, duration: 1.5 },
  { id: "hit", code: "J", label: "Hit Reaction", loop: false, duration: 0.65 },
  { id: "stagger", code: "K", label: "Stagger", loop: false, duration: 1.7 },
  { id: "phaseTransition", code: "L", label: "Phase II", loop: false, duration: 2.4 },
  { id: "death", code: "M", label: "Death", loop: false, duration: 2.8 },
] as const;

export interface VorakState {
  animation: VorakAnimationId;
  phase: 1 | 2;
  isDead: boolean;
  triggerId: number;
}

export const INITIAL_VORAK_STATE: VorakState = {
  animation: "idle",
  phase: 1,
  isDead: false,
  triggerId: 0,
};

export function getAnimationMeta(id: VorakAnimationId): VorakAnimationMeta {
  const found = VORAK_ANIMATIONS.find((item) => item.id === id);
  return found ?? VORAK_ANIMATIONS[0]!;
}

/**
 * Transitions Vorak to a requested animation.
 * Once defeated (Death), Vorak never returns to idle or combat animations.
 */
export function transitionVorakAnimation(
  state: VorakState,
  next: VorakAnimationId,
): VorakState {
  if (state.isDead) {
    return state;
  }
  return {
    animation: next,
    phase: next === "phaseTransition" ? 2 : state.phase,
    isDead: next === "death",
    triggerId: state.triggerId + 1,
  };
}

/**
 * Called when a non-looping animation finishes.
 * Death remains permanently defeated; all other one-shot animations return to idle.
 */
export function completeVorakAnimation(state: VorakState): VorakState {
  if (state.isDead || state.animation === "death") {
    return state;
  }
  const meta = getAnimationMeta(state.animation);
  if (meta.loop) {
    return state;
  }
  return {
    ...state,
    animation: "idle",
  };
}

export function resetVorak(): VorakState {
  return {
    animation: "awakening",
    phase: 1,
    isDead: false,
    triggerId: 0,
  };
}