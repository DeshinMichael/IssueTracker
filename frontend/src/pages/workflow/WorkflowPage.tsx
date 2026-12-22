import '../../styles/workflow.css'
import { useCallback } from 'react'
import { Navigate, useLocation, useParams } from 'react-router-dom'
import { getCurrentUser } from '../../api/auth'
import { getBoard } from '../../api/projects'
import { ApiError } from '../../api/request'
import { getWorkflow, getWorkflowRoles } from '../../api/workflow'
import { loginPathFor } from '../../app/paths'
import { Status } from '../../components/feedback/Status'
import { Layout } from '../../components/layout/Layout'
import { useResource } from '../../hooks/useResource'
import { WorkflowEditor } from './WorkflowEditor'

export function WorkflowPage() {
  const { id } = useParams()
  const location = useLocation()
  const load = useCallback(
    async (signal: AbortSignal) => {
      if (!id) throw new ApiError('Проект не найден.', [], 404)
      const [board, workflow, roles, user] = await Promise.all([
        getBoard(id, signal),
        getWorkflow(id, signal),
        getWorkflowRoles(id, signal),
        getCurrentUser(signal),
      ])
      const role = roles.find(
        (item) => item.id === board.project.currentUserRole?.id,
      )
      if (!role)
        throw new ApiError('Не удалось определить вашу роль в проекте.')
      return { board, workflow, roles, role, userId: user.id }
    },
    [id],
  )
  const { result, retry } = useResource(load)
  const ready = result.status === 'ready' ? result.data : null
  if (
    result.status === 'error' &&
    result.error instanceof ApiError &&
    result.error.status === 401
  )
    return <Navigate to={loginPathFor(location, true)} replace />
  return (
    <Layout page="Граф переходов" project={ready?.board.project}>
      {ready ? (
        <WorkflowEditor
          key={ready.board.project.id}
          initial={ready.workflow}
          board={ready.board}
          roles={ready.roles}
          role={ready.role}
          userId={ready.userId}
        />
      ) : result.status === 'error' ? (
        <Status
          message={
            result.error instanceof Error
              ? result.error.message
              : 'Не удалось загрузить граф.'
          }
          retry={retry}
        />
      ) : (
        <Status message="Загружаем граф переходов…" />
      )}
    </Layout>
  )
}
