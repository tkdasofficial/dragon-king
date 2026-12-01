import * as THREE from "three";

interface Shockwave {
  mesh: THREE.Mesh;
  mat: THREE.MeshBasicMaterial;
  age: number;
  maxAge: number;
  maxScale: number;
}

interface BurstParticle {
  mesh: THREE.Mesh;
  mat: THREE.MeshBasicMaterial;
  vel: THREE.Vector3;
  age: number;
  maxAge: number;
  gravity: number;
}

interface AmbientEmber {
  mesh: THREE.Mesh;
  angle: number;
  radius: number;
  speed: number;
  y: number;
}

export interface VorakVfx {
  group: THREE.Group;
  spawnShockwave: (x: number, z: number, maxScale?: number, duration?: number) => void;
  spawnImpactBurst: (
    x: number,
    y: number,
    z: number,
    count?: number,
    color?: number,
    spread?: number,
  ) => void;
  update: (dt: number, emberIntensity: number) => void;
  dispose: () => void;
}

export function createVorakVfx(): VorakVfx {
  const group = new THREE.Group();
  const ringGeo = new THREE.RingGeometry(0.45, 0.72, 24);
  ringGeo.rotateX(-Math.PI / 2);
  const cubeGeo = new THREE.BoxGeometry(0.11, 0.11, 0.11);
  const emberGeo = new THREE.BoxGeometry(0.06, 0.06, 0.06);
  const emberMat = new THREE.MeshBasicMaterial({
    color: 0xcc1624,
    transparent: true,
    opacity: 0.65,
  });

  const shockwaves: Shockwave[] = [];
  const particles: BurstParticle[] = [];
  const embers: AmbientEmber[] = [];

  for (let i = 0; i < 12; i++) {
    const mesh = new THREE.Mesh(emberGeo, emberMat);
    const angle = (i / 12) * Math.PI * 2;
    const radius = 1.6 + (i % 3) * 0.65;
    const y = (i / 12) * 4.8;
    mesh.position.set(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
    group.add(mesh);
    embers.push({ mesh, angle, radius, speed: 0.35 + (i % 4) * 0.12, y });
  }

  function spawnShockwave(x: number, z: number, maxScale = 4.5, duration = 0.65) {
    const mat = new THREE.MeshBasicMaterial({
      color: 0xe6192a,
      transparent: true,
      opacity: 0.85,
      side: THREE.DoubleSide,
      depthWrite: false,
    });
    const mesh = new THREE.Mesh(ringGeo, mat);
    mesh.position.set(x, 0.04, z);
    mesh.scale.setScalar(0.3);
    group.add(mesh);
    shockwaves.push({ mesh, mat, age: 0, maxAge: duration, maxScale });
  }

  function spawnImpactBurst(
    x: number,
    y: number,
    z: number,
    count = 10,
    color = 0xd91a28,
    spread = 2.6,
  ) {
    for (let i = 0; i < count; i++) {
      const mat = new THREE.MeshBasicMaterial({
        color: i % 3 === 0 ? 0x6b696e : color,
        transparent: true,
        opacity: 0.9,
      });
      const mesh = new THREE.Mesh(cubeGeo, mat);
      mesh.position.set(x, y, z);
      const a = (i / count) * Math.PI * 2 + Math.random() * 0.4;
      const speed = (0.45 + Math.random() * 0.65) * spread;
      group.add(mesh);
      particles.push({
        mesh,
        mat,
        vel: new THREE.Vector3(Math.cos(a) * speed, 1.4 + Math.random() * 2.2, Math.sin(a) * speed),
        age: 0,
        maxAge: 0.45 + Math.random() * 0.35,
        gravity: 7.5,
      });
    }
  }

  function update(dt: number, emberIntensity: number) {
    emberMat.opacity = Math.max(0, Math.min(0.75, emberIntensity * 0.55));
    for (const e of embers) {
      e.y += dt * e.speed * (0.6 + emberIntensity * 0.6);
      e.angle += dt * 0.25;
      if (e.y > 5.4) e.y = 0.2;
      e.mesh.position.set(Math.cos(e.angle) * e.radius, e.y, Math.sin(e.angle) * e.radius);
      e.mesh.visible = emberIntensity > 0.05;
    }

    for (let i = shockwaves.length - 1; i >= 0; i--) {
      const s = shockwaves[i]!;
      s.age += dt;
      const p = Math.min(1, s.age / s.maxAge);
      const scale = 0.3 + (s.maxScale - 0.3) * (1 - Math.pow(1 - p, 2));
      s.mesh.scale.setScalar(scale);
      s.mat.opacity = (1 - p) * 0.85;
      if (s.age >= s.maxAge) {
        group.remove(s.mesh);
        s.mat.dispose();
        shockwaves.splice(i, 1);
      }
    }

    for (let i = particles.length - 1; i >= 0; i--) {
      const pt = particles[i]!;
      pt.age += dt;
      pt.vel.y -= pt.gravity * dt;
      pt.mesh.position.addScaledVector(pt.vel, dt);
      if (pt.mesh.position.y < 0.05) {
        pt.mesh.position.y = 0.05;
        pt.vel.y *= -0.25;
      }
      const p = Math.min(1, pt.age / pt.maxAge);
      pt.mat.opacity = 1 - p;
      pt.mesh.scale.setScalar(1 - p * 0.5);
      if (pt.age >= pt.maxAge) {
        group.remove(pt.mesh);
        pt.mat.dispose();
        particles.splice(i, 1);
      }
    }
  }

  return {
    group,
    spawnShockwave,
    spawnImpactBurst,
    update,
    dispose: () => {
      ringGeo.dispose();
      cubeGeo.dispose();
      emberGeo.dispose();
      emberMat.dispose();
      for (const s of shockwaves) s.mat.dispose();
      for (const p of particles) p.mat.dispose();
    },
  };
}