import { useMemo, type ReactNode } from 'react'
import { Plus } from 'lucide-react'
import {
  Link,
  Navigate,
  useLocation,
  useRouteLoaderData,
  useSearchParams,
} from 'react-router-dom'
import type { Board } from '../../api/projects'
import { features } from '../../app/features'
import { loginPathFor, newTaskPath, projectsPath } from '../../app/paths'
import { workspaceRouteId, type requireSession } from '../../app/session'
import { Layout } from '../layout/Layout'
import { Status } from '../feedback/Status'
import { BoardColumns } from './BoardColumns'
import { useTaskMove } from './useTaskMove'
import { useBoardRefresh } from './useBoardRefresh'

export function BoardContent({
  projectId,
  children,
}: {
  projectId: string
  children?: (board: Board) => ReactNode
}) {
  const [params, setParams] = useSearchParams()
  const user = useRouteLoaderData<typeof requireSession>(workspaceRouteId)
  const Filters = features.find(
    ({ BoardFilters }) => BoardFilters,
  )?.BoardFilters
  const query = Filters && !children ? params.toString() : ''
  const { result, refreshNow, refreshing } = useBoardRefresh(
    projectId,
    query,
    user?.id,
  )
  const { move, pending, error } = useTaskMove(refreshNow)
  const location = useLocation()
  const lostProject = useMemo(() => ({ lostProjectId: projectId }), [projectId])
  if (result.status === 'expired')
    return <Navigate to={loginPathFor(location, true)} replace />
  if (result.status === 'closed')
    return <Navigate to={projectsPath} state={lostProject} replace />
  const board = result.status === 'ready' ? result.data : undefined
  return (
    <Layout page="Доска задач" project={board?.project}>
      {board && (
        <div className="page-heading board-heading">
          <div>
            <h1>{board.project.name}</h1>
            <p className="subtitle">
              Доска задач · Колонок: {board.columns.length}
            </p>
          </div>
          {board.canCreateTask !== false && (
            <Link className="primary" to={newTaskPath(projectId)}>
              <Plus aria-hidden="true" size={16} />
              Создать задачу
            </Link>
          )}
        </div>
      )}
      {Filters && !children && (
        <Filters
          projectId={projectId}
          params={params}
          onChange={setParams}
          disabled={Boolean(pending)}
        />
      )}
      {result.status === 'ready' && result.warning && (
        <div className="board-refresh-warning" role="status">
          <span>{result.warning} Показаны последние загруженные данные.</span>
          <button
            type="button"
            className="secondary"
            onClick={() => refreshNow()}
          >
            Повторить
          </button>
        </div>
      )}
      {error && (
        <p className="board-move-error" role="alert">
          {error}
        </p>
      )}
      {result.status === 'error' ? (
        <Status
          message={
            result.error instanceof Error
              ? result.error.message
              : 'Не удалось загрузить доску.'
          }
          retry={() => refreshNow()}
        />
      ) : !board ? (
        <Status message="Загружаем доску…" />
      ) : (
        <>
          {!refreshing && query && board.tasks.length === 0 && (
            <p className="board-filter-empty" role="status">
              Задачи не найдены. Измените или сбросьте фильтры.
            </p>
          )}
          <div aria-busy={refreshing} inert={refreshing}>
            <BoardColumns
              board={board}
              pending={pending}
              onMove={(task, targetId) => void move(board, task, targetId)}
            />
          </div>
          {children &&
            (board.canCreateTask === false ? (
              <p className="error" role="alert">
                У вас нет права создавать задачи в этом проекте.
              </p>
            ) : (
              children(board)
            ))}
        </>
      )}
    </Layout>
  )
}
