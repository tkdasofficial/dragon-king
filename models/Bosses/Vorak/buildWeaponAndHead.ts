import * as THREE from "three";
import type { VorakMaterials } from "./materials";

// Single shared unit cube geometry scaled per armor block (1 GPU vertex buffer instead of ~100)
const UNIT_BOX_GEO = new THREE.BoxGeometry(1, 1, 1);

export function addBox(
  parent: THREE.Object3D,
  w: number,
  h: number,
  d: number,
  mat: THREE.Material,
  x = 0,
  y = 0,
  z = 0,
  rx = 0,
  ry = 0,
  rz = 0,
): THREE.Mesh {
  const mesh = new THREE.Mesh(UNIT_BOX_GEO, mat);
  mesh.scale.set(w, h, d);
  mesh.position.set(x, y, z);
  mesh.rotation.set(rx, ry, rz);
  mesh.castShadow = true;
  mesh.receiveShadow = true;
  parent.add(mesh);
  return mesh;
}

export function buildHead(mats: VorakMaterials): THREE.Group {
  const head = new THREE.Group();
  head.name = "VorakHead";

  addBox(head, 0.94, 0.96, 0.96, mats.obsidian, 0, 0.48, 0);
  addBox(head, 1.04, 0.24, 1.04, mats.gunmetal, 0, 0.8, 0.03);
  addBox(head, 0.24, 0.54, 0.88, mats.charcoal, -0.44, 0.42, 0.04);
  addBox(head, 0.24, 0.54, 0.88, mats.charcoal, 0.44, 0.42, 0.04);
  addBox(head, 0.78, 0.2, 0.92, mats.gunmetal, 0, 0.1, 0.06);

  addBox(head, 0.66, 0.6, 0.14, mats.faceplate, 0, 0.45, 0.45);
  addBox(head, 0.2, 0.09, 0.06, mats.crimsonEyes, -0.18, 0.54, 0.52);
  addBox(head, 0.2, 0.09, 0.06, mats.crimsonEyes, 0.18, 0.54, 0.52);
  addBox(head, 0.26, 0.08, 0.14, mats.obsidian, -0.18, 0.63, 0.51, 0, 0, -0.18);
  addBox(head, 0.26, 0.08, 0.14, mats.obsidian, 0.18, 0.63, 0.51, 0, 0, 0.18);
  addBox(head, 0.42, 0.045, 0.05, mats.crimsonEyes, 0, 0.26, 0.52);

  addBox(head, 0.98, 0.035, 0.04, mats.crimsonVein, 0, 0.69, 0.49);
  addBox(head, 0.04, 0.4, 0.04, mats.crimsonVein, -0.5, 0.48, 0.26);
  addBox(head, 0.04, 0.4, 0.04, mats.crimsonVein, 0.5, 0.48, 0.26);
  addBox(head, 0.6, 0.04, 0.04, mats.crimsonVein, 0, 0.32, -0.49);

  // Integrated sharp crown structure
  addBox(head, 0.98, 0.14, 0.98, mats.metallicGrey, 0, 0.98, 0);
  addBox(head, 0.16, 0.44, 0.16, mats.agedSilver, 0, 1.24, 0.36);
  addBox(head, 0.14, 0.32, 0.14, mats.gunmetal, -0.28, 1.16, 0.32, 0, 0, 0.16);
  addBox(head, 0.14, 0.32, 0.14, mats.gunmetal, 0.28, 1.16, 0.32, 0, 0, -0.16);
  addBox(head, 0.16, 0.28, 0.16, mats.obsidian, -0.34, 1.12, -0.22, -0.12, 0, 0.15);
  addBox(head, 0.16, 0.28, 0.16, mats.obsidian, 0.34, 1.12, -0.22, -0.12, 0, -0.15);

  // Two upward-curving angular horns
  for (const side of [-1, 1] as const) {
    const horn = new THREE.Group();
    horn.position.set(side * 0.5, 0.78, 0.02);
    addBox(horn, 0.32, 0.24, 0.24, mats.gunmetal, side * 0.14, 0.04, 0, 0, 0, -side * 0.22);
    addBox(horn, 0.34, 0.2, 0.2, mats.obsidian, side * 0.4, 0.18, 0.04, 0, 0, -side * 0.58);
    addBox(horn, 0.2, 0.4, 0.18, mats.obsidian, side * 0.62, 0.44, 0.08, 0.06, 0, -side * 0.24);
    addBox(horn, 0.13, 0.34, 0.13, mats.agedSilver, side * 0.66, 0.78, 0.12, 0.1, 0, side * 0.12);
    addBox(horn, 0.06, 0.18, 0.18, mats.crimsonVein, side * 0.02, 0.02, 0);
    head.add(horn);
  }

  return head;
}

export function buildWarhammer(mats: VorakMaterials): THREE.Group {
  const hammer = new THREE.Group();
  hammer.name = "AbyssalWarhammer";

  // Thick handle with compact pommel right below lower grip
  addBox(hammer, 0.16, 3.65, 0.16, mats.charcoal, 0, 0.82, 0);
  addBox(hammer, 0.22, 0.55, 0.22, mats.gunmetal, 0, -0.12, 0);
  addBox(hammer, 0.22, 0.45, 0.22, mats.gunmetal, 0, 0.85, 0);
  addBox(hammer, 0.26, 0.26, 0.26, mats.metallicGrey, 0, 1.95, 0);
  addBox(hammer, 0.28, 0.2, 0.28, mats.metallicGrey, 0, -1.02, 0);
  addBox(hammer, 0.14, 0.2, 0.14, mats.agedSilver, 0, -1.16, 0);

  addBox(hammer, 0.04, 2.4, 0.18, mats.crimsonVein, 0, 0.82, 0);
  addBox(hammer, 0.18, 2.4, 0.04, mats.crimsonVein, 0, 0.82, 0);

  const rightGripAnchor = new THREE.Object3D();
  rightGripAnchor.name = "rightGripAnchor";
  rightGripAnchor.position.set(0, 0.08, 0);
  hammer.add(rightGripAnchor);

  const leftGripAnchor = new THREE.Object3D();
  leftGripAnchor.name = "leftGripAnchor";
  leftGripAnchor.position.set(0, -0.74, 0);
  hammer.add(leftGripAnchor);

  const pommelAnchor = new THREE.Object3D();
  pommelAnchor.name = "pommelAnchor";
  pommelAnchor.position.set(0, -1.16, 0);
  hammer.add(pommelAnchor);

  // Oversized rectangular hammerhead rotated 90 deg so iron striking faces align with swing plane
  const headGroup = new THREE.Group();
  headGroup.position.set(0, 2.55, 0);
  headGroup.rotation.y = Math.PI / 2;
  hammer.add(headGroup);

  addBox(headGroup, 1.56, 0.92, 0.94, mats.obsidian, 0, 0, 0);
  addBox(headGroup, 1.38, 0.18, 1.04, mats.gunmetal, 0, 0.48, 0);
  addBox(headGroup, 1.38, 0.16, 1.04, mats.gunmetal, 0, -0.46, 0);
  addBox(headGroup, 0.44, 1.08, 1.08, mats.metallicGrey, 0, 0, 0);

  for (const side of [-1, 1] as const) {
    addBox(headGroup, 0.22, 1.02, 1.02, mats.mutedIron, side * 0.82, 0, 0);
    addBox(headGroup, 0.1, 0.82, 0.82, mats.agedSilver, side * 0.93, 0, 0);
    addBox(headGroup, 0.05, 0.86, 0.98, mats.crimsonVein, side * 0.68, 0, 0);
  }

  addBox(headGroup, 0.34, 0.34, 1.12, mats.crimsonCore, 0, 0, 0);
  addBox(headGroup, 0.5, 0.08, 1.14, mats.obsidian, 0, 0.21, 0);
  addBox(headGroup, 0.5, 0.08, 1.14, mats.obsidian, 0, -0.21, 0);
  addBox(headGroup, 1.32, 0.06, 0.98, mats.crimsonVein, 0, 0, 0);
  addBox(headGroup, 0.28, 0.34, 0.28, mats.agedSilver, 0, 0.7, 0);

  const strikeFaceAnchor = new THREE.Object3D();
  strikeFaceAnchor.name = "strikeFaceAnchor";
  strikeFaceAnchor.position.set(-0.98, 0, 0);
  headGroup.add(strikeFaceAnchor);

  return hammer;
}