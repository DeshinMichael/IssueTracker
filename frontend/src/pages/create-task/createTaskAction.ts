import {
  replace,
  type ActionFunctionArgs,
  type LoaderFunctionArgs,
} from 'react-router-dom'
import { ApiError } from '../../api/request'
import {
  createTask,
  getTaskAssignees,
  isTaskPriority,
  type CreateTask,
} from '../../api/tasks'
import { boardPath, loginPathFor } from '../../app/paths'

type FieldErrors = Partial<Record<keyof CreateTask, string>>

export async function createTaskLoader({
  params,
  request,
}: LoaderFunctionArgs) {
  if (!params.id) throw new Response(null, { status: 404 })
  try {
    return { assignees: await getTaskAssignees(params.id, request.signal) }
  } catch (error) {
    if (request.signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    return {
      assignees: [],
      assigneeError:
        error instanceof Error
          ? error.message
          : 'Не удалось загрузить исполнителей.',
    }
  }
}

export async function createTaskAction({
  params,
  request,
}: ActionFunctionArgs) {
  const projectId = params.id
  if (!projectId) throw new Response(null, { status: 404 })

  const form = await request.formData()
  const title = String(form.get('title') ?? '').trim()
  const description = String(form.get('description') ?? '').trim()
  const priority = form.get('priority')
  const assigneeIds = form.getAll('assigneeIds').map(String)
  const tags = String(form.get('tags') ?? '')
    .split(',')
    .map((tag) => tag.trim())
    .filter(Boolean)
  const dateInput = String(form.get('dueDate') ?? '')
  const date = dateInput ? new Date(dateInput) : null
  const fields: FieldErrors = {}

  if (!title) fields.title = 'Введите название задачи.'
  else if ([...title].length > 200)
    fields.title = 'Название должно содержать не более 200 символов.'
  if ([...description].length > 5000)
    fields.description = 'Описание должно содержать не более 5000 символов.'
  if (
    date &&
    (!Number.isFinite(date.getTime()) ||
      date.getUTCFullYear() < 1 ||
      date.getUTCFullYear() > 9999)
  )
    fields.dueDate = 'Укажите дату и время.'
  if (tags.length > 10 || tags.some((tag) => [...tag].length > 30))
    fields.tags = 'Можно добавить до 10 тегов, каждый до 30 символов.'
  else if (new Set(tags).size !== tags.length)
    fields.tags = 'Уберите повторяющиеся теги.'
  if (!isTaskPriority(priority)) {
    fields.priority = 'Выберите приоритет.'
    return { fields }
  }
  if (Object.keys(fields).length) return { fields }

  try {
    await createTask(
      projectId,
      {
        title,
        description: description || null,
        priority,
        assigneeIds,
        tags,
        dueDate: date?.toISOString() ?? null,
      },
      request.signal,
    )
    return replace(boardPath(projectId))
  } catch (error) {
    if (request.signal.aborted) throw error
    if (!(error instanceof ApiError))
      return { fields, message: 'Не удалось сохранить задачу.' }
    if (error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    for (const { field, message } of error.fieldErrors) {
      if (
        field === 'title' ||
        field === 'description' ||
        field === 'priority' ||
        field === 'assigneeIds' ||
        field === 'tags' ||
        field === 'dueDate'
      )
        fields[field] = message
    }
    return { fields, message: error.message }
  }
}
