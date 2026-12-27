import { useEffect, useState } from 'react'
import { isDemo, type Project, urls, useApi } from './api.ts'
import { date } from './format.ts'
import { Card, Waiting } from './parts.tsx'
import { ProjectView } from './ProjectView.tsx'
import { RunView } from './RunView.tsx'

export function App() {
  const [, page, value] = useHash().split('/')
  return (
    <div className="mx-auto max-w-5xl px-4 pb-16">
      <header className="flex flex-wrap items-baseline justify-between gap-x-4 py-6">
        <a href="#/" className="font-semibold">TestScope</a>
        {isDemo && <p className="text-sm text-muted">Demo with real runs on Apache Commons Lang</p>}
      </header>
      <main>
        {page === 'run' ? <RunView key={value} id={value} />
          : page === 'project' ? <ProjectView key={value} name={decodeURIComponent(value)} />
          : <Projects />}
      </main>
    </div>
  )
}

function Projects() {
  const state = useApi<Project[]>(urls.projects())
  if (!state.data) return <Waiting state={state} />
  if (state.data.length === 1) return <ProjectView name={state.data[0].name} />
  return (
    <Card title="Projects" note={state.data.length === 0 ? 'No runs yet. Upload the report.json that "testscope run" writes.' : undefined}>
      <ul className="divide-y divide-line">
        {state.data.map((p) => (
          <li key={p.name} className="flex flex-wrap justify-between gap-x-4 py-3">
            <a className="font-medium break-all hover:underline" href={`#/project/${encodeURIComponent(p.name)}`}>{p.name}</a>
            <span className="text-sm text-muted">{p.runs} runs, last on {date(p.lastRunAt)}</span>
          </li>
        ))}
      </ul>
    </Card>
  )
}

function useHash(): string {
  const [hash, setHash] = useState(window.location.hash)
  useEffect(() => {
    const update = () => { setHash(window.location.hash); window.scrollTo(0, 0) }
    window.addEventListener('hashchange', update)
    return () => window.removeEventListener('hashchange', update)
  }, [])
  return hash
}
