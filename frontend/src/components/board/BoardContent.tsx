import { useCallback, type ReactNode } from 'react'
import { Plus } from 'lucide-react'
import { Link } from 'react-router-dom'
import { getBoard, type Board } from '../../api/projects'
import { newTaskPath } from '../../app/paths'
import { Layout } from '../layout/Layout'
import { Status } from '../feedback/Status'
import { useResource } from '../../hooks/useResource'
import { BoardColumns } from './BoardColumns'
import { useTaskMove } from './useTaskMove'

export function BoardContent({
  projectId,
  children,
}: {
  projectId: string
  children?: (board: Board) => ReactNode
}) {
  const load = useCallback(
    (signal: AbortSignal) => getBoard(projectId, signal),
    [projectId],
  )
  const { result, retry } = useResource(load)
  const { move, pending, error } = useTaskMove(retry)
  const board = result.status === 'ready' ? result.data : undefined
  return (
    <Layout page="Доска задач" project={board?.project}>
      {error && (
        <p className="board-move-error" role="alert">
          {error}
        </p>
      )}
      {result.status === 'error' ? (
        <Status message={result.message} retry={retry} />
      ) : !board ? (
        <Status message="Загружаем доску…" />
      ) : (
        <>
          <div className="page-heading board-heading">
            <div>
              <h1>{board.project.name}</h1>
              <p className="subtitle">
                Доска задач · Колонок: {board.columns.length}
              </p>
            </div>
            <Link className="primary" to={newTaskPath(projectId)}>
              <Plus aria-hidden="true" size={16} />
              Создать задачу
            </Link>
          </div>
          <BoardColumns
            board={board}
            pending={pending}
            onMove={(task, targetId) => void move(board, task, targetId)}
          />
          {children?.(board)}
        </>
      )}
    </Layout>
  )
}
