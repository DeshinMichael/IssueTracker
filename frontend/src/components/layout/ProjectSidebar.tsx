import { Link, NavLink, useMatch } from 'react-router-dom'
import { Check, Clock, Columns3, Eye, Users } from 'lucide-react'
import { boardPath, membersPath, projectsPath } from '../../app/paths'
import { useWorkspaceProjects } from '../../app/workspaceProjects'

import { features } from '../../app/features'

const quickLinks = [
  { label: 'Мои задачи', Icon: Check },
  { label: 'На проверке', Icon: Eye },
  { label: 'Просрочено', Icon: Clock },
]

export function ProjectSidebar({
  projectId,
  projectName,
}: {
  projectId: string
  projectName?: string
}) {
  const { result } = useWorkspaceProjects()
  const taskPage = useMatch('/projects/:id/tasks/*')
  const projectSections = [
    { label: 'Участники', icon: Users, path: membersPath, order: 20 },
    ...features.flatMap(({ projectLinks }) => projectLinks ?? []),
  ].sort((a, b) => a.order - b.order)
  const name =
    projectName ?? result?.projects?.find(({ id }) => id === projectId)?.name

  return (
    <div className="project-sidebar">
      <p className="side-label">Текущий проект</p>
      <p className="project-sidebar-name">
        <Columns3 size={16} aria-hidden="true" />
        {name ?? 'Проект'}
      </p>
      <nav className="project-sidebar-nav" aria-label="Навигация по проекту">
        <p className="side-label">Навигация</p>
        <NavLink
          end
          className={taskPage ? 'active' : undefined}
          to={boardPath(projectId)}
        >
          <Columns3 aria-hidden="true" />
          Доска задач
        </NavLink>
        {projectSections.map(({ label, icon: Icon, path }) => (
          <NavLink key={label} to={path(projectId)}>
            <Icon size={16} aria-hidden="true" />
            {label}
          </NavLink>
        ))}
        <Link className="project-sidebar-all" to={projectsPath}>
          Все проекты
        </Link>
      </nav>
      <nav className="project-sidebar-quick" aria-label="Быстрый доступ">
        <p className="side-label">Быстрый доступ</p>
        {quickLinks.map(({ label, Icon }) => (
          <button
            key={label}
            type="button"
            className="project-sidebar-item"
            disabled
          >
            <Icon size={16} aria-hidden="true" />
            {label}
          </button>
        ))}
      </nav>
    </div>
  )
}
