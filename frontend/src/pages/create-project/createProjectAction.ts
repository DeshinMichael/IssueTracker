import { replace, type ActionFunctionArgs } from 'react-router-dom'
import { createProject } from '../../api/projects'
import { ApiError } from '../../api/request'
import { boardPath, loginPathFor } from '../../app/paths'
import { validateProject } from './validateProject'

export async function createProjectAction({ request }: ActionFunctionArgs) {
  const form = await request.formData()
  const name = String(form.get('name') ?? '').trim()
  const description = String(form.get('description') ?? '').trim()
  const errors = validateProject(name, description)
  if (errors.name || errors.description) {
    return {
      message: 'Проверьте поля формы.',
      fieldErrors: [],
      submitted: { name, description },
    }
  }
  try {
    const id = await createProject(
      { name, description: description || null },
      request.signal,
    )
    return replace(boardPath(id))
  } catch (error) {
    if (request.signal.aborted) throw error
    const failure =
      error instanceof ApiError
        ? error
        : new ApiError('Не удалось создать проект.')
    if (failure.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    return {
      message: failure.message,
      fieldErrors: failure.fieldErrors,
      submitted: { name, description },
    }
  }
}
