import { useOutletContext, type LoaderFunctionArgs } from 'react-router-dom'
import { getProjects } from '../api/projects'

export const projectsResourcePath = '/resources/projects'

export async function projectsLoader({ request }: LoaderFunctionArgs) {
  try {
    return {
      status: 'ready' as const,
      projects: await getProjects(request.signal),
    }
  } catch (error) {
    if (request.signal.aborted) throw error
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
