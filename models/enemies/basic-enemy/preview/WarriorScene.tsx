import { Canvas, useFrame } from "@react-three/fiber";
import { ContactShadows, Environment, Lightformer, OrbitControls } from "@react-three/drei";
import { useEffect, useMemo, useRef, useState, type RefObject } from "react";
import * as THREE from "three";
import { AnimationPlayer, BASE_POSE, CLIPS, type Pose } from "../animations";
import { EnemyModel, pixelTexture } from "../character";

function Ground() {
  const mats = useMemo(() => {
    const grass = new THREE.MeshStandardMaterial({
      map: pixelTexture("#5d9b3a", ["#4f8a30", "#6aab44", "#77b84d"]),
      roughness: 1,
    });
    const dirt = new THREE.MeshStandardMaterial({
      map: pixelTexture("#7a5634", ["#6b4a2c", "#866040", "#5d9b3a"]),
      roughness: 1,
    });
    return [dirt, dirt, grass, dirt, dirt, dirt];
  }, []);
  const blocks = useMemo(() => {
    const out: [number, number][] = [];
    const R = 7;
    for (let x = -R; x <= R; x++) for (let z = -R; z <= R; z++) if (x * x + z * z <= R * R) out.push([x, z]);
    return out;
  }, []);
  return (
    <group>
      {blocks.map(([x, z]) => (
        <mesh key={`${x},${z}`} position={[x, -0.5, z]} material={mats} receiveShadow>
          <boxGeometry args={[1, 1, 1]} />
        </mesh>
      ))}
    </group>
  );
}

function Stepper({
  player,
  poseRef,
  onReady,
  barRef,
}: {
  player: AnimationPlayer;
  poseRef: RefObject<Pose>;
  onReady: () => void;
  barRef: RefObject<HTMLDivElement | null>;
}) {
  const ready = useRef(false);
  useFrame((_, d) => {
    poseRef.current = player.update(Math.min(d, 0.05));
    if (barRef.current) barRef.current.style.width = `${player.progress * 100}%`;
    if (!ready.current) {
      ready.current = true;
      onReady();
    }
  });
  return null;
}

export default function WarriorScene() {
  const player = useMemo(() => new AnimationPlayer(), []);
  const poseRef = useRef<Pose>({ ...BASE_POSE });
  const barRef = useRef<HTMLDivElement>(null);
  const [ready, setReady] = useState(false);
  const [clipId, setClipId] = useState("idle");
  const [playing, setPlaying] = useState(true);
  useEffect(() => {
    if ((import.meta as { env?: { DEV?: boolean } }).env?.DEV) {
      (window as unknown as { __enemy: AnimationPlayer }).__enemy = player;
    }
  }, [player]);
  useEffect(() => {
    const id = setInterval(() => setPlaying(player.playing), 200);
    return () => clearInterval(id);
  }, [player]);

  return (
    <div
      className="relative h-screen w-screen"
      style={{ background: "linear-gradient(#8ec5ee, #d9eefc)" }}
      data-scene-ready={ready ? "" : undefined}
    >
      <Canvas shadows camera={{ position: [5, 3.4, 8], fov: 42 }}>
        <hemisphereLight args={["#cfe8ff", "#4a6b2a", 0.6]} />
        <directionalLight
          position={[6, 10, 5]}
          intensity={2.2}
          castShadow
          shadow-mapSize={[2048, 2048]}
          shadow-camera-left={-6}
          shadow-camera-right={6}
          shadow-camera-top={6}
          shadow-camera-bottom={-6}
        />
        <Environment>
          <Lightformer intensity={4} position={[0, 5, 0]} scale={[10, 10, 1]} />
          <Lightformer intensity={1} color="#bcd" position={[-5, 1, -1]} rotation-y={Math.PI / 2} scale={[20, 1, 1]} />
        </Environment>
        <Ground />
        <EnemyModel poseRef={poseRef} />
        <ContactShadows position={[0, 0.01, 0]} opacity={0.4} scale={6} blur={2} />
        <OrbitControls target={[0, 1.2, 0]} enablePan={false} minDistance={2.5} maxDistance={14} maxPolarAngle={Math.PI / 2.1} />
        <Stepper player={player} poseRef={poseRef} barRef={barRef} onReady={() => setReady(true)} />
      </Canvas>

      <div className="absolute inset-x-0 bottom-0 flex justify-center p-2 sm:bottom-4">
        <div className="w-full max-w-3xl rounded-lg bg-black/55 p-2 text-white backdrop-blur-sm">
          <div className="grid grid-cols-3 gap-1.5 sm:grid-cols-5">
            {CLIPS.map((c) => (
              <button
                key={c.id}
                onClick={() => {
                  player.play(c.id);
                  setClipId(c.id);
                  setPlaying(true);
                }}
                className={`rounded-md px-2 py-1.5 font-mono text-[11px] font-bold uppercase leading-tight ${
                  clipId === c.id ? "bg-white text-black" : "bg-white/15 text-white"
                }`}
              >
                {c.label}
              </button>
            ))}
          </div>
          <div className="mt-2 grid grid-cols-[auto_auto_minmax(0,1fr)] items-center gap-2">
            <button
              onClick={() => {
                if (player.playing) player.pause();
                else player.resume();
                setPlaying(player.playing);
              }}
              className="rounded-md bg-amber-400 px-3 py-1.5 font-mono text-xs font-bold uppercase text-black"
            >
              {playing ? "Pause" : "Play"}
            </button>
            <button
              onClick={() => {
                player.pause();
                player.reset();
                setPlaying(false);
              }}
              className="rounded-md bg-white/15 px-3 py-1.5 font-mono text-xs font-bold uppercase"
            >
              Reset
            </button>
            <div className="relative h-4 min-w-0">
              <div className="absolute inset-x-0 top-1 h-2 overflow-hidden rounded bg-white/20">
                <div ref={barRef} className="h-full bg-amber-400" style={{ width: "0%" }} />
              </div>
              <input
                type="range"
                min={0}
                max={1000}
                defaultValue={0}
                aria-label="Scrub animation"
                onChange={(e) => {
                  player.pause();
                  player.seek(Number(e.target.value) / 1000);
                  setPlaying(false);
                }}
                className="absolute inset-0 h-4 w-full cursor-pointer opacity-0"
              />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
