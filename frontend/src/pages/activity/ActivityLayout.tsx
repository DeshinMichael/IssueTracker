import { useCallback, type ReactNode } from 'react'
import { useParams } from 'react-router-dom'
import { listActivityMembers } from '../../api/history'
import { useWorkspaceProjects } from '../../app/workspaceProjects'
import { Layout } from '../../components/layout/Layout'
import { useResource } from '../../hooks/useResource'

export function useActivityProjectId() {
  const { id } = useParams()
  if (!id) throw new Response(null, { status: 404 })
  return id
}

export function useActivityMembers(projectId: string) {
  const load = useCallback(
    (signal: AbortSignal) => listActivityMembers(projectId, signal),
    [projectId],
  )
  return useResource(load)
}

export function ActivityLayout({
  projectId,
  title,
  subtitle,
  action,
  children,
}: {
  projectId: string
  title: string
  subtitle?: string
  action?: ReactNode
  children: ReactNode
}) {
  const { result } = useWorkspaceProjects()
  const project = result?.projects?.find(({ id }) => id === projectId)

  return (
    <Layout page={title} project={project}>
      <header className="page-heading activity-heading">
        <div>
          <h1>{title}</h1>
          {subtitle && <p className="subtitle">{subtitle}</p>}
        </div>
        {action}
      </header>
      {children}
    </Layout>
  )
}
