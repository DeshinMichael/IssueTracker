import { useCallback, useEffect } from 'react'
import { Navigate, Outlet, useFetcher, useLocation } from 'react-router-dom'
import { loginPathFor } from './paths'
import { projectsResourcePath, type projectsLoader } from './workspaceProjects'

export function Workspace() {
  const { data, load } = useFetcher<typeof projectsLoader>()
  const location = useLocation()
  const lostProjectId: unknown = location.state?.lostProjectId
  const unavailable =
    new URLSearchParams(location.search).get('notice') === 'project-unavailable'
  const loadProjects = useCallback(
    () => void load(projectsResourcePath),
    [load],
  )
  useEffect(() => {
    loadProjects()
  }, [loadProjects, lostProjectId, unavailable])

  if (data?.status === 'expired') {
    return <Navigate to={loginPathFor(location, true)} replace />
  }

  return (
    <Outlet
      context={{
        result:
          data?.status === 'ready' && typeof lostProjectId === 'string'
            ? {
                ...data,
                projects: data.projects.filter(
                  ({ id }) => id !== lostProjectId,
                ),
              }
            : data,
        retry: loadProjects,
      }}
    />
  )
}
