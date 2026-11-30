import type { SlimePatrolSpec } from "../level-1/layout";

export type MovingPlatformSpec = {
  id: number;
  x: number;
  y: number;
  width: number;
  height: number;
  minX: number;
  maxX: number;
  minY: number;
  maxY: number;
  speedX: number;
  speedY: number;
  startReversed?: boolean;
};

export const LEVEL_2_ROWS: readonly string[] = [
  "...............................................................................................................................................",
  "...............................................................................................................................................",
  "...............................................................................................................................................",
  ".....................................................................................***.......................................................",
  "......***....***...............***...................................................MMM....***................................................",
  ".....MMMM....MMM...............MMM..........................*.B.***..E...*..................MMM................................................",
  ".........................**.................**.............SSSSSSSSSSSSSSSS........................*..*.....**.................................",
  ".............*.*...............*.*.....................*...............................................................***.............F.......",
  ".......S.....................................C...............................................................C........................SSS......",
  "...B...S............C...E..............E....CC.B.P.............E.......^^^..C.B.P.............E..........P..CC...E.........B...E.....SDDD..B...",
  "GGGGGGGGGGGG......GGGGGGGGGGGG.....GGGGGGGGGGGGGGGGGG.....GGGGGGGGGGGGGGGGGGGGGGGGG.......GGGGGGGGG.....GGGGGGGGGGGGGGG...GGGGGGGGGGGGGGGGGGGGG",
  "DDDDDDDDDDDD......DDDDDDDDDDDD.....DDDDDDDDDDDDDDDDDD.....DDDDDDDDDDDDDDDDDDDDDDDDD.......DDDDDDDDD.....DDDDDDDDDDDDDDD...DDDDDDDDDDDDDDDDDDDDD",
];

export const LEVEL_2_ENEMIES: readonly SlimePatrolSpec[] = [
  { id: 1, spawnCol: 24, spawnRow: 9, minCol: 21, maxCol: 28, vx: 32 },
  { id: 2, spawnCol: 39, spawnRow: 9, minCol: 36, maxCol: 42, vx: 32 },
  { id: 3, spawnCol: 63, spawnRow: 9, minCol: 59, maxCol: 68, vx: 32 },
  { id: 4, spawnCol: 69, spawnRow: 5, minCol: 61, maxCol: 73, vx: 32 },
  { id: 5, spawnCol: 94, spawnRow: 9, minCol: 91, maxCol: 97, vx: 32 },
  { id: 6, spawnCol: 113, spawnRow: 9, minCol: 110, maxCol: 117, vx: 32 },
  { id: 7, spawnCol: 127, spawnRow: 9, minCol: 124, maxCol: 131, vx: 32 },
];

export const LEVEL_2_MOVING_PLATFORMS: readonly MovingPlatformSpec[] = [
  { id: 1, x: 192, y: 144, width: 32, height: 10, minX: 192, maxX: 256, minY: 144, maxY: 144, speedX: 40, speedY: 0 },
  { id: 2, x: 864, y: 152, width: 32, height: 10, minX: 864, maxX: 864, minY: 88, maxY: 152, speedX: 0, speedY: 38, startReversed: true },
  { id: 3, x: 1328, y: 144, width: 32, height: 10, minX: 1328, maxX: 1408, minY: 144, maxY: 144, speedX: 46, speedY: 0 },
  { id: 4, x: 1632, y: 112, width: 32, height: 10, minX: 1584, maxX: 1632, minY: 112, maxY: 112, speedX: 42, speedY: 0, startReversed: true },
];

export function createLevel2Layout() {
  return {
    rows: LEVEL_2_ROWS,
    slimes: LEVEL_2_ENEMIES,
    movingPlatforms: LEVEL_2_MOVING_PLATFORMS,
  };
}
