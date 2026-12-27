import { useState } from 'react'
import { type RunPage, type TestResult, urls, useApi } from './api.ts'
import { date, duration, simpleName } from './format.ts'
import { Card, Problem, result, Stat, Stats, Waiting } from './parts.tsx'

const filters: Record<string, (test: TestResult) => boolean> = {
  Selected: (t) => t.selected,
  Failed: (t) => t.outcome === 'FAILED',
  'Not selected': (t) => !t.selected,
}
const PAGE = 100

export function RunView({ id }: { id: string }) {
  const state = useApi<RunPage>(urls.run(id))
  const [filter, setFilter] = useState('Selected')
  const [limit, setLimit] = useState(PAGE)
  if (!state.data) return <Waiting state={state} />
  const { run, changes, tests } = state.data
  const shown = tests.filter(filters[filter])

  return (
    <div className="space-y-6">
      <div>
        <a className="text-sm text-accent hover:underline" href={`#/project/${encodeURIComponent(run.project)}`}>
          {run.project}
        </a>
        <h1 className="mt-1 text-xl font-semibold break-words">{run.title || `Run ${run.id}`}</h1>
        <p className="mt-1 text-sm text-muted">
          {[run.commit.slice(0, 7), run.branch, date(run.startedAt)].filter(Boolean).join(', ')}
        </p>
      </div>

      <Stats>
        <Stat label="Test classes" value={result(run)} note={run.mode === 'SHADOW' ? 'Shadow mode skips nothing' : run.runEverything.length > 0 ? 'Reasons are listed below' : 'Chosen from the recording'} />
        <Stat label="Time" value={duration(run.seconds)} note="The whole Maven run" />
        <Stat label="Failed" value={String(run.failed)} note={run.failed === 0 ? 'Every test that ran passed' : 'Listed below'} />
        {run.mode === 'SHADOW' && <Stat label="Missed failures" value={String(run.missed)} note="Failed, but not selected" />}
      </Stats>

      {run.runEverything.length > 0 && (
        <Card title="Why every test ran">
          <ul className="space-y-1 text-sm">
            {run.runEverything.slice(0, 10).map((reason) => (
              <li key={reason} className="break-words">{reason}</li>
            ))}
          </ul>
        </Card>
      )}

      <Card title="Changed classes" note={changes.length === 0 ? 'No class differs from the recording.' : undefined}>
        <ul className="space-y-1 text-sm">
          {changes.slice(0, 30).map((c) => (
            <li key={c.name} className="break-all">
              {c.name} <span className="text-muted">{c.change}</span>
            </li>
          ))}
          {changes.length > 30 && <li className="text-muted">and {changes.length - 30} more</li>}
        </ul>
      </Card>

      <Card title="Tests">
        <div className="flex flex-wrap gap-2" role="group" aria-label="Show">
          {Object.entries(filters).map(([name, matches]) => (
            <button
              key={name}
              type="button"
              aria-pressed={filter === name}
              className="cursor-pointer rounded-md border border-line px-3 py-1.5 text-sm hover:bg-page aria-pressed:border-accent aria-pressed:font-medium"
              onClick={() => { setFilter(name); setLimit(PAGE) }}
            >
              {name} <span className="text-muted tabular-nums">{tests.filter(matches).length}</span>
            </button>
          ))}
        </div>
        <ul className="mt-4 divide-y divide-line text-sm">
          {shown.slice(0, limit).map((t) => <TestRow key={t.name} test={t} />)}
          {shown.length === 0 && <li className="py-3 text-muted">No tests here.</li>}
        </ul>
        {shown.length > limit && (
          <button type="button" className="mt-3 cursor-pointer text-sm text-accent hover:underline" onClick={() => setLimit(limit + PAGE)}>
            Show more
          </button>
        )}
      </Card>
    </div>
  )
}

function TestRow({ test }: { test: TestResult }) {
  return (
    <li className="py-3">
      <div className="flex flex-wrap justify-between gap-x-4">
        <span className="font-medium break-all" title={test.name}>{simpleName(test.name)}</span>
        {test.outcome === 'FAILED' ? <Problem>{test.selected ? 'Failed' : 'Failed, would be missed'}</Problem>
          : <span className="text-muted">{test.outcome === 'PASSED' ? `Passed in ${duration(test.seconds)}` : 'Skipped'}</span>}
      </div>
      {test.path.length > 1 ? (
        <ol className="mt-1.5 flex flex-wrap items-center gap-1 text-muted" aria-label="How this test reaches the changed class">
          {test.path.map((name, i) => (
            <li key={name} className="flex items-center gap-1" title={name}>
              {i > 0 && <span aria-hidden="true">→</span>}
              <span className={i === test.path.length - 1 ? 'rounded border border-accent px-1.5 text-ink' : 'rounded border border-line px-1.5'}>
                {simpleName(name)}
              </span>
            </li>
          ))}
        </ol>
      ) : (
        <p className="mt-1 text-muted">{test.reason}</p>
      )}
    </li>
  )
}
