import type { ReactNode } from 'react'
import type { Loaded, Run } from './api.ts'

export function Card({ title, note, children }: { title: string; note?: string; children: ReactNode }) {
  return (
    <section className="rounded-lg border border-line bg-surface p-5">
      <h2 className="font-semibold">{title}</h2>
      {note && <p className="mt-1 max-w-prose text-sm text-muted">{note}</p>}
      <div className="mt-4">{children}</div>
    </section>
  )
}

export function Stat({ label, value, note }: { label: string; value: string; note: string }) {
  return (
    <div className="bg-surface p-5">
      <dt className="text-sm text-muted">{label}</dt>
      <dd className="mt-1 text-2xl font-semibold">{value}</dd>
      <dd className="mt-1 text-sm text-muted">{note}</dd>
    </div>
  )
}

/** Stats in one bordered block. The 1px gap shows the line colour between them. */
export function Stats({ children }: { children: ReactNode }) {
  return (
    <dl className="grid grid-cols-[repeat(auto-fit,minmax(13rem,1fr))] gap-px overflow-hidden rounded-lg border border-line bg-line">
      {children}
    </dl>
  )
}

export function Waiting({ state }: { state: Loaded<unknown> }) {
  return <p className="py-16 text-center text-muted">{state.error ? `Couldn't load this page. ${state.error}` : 'Loading…'}</p>
}

/** What a run did, in a few words. */
export function result(run: Run): string {
  if (run.runEverything.length > 0) return `Ran all ${run.total}`
  return run.mode === 'SHADOW' ? `Ran all ${run.total}, would pick ${run.selected}` : `Ran ${run.selected} of ${run.total}`
}

export function Problem({ children }: { children: ReactNode }) {
  return (
    <span className="whitespace-nowrap font-medium text-critical">
      <span aria-hidden="true">✕ </span>
      {children}
    </span>
  )
}
