import { describe, expect, it } from "vitest";
import { CLIPS, sampleClip } from "../animations";
import { REACH, solveRig, u } from "../character";

// In two-handed poses both fists must actually land on the hilt (not stretch short of it).
describe("both hands on the hilt during two-handed moves", () => {
  for (const c of CLIPS) {
    it(c.label, () => {
      const bad: string[] = [];
      for (let t = 0; t <= c.duration + 1e-6; t += c.duration / 100) {
        const p = sampleClip(c, t);
        if (p.socket !== "hand" || p.twoHand < 0.99) continue;
        const r = solveRig(p);
        const gR = r.armR.fist.distanceTo(r.targets!.R) / u,
          gL = r.armL.fist.distanceTo(r.targets!.L) / u;
        if (gR > 0.3 || gL > 0.3) bad.push(`${(t / c.duration).toFixed(2)} R${gR.toFixed(1)} L${gL.toFixed(1)}`);
      }
      expect(bad).toEqual([]);
      expect(REACH).toBeGreaterThan(0);
    });
  }
});
