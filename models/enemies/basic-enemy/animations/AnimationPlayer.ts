import { CLIP_BY_ID } from "./clips";
import { isLocked, lerpPose, sampleClip, smooth } from "./interpolation";
import { BASE_POSE } from "./poses";
import type { Clip, Pose } from "./types";

export const BLEND_TIME = 0.22;

/** Plays one clip at a time with a short cross-fade when switching. */
export class AnimationPlayer {
  clip: Clip = CLIP_BY_ID["idle"]!;
  time = 0;
  playing = true;
  pose: Pose = { ...BASE_POSE };
  private from: Pose | null = null;
  private blend = 0;

  /** Clip waiting for the current one to leave its locked window. */
  pending: string | null = null;

  play(id: string) {
    const next = CLIP_BY_ID[id];
    if (!next) return;
    if (this.playing && isLocked(this.clip, this.progress)) {
      this.pending = id;
      return;
    }
    this.pending = null;
    this.from = { ...this.pose };
    this.blend = 0;
    this.clip = next;
    this.time = 0;
    this.playing = true;
  }

  resume() {
    if (!this.clip.loop && this.time >= this.clip.duration) this.time = 0;
    this.playing = true;
  }

  pause() {
    this.playing = false;
  }

  /** Jump to a normalised point (0..1) in the current clip, without blending. */
  seek(n: number) {
    this.time = Math.min(Math.max(n, 0), 1) * this.clip.duration;
    this.from = null;
    this.pose = sampleClip(this.clip, this.time);
  }

  reset() {
    this.time = 0;
    this.from = null;
    this.pose = sampleClip(this.clip, 0);
  }

  get finished(): boolean {
    return !this.clip.loop && this.time >= this.clip.duration;
  }

  get progress(): number {
    return this.clip.loop
      ? (this.time % this.clip.duration) / this.clip.duration
      : Math.min(this.time / this.clip.duration, 1);
  }

  update(dt: number): Pose {
    if (this.playing) {
      this.time += dt;
      if (!this.clip.loop && this.time >= this.clip.duration) {
        this.time = this.clip.duration;
        this.playing = false;
      }
      if (this.from) this.blend += dt;
    }
    if (this.pending && !isLocked(this.clip, this.progress)) this.play(this.pending);
    const target = sampleClip(this.clip, this.time);
    if (this.from && this.blend < BLEND_TIME) {
      this.pose = lerpPose(this.from, target, smooth(this.blend / BLEND_TIME), target.socket);
    } else {
      this.from = null;
      this.pose = target;
    }
    return this.pose;
  }
}
