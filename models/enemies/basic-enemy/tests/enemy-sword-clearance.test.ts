import { describe, expect, it } from "vitest";
import { CLIPS, isLocked, lerpPose, sampleClip, type Pose } from "../animations";
import { bladePoints, insideHelmet, solveRig } from "../character";

const bladeHitsHead = (p: Pose) => {
  const s = solveRig(p).sword;
  return !!s && bladePoints(s).some((pt) => insideHelmet(pt, p));
};

describe("sword never passes through the helmet", () => {
  for (const c of CLIPS) {
    it(c.label, () => {
      const bad: number[] = [];
      for (let t = 0; t <= c.duration + 1e-6; t += c.duration / 200) {
        if (bladeHitsHead(sampleClip(c, t))) bad.push(+(t / c.duration).toFixed(2));
      }
      expect(bad).toEqual([]);
    });
  }
});

describe("switching between animations never drags the sword through the helmet", () => {
  it("all clip-to-clip cross-fades", () => {
    const bad: string[] = [];
    for (const a of CLIPS) {
      for (const b of CLIPS) {
        for (let f = 0; f <= 1; f += 0.05) {
          if (isLocked(a, f)) continue; // player defers switches inside a locked window
          const from = sampleClip(a, a.duration * f),
            to = sampleClip(b, 0);
          for (let w = 0; w <= 1; w += 0.05) {
            if (bladeHitsHead(lerpPose(from, to, w, to.socket))) {
              bad.push(`${a.id}@${f.toFixed(2)}->${b.id}`);
              break;
            }
          }
        }
      }
    }
    expect(bad).toEqual([]);
  });
});
