import type { ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { ChevronRight, Columns3 } from 'lucide-react'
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
  return (
    <div className="app">
      <header className="topbar">
        <Link to="/" className="brand">
          <span className="brand-icon">
            <Columns3 size={21} />
          </span>
          IssueTracker
        </Link>
        <div className="top-path">
          Рабочее пространство <span>/</span> <strong>{page}</strong>
        </div>
        <SessionControls />
      </header>
      <Sidebar />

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
