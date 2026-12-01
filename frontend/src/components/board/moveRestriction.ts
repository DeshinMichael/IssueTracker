import type { Board } from '../../api/projects'
import type { TaskCardData } from '../../api/tasks'

export function moveRestriction(
  board: Board,
  task: TaskCardData,
  targetColumnId: string,
) {
  if (task.columnId === targetColumnId) return 'current'
  if (board.project.currentUserRole?.hasAllPermissions === false)
    return 'permission'
  const allowed = board.transitions.some(
    (edge) =>
      edge.sourceId === task.columnId && edge.targetId === targetColumnId,
  )
  return allowed ? null : 'transition'
}
