import { getCsrfToken } from './csrf'
import { ApiError, isRecord, requestJson } from './request'
import { isTaskCard, type TaskCardData } from './tasks'

export interface Project {
  id: string
  name: string
  description: string | null
  currentUserRole?: { hasAllPermissions: boolean }
}
export interface Column {
  id: string
  name: string
  position: number
}
export interface Board {
  project: Project
  columns: Column[]
  tasks: TaskCardData[]
  transitions: Transition[]
}
interface Transition {
  sourceId: string
  targetId: string
}
export interface CreateProject {
  name: string
  description: string | null
}
function project(value: unknown): value is Project {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.name === 'string' &&
    (value.description === null || typeof value.description === 'string') &&
    (value.currentUserRole === undefined ||
      (isRecord(value.currentUserRole) &&
        typeof value.currentUserRole.hasAllPermissions === 'boolean'))
  )
}
function column(value: unknown): value is Column {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.name === 'string' &&
    typeof value.position === 'number'
  )
}
function transition(value: unknown): value is Transition {
  return (
    isRecord(value) &&
    typeof value.sourceId === 'string' &&
    typeof value.targetId === 'string'
  )
}
const checkList = 'Перед повторной отправкой проверьте список проектов.'

export async function getProjects(signal: AbortSignal): Promise<Project[]> {
  const data = await requestJson('/api/projects', { signal })
  if (isRecord(data) && Array.isArray(data.items) && data.items.every(project))
    return data.items
  throw new ApiError('Не удалось прочитать список проектов.')
}
export async function createProject(
  input: CreateProject,
  signal: AbortSignal,
): Promise<string> {
  const token = await getCsrfToken(signal)
  const data = await requestJson(
    '/api/projects',
    {
      method: 'POST',
      signal,
      headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': token },
      body: JSON.stringify(input),
    },
    201,
    {
      network: 'Связь прервалась. ' + checkList,
      unavailable: 'Сервер API недоступен. ' + checkList,
      unexpectedSuffix: ' ' + checkList,
    },
  )
  if (project(data)) return data.id
  throw new ApiError('Не удалось прочитать созданный проект. ' + checkList)
}
export async function getBoard(
  projectId: string,
  signal: AbortSignal,
): Promise<Board> {
  const data = await requestJson(
    `/api/projects/${encodeURIComponent(projectId)}/board`,
    { signal },
    200,
    { notFound: 'Проект не найден или недоступен.' },
  )
  if (
    isRecord(data) &&
    project(data.project) &&
    isRecord(data.workflow) &&
    Array.isArray(data.workflow.columns) &&
    data.workflow.columns.every(column) &&
    Array.isArray(data.workflow.transitions) &&
    data.workflow.transitions.every(transition) &&
    Array.isArray(data.tasks) &&
    data.tasks.every(isTaskCard)
  ) {
    return {
      project: data.project,
      tasks: data.tasks,
      transitions: data.workflow.transitions,
      columns: data.workflow.columns
        .slice()
        .sort((a, b) => a.position - b.position),
    }
  }
  throw new ApiError('Не удалось прочитать данные доски.')
}
