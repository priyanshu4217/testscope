import { type ProjectPage, urls, useApi } from './api.ts'
import { date, duration, percent } from './format.ts'
import { Card, Problem, result, Stat, Stats, Waiting } from './parts.tsx'
import { TimeChart } from './TimeChart.tsx'

export function ProjectView({ name }: { name: string }) {
  const state = useApi<ProjectPage>(urls.project(name))
  if (!state.data) return <Waiting state={state} />
  const { summary, runs, flakyTests } = state.data

  return (
    <div className="space-y-6">
      <h1 className="text-xl font-semibold break-words">{name}</h1>
      <Stats>
        <Stat
          label="Missed failures"
          value={summary.shadowRuns === 0 ? 'Unknown' : String(summary.missedFailures)}
          note={summary.shadowRuns === 0 ? 'Needs a shadow run to measure' : `Checked in ${count(summary.shadowRuns, 'shadow run')}`}
        />
        <Stat
          label="Typical selected run"
          value={summary.selectedSeconds === null ? 'None yet' : duration(summary.selectedSeconds)}
          note={summary.fullSeconds === null ? 'No full run to compare with' : `A full run takes ${duration(summary.fullSeconds)}`}
        />
        <Stat label="Tests skipped" value={percent(summary.skippedShare)} note="Average over all runs" />
        <Stat label="Full runs needed" value={percent(summary.fullRunShare)} note="A change could affect any test" />
      </Stats>

      <Card title="Time per run" note="Total time of the Maven run, including compiling and choosing tests. Select a column to see the run.">
        <TimeChart runs={runs.slice(0, 40).reverse()} fullSeconds={summary.fullSeconds} />
      </Card>

      <Card title="Runs">
        <div className="overflow-x-auto">
          <table className="w-full min-w-2xl text-left text-sm">
            <thead className="text-muted">
              <tr className="border-b border-line">
                <th className="py-2 pr-4 font-normal">Commit</th>
                <th className="py-2 pr-4 font-normal">Tests</th>
                <th className="py-2 pr-4 text-right font-normal">Time</th>
                <th className="py-2 pr-4 font-normal">Result</th>
                <th className="py-2 font-normal">Started</th>
              </tr>
            </thead>
            <tbody>
              {runs.map((run) => (
                <tr key={run.id} className="border-b border-line last:border-0">
                  <td className="max-w-80 py-2 pr-4">
                    <a className="block truncate hover:underline" href={`#/run/${run.id}`} title={run.title}>
                      {run.title || run.commit.slice(0, 7) || `Run ${run.id}`}
                    </a>
                  </td>
                  <td className="py-2 pr-4 whitespace-nowrap">{result(run)}</td>
                  <td className="py-2 pr-4 text-right whitespace-nowrap tabular-nums">{duration(run.seconds)}</td>
                  <td className="py-2 pr-4 whitespace-nowrap">
                    {run.missed > 0 ? <Problem>{run.missed} missed</Problem> : run.failed > 0 ? <Problem>{run.failed} failed</Problem> : 'Passed'}
                  </td>
                  <td className="py-2 whitespace-nowrap text-muted">{date(run.startedAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>

      <Card title="Flaky tests" note="Tests that both passed and failed on the same commit.">
        {flakyTests.length === 0 ? (
          <p className="text-sm text-muted">None found.</p>
        ) : (
          <ul className="space-y-2 text-sm">
            {flakyTests.map((t) => (
              <li key={t.name} className="flex flex-wrap justify-between gap-x-4">
                <span className="break-all">{t.name}</span>
                <span className="text-muted">
                  {count(t.commits, 'commit')}, last on {date(t.lastSeenAt)}
                </span>
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  )
}

function count(n: number, noun: string): string {
  return `${n} ${noun}${n === 1 ? '' : 's'}`
}
