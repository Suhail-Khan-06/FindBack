/** Evenly spaced, human-friendly y-axis ticks from 0 up to at least `max`. */
export function niceTicks(rawMax: number): number[] {
  const max = Math.max(1, rawMax)
  const step = max <= 4 ? 1 : max <= 10 ? 2 : max <= 25 ? 5 : Math.ceil(max / 4 / 10) * 10
  const ticks: number[] = []
  for (let t = 0; t <= max + step - 1 && ticks.length < 8; t += step) ticks.push(t)
  if (ticks[ticks.length - 1]! < max) ticks.push(ticks[ticks.length - 1]! + step)
  return ticks
}
