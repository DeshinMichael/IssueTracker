import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight, Columns3, Search } from 'lucide-react'
import type { Project } from '../../api/projects'
import { boardPath } from '../../app/paths'
import { CreateLink } from './CreateLink'

export function ProjectList({ projects }: { projects: Project[] }) {
  const [query, setQuery] = useState('')
  const filtered = projects.filter((p) =>
    p.name
      .toLocaleLowerCase('ru')
      .includes(query.trim().toLocaleLowerCase('ru')),
  )
  return (
    <>
      <div className="title-row">
        <h1>Мои проекты</h1>
        <CreateLink />
      </div>
      <label className="search">
        <Search />
        <input
          aria-label="Поиск по проектам"
          placeholder="Поиск по проектам"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
        />
      </label>
      <div className="projects">
        {filtered.map((p) => (
          <Link className="project-row" to={boardPath(p.id)} key={p.id}>
            <span className="tile">
              <Columns3 />
            </span>
            <div>
              <strong>{p.name}</strong>
              {p.description && <p>{p.description}</p>}
            </div>
            <ArrowRight />
          </Link>
        ))}
        {filtered.length === 0 && <p>Проекты не найдены</p>}
      </div>
    </>
  )
}
