import { data, replace, type ActionFunctionArgs } from 'react-router-dom'
import { getCurrentUser } from '../../api/auth'
import { projectResource, removeResource } from '../../api/deletion'
import { getBoard } from '../../api/projects'
import { ApiError } from '../../api/request'
import {
  boardPath,
  loginPathFor,
  membersPath,
  projectUnavailablePath,
  projectsPath,
} from '../../app/paths'

export async function removeTaskAction({
  params,
  request,
}: ActionFunctionArgs) {
  const { id, taskId } = params
  if (!id || !taskId) throw new Response(null, { status: 404 })
  return runRemoval(id, request, async () => {
    await removeResource(
      projectResource(id) + '/tasks/' + encodeURIComponent(taskId),
      request.signal,
    )
    return boardPath(id)
  })
}

export async function removeProjectAction({
  params,
  request,
}: ActionFunctionArgs) {
  const { id } = params
  if (!id) throw new Response(null, { status: 404 })
  const name = (await request.formData()).get('confirmationName')
  if (typeof name !== 'string' || name === '')
    return data({ error: 'Введите название проекта.' }, { status: 400 })
  return runRemoval(id, request, async () => {
    await removeResource(projectResource(id), request.signal, name)
    return projectsPath
  })
}

export async function removeMemberAction({
  params,
  request,
}: ActionFunctionArgs) {
  const { id } = params
  if (!id) throw new Response(null, { status: 404 })
  const memberId = (await request.formData()).get('memberId')
  if (typeof memberId !== 'string' || !memberId)
    return data({ error: 'Выберите участника.' }, { status: 400 })
  return runRemoval(id, request, async () => {
    const user = await getCurrentUser(request.signal)
    await removeResource(
      projectResource(id) + '/members/' + encodeURIComponent(memberId),
      request.signal,
    )
    return user.id === memberId ? projectsPath : membersPath(id)
  })
}

export type RemovalError = { error: string; expectedName?: string }

async function runRemoval(
  projectId: string,
  request: Request,
  remove: () => Promise<string>,
) {
  try {
    return replace(await remove())
  } catch (error) {
    if (request.signal.aborted) throw error
    if (error instanceof ApiError) {
      if (error.status === 401)
        return replace(loginPathFor(new URL(request.url), true))
      if (error.code === 'PROJECT_NOT_FOUND')
        return replace(projectUnavailablePath)
      if (error.code === 'LAST_PROJECT_ADMIN')
        return data<RemovalError>(
          { error: 'В проекте должен остаться хотя бы один администратор.' },
          { status: 409 },
        )
      if (error.code === 'INVALID_CONFIRMATION') {
        const board = await getBoard(projectId, request.signal).catch(
          () => undefined,
        )
        if (request.signal.aborted) throw error
        return data<RemovalError>(
          {
            error: 'Название не совпадает. Введите текущее название проекта.',
            expectedName: board?.project.name,
          },
          { status: 400 },
        )
      }
    }
    return data<RemovalError>(
      {
        error:
          error instanceof Error
            ? error.message
            : 'Не удалось выполнить удаление.',
      },
      { status: error instanceof ApiError ? (error.status ?? 502) : 500 },
    )
  }
}
