import { CalendarDays, UsersRound } from 'lucide-react'
import { Link } from 'react-router-dom'
import { taskPriorities, type TaskCardData } from '../../api/tasks'
import { taskPath } from '../../app/paths'

export function TaskCard({
  task,
  projectId,
}: {
  task: TaskCardData
  projectId: string
}) {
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
      <h3>
        <Link to={taskPath(projectId, task.id)}>{task.title}</Link>
      </h3>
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
