import { ArrowLeft } from 'lucide-react'
import {
  Link,
  useLoaderData,
  useParams,
  useRevalidator,
} from 'react-router-dom'
import { taskPriorities } from '../../api/tasks'
import { boardPath } from '../../app/paths'
import { Status } from '../../components/feedback/Status'
import { Layout } from '../../components/layout/Layout'
import { TaskActions, TaskSections } from '../../components/layout/FeatureSlots'
import type { taskDetailsLoader } from './taskDetailsLoader'

export function TaskDetailsPage() {
  const { id } = useParams()
  const result = useLoaderData<typeof taskDetailsLoader>()
  const { revalidate } = useRevalidator()
  if (!id) throw new Response(null, { status: 404 })

  if (result.status === 'error') {
    return (
      <Layout page="Задача">
        <Link className="task-back" to={boardPath(id)}>
          Вернуться к доске
        </Link>
        {result.retryable ? (
          <Status message={result.message} retry={() => void revalidate()} />
        ) : (
          <p className="error" role="alert">
            {result.message}
          </p>
        )}
      </Layout>
    )
  }

  const { task, project, column } = result
  const due = task.dueDate ? new Date(task.dueDate) : null
  const dueLabel =
    due && Number.isFinite(due.getTime())
      ? due.toLocaleString('ru-RU', { dateStyle: 'medium', timeStyle: 'short' })
      : null

  return (
    <Layout page="Задача" project={project}>
      <Link className="task-back" to={boardPath(id)}>
        <ArrowLeft size={16} aria-hidden="true" />
        Вернуться к доске
      </Link>
      <div className="task-details">
        <article className="panel task-description">
          <div className="task-description-title">
            <h1>{task.title}</h1>
            <span className="task-readonly">Только просмотр</span>
          </div>
          <h2>Описание</h2>
          <p className={task.description ? 'task-description-text' : 'muted'}>
            {task.description || 'Описание не добавлено.'}
          </p>
          <TaskSections key={task.id} projectId={id} taskId={task.id} />
          <TaskActions project={project} task={task} />
        </article>
        <aside className="panel task-properties">
          <h2>Свойства задачи</h2>
          <dl>
            <dt>Текущая колонка</dt>
            <dd>{column ?? 'Колонка недоступна'}</dd>
            <dt>Исполнители</dt>
            <dd>
              {task.assignees.map((person) => person.name).join(', ') ||
                'Не назначены'}
            </dd>
            <dt>Приоритет</dt>
            <dd>
              <span className="task-priority" data-priority={task.priority}>
                {taskPriorities[task.priority]}
              </span>
            </dd>
            <dt>Срок выполнения</dt>
            <dd>
              {dueLabel && task.dueDate ? (
                <time dateTime={task.dueDate}>{dueLabel}</time>
              ) : (
                'Не указан'
              )}
            </dd>
          </dl>
          <h3>Теги</h3>
          {task.tags.length ? (
            <ul className="task-tags">
              {task.tags.map((tag) => (
                <li key={tag}>{tag}</li>
              ))}
            </ul>
          ) : (
            <p className="muted">Тегов нет.</p>
          )}
        </aside>
      </div>
    </Layout>
  )
}
