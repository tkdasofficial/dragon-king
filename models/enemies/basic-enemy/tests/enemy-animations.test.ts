import { describe, expect, it } from "vitest";
import { AnimationPlayer, CLIPS, CLIP_BY_ID, NUM_KEYS, sampleClip } from "../animations";

describe("enemy animations", () => {
  it("has all 13 clips with finite poses", () => {
    expect(CLIPS).toHaveLength(13);
    for (const c of CLIPS) {
      for (let t = 0; t <= c.duration; t += 0.05) {
        const p = sampleClip(c, t);
        for (const k of NUM_KEYS) expect(Number.isFinite(p[k])).toBe(true);
      }
    }
  });

  it("sword is sheathed when idle/walking and in hand for combat and lowered stance", () => {
    expect(sampleClip(CLIP_BY_ID["idle"]!, 0.5).socket).toBe("back");
    expect(sampleClip(CLIP_BY_ID["walk"]!, 0.5).socket).toBe("back");
    expect(sampleClip(CLIP_BY_ID["slash1"]!, 0.3).socket).toBe("hand");
    expect(sampleClip(CLIP_BY_ID["lowered"]!, 1).socket).toBe("hand");
  });

  it("draw moves sword from back to hand; sheath does the reverse", () => {
    const d = CLIP_BY_ID["draw"]!,
      s = CLIP_BY_ID["sheath"]!;
    expect(sampleClip(d, 0).socket).toBe("back");
    expect(sampleClip(d, d.duration).socket).toBe("hand");
    expect(sampleClip(s, 0).socket).toBe("hand");
    expect(sampleClip(s, s.duration).socket).toBe("back");
  });

  it("non-looping clips stop at the end; pause freezes time", () => {
    const p = new AnimationPlayer();
    p.play("hit");
    for (let i = 0; i < 100; i++) p.update(0.05);
    expect(p.finished).toBe(true);
    p.play("walk");
    p.update(0.1);
    p.pause();
    const t = p.time;
    p.update(0.5);
    expect(p.time).toBe(t);
  });

  it("a request during the draw waits until the sword is out", () => {
    const p = new AnimationPlayer();
    p.play("draw");
    p.update(0.5);
    p.play("slash1");
    expect(p.clip.id).toBe("draw");
    for (let i = 0; i < 40; i++) p.update(0.05);
    expect(p.clip.id).toBe("slash1");
  });
});
