# VORAK – The Abyssal King (Portable 3D Character Module)

Self-contained, DOM-free Three.js boss character rig, PBR materials, two-handed IK solver, and 13 modular animations (`A`–`M`) optimized for **WebGL**, **Android**, and **iOS** (React Native / Expo GL, Capacitor, WebView, or native game engine porting).

## Folder Structure

```text
vorak/
├── index.ts                  # Single entry barrel export
├── types.ts                  # Animation metadata & boss state machine (zero deps)
├── materials.ts              # PBR materials with DOM-free DataTexture bump map
├── buildWeaponAndHead.ts     # Shared-VBO unit cube armor, head, and Abyssal Warhammer
├── buildVorakRig.ts          # Full named joint hierarchy & weapon mount anchors
├── twoHandIk.ts              # Zero-allocation symmetric 2-bone IK solver
├── vfx.ts                    # Optional lightweight shockwave & ember particle system
├── animateVorak.ts           # Zero-allocation 60fps animation driver
└── animations/
    ├── index.ts              # Evaluator registry (A–M)
    ├── types.ts              # Pose struct & deterministic math helpers
    ├── movement.ts           # A: idle, B: awakening, C: walk, D: charge
    ├── combat.ts             # E: basicAttack, F: groundSlam, G: horizontalSweep, H: stomp, I: defend
    └── reactions.ts          # J: hit, K: stagger, L: phaseTransition, M: death
```

## Mobile & Native Game Optimizations

- **Zero DOM dependencies**: `materials.ts` uses `THREE.DataTexture` instead of `<canvas>`, running cleanly in React Native (`expo-three` / `three` on Android & iOS) and headless runtimes.
- **Single shared GPU vertex buffer**: All armor and weapon blocks reuse one `BoxGeometry(1, 1, 1)` scaled per part.
- **Zero per-frame GC allocations**: Animation poses, IK vectors, quaternions, and matrices reuse pre-allocated scratch buffers.
- **Optional VFX**: Pass `null` for `vfx` in `stepVorakAnimation` when using your game engine's native particle system.

## Quick Start (Web / React Native Android & iOS)

```ts
import {
  buildVorakRig,
  createAnimationRuntime,
  createVorakMaterials,
  createVorakVfx,
  stepVorakAnimation,
} from "./vorak";

const mats = createVorakMaterials();
const rig = buildVorakRig(mats);
const vfx = createVorakVfx(); // optional; pass null to use your own VFX
const runtime = createAnimationRuntime("idle");

scene.add(rig.root);
scene.add(vfx.group);

// Inside your game loop (dt in seconds):
stepVorakAnimation(rig, mats, vfx, runtime, dt);
```