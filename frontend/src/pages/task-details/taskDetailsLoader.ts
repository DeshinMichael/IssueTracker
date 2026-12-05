import { replace, type LoaderFunctionArgs } from 'react-router-dom'
import { getBoard } from '../../api/projects'
import { ApiError } from '../../api/request'
import { getTask } from '../../api/tasks'
import { loginPathFor } from '../../app/paths'

export async function taskDetailsLoader({
  params,
  request,
}: LoaderFunctionArgs) {
  if (!params.id || !params.taskId) throw new Response(null, { status: 404 })

  try {
    const [board, task] = await Promise.all([
      getBoard(params.id, request.signal),
      getTask(params.id, params.taskId, request.signal),
    ])
    return {
      status: 'ready' as const,
      project: board.project,
      task,
      column: board.columns.find((item) => item.id === task.columnId)?.name,
    }
  } catch (error) {
    if (request.signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    return {
      status: 'error' as const,
      retryable: !(
        error instanceof ApiError &&
        (error.status === 403 || error.status === 404)
      ),
      message:
        error instanceof Error ? error.message : 'Не удалось загрузить задачу.',
    }
  }
}
