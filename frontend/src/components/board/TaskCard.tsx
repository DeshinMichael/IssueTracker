import { CalendarDays, UsersRound } from 'lucide-react'
import { taskPriorities, type TaskCardData } from '../../api/tasks'

export function TaskCard({ task }: { task: TaskCardData }) {
  const assignees = task.assignees.map((person) => person.name).join(', ')
  const date = task.dueDate ? new Date(task.dueDate) : null
  const due =
    date && Number.isFinite(date.getTime())
      ? date.toLocaleDateString('ru-RU', { day: 'numeric', month: 'short' })
      : null

  return (
    <article className="task-card">
      <span className="task-priority" data-priority={task.priority}>
        {taskPriorities[task.priority]}
      </span>
      <h3>{task.title}</h3>
      {task.tags.length > 0 && (
        <ul className="task-tags" aria-label="Теги">
          {task.tags.map((tag) => (
            <li key={tag}>{tag}</li>
          ))}
        </ul>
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
            <time dateTime={task.dueDate}>
              <CalendarDays aria-hidden="true" size={14} />
              {due}
            </time>
          )}
        </div>
      )}
    </article>
  )
}
