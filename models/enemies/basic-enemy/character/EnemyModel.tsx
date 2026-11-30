import { useRef, type ReactNode, type RefObject } from "react";
import { useFrame } from "@react-three/fiber";
import type * as THREE from "three";
import { SHOULDER_Y, THIGH, UPPER_ARM, u } from "./constants";
import { Box, useEnemyMaterials } from "./materials";
import { solveRig } from "./rig";
import { Sword } from "./Sword";
import type { EnemyModelProps } from "./types";

/** Blocky Basic Enemy. Reads poseRef every frame; knows nothing about which clip is playing. */
export function EnemyModel({ poseRef }: EnemyModelProps) {
  const m = useEnemyMaterials();
  const root = useRef<THREE.Group>(null);
  const hips = useRef<THREE.Group>(null);
  const head = useRef<THREE.Group>(null);
  const armL = useRef<THREE.Group>(null);
  const armR = useRef<THREE.Group>(null);
  const foreL = useRef<THREE.Group>(null);
  const foreR = useRef<THREE.Group>(null);
  const legL = useRef<THREE.Group>(null);
  const legR = useRef<THREE.Group>(null);
  const shinL = useRef<THREE.Group>(null);
  const shinR = useRef<THREE.Group>(null);
  const cape = useRef<THREE.Group>(null);
  const heldSword = useRef<THREE.Group>(null);
  const backSword = useRef<THREE.Group>(null);
  const groundSword = useRef<THREE.Group>(null);

  useFrame(() => {
    const p = poseRef.current;
    if (!p || !root.current || !hips.current || !head.current || !armL.current || !armR.current || !legL.current || !legR.current) return;
    if (!foreL.current || !foreR.current || !shinL.current || !shinR.current) return;
    shinL.current.rotation.x = p.kneeL;
    shinR.current.rotation.x = p.kneeR;
    legL.current.position.y = 12 * u + p.hipsY;
    legR.current.position.y = 12 * u + p.hipsY;
    if (cape.current) cape.current.rotation.x = p.cape;
    root.current.position.y = p.rootY;
    root.current.rotation.x = p.rootRx;
    hips.current.position.y = 12 * u + p.hipsY;
    hips.current.rotation.set(p.hipsRx, p.hipsRy, 0);
    head.current.rotation.set(p.headRx, p.headRy, 0);
    legL.current.rotation.x = p.legLRx;
    legR.current.rotation.x = p.legRRx;
    // Arms + held sword come from the shared rig solver (FK, or two-hand IK on the authored sword).
    const rig = solveRig(p);
    armR.current.quaternion.copy(rig.armR.upper);
    foreR.current.quaternion.copy(rig.armR.fore);
    armL.current.quaternion.copy(rig.armL.upper);
    foreL.current.quaternion.copy(rig.armL.fore);
    if (heldSword.current) {
      heldSword.current.visible = !!rig.sword;
      if (rig.sword) {
        heldSword.current.position.copy(rig.sword.pos);
        heldSword.current.quaternion.copy(rig.sword.quat);
      }
    }
    if (backSword.current) backSword.current.visible = p.socket === "back";
    if (groundSword.current) groundSword.current.visible = p.socket === "ground";
  });

  const leg = (r: RefObject<THREE.Group | null>, shin: RefObject<THREE.Group | null>, x: number) => (
    <group ref={r} position={[x * u, 12 * u, 0]}>
      <Box p={[0, -3 * u, 0]} s={[4 * u, 6 * u, 4 * u]} m={m.silver} />
      <Box p={[0, -1 * u, 0]} s={[4.3 * u, 1 * u, 4.3 * u]} m={m.dark} />
      <group ref={shin} position={[0, -THIGH, 0]}>
        <Box p={[0, -3 * u, 0]} s={[3.9 * u, 6 * u, 3.9 * u]} m={m.silver} />
        <Box p={[0, 0, 0]} s={[4.4 * u, 1.6 * u, 4.4 * u]} m={m.dark} />
        <Box p={[0, 0, 2.25 * u]} s={[2 * u, 2 * u, 0.4 * u]} m={m.gold} />
        <Box p={[0, -5 * u, 0.4 * u]} s={[4.4 * u, 2 * u, 5 * u]} m={m.dark} />
      </group>
    </group>
  );

  const arm = (r: RefObject<THREE.Group | null>, fore: RefObject<THREE.Group | null>, side: -1 | 1, children?: ReactNode) => (
    <group ref={r} position={[side * 6 * u, SHOULDER_Y, 0]}>
      <Box p={[0, -2.25 * u, 0]} s={[4 * u, 6.5 * u, 4 * u]} m={m.silver} />
      <Box p={[side * 0.3 * u, 0, 0]} s={[5.2 * u, 3.4 * u, 5.2 * u]} m={m.dark} />
      <Box p={[side * 0.5 * u, 1.5 * u, 0]} s={[4.6 * u, 1 * u, 4.6 * u]} m={m.gold} />
      <group ref={fore} position={[0, -UPPER_ARM, 0]}>
        <Box p={[0, 0, 0]} s={[4.3 * u, 1.8 * u, 4.3 * u]} m={m.dark} />
        <Box p={[0, 0, -2.2 * u]} s={[1.6 * u, 1.6 * u, 0.5 * u]} m={m.gold} />
        <Box p={[0, -2.6 * u, 0]} s={[3.8 * u, 5.2 * u, 3.8 * u]} m={m.silver} />
        <Box p={[0, -5 * u, 0]} s={[4.5 * u, 3 * u, 4.5 * u]} m={m.dark} />
        {children}
      </group>
    </group>
  );

  return (
    <group>
      <group ref={root}>
        {leg(legL, shinL, -2)}
        {leg(legR, shinR, 2)}
        {/* everything above the waist pivots at the hips */}
        <group ref={hips} position={[0, 12 * u, 0]}>
          <Box p={[0, 6 * u, 0]} s={[8 * u, 12 * u, 4 * u]} m={m.silver} />
          <Box p={[0, 7.5 * u, 2.15 * u]} s={[6 * u, 7 * u, 0.5 * u]} m={m.dark} />
          <Box p={[0, 8 * u, 2.45 * u]} s={[1 * u, 5 * u, 0.3 * u]} m={m.gold} />
          <Box p={[0, 9 * u, 2.45 * u]} s={[4 * u, 1 * u, 0.3 * u]} m={m.gold} />
          <Box p={[0, 1.5 * u, 0]} s={[8.6 * u, 1.6 * u, 4.6 * u]} m={m.grip} />
          <Box p={[0, 1.5 * u, 2.35 * u]} s={[1.8 * u, 1.8 * u, 0.4 * u]} m={m.gold} />
          <Box p={[0, -0.5 * u, 2.1 * u]} s={[4 * u, 3 * u, 0.4 * u]} m={m.cloth} />
          <group ref={cape} position={[0, 11.5 * u, -2.3 * u]}>
            <Box p={[0, -6.5 * u, 0]} s={[7.5 * u, 13 * u, 0.4 * u]} m={m.cloth} />
          </group>
          {/* back scabbard strap + sheathed sword (hilt over right shoulder) */}
          <group position={[0, 6 * u, -2.7 * u]} rotation={[0, 0, 0.75]}>
            <Box p={[0, 0, 0]} s={[1.2 * u, 15 * u, 0.4 * u]} m={m.grip} />
          </group>
          <group ref={backSword} position={[2.6 * u, 11.5 * u, -3.1 * u]} rotation={[0, 0, Math.PI - 0.65]}>
            <group rotation={[0, Math.PI / 2, 0]}>
              <Sword m={m} />
            </group>
          </group>
          {arm(armL, foreL, -1)}
          {arm(armR, foreR, 1)}
          <group ref={heldSword}>
            <Sword m={m} />
          </group>
          <group ref={head} position={[0, 12 * u, 0]}>
            <Box p={[0, 4 * u, 0]} s={[8 * u, 8 * u, 8 * u]} m={m.silver} />
            <Box p={[0, 4.5 * u, 4.05 * u]} s={[6 * u, 1.2 * u, 0.2 * u]} m={m.visor} />
            <Box p={[0, 2.5 * u, 4.05 * u]} s={[1 * u, 3 * u, 0.2 * u]} m={m.visor} />
            <Box p={[0, 1 * u, 0]} s={[8.6 * u, 2 * u, 8.6 * u]} m={m.dark} />
            <Box p={[0, 6.5 * u, 4.2 * u]} s={[8.2 * u, 0.8 * u, 0.3 * u]} m={m.gold} />
            <Box p={[0, 8.5 * u, 0]} s={[1.5 * u, 1 * u, 8.4 * u]} m={m.dark} />
            <Box p={[0, 10 * u, -1 * u]} s={[1.2 * u, 2.5 * u, 7 * u]} m={m.cloth} />
            <Box p={[0, 9.5 * u, -4.5 * u]} s={[1.2 * u, 4 * u, 1.5 * u]} m={m.cloth} />
          </group>
        </group>
      </group>
      {/* sword dropped on death */}
      <group ref={groundSword} position={[1.1, 0.1, 0.4]} rotation={[0, 0.5, Math.PI / 2]} visible={false}>
        <Sword m={m} />
      </group>
    </group>
  );
}
