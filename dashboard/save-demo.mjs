// Saves one project from a running TestScope server as the data for the online demo.
// Usage: node save-demo.mjs http://localhost:8080 owner/project
import { mkdir, rm, writeFile } from 'node:fs/promises'

const [server, name] = process.argv.slice(2)
const folder = new URL('./public/demo/', import.meta.url)
const get = async (path) => {
  const response = await fetch(server + path)
  if (!response.ok) throw new Error(`${path}: ${response.status}`)
  return response.json()
}
const save = (file, data) => writeFile(new URL(file, folder), JSON.stringify(data))

await rm(folder, { recursive: true, force: true })
await mkdir(folder, { recursive: true })
await save('projects.json', (await get('/api/projects')).filter((p) => p.name === name))
const project = await get(`/api/project?name=${encodeURIComponent(name)}`)
await save('project.json', project)
for (const { id } of project.runs) await save(`run-${id}.json`, await get(`/api/runs/${id}`))
console.log(`Saved ${project.runs.length} runs.`)
