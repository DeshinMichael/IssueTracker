import { CalendarDays, UsersRound } from 'lucide-react'
import { Link } from 'react-router-dom'
import type { Board } from '../../api/projects'
import { taskPriorities, type TaskCardData } from '../../api/tasks'
import { taskPath } from '../../app/paths'
import { features } from '../../app/features'
import { moveRestriction } from './moveRestriction'

export function TaskCard({
  task,
  board,
  busy,
  pending,
  onMove,
  onDrag,
}: {
  task: TaskCardData
  board: Board
  busy: boolean
  pending: boolean
  onMove: (targetId: string) => void
  onDrag: (dragging: boolean) => void
}) {
  const assignees = task.assignees.map((person) => person.name).join(', ')
  const date = task.dueDate ? new Date(task.dueDate) : null
  const due =
    date && Number.isFinite(date.getTime())
      ? date.toLocaleDateString('ru-RU', { day: 'numeric', month: 'short' })
      : null
  const targets = board.columns.filter((column) => column.id !== task.columnId)
  const allowed = targets.some(
    (column) => !moveRestriction(board, task, column.id),
  )
  const noPermission = targets.some(
    (column) => moveRestriction(board, task, column.id) === 'permission',
  )

  return (
    <article
      className="task-card"
      draggable={allowed && !busy}
      aria-busy={pending}
      onDragStart={(event) => {
        event.dataTransfer.setData('text/plain', task.id)
        event.dataTransfer.effectAllowed = 'move'
        onDrag(true)
      }}
      onDragEnd={() => onDrag(false)}
    >
      <span className="task-priority" data-priority={task.priority}>
        {taskPriorities[task.priority]}
      </span>
      <h3>
        <Link to={taskPath(board.project.id, task.id)} draggable={false}>
          {task.title}
        </Link>
      </h3>
      {task.tags.length > 0 && (
        <ul className="task-tags" aria-label="Теги">
          {task.tags.map((tag) => (
            <li key={tag}>{tag}</li>
          ))}
        </ul>
      )}
      {pending ? (
        <p className="task-move-note" role="status">
          Переносим…
        </p>
      ) : allowed ? (
        <details className="task-move">
          <summary>Перенести</summary>
          {targets.map((column) => {
            const reason = moveRestriction(board, task, column.id)
            return (
              <button
                type="button"
                disabled={busy || Boolean(reason)}
                key={column.id}
                onClick={() => onMove(column.id)}
              >
                {column.name}
                {reason === 'transition' && ' — нет перехода'}
              </button>
            )
          })}
        </details>
      ) : (
        <p className="task-move-note">
          {noPermission ? 'Нет прав на перенос' : 'Нет доступных переходов'}
        </p>
      )}
      {(assignees || due) && (
        <div className="task-card-meta">
          {assignees && (
            <span title={assignees}>
              <UsersRound aria-hidden="true" size={14} />
              {assignees}
            </span>
          )}
          {due && task.dueDate && (
            <time
              className={features
                .find(({ deadlineClass }) => deadlineClass)
                ?.deadlineClass?.(date)}
              dateTime={task.dueDate}
            >
              <CalendarDays aria-hidden="true" size={14} />
              {due}
            </time>
          )}
        </div>
      )}
    </article>
  )
}
