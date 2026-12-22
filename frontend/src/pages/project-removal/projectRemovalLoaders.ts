import { replace, type LoaderFunctionArgs } from 'react-router-dom'
import { getBoard } from '../../api/projects'
import { ApiError } from '../../api/request'
import { loginPathFor, projectUnavailablePath } from '../../app/paths'

export async function projectSettingsLoader({
  params,
  request,
}: LoaderFunctionArgs) {
  const { id } = params
  if (!id) throw new Response(null, { status: 404 })
  try {
    const { project } = await getBoard(id, request.signal)
    return { status: 'ready' as const, project }
  } catch (error) {
    return projectLoadError(error, request)
  }
}

function projectLoadError(error: unknown, request: Request) {
  if (request.signal.aborted) throw error
  if (error instanceof ApiError) {
    if (error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    if (error.code === 'PROJECT_NOT_FOUND')
      return replace(projectUnavailablePath)
  }
  return {
    status: 'error' as const,
    message:
      error instanceof Error ? error.message : 'Не удалось загрузить проект.',
  }
}
