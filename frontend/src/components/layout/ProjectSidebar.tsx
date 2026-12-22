import { Link, NavLink, useMatch } from 'react-router-dom'
import { Columns3, Settings, Users } from 'lucide-react'
import {
  boardPath,
  membersPath,
  projectSettingsPath,
  projectsPath,
} from '../../app/paths'
import { useWorkspaceProjects } from '../../app/workspaceProjects'

import { features, projectSettingsFeature } from '../../app/features'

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
    ...(projectSettingsFeature()
      ? [
          {
            label: 'Настройки проекта',
            icon: Settings,
            path: projectSettingsPath,
            order: 40,
          },
        ]
      : []),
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
    </div>
  )
}
