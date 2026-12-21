import { createContext, useCallback, useContext, type ReactNode } from 'react'
import { useParams, useRouteLoaderData } from 'react-router-dom'
import { getRemovalRights } from '../../api/deletion'
import { getBoard } from '../../api/projects'
import { workspaceRouteId, type requireSession } from '../../app/session'
import type { MemberActionProps, TaskActionProps } from '../../app/features'
import { membersPath, taskPath } from '../../app/paths'
import { ConfirmRemoval } from '../../components/feedback/ConfirmRemoval'
import { useResource } from '../../hooks/useResource'

const MemberRemoval = createContext({ userId: '', canRemove: false })
export function RemovalProvider({ children }: { children: ReactNode }) {
  const { id } = useParams()
  const userId =
    useRouteLoaderData<typeof requireSession>(workspaceRouteId)?.id ?? ''
  const load = useCallback(
    async (signal: AbortSignal) => {
      if (!id || !userId) return false
      const { project } = await getBoard(id, signal)
      const role = project.currentUserRole
      return (
        role?.hasAllPermissions ||
        (role?.id ? await getRemovalRights(id, role.id, userId, signal) : false)
      )
    },
    [id, userId],
  )
  const { result } = useResource(load)
  return (
    <MemberRemoval.Provider
      value={{ userId, canRemove: result.status === 'ready' && result.data }}
    >
      {children}
    </MemberRemoval.Provider>
  )
}

export function RemoveMember({
  project,
  member,
  administratorCount,
}: MemberActionProps) {
  const { userId, canRemove } = useContext(MemberRemoval)
  const self = member.user.id === userId
  if (!self && !canRemove) return null
  if (member.role.hasAllPermissions && administratorCount === 1)
    return (
      <span className="muted removal-member-protection">
        Нельзя исключить последнего администратора
      </span>
    )
  return (
    <ConfirmRemoval
      action={membersPath(project.id) + '/remove'}
      button={self ? 'Выйти из проекта' : 'Исключить'}
      title={
        self ? 'Выйти из проекта?' : 'Исключить «' + member.user.name + '»?'
      }
      description={
        self
          ? 'Вы потеряете доступ к доске.'
          : 'Участник потеряет доступ к доске.'
      }
      warningTitle="Доступ будет отозван"
      warning={
        self
          ? 'Ваши назначения на задачи проекта будут сняты.'
          : 'Назначения участника на задачи проекта будут сняты.'
      }
      memberId={member.user.id}
      triggerClassName="removal-member-action"
    />
  )
}

export function RemoveTask({ project, task }: TaskActionProps) {
  const userId = useRouteLoaderData<typeof requireSession>(workspaceRouteId)?.id
  const role = project.currentUserRole
  const load = useCallback(
    async (signal: AbortSignal) =>
      role?.hasAllPermissions ||
      (role?.id && userId
        ? await getRemovalRights(project.id, role.id, userId, signal, task)
        : false),
    [role, project.id, task, userId],
  )
  const { result } = useResource(load)
  if (result.status !== 'ready' || !result.data) return null
  return (
    <div className="removal-task-action">
      <ConfirmRemoval
        action={taskPath(project.id, task.id) + '/remove'}
        button="Удалить задачу"
        title={'Удалить «' + task.title + '»?'}
        warningTitle="Это действие нельзя отменить"
        warning="Задача будет удалена из проекта."
      />
    </div>
  )
}
