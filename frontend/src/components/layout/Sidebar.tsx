import { Link, useLocation } from 'react-router-dom'
import {
  LayoutGrid,
  FolderClosed,
  Columns3,
  Plus,
  UserRound,
} from 'lucide-react'
import { boardPath } from '../../app/paths'
import type { Project } from '../../api/projects'
export function Sidebar({
  projects,
  project,
}: {
  projects?: Project[]
  project?: Project
}) {
  const { pathname } = useLocation()
  return (
    <aside className="sidebar">
      <p className="side-label">Рабочее пространство</p>
      <nav aria-label="Рабочее пространство">
        <Link className={pathname === '/' ? 'active' : ''} to="/">
          <LayoutGrid />
          Обзор
        </Link>
        <Link
          className={pathname === '/projects' ? 'active' : ''}
          to="/projects"
        >
          <FolderClosed />
          Мои проекты
          {projects && <span className="count">{projects.length}</span>}
        </Link>
        <Link className="mobile-create" to="/projects/new">
          <Plus />
          Новая доска
        </Link>
      </nav>
      <div className="side-boards">
        <p className="side-label">Ваши доски</p>
        {projects?.length === 0 ? (
          <div className="side-empty">
            <span className="tile">
              <Columns3 />
            </span>
            <b>Пока нет досок</b>
            <p>Создайте проект, чтобы начать работу с задачами</p>
            <Link to="/projects/new">
              <Plus />
              Новая доска
            </Link>
          </div>
        ) : (
          <>
            {(projects ?? (project ? [project] : [])).map((item) => (
              <Link
                className="side-project"
                key={item.id}
                to={boardPath(item.id)}
              >
                <Columns3 />
                {item.name}
              </Link>
            ))}
            <Link className="side-project new-link" to="/projects/new">
              <Plus />
              Новая доска
            </Link>
          </>
        )}
      </div>
      <div className="profile">
        <span className="avatar mint">
          <UserRound size={16} />
        </span>
        <div>
          <b>Пользователь</b>
          <small>Личное пространство</small>
        </div>
      </div>
    </aside>
  )
}
