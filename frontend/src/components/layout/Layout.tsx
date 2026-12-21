import type { ReactNode } from 'react'
import { Link, useLocation, useParams } from 'react-router-dom'
import { ChevronRight, Columns3, History, Settings } from 'lucide-react'
import type { Project } from '../../api/projects'

import { Sidebar } from './Sidebar'
import { SessionControls } from './SessionControls'
export function Layout({
  children,
  page,
  project,
}: {
  children: ReactNode
  page: string
  project?: Project
}) {
  const { pathname } = useLocation()
  const { id: projectId } = useParams()
  return (
    <div className="app">
      <header className="topbar">
        <Link to="/" className="brand">
          <span className="brand-icon">
            <Columns3 size={21} />
          </span>
          IssueTracker
        </Link>
        {projectId ? (
          <div
            className="project-header-actions"
            role="group"
            aria-label="Действия проекта"
          >
            <button
              type="button"
              aria-label="Журнал событий"
              title="Журнал событий"
              disabled
            >
              <History size={17} aria-hidden="true" />
            </button>
            <button
              type="button"
              aria-label="Настройки проекта"
              title="Настройки проекта"
              disabled
            >
              <Settings size={17} aria-hidden="true" />
            </button>
          </div>
        ) : (
          <div className="top-path">
            Рабочее пространство <span>/</span> <strong>{page}</strong>
          </div>
        )}
        <SessionControls />
      </header>
      <Sidebar projectId={projectId} projectName={project?.name} />

      <main>
        <div className="content">
          <nav className="crumb" aria-label="Путь к странице">
            <Link to={pathname.startsWith('/projects/') ? '/projects' : '/'}>
              {pathname.startsWith('/projects/')
                ? 'Все проекты'
                : 'Рабочее пространство'}
            </Link>
            <ChevronRight />
            {project && (
              <>
                {project.name}
                <ChevronRight />
              </>
            )}
            {page}
          </nav>
          {children}
        </div>
      </main>
    </div>
  )
}
