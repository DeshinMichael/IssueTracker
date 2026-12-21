import {
  Link,
  NavLink,
  useLocation,
  useRouteLoaderData,
} from 'react-router-dom'
import {
  LayoutGrid,
  FolderClosed,
  Columns3,
  Plus,
  UserRound,
} from 'lucide-react'
import { boardPath } from '../../app/paths'
import { workspaceRouteId, type requireSession } from '../../app/session'
import { useWorkspaceProjects } from '../../app/workspaceProjects'

export function Sidebar() {
  const { pathname } = useLocation()
  const user = useRouteLoaderData<typeof requireSession>(workspaceRouteId)
  const name = user?.name.trim() || 'Пользователь'
  const { result, retry } = useWorkspaceProjects()
  const projects = result?.projects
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
            {!result && <p className="side-message">Загружаем доски…</p>}
            {result?.status === 'error' && (
              <div className="side-message">
                Не удалось загрузить доски.{' '}
                <button type="button" onClick={retry}>
                  Повторить
                </button>
              </div>
            )}
            {projects?.map((item) => (
              <NavLink
                end
                className="side-project"
                key={item.id}
                to={boardPath(item.id)}
              >
                <Columns3 />
                {item.name}
              </NavLink>
            ))}
            <Link className="side-project new-link" to="/projects/new">
              <Plus />
              Новая доска
            </Link>
          </>
        )}
      </div>
      <div className="profile">
        <span className="avatar" aria-hidden="true">
          <UserRound size={16} />
        </span>
        <div>
          <b>{name}</b>
          <small>Личное пространство</small>
        </div>
      </div>
    </aside>
  )
}
