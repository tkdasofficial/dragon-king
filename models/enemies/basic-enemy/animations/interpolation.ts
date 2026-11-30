import { NUM_KEYS, type Clip, type Ease, type Pose, type SwordSocket } from "./types";

export const isLocked = (c: Clip, n: number): boolean => !!c.lock && n >= c.lock[0] && n < c.lock[1];

export const smooth = (x: number): number => x * x * (3 - 2 * x);

const EASES: Record<Ease, (x: number) => number> = {
  smooth,
  linear: (x) => x,
  in: (x) => x * x * x, // accelerate into a strike
  out: (x) => 1 - (1 - x) ** 3, // decelerate into a hold
};

export function lerpPose(a: Pose, b: Pose, w: number, socket: SwordSocket): Pose {
  const out = { socket } as Pose;
  for (const k of NUM_KEYS) out[k] = a[k] + (b[k] - a[k]) * w;
  return out;
}

/** Pose of a clip at absolute time t (seconds). Sword socket switches discretely at keyframes. */
export function sampleClip(clip: Clip, time: number): Pose {
  const n = clip.loop
    ? (((time % clip.duration) + clip.duration) % clip.duration) / clip.duration
    : Math.min(Math.max(time / clip.duration, 0), 1);
  const keys = clip.keys;
  let i = 0;
  while (i < keys.length - 2 && n >= keys[i + 1]!.t) i++;
  const a = keys[i]!,
    b = keys[i + 1] ?? a;
  const span = b.t - a.t;
  const w = span > 0 ? EASES[b.ease](Math.min(Math.max((n - a.t) / span, 0), 1)) : 1;
  return lerpPose(a.pose, b.pose, w, n >= b.t ? b.pose.socket : a.pose.socket);
}
