import { useCallback } from 'react'
import { getBoard } from '../../api/projects'
import { Layout } from '../layout/Layout'
import { Status } from '../feedback/Status'
import { useResource } from '../../hooks/useResource'
import { BoardColumns } from './BoardColumns'

export function BoardContent({ projectId }: { projectId: string }) {
  const load = useCallback(
    (signal: AbortSignal) => getBoard(projectId, signal),
    [projectId],
  )
  const { result, retry } = useResource(load)
  const board = result.status === 'ready' ? result.data : undefined
  return (
    <Layout page="Доска задач" project={board?.project}>
      {result.status === 'error' ? (
        <Status message={result.message} retry={retry} />
      ) : !board ? (
        <Status message="Загружаем доску…" />
      ) : (
        <>
          <div className="page-heading">
            <h1>{board.project.name}</h1>
            <p className="subtitle">
              Доска задач · Колонок: {board.columns.length}
            </p>
          </div>
          <BoardColumns board={board} />
        </>
      )}
    </Layout>
  )
}
