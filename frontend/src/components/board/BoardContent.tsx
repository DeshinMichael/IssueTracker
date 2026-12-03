import { useCallback } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { getBoard } from '../../api/projects'
import { ApiError } from '../../api/request'
import { loginPathFor } from '../../app/paths'
import { Layout } from '../layout/Layout'
import { Status } from '../feedback/Status'
import { useResource } from '../../hooks/useResource'

export function BoardContent({ projectId }: { projectId: string }) {
  const load = useCallback(
    (signal: AbortSignal) => getBoard(projectId, signal),
    [projectId],
  )
  const { result, retry } = useResource(load)
  const location = useLocation()
  if (
    result.status === 'error' &&
    result.error instanceof ApiError &&
    result.error.status === 401
  )
    return <Navigate to={loginPathFor(location, true)} replace />

  const board = result.status === 'ready' ? result.data : undefined
  return (
    <Layout page="Доска задач" project={board?.project}>
      {result.status === 'error' ? (
        <Status
          message={
            result.error instanceof Error
              ? result.error.message
              : 'Не удалось загрузить доску.'
          }
          retry={retry}
        />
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
          <div className="board">
            {board.columns.map((column) => (
              <section className="column" key={column.id}>
                <h2>
                  <i />
                  {column.name}
                </h2>
              </section>
            ))}
          </div>
        </>
      )}
    </Layout>
  )
}
