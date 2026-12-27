import { useEffect, useState } from 'react'

export type Run = {
  id: number
  project: string
  commit: string
  branch: string
  title: string
  startedAt: string
  mode: 'SELECT' | 'SHADOW'
  seconds: number
  runEverything: string[]
  total: number
  selected: number
  failed: number
  missed: number
}

export type Summary = {
  runs: number
  shadowRuns: number
  missedFailures: number
  fullSeconds: number | null
  selectedSeconds: number | null
  fullRunShare: number
  skippedShare: number
}

export type FlakyTest = { name: string; commits: number; lastSeenAt: string }
export type Project = { name: string; runs: number; lastRunAt: string }
export type ProjectPage = { summary: Summary; runs: Run[]; flakyTests: FlakyTest[] }
export type TestResult = {
  name: string
  selected: boolean
  reason: string
  path: string[]
  outcome: 'PASSED' | 'FAILED' | 'SKIPPED'
  seconds: number
}
export type RunPage = { run: Run; changes: { name: string; change: string }[]; tests: TestResult[] }

/** The demo on GitHub Pages has no server, so it reads saved copies of the same responses. */
export const isDemo = import.meta.env.VITE_DEMO === '1'

export const urls = {
  projects: () => (isDemo ? 'demo/projects.json' : '/api/projects'),
  project: (name: string) => (isDemo ? 'demo/project.json' : `/api/project?name=${encodeURIComponent(name)}`),
  run: (id: string) => (isDemo ? `demo/run-${id}.json` : `/api/runs/${id}`),
}

export type Loaded<T> = { data?: T; error?: string }

export function useApi<T>(url: string): Loaded<T> {
  const [state, setState] = useState<Loaded<T> & { url?: string }>({})
  useEffect(() => {
    const abort = new AbortController()
    fetch(url, { signal: abort.signal })
      .then(async (response) => {
        if (!response.ok) throw new Error(response.status === 404 ? 'Not found.' : `The server answered with ${response.status}.`)
        setState({ url, data: await response.json() })
      })
      .catch((error) => {
        if (!abort.signal.aborted) setState({ url, error: error instanceof Error ? error.message : String(error) })
      })
    return () => abort.abort()
  }, [url])
  return state.url === url ? state : {}
}
