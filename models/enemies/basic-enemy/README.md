# Basic Enemy — Blocky Silver-Armored Warrior

Extracted and organized under `models/enemies/basic-enemy/` alongside `models/dragons/red-dragon/` so reusable TypeScript/TSX character models follow Dragon King's shared module structure without adding AI, combat, or Level 1 wiring.

## Folder Structure

- `character/` — 3D voxel geometry, body parts, materials/procedural textures, attachable `Sword`, pure Three.js FK/two-bone IK `rig.ts`, constants, and types (`EnemyModel`).
- `animations/` — `AnimationPlayer`, interpolation/sampling utilities, shared poses, and all 13 individual animation clips (`idle`, `walk`, `run`, `draw`, `slash1`, `slash2`, `slash3`, `recover`, `look`, `lowered`, `sheath`, `hit`, `death`) under `animations/clips/`.
- `preview/` — Standalone `WarriorScene` animation preview component.

## Usage

```tsx
import { useRef } from "react";
import { useFrame } from "@react-three/fiber";
import { AnimationPlayer, BASE_POSE, EnemyModel, type Pose } from "./models/enemies/basic-enemy";

const player = new AnimationPlayer();
const poseRef = useRef<Pose>({ ...BASE_POSE });

useFrame((_, dt) => {
  poseRef.current = player.update(Math.min(dt, 0.05));
});

<EnemyModel poseRef={poseRef} />;
```
