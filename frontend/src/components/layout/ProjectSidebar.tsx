import { Link } from 'react-router-dom'
import {
  Check,
  Clock,
  Columns3,
  Eye,
  GitFork,
  History,
  Settings,
  Users,
} from 'lucide-react'
import { boardPath, projectsPath } from '../../app/paths'
import { useWorkspaceProjects } from '../../app/workspaceProjects'

const projectSections = [
  { label: 'Граф переходов', Icon: GitFork },
  { label: 'Участники', Icon: Users },
  { label: 'Журнал событий', Icon: History },
  { label: 'Настройки проекта', Icon: Settings },
]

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
        <Link className="active" to={boardPath(projectId)}>
          <Columns3 aria-hidden="true" />
          Доска задач
        </Link>
        {projectSections.map(({ label, Icon }) => (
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
