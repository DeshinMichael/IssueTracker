export interface Project {
  id: string
  name: string
  description: string | null
}
export interface Column {
  id: string
  name: string
  position: number
}
export interface Board {
  project: Project
  columns: Column[]
}
export interface CreateProject {
  name: string
  description: string | null
  boardType: 'BASIC'
}
type FieldError = { field: string; message: string }
export class ApiError extends Error {
  constructor(
    message: string,
    readonly fieldErrors: FieldError[] = [],
  ) {
    super(message)
  }
}
function record(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}
function project(value: unknown): value is Project {
  return (
    record(value) &&
    typeof value.id === 'string' &&
    typeof value.name === 'string' &&
    (value.description === null || typeof value.description === 'string')
  )
}
function column(value: unknown): value is Column {
  return (
    record(value) &&
    typeof value.id === 'string' &&
    typeof value.name === 'string' &&
    typeof value.position === 'number'
  )
}
function fieldError(value: unknown): value is FieldError {
  return (
    record(value) &&
    typeof value.field === 'string' &&
    typeof value.message === 'string'
  )
}
const checkList = 'Перед повторной отправкой проверьте список проектов.'

async function request(
  url: string,
  options: RequestInit,
  expectedStatus = 200,
): Promise<unknown> {
  const creating = options.method === 'POST'
  let response: Response
  try {
    response = await fetch(url, options)
  } catch (error) {
    if (options.signal?.aborted) throw error
    throw new ApiError(
      creating
        ? 'Связь прервалась. ' + checkList
        : 'Не удалось связаться с сервером.',
    )
  }
  const data: unknown = await response.json().catch(() => null)
  if (response.status === expectedStatus && data !== null) return data
  if (record(data) && typeof data.message === 'string' && !response.ok) {
    throw new ApiError(
      data.message,
      Array.isArray(data.fieldErrors)
        ? data.fieldErrors.filter(fieldError)
        : [],
    )
  }
  if ([502, 503, 504].includes(response.status)) {
    throw new ApiError(
      'Сервер API недоступен. ' +
        (creating ? checkList : 'Попробуйте загрузить данные позже.'),
    )
  }
  if (response.status === 404)
    throw new ApiError('Проект не найден или недоступен.')
  throw new ApiError(
    `Не удалось обработать ответ сервера (HTTP ${response.status}).` +
      (creating ? ' ' + checkList : ''),
  )
}

export async function getProjects(signal: AbortSignal): Promise<Project[]> {
  const data = await request('/api/projects', { signal })
  if (record(data) && Array.isArray(data.items) && data.items.every(project))
    return data.items
  throw new ApiError('Не удалось прочитать список проектов.')
}
export async function createProject(
  input: CreateProject,
  signal: AbortSignal,
): Promise<string> {
  const data = await request(
    '/api/projects',
    {
      method: 'POST',
      signal,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(input),
    },
    201,
  )
  if (project(data)) return data.id
  throw new ApiError('Не удалось прочитать созданный проект. ' + checkList)
}
export async function getBoard(
  projectId: string,
  signal: AbortSignal,
): Promise<Board> {
  const data = await request(
    `/api/projects/${encodeURIComponent(projectId)}/board`,
    { signal },
  )
  if (
    record(data) &&
    project(data.project) &&
    record(data.workflow) &&
    Array.isArray(data.workflow.columns) &&
    data.workflow.columns.every(column) &&
    Array.isArray(data.tasks)
  ) {
    return {
      project: data.project,
      columns: data.workflow.columns
        .slice()
        .sort((a, b) => a.position - b.position),
    }
  }
  throw new ApiError('Не удалось прочитать данные доски.')
}
