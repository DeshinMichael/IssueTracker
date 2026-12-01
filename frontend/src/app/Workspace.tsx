import { useEffect } from 'react'
import { Navigate, Outlet, useFetcher, useLocation } from 'react-router-dom'
import { loginPathFor } from './paths'
import { projectsResourcePath, type projectsLoader } from './workspaceProjects'

export function Workspace() {
  const { data, load } = useFetcher<typeof projectsLoader>()
  const location = useLocation()
  useEffect(() => {
    void load(projectsResourcePath)
  }, [load])

  if (data?.status === 'expired') {
    return <Navigate to={loginPathFor(location, true)} replace />
  }

  return (
    <Outlet
      context={{ result: data, retry: () => load(projectsResourcePath) }}
    />
  )
}
