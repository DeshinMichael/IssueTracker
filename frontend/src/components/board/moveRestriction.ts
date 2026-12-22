import type { Board } from '../../api/projects'
import type { TaskCardData } from '../../api/tasks'

export function moveRestriction(
  board: Board,
  task: TaskCardData,
  targetColumnId: string,
) {
  if (task.columnId === targetColumnId) return 'current'
  const allowed = board.transitions.some(
    (edge) =>
      edge.sourceId === task.columnId && edge.targetId === targetColumnId,
  )
  if (!allowed) return 'transition'
  if (board.canMoveTask)
    return board.canMoveTask(task, targetColumnId) ? null : 'permission'
  return board.project.currentUserRole?.hasAllPermissions === false
    ? 'permission'
    : null
}
