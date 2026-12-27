import { useState } from 'react'
import type { Run } from './api.ts'
import { date, duration, timeTicks } from './format.ts'
import { result } from './parts.tsx'

/** One column per run, oldest first. The runs table below shows the same values. */
export function TimeChart({ runs, fullSeconds }: { runs: Run[]; fullSeconds: number | null }) {
  const [active, setActive] = useState<number | null>(null)
  const ticks = timeTicks(Math.max(1, fullSeconds ?? 0, ...runs.map((r) => r.seconds)))
  const top = ticks[ticks.length - 1]
  const height = (seconds: number) => `${(seconds / top) * 100}%`
  const current = active === null ? undefined : runs[active]

  return (
    <figure>
      <figcaption className="flex flex-wrap gap-x-5 gap-y-1 text-sm text-muted">
        <Key className="bg-accent" name="Skipped some tests" />
        <Key className="bg-rest" name="Ran every test" />
        {fullSeconds !== null && (
          <span className="flex items-center gap-2">
            <DashedLine className="w-6" />
            Typical full run, {duration(fullSeconds)}
          </span>
        )}
      </figcaption>

      <div className="mt-4 grid grid-cols-[auto_1fr] gap-x-3">
        <div className="relative w-14 text-right text-xs text-muted tabular-nums">
          {ticks.map((t) => (
            <span key={t} className="absolute right-0 translate-y-1/2 whitespace-nowrap" style={{ bottom: height(t) }}>
              {duration(t)}
            </span>
          ))}
        </div>
        <div className="relative h-56">
          {ticks.map((t) => (
            <div key={t} className={`absolute inset-x-0 border-t ${t === 0 ? 'border-axis' : 'border-line'}`} style={{ bottom: height(t) }} />
          ))}
          <div className="absolute inset-0 flex items-end gap-0.5" onPointerLeave={() => setActive(null)}>
            {runs.map((run, i) => (
              <a
                key={run.id}
                href={`#/run/${run.id}`}
                aria-label={`${run.title}: ${result(run)}, ${duration(run.seconds)}`}
                className="flex h-full min-w-0 flex-1 items-end justify-center"
                onPointerEnter={() => setActive(i)}
                onFocus={() => setActive(i)}
                onBlur={() => setActive(null)}
              >
                <span
                  className={`w-full max-w-6 rounded-t ${ranEverything(run) ? 'bg-rest' : 'bg-accent'} ${active === i ? 'opacity-75' : ''}`}
                  style={{ height: height(run.seconds), minHeight: 2 }}
                />
              </a>
            ))}
          </div>
          {fullSeconds !== null && (
            <div className="pointer-events-none absolute inset-x-0" style={{ bottom: height(fullSeconds) }}>
              <DashedLine className="w-full" />
            </div>
          )}
          {current && active !== null && (
            <div
              className="pointer-events-none absolute bottom-full z-10 mb-2 w-60 rounded-md border border-line bg-surface p-3 text-sm shadow-lg"
              style={active < runs.length / 2 ? { left: `${(active / runs.length) * 100}%` } : { right: `${((runs.length - 1 - active) / runs.length) * 100}%` }}
            >
              <p className="font-semibold">{duration(current.seconds)}</p>
              <p>{result(current)}</p>
              <p className="mt-1 text-muted">{current.title}</p>
            </div>
          )}
        </div>
        <div />
        <div className="mt-2 flex justify-between text-xs text-muted">
          <span>{date(runs[0].startedAt)}</span>
          {runs.length > 1 && <span>{date(runs[runs.length - 1].startedAt)}</span>}
        </div>
      </div>
    </figure>
  )
}

function ranEverything(run: Run): boolean {
  return run.mode === 'SHADOW' || run.runEverything.length > 0
}

function Key({ className, name }: { className: string; name: string }) {
  return (
    <span className="flex items-center gap-2">
      <span className={`size-2.5 rounded-xs ${className}`} />
      {name}
    </span>
  )
}

function DashedLine({ className }: { className: string }) {
  return (
    <svg className={`block h-0.5 text-muted ${className}`} aria-hidden="true">
      <line x1="0" x2="100%" y1="1" y2="1" stroke="currentColor" strokeWidth="1.5" strokeDasharray="6 4" />
    </svg>
  )
}
