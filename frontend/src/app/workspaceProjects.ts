import {
  replace,
  useOutletContext,
  type LoaderFunctionArgs,
} from 'react-router-dom'
import { getProjects } from '../api/projects'
import { ApiError } from '../api/request'
import { loginPath } from './paths'

export const projectsResourcePath = '/resources/projects'

export async function projectsLoader({ request }: LoaderFunctionArgs) {
  try {
    return {
      status: 'ready' as const,
      projects: await getProjects(request.signal),
    }
  } catch (error) {
    if (request.signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      throw replace(loginPath)
    return {
      status: 'error' as const,
      message:
        error instanceof Error
          ? error.message
          : 'Не удалось загрузить проекты.',
    }
  }
}

export function useWorkspaceProjects() {
  return useOutletContext<{
    result: Awaited<ReturnType<typeof projectsLoader>> | undefined
    retry: () => void
  }>()
}
