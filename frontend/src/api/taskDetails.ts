import { getCsrfToken } from './csrf'
import { ApiError, isRecord, requestJson } from './request'
import type { Assignee, CreateTask } from './tasks'

export const commentPageSize = 50

export interface TaskComment {
  id: string
  author: Assignee
  text: string
  isEdited: boolean
  createdAt: string
}

interface TagOption {
  name: string
  color: string
}

function projectApi(projectId: string) {
  return '/api/projects/' + encodeURIComponent(projectId)
}

function taskApi(projectId: string, taskId: string) {
  return projectApi(projectId) + '/tasks/' + encodeURIComponent(taskId)
}

function isAssignee(item: unknown): item is Assignee {
  return (
    isRecord(item) &&
    typeof item.id === 'string' &&
    typeof item.name === 'string'
  )
}

function isComment(item: unknown): item is TaskComment {
  return (
    isRecord(item) &&
    typeof item.id === 'string' &&
    isAssignee(item.author) &&
    typeof item.text === 'string' &&
    typeof item.isEdited === 'boolean' &&
    typeof item.createdAt === 'string'
  )
}

function isTag(item: unknown): item is TagOption {
  return (
    isRecord(item) &&
    typeof item.name === 'string' &&
    typeof item.color === 'string'
  )
}

export async function getTaskComments(
  projectId: string,
  taskId: string,
  offset: number,
  signal: AbortSignal,
) {
  const data = await requestJson(
    taskApi(projectId, taskId) +
      '/comments?limit=' +
      commentPageSize +
      '&offset=' +
      offset,
    { signal },
  )
  if (
    isRecord(data) &&
    Array.isArray(data.items) &&
    data.items.every(isComment) &&
    typeof data.total === 'number' &&
    Number.isSafeInteger(data.total) &&
    data.total >= 0
  )
    return { items: data.items, total: data.total }
  throw new ApiError('Не удалось прочитать комментарии.')
}

export async function getTaskAssignees(projectId: string, signal: AbortSignal) {
  const data = await requestJson(projectApi(projectId) + '/members', { signal })
  if (isRecord(data) && Array.isArray(data.items)) {
    const users: unknown[] = data.items.map((item: unknown) =>
      isRecord(item) ? item.user : null,
    )
    if (users.every(isAssignee)) return users
  }
  throw new ApiError('Не удалось прочитать исполнителей.')
}

export async function getTaskTagOptions(
  projectId: string,
  signal: AbortSignal,
) {
  const data = await requestJson(projectApi(projectId) + '/tags', { signal })
  if (isRecord(data) && Array.isArray(data.items) && data.items.every(isTag))
    return data.items
  throw new ApiError('Не удалось прочитать каталог тегов.')
}

export async function getTaskActions(
  task: { id: string; projectId: string; columnId: string },
  userId: string,
  roleId: string,
  signal: AbortSignal,
) {
  const data = await requestJson(projectApi(task.projectId) + '/roles', {
    signal,
  })
  if (!isRecord(data) || !Array.isArray(data.items))
    throw new ApiError('Не удалось прочитать права задачи.')
  const role: unknown = data.items.find(
    (item: unknown) => isRecord(item) && item.id === roleId,
  )
  if (!isRecord(role) || !isRecord(role.permissions))
    throw new ApiError('Не удалось определить права вашей роли.')

  const permissions = role.permissions
  const allows = (group: 'tasks' | 'commentsAndHistory', action: string) => {
    const block = permissions[group]
    return (
      isRecord(block) &&
      Array.isArray(block.rules) &&
      block.rules.some((rule) => {
        if (
          !isRecord(rule) ||
          rule.action !== action ||
          !Array.isArray(rule.userRestrictions)
        )
          return false
        return (
          (rule.userRestrictions.length === 0 ||
            rule.userRestrictions.includes(userId)) &&
          ((rule.scopeType === 'PROJECT' && rule.scopeId === task.projectId) ||
            (rule.scopeType === 'COLUMN' && rule.scopeId === task.columnId) ||
            (rule.scopeType === 'TASK' && rule.scopeId === task.id))
        )
      })
    )
  }
  return {
    edit: allows('tasks', 'EDIT_TASK'),
    tags: allows('tasks', 'ADD_TAG'),
    comment: allows('commentsAndHistory', 'COMMENT_TASK'),
  }
}

async function mutateTask(
  path: string,
  method: 'POST' | 'PATCH' | 'DELETE',
  body: object | undefined,
  signal: AbortSignal,
  status = 200,
) {
  const token = await getCsrfToken(signal)
  return requestJson(
    path,
    {
      method,
      signal,
      headers: body
        ? { 'X-CSRF-Token': token, 'Content-Type': 'application/json' }
        : { 'X-CSRF-Token': token },
      body: body && JSON.stringify(body),
    },
    status,
  )
}

export function updateTaskDetails(
  projectId: string,
  taskId: string,
  patch: Partial<CreateTask> & { expectedUpdatedAt: string },
  signal: AbortSignal,
) {
  return mutateTask(taskApi(projectId, taskId), 'PATCH', patch, signal)
}

export function changeTaskComment(
  projectId: string,
  taskId: string,
  commentId: string | null,
  text: string | null,
  signal: AbortSignal,
) {
  const path =
    taskApi(projectId, taskId) +
    '/comments' +
    (commentId ? '/' + encodeURIComponent(commentId) : '')
  if (text === null) return mutateTask(path, 'DELETE', undefined, signal, 204)
  return mutateTask(
    path,
    commentId ? 'PATCH' : 'POST',
    { text },
    signal,
    commentId ? 200 : 201,
  )
}
