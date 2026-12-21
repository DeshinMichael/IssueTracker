import { replace, type LoaderFunctionArgs } from 'react-router-dom'
import { getCurrentUser } from '../../api/auth'
import { getBoard } from '../../api/projects'
import { ApiError } from '../../api/request'
import {
  commentPageSize,
  getTaskActions,
  getTaskAssignees,
  getTaskComments,
  getTaskTagOptions,
} from '../../api/taskDetails'
import { getTask } from '../../api/tasks'
import { loginPathFor } from '../../app/paths'

export async function taskDetailsLoader({
  params,
  request,
}: LoaderFunctionArgs) {
  if (!params.id || !params.taskId) throw new Response(null, { status: 404 })

  try {
    const [board, task, user] = await Promise.all([
      getBoard(params.id, request.signal),
      getTask(params.id, params.taskId, request.signal),
      getCurrentUser(request.signal),
    ])
    const rawOffset = Number(
      new URL(request.url).searchParams.get('commentsOffset'),
    )
    const offset =
      Number.isSafeInteger(rawOffset) && rawOffset > 0
        ? Math.floor(rawOffset / commentPageSize) * commentPageSize
        : 0
    const role = board.project.currentUserRole
    const admin = role?.hasAllPermissions === true
    const actions = admin
      ? { edit: true, tags: true, comment: true }
      : role?.id
        ? await getTaskActions(task, user.id, role.id, request.signal)
        : { edit: false, tags: false, comment: false }
    const [assignees, tags, comments] = await Promise.all([
      actions.edit
        ? getTaskAssignees(params.id, request.signal)
        : Promise.resolve([]),
      getTaskTagOptions(params.id, request.signal),
      getTaskComments(params.id, params.taskId, offset, request.signal).then(
        (page) => ({ status: 'ready' as const, ...page }),
        (error: unknown) => {
          if (
            request.signal.aborted ||
            (error instanceof ApiError && error.status === 401)
          )
            throw error
          return {
            status: 'error' as const,
            message:
              error instanceof Error
                ? error.message
                : 'Не удалось загрузить комментарии.',
          }
        },
      ),
    ])
    return {
      status: 'ready' as const,
      project: board.project,
      task,
      column: board.columns.find((item) => item.id === task.columnId)?.name,
      assignees,
      tags,
      comments,
      offset,
      userId: user.id,
      admin,
      actions,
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
