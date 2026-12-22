import { getCsrfToken } from './csrf'
import { ApiError, isRecord, requestJson } from './request'

export const taskPriorities = {
  LOW: 'Низкий',
  NORMAL: 'Обычный',
  HIGH: 'Высокий',
  CRITICAL: 'Критический',
}

export type TaskPriority = keyof typeof taskPriorities

export interface Assignee {
  id: string
  name: string
}

export interface TaskCardData {
  id: string
  title: string
  columnId: string
  position: number
  priority: TaskPriority
  assignees: Assignee[]
  tags: string[]
  dueDate: string | null
  createdAt: string
}

export interface TaskDetails extends TaskCardData {
  projectId: string
  description: string | null
  creator: Assignee
  updatedAt: string
}

export interface CreateTask {
  title: string
  description: string | null
  priority: TaskPriority
  assigneeIds: string[]
  tags: string[]
  dueDate: string | null
}

function isAssignee(value: unknown): value is Assignee {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.name === 'string'
  )
}

export function isTaskPriority(value: unknown): value is TaskPriority {
  return typeof value === 'string' && Object.hasOwn(taskPriorities, value)
}

export function isTaskCard(value: unknown): value is TaskCardData {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.title === 'string' &&
    typeof value.columnId === 'string' &&
    typeof value.position === 'number' &&
    isTaskPriority(value.priority) &&
    Array.isArray(value.assignees) &&
    value.assignees.every(isAssignee) &&
    Array.isArray(value.tags) &&
    value.tags.every((tag) => typeof tag === 'string') &&
    (value.dueDate === null || typeof value.dueDate === 'string') &&
    typeof value.createdAt === 'string'
  )
}

export async function getTaskAssignees(projectId: string, signal: AbortSignal) {
  const path = '/api/projects/' + encodeURIComponent(projectId) + '/members'
  const data = await requestJson(path, { signal })
  if (isRecord(data) && Array.isArray(data.items)) {
    const users: unknown[] = data.items.map((item: unknown) =>
      isRecord(item) ? item.user : null,
    )
    if (users.every(isAssignee)) return users
  }
  throw new ApiError('Не удалось прочитать список исполнителей.')
}

function tasksUrl(projectId: string) {
  return '/api/projects/' + encodeURIComponent(projectId) + '/tasks'
}

function taskUrl(projectId: string, taskId: string) {
  return tasksUrl(projectId) + '/' + encodeURIComponent(taskId)
}

function isTaskDetails(value: unknown): value is TaskDetails {
  return (
    isRecord(value) &&
    isTaskCard(value) &&
    typeof value.projectId === 'string' &&
    (value.description === null || typeof value.description === 'string') &&
    isAssignee(value.creator) &&
    typeof value.updatedAt === 'string'
  )
}

export async function getTask(
  projectId: string,
  taskId: string,
  signal: AbortSignal,
) {
  const data = await requestJson(taskUrl(projectId, taskId), { signal }, 200, {
    notFound: 'Задача не найдена или недоступна.',
  })
  if (isTaskDetails(data)) return data
  throw new ApiError('Не удалось прочитать данные задачи.')
}

export async function createTask(
  projectId: string,
  input: CreateTask,
  signal: AbortSignal,
) {
  const token = await getCsrfToken(signal)
  const data = await requestJson(
    tasksUrl(projectId),
    {
      method: 'POST',
      signal,
      headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': token },
      body: JSON.stringify(input),
    },
    201,
    {
      network: 'Связь прервалась. Перед повтором проверьте доску.',
      unavailable: 'Сервер недоступен. Перед повтором проверьте доску.',
    },
  )
  if (!isTaskCard(data))
    throw new ApiError(
      'Не удалось прочитать ответ. Перед повтором проверьте доску.',
    )
}

export async function moveTask(
  projectId: string,
  task: TaskCardData,
  targetColumnId: string,
  signal: AbortSignal,
) {
  const token = await getCsrfToken(signal)
  const data = await requestJson(taskUrl(projectId, task.id) + '/move', {
    method: 'POST',
    signal,
    headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': token },
    body: JSON.stringify({ expectedColumnId: task.columnId, targetColumnId }),
  })
  if (!isTaskDetails(data) || data.id !== task.id)
    throw new ApiError('Не удалось подтвердить перенос.')
  return data
}
