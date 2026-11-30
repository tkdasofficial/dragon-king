import { u } from "./constants";
import { Box } from "./materials";
import type { SwordProps } from "./types";

/** Attachable sword. Origin = centre of the (two-hand) grip; blade runs along +Y, edges face ±Z. */
export function Sword({ m }: SwordProps) {
  return (
    <group>
      <Box p={[0, 0, 0]} s={[1.2 * u, 8 * u, 1.2 * u]} m={m.grip} />
      <Box p={[0, -4.6 * u, 0]} s={[1.8 * u, 1.4 * u, 1.8 * u]} m={m.gold} />
      <Box p={[0, 4.6 * u, 0]} s={[7 * u, 1.2 * u, 1.4 * u]} m={m.gold} />
      <Box p={[0, 4.6 * u, 0.75 * u]} s={[1 * u, 1 * u, 0.2 * u]} m={m.gem} />
      <Box p={[0, 13.2 * u, 0]} s={[0.5 * u, 16 * u, 2.2 * u]} m={m.blade} />
      <Box p={[0, 13.2 * u, 0]} s={[0.6 * u, 15 * u, 0.6 * u]} m={m.edge} />
      <Box p={[0, 21.7 * u, 0]} s={[0.5 * u, 1.5 * u, 1.2 * u]} m={m.blade} />
    </group>
  );
}
