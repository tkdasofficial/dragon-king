import * as THREE from "three";
import { addBox, buildHead, buildWarhammer } from "./buildWeaponAndHead";
import type { VorakMaterials } from "./materials";

export interface FloatingFragment {
  mesh: THREE.Group;
  basePos: THREE.Vector3;
  phaseOffset: number;
  speed: number;
}

export interface VorakRig {
  root: THREE.Group;
  pelvis: THREE.Group;
  torso: THREE.Group;
  head: THREE.Group;
  leftShoulder: THREE.Group;
  rightShoulder: THREE.Group;
  leftUpperArm: THREE.Group;
  leftForearm: THREE.Group;
  leftHand: THREE.Group;
  rightUpperArm: THREE.Group;
  rightForearm: THREE.Group;
  rightHand: THREE.Group;
  weaponMount: THREE.Group;
  centerWeaponPivot: THREE.Group;
  warhammer: THREE.Group;
  rightGripAnchor: THREE.Object3D;
  leftGripAnchor: THREE.Object3D;
  pommelAnchor: THREE.Object3D;
  strikeFaceAnchor: THREE.Object3D;
  leftThigh: THREE.Group;
  leftShin: THREE.Group;
  leftFoot: THREE.Group;
  rightThigh: THREE.Group;
  rightShin: THREE.Group;
  rightFoot: THREE.Group;
  floatingFragments: FloatingFragment[];
  coreLight: THREE.PointLight;
  hammerLight: THREE.PointLight;
  weaponDetached: boolean;
  weaponInCenter: boolean;
  weaponDropVelocity: THREE.Vector3;
  attachWeaponToHand: () => void;
  attachWeaponToCenter: () => void;
  detachWeaponToRoot: () => void;
}

function buildArm(side: -1 | 1, mats: VorakMaterials) {
  const isRight = side === 1;
  const shoulder = new THREE.Group();
  shoulder.name = isRight ? "RightShoulder" : "LeftShoulder";
  shoulder.position.set(side * 1.24, 1.5, 0);

  const sScale = isRight ? 1.18 : 0.96;
  addBox(shoulder, 0.88 * sScale, 0.56 * sScale, 1.06 * sScale, mats.obsidian, side * 0.16, 0.2, 0);
  addBox(
    shoulder,
    0.96 * sScale,
    0.26 * sScale,
    1.14 * sScale,
    mats.gunmetal,
    side * 0.24,
    0.42 * sScale,
    0,
    0,
    0,
    -side * 0.16,
  );
  addBox(
    shoulder,
    0.62 * sScale,
    0.34 * sScale,
    0.86 * sScale,
    mats.metallicGrey,
    side * 0.34,
    0.64 * sScale,
    0,
    0,
    0,
    -side * 0.28,
  );
  if (isRight) {
    addBox(shoulder, 0.26, 0.62, 0.72, mats.agedSilver, 0.64, 0.82, 0, 0, 0, -0.34);
    addBox(shoulder, 0.22, 0.42, 0.54, mats.obsidian, 0.56, 0.44, 0.38, 0.25, 0, -0.2);
  }
  addBox(shoulder, 0.78 * sScale, 0.06, 1.16 * sScale, mats.crimsonVein, side * 0.22, 0.28 * sScale, 0);

  const upperArm = new THREE.Group();
  upperArm.name = isRight ? "RightUpperArm" : "LeftUpperArm";
  upperArm.position.set(side * 0.14, -0.1, 0);
  shoulder.add(upperArm);
  addBox(upperArm, 0.54, 0.88, 0.56, mats.charcoal, 0, -0.44, 0);
  addBox(upperArm, 0.6, 0.52, 0.62, mats.obsidian, side * 0.04, -0.42, 0);
  addBox(upperArm, 0.58, 0.08, 0.58, mats.crimsonVein, 0, -0.86, 0);

  const forearm = new THREE.Group();
  forearm.name = isRight ? "RightForearm" : "LeftForearm";
  forearm.position.set(0, -0.9, 0);
  upperArm.add(forearm);
  addBox(forearm, 0.62, 0.96, 0.64, mats.obsidian, 0, -0.48, 0);
  addBox(forearm, 0.68, 0.62, 0.7, mats.gunmetal, side * 0.04, -0.52, 0.02);
  addBox(forearm, 0.16, 0.72, 0.42, mats.metallicGrey, side * 0.36, -0.46, 0);
  addBox(forearm, 0.66, 0.06, 0.68, mats.crimsonVein, 0, -0.88, 0);

  const hand = new THREE.Group();
  hand.name = isRight ? "RightHand" : "LeftHand";
  hand.position.set(0, -1.0, 0);
  forearm.add(hand);
  addBox(hand, 0.52, 0.36, 0.5, mats.gunmetal, 0, -0.16, 0);
  for (let i = 0; i < 4; i++) {
    const zOff = -0.18 + i * 0.12;
    addBox(hand, 0.12, 0.24, 0.1, mats.obsidian, side * 0.14, -0.42, zOff, 0, 0, side * 0.25);
    addBox(hand, 0.08, 0.16, 0.07, mats.agedSilver, side * 0.06, -0.56, zOff, 0, 0, side * 0.55);
  }
  addBox(hand, 0.14, 0.22, 0.12, mats.obsidian, -side * 0.22, -0.34, 0.16, 0, 0, -side * 0.4);
  addBox(hand, 0.09, 0.14, 0.08, mats.agedSilver, -side * 0.16, -0.48, 0.2, 0, 0, -side * 0.15);

  return { shoulder, upperArm, forearm, hand };
}

function buildLeg(side: -1 | 1, mats: VorakMaterials) {
  const isRight = side === 1;
  const thigh = new THREE.Group();
  thigh.name = isRight ? "RightThigh" : "LeftThigh";
  thigh.position.set(side * 0.58, -0.1, 0);
  addBox(thigh, 0.72, 1.0, 0.78, mats.obsidian, 0, -0.5, 0);
  addBox(thigh, 0.78, 0.58, 0.84, mats.gunmetal, side * 0.04, -0.38, 0);
  addBox(thigh, 0.06, 0.56, 0.86, mats.crimsonVein, side * 0.38, -0.46, 0);

  const shin = new THREE.Group();
  shin.name = isRight ? "RightShin" : "LeftShin";
  shin.position.set(0, -0.98, 0);
  thigh.add(shin);
  addBox(shin, 0.68, 0.96, 0.72, mats.charcoal, 0, -0.48, 0);
  addBox(shin, 0.76, 0.68, 0.78, mats.obsidian, 0, -0.52, 0.03);
  addBox(shin, 0.56, 0.38, 0.28, mats.metallicGrey, 0, -0.06, 0.44, -0.15, 0, 0);
  addBox(shin, 0.38, 0.06, 0.1, mats.crimsonVein, 0, -0.06, 0.58);

  const foot = new THREE.Group();
  foot.name = isRight ? "RightFoot" : "LeftFoot";
  foot.position.set(0, -0.96, 0.06);
  shin.add(foot);
  addBox(foot, 0.86, 0.38, 1.18, mats.obsidian, 0, -0.19, 0.14);
  addBox(foot, 0.92, 0.18, 1.24, mats.gunmetal, 0, -0.29, 0.14);
  addBox(foot, 0.62, 0.24, 0.36, mats.mutedIron, 0, -0.14, 0.62);
  addBox(foot, 0.88, 0.05, 0.3, mats.crimsonVein, 0, -0.2, 0.44);

  return { thigh, shin, foot };
}

export function buildVorakRig(mats: VorakMaterials): VorakRig {
  const root = new THREE.Group();
  root.name = "VorakRoot";

  const pelvis = new THREE.Group();
  pelvis.name = "Pelvis";
  pelvis.position.set(0, 2.42, 0);
  root.add(pelvis);
  addBox(pelvis, 1.72, 0.48, 1.06, mats.charcoal, 0, 0.12, 0);
  addBox(pelvis, 1.84, 0.22, 1.14, mats.gunmetal, 0, 0.26, 0);
  addBox(pelvis, 0.68, 0.56, 0.18, mats.obsidian, 0, -0.08, 0.56);
  addBox(pelvis, 0.32, 0.18, 0.22, mats.agedSilver, 0, 0.24, 0.56);
  addBox(pelvis, 0.12, 0.34, 0.2, mats.crimsonVein, 0, -0.1, 0.58);

  const torso = new THREE.Group();
  torso.name = "Torso";
  torso.position.set(0, 0.36, 0);
  pelvis.add(torso);

  addBox(torso, 1.86, 1.72, 1.12, mats.charcoal, 0, 0.86, 0);
  addBox(torso, 2.08, 1.24, 1.24, mats.obsidian, 0, 1.04, 0.04);
  addBox(torso, 0.96, 0.64, 0.38, mats.gunmetal, -0.62, 1.38, 0.56, 0.1, 0.14, 0.22);
  addBox(torso, 0.96, 0.64, 0.38, mats.gunmetal, 0.62, 1.38, 0.56, 0.1, -0.14, -0.22);
  addBox(torso, 1.46, 0.34, 0.22, mats.obsidian, 0, 0.36, 0.56);
  addBox(torso, 1.26, 0.22, 0.24, mats.gunmetal, 0, 0.12, 0.54);

  addBox(torso, 0.66, 0.66, 0.18, mats.metallicGrey, 0, 1.04, 0.64);
  addBox(torso, 0.52, 0.52, 0.22, mats.obsidian, 0, 1.04, 0.66);
  addBox(torso, 0.38, 0.38, 0.25, mats.crimsonCore, 0, 1.04, 0.68);
  addBox(torso, 1.64, 0.06, 0.08, mats.crimsonVein, 0, 1.04, 0.68);
  addBox(torso, 0.07, 0.66, 0.08, mats.crimsonVein, 0, 0.62, 0.66);
  addBox(torso, 0.66, 0.06, 0.08, mats.crimsonVein, -0.58, 1.34, 0.72, 0, 0.14, 0.26);
  addBox(torso, 0.66, 0.06, 0.08, mats.crimsonVein, 0.58, 1.34, 0.72, 0, -0.14, -0.26);

  const coreLight = new THREE.PointLight(0xff1e2c, 3.2, 7.5, 1.8);
  coreLight.position.set(0, 1.04, 0.95);
  torso.add(coreLight);

  addBox(torso, 1.66, 1.46, 0.34, mats.obsidian, 0, 1.02, -0.66);
  addBox(torso, 1.18, 0.86, 0.24, mats.gunmetal, 0, 1.16, -0.82);
  for (const side of [-1, 1] as const) {
    addBox(torso, 0.3, 0.78, 0.34, mats.metallicGrey, side * 0.56, 1.44, -0.88, -0.35, 0, -side * 0.22);
    addBox(torso, 0.22, 0.54, 0.26, mats.obsidian, side * 0.36, 0.72, -0.86, -0.25, 0, -side * 0.14);
  }
  addBox(torso, 0.12, 1.18, 0.1, mats.crimsonVein, 0, 1.06, -0.92);

  const fragmentOffsets: [number, number, number, number, number, number][] = [
    [-1.08, 1.86, -1.06, 0.22, 0.44, 0.18],
    [1.12, 1.92, -1.02, 0.24, 0.48, 0.2],
    [-0.68, 2.24, -1.18, 0.18, 0.34, 0.16],
    [0.72, 2.18, -1.16, 0.2, 0.36, 0.16],
    [-1.28, 1.28, -0.94, 0.16, 0.3, 0.16],
    [1.26, 1.34, -0.92, 0.18, 0.32, 0.16],
  ];
  const floatingFragments: FloatingFragment[] = fragmentOffsets.map(([x, y, z, w, h, d], idx) => {
    const fragGroup = new THREE.Group();
    fragGroup.position.set(x, y, z);
    addBox(fragGroup, w, h, d, mats.obsidian, 0, 0, 0, 0.2 * (idx % 2 ? 1 : -1), 0.3, 0.18);
    addBox(fragGroup, w * 0.42, h * 0.55, d * 0.42, mats.crimsonVein, 0, -h * 0.28, 0);
    torso.add(fragGroup);
    return {
      mesh: fragGroup,
      basePos: new THREE.Vector3(x, y, z),
      phaseOffset: idx * 1.05,
      speed: 1.2 + (idx % 3) * 0.25,
    };
  });

  const head = buildHead(mats);
  head.position.set(0, 1.76, 0.04);
  torso.add(head);

  const leftArm = buildArm(-1, mats);
  const rightArm = buildArm(1, mats);
  torso.add(leftArm.shoulder);
  torso.add(rightArm.shoulder);

  const weaponMount = new THREE.Group();
  weaponMount.name = "WeaponMount";
  weaponMount.position.set(0, -0.34, 0.06);
  weaponMount.rotation.set(Math.PI * 0.48, 0, 0);
  rightArm.hand.add(weaponMount);

  const centerWeaponPivot = new THREE.Group();
  centerWeaponPivot.name = "CenterWeaponPivot";
  centerWeaponPivot.position.set(0, 1.28, 1.28);
  torso.add(centerWeaponPivot);

  const warhammer = buildWarhammer(mats);
  weaponMount.add(warhammer);
  const rightGripAnchor = warhammer.getObjectByName("rightGripAnchor") ?? warhammer;
  const leftGripAnchor = warhammer.getObjectByName("leftGripAnchor") ?? warhammer;
  const pommelAnchor = warhammer.getObjectByName("pommelAnchor") ?? warhammer;
  const strikeFaceAnchor = warhammer.getObjectByName("strikeFaceAnchor") ?? warhammer;

  const hammerLight = new THREE.PointLight(0xff1a28, 1.6, 5.0, 2.0);
  hammerLight.position.set(0, 2.55, 0.72);
  warhammer.add(hammerLight);

  const leftLeg = buildLeg(-1, mats);
  const rightLeg = buildLeg(1, mats);
  pelvis.add(leftLeg.thigh);
  pelvis.add(rightLeg.thigh);

  const rig: VorakRig = {
    root,
    pelvis,
    torso,
    head,
    leftShoulder: leftArm.shoulder,
    rightShoulder: rightArm.shoulder,
    leftUpperArm: leftArm.upperArm,
    leftForearm: leftArm.forearm,
    leftHand: leftArm.hand,
    rightUpperArm: rightArm.upperArm,
    rightForearm: rightArm.forearm,
    rightHand: rightArm.hand,
    weaponMount,
    centerWeaponPivot,
    warhammer,
    rightGripAnchor,
    leftGripAnchor,
    pommelAnchor,
    strikeFaceAnchor,
    leftThigh: leftLeg.thigh,
    leftShin: leftLeg.shin,
    leftFoot: leftLeg.foot,
    rightThigh: rightLeg.thigh,
    rightShin: rightLeg.shin,
    rightFoot: rightLeg.foot,
    floatingFragments,
    coreLight,
    hammerLight,
    weaponDetached: false,
    weaponInCenter: false,
    weaponDropVelocity: new THREE.Vector3(),
    attachWeaponToHand() {
      rig.weaponDetached = false;
      rig.weaponInCenter = false;
      weaponMount.add(warhammer);
      warhammer.position.set(0, 0, 0);
      warhammer.rotation.set(0, 0, 0);
    },
    attachWeaponToCenter() {
      if (rig.weaponDetached) return;
      if (!rig.weaponInCenter) {
        rig.weaponInCenter = true;
        centerWeaponPivot.add(warhammer);
        warhammer.position.set(0, 0, 0);
        warhammer.rotation.set(0, 0, 0);
      }
    },
    detachWeaponToRoot() {
      if (rig.weaponDetached) return;
      rig.weaponDetached = true;
      rig.weaponInCenter = false;
      root.attach(warhammer);
      rig.weaponDropVelocity.set(1.1, 0.8, 0.9);
    },
  };

  return rig;
}