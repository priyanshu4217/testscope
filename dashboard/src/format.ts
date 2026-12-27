export function duration(seconds: number): string {
  const s = Math.round(seconds)
  if (s < 60) return `${s} s`
  const minutes = Math.floor(s / 60)
  return s % 60 === 0 ? `${minutes} min` : `${minutes} min ${s % 60} s`
}

export function percent(share: number): string {
  return `${Math.round(share * 100)}%`
}

export function date(iso: string): string {
  return new Date(iso).toLocaleString(undefined, { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })
}

export function simpleName(className: string): string {
  return className.slice(className.lastIndexOf('.') + 1)
}

/** Round axis steps, in seconds, that cover the largest value with two to five lines. */
export function timeTicks(max: number): number[] {
  const steps = [1, 2, 5, 10, 15, 30, 60, 120, 300, 600, 900, 1800, 3600, 7200, 14400, 28800, 86400]
  const step = steps.find((s) => max / s <= 4) ?? Math.ceil(max / 4)
  const ticks = [0]
  while (ticks[ticks.length - 1] < max) ticks.push(ticks[ticks.length - 1] + step)
  return ticks
}
