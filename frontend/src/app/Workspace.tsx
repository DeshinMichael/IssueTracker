import { useEffect } from 'react'
import { Outlet, useFetcher } from 'react-router-dom'
import { projectsResourcePath, type projectsLoader } from './workspaceProjects'

export function Workspace() {
  const { data, load } = useFetcher<typeof projectsLoader>()
  useEffect(() => {
    void load(projectsResourcePath)
  }, [load])

  return (
    <Outlet
      context={{ result: data, retry: () => load(projectsResourcePath) }}
    />
  )
}
