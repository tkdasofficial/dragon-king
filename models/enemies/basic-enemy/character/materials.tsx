import { useMemo } from "react";
import * as THREE from "three";
import type { BoxProps, EnemyMaterials } from "./types";

export function pixelTexture(base: string, vary: string[], size = 16): THREE.CanvasTexture {
  const c = document.createElement("canvas");
  c.width = c.height = size;
  const g = c.getContext("2d")!;
  g.fillStyle = base;
  g.fillRect(0, 0, size, size);
  for (let i = 0; i < size * size * 0.5; i++) {
    g.fillStyle = vary[Math.floor(Math.random() * vary.length)] ?? base;
    g.fillRect(Math.floor(Math.random() * size), Math.floor(Math.random() * size), 1, 1);
  }
  const t = new THREE.CanvasTexture(c);
  t.magFilter = THREE.NearestFilter;
  t.minFilter = THREE.NearestFilter;
  t.colorSpace = THREE.SRGBColorSpace;
  return t;
}

export function Box({ p, s, m }: BoxProps) {
  return (
    <mesh position={p} material={m} castShadow receiveShadow>
      <boxGeometry args={s} />
    </mesh>
  );
}

export function useEnemyMaterials(): EnemyMaterials {
  return useMemo(
    () => ({
      silver: new THREE.MeshStandardMaterial({
        map: pixelTexture("#c9ced6", ["#b3b9c3", "#dfe3e8", "#a7adb8"]),
        metalness: 0.45,
        roughness: 0.35,
      }),
      dark: new THREE.MeshStandardMaterial({
        map: pixelTexture("#8d939e", ["#7a808b", "#9aa0aa"]),
        metalness: 0.45,
        roughness: 0.45,
      }),
      visor: new THREE.MeshStandardMaterial({ color: "#1b1d22", roughness: 0.6 }),
      blade: new THREE.MeshStandardMaterial({ color: "#e8f0f8", metalness: 0.5, roughness: 0.2 }),
      edge: new THREE.MeshStandardMaterial({ color: "#9fb3c8", metalness: 0.6, roughness: 0.2 }),
      gold: new THREE.MeshStandardMaterial({ color: "#c9a23a", metalness: 0.7, roughness: 0.3 }),
      grip: new THREE.MeshStandardMaterial({ color: "#5a3a22", roughness: 0.9 }),
      cloth: new THREE.MeshStandardMaterial({
        map: pixelTexture("#8e1f1f", ["#7a1717", "#a32a2a"]),
        roughness: 0.9,
      }),
      gem: new THREE.MeshStandardMaterial({ color: "#2f7fd8", emissive: "#123a66", roughness: 0.2 }),
    }),
    [],
  );
}
