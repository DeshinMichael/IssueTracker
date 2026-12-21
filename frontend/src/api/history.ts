import { ApiError, isRecord, requestJson } from './request'

interface Person {
  id: string
  name: string
}

export interface ActivityEvent {
  id: string
  actor: Person
  createdAt: string
  eventType: string
  objectId: string
  objectName: string
  taskId: string | null
  changes: {
    field: string
    oldValue?: unknown
    newValue?: unknown
  }[]
}

interface Member {
  user: Person & { email: string }
  role: { name: string }
}

export interface ActivityFilters {
  from?: string
  eventType?: string
  actorId?: string
}

export interface ActivityPageData<T> {
  items: T[]
  total: number
}

export const activityPageSize = 20

const apiProjectPath = (projectId: string) =>
  '/api/projects/' + encodeURIComponent(projectId)

export const projectHistoryEndpoint = (projectId: string) =>
  apiProjectPath(projectId) + '/history'

export const memberActivityEndpoint = (projectId: string, userId: string) =>
  apiProjectPath(projectId) +
  '/members/' +
  encodeURIComponent(userId) +
  '/activity'

const taskEndpoint = (projectId: string, taskId: string) =>
  apiProjectPath(projectId) + '/tasks/' + encodeURIComponent(taskId)

export const taskHistoryEndpoint = (projectId: string, taskId: string) =>
  taskEndpoint(projectId, taskId) + '/history'

function isPerson(value: unknown): value is Person {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.name === 'string'
  )
}

function isEvent(value: unknown): value is ActivityEvent {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    isPerson(value.actor) &&
    typeof value.createdAt === 'string' &&
    Number.isFinite(Date.parse(value.createdAt)) &&
    typeof value.eventType === 'string' &&
    typeof value.objectId === 'string' &&
    typeof value.objectName === 'string' &&
    (value.taskId === null || typeof value.taskId === 'string') &&
    Array.isArray(value.changes) &&
    value.changes.every(
      (change) => isRecord(change) && typeof change.field === 'string',
    )
  )
}

function isMember(value: unknown): value is Member {
  return (
    isRecord(value) &&
    isRecord(value.user) &&
    typeof value.user.email === 'string' &&
    isPerson(value.user) &&
    isRecord(value.role) &&
    typeof value.role.name === 'string'
  )
}

async function readPage<T>(
  path: string,
  offset: number,
  signal: AbortSignal,
  isItem: (value: unknown) => value is T,
  invalidMessage: string,
  filters?: ActivityFilters,
): Promise<ActivityPageData<T>> {
  const params = new URLSearchParams({
    limit: String(activityPageSize),
    offset: String(offset),
  })
  if (filters?.from) params.set('from', filters.from)
  if (filters?.actorId) params.set('actorId', filters.actorId)
  if (filters?.eventType) params.set('eventType', filters.eventType)

  const data = await requestJson(path + '?' + params, { signal })
  if (
    isRecord(data) &&
    Array.isArray(data.items) &&
    data.items.every(isItem) &&
    typeof data.total === 'number' &&
    Number.isSafeInteger(data.total) &&
    data.total >= 0
  )
    return { items: data.items, total: data.total }
  throw new ApiError(invalidMessage)
}

export const listHistory = (
  path: string,
  offset: number,
  signal: AbortSignal,
  filters?: ActivityFilters,
) =>
  readPage(
    path,
    offset,
    signal,
    isEvent,
    'Не удалось прочитать историю.',
    filters,
  )

export async function listActivityMembers(
  projectId: string,
  signal: AbortSignal,
) {
  const data = await requestJson(apiProjectPath(projectId) + '/members', {
    signal,
  })
  if (isRecord(data) && Array.isArray(data.items) && data.items.every(isMember))
    return data.items
  throw new ApiError('Не удалось прочитать список участников.')
}
