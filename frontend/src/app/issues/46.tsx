import { Settings } from 'lucide-react'
import {
  allows,
  canCreateTaskOnBoard,
  getPermissionRoles,
} from '../../api/projectPermissions'
import type { Board } from '../../api/projects'
import { ProjectPermissionsPage } from '../../pages/project-permissions/ProjectPermissionsPage'
import {
  permissionsAction,
  permissionsLoader,
} from '../../pages/project-permissions/permissionsRoute'
import '../../styles/member-picker.css'
import '../../styles/permissions.css'
import { permissionsPath } from '../paths'
import type { Feature } from '../features'

async function enrichBoard(
  board: Board,
  userId: string,
  signal: AbortSignal,
): Promise<Board> {
  const role = board.project.currentUserRole
  if (role?.hasAllPermissions)
    return { ...board, canCreateTask: true, canMoveTask: () => true }
  const currentRole = role?.id
    ? (await getPermissionRoles(board.project.id, signal)).find(
        ({ id }) => id === role.id,
      )
    : undefined
  if (!currentRole)
    return { ...board, canCreateTask: false, canMoveTask: () => false }
  const access = { role: currentRole, userId }
  return {
    ...board,
    canCreateTask: canCreateTaskOnBoard({ ...board, access }),
    canMoveTask(task, targetId) {
      const edge = board.transitions.find(
        ({ sourceId, targetId: target }) =>
          sourceId === task.columnId && target === targetId,
      )
      if (
        !edge ||
        (edge.allowedRoleIds && !edge.allowedRoleIds.includes(currentRole.id))
      )
        return false
      return allows(access, 'MOVE_TASK', [
        { scopeType: 'PROJECT', scopeId: board.project.id },
        { scopeType: 'COLUMN', scopeId: task.columnId },
        ...(edge.id
          ? [{ scopeType: 'TRANSITION' as const, scopeId: edge.id }]
          : []),
      ])
    },
  }
}

export default {
  routes: [
    {
      path: '/projects/:id/permissions',
      element: <ProjectPermissionsPage />,
      loader: permissionsLoader,
      action: permissionsAction,
    },
  ],
  projectLinks: [
    {
      label: 'Права проекта',
      icon: Settings,
      path: permissionsPath,
      order: 40,
    },
  ],
  enrichBoard,
} satisfies Feature
