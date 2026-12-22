import {
  ArrowLeft,
  CalendarDays,
  Flag,
  Layers,
  Pencil,
  Plus,
  Users,
} from 'lucide-react'
import { useState } from 'react'
import {
  Link,
  useLoaderData,
  useParams,
  useRevalidator,
} from 'react-router-dom'
import { taskPriorities } from '../../api/tasks'
import { boardPath } from '../../app/paths'
import { taskDeadlineClass } from '../../app/taskDeadline'
import { Status } from '../../components/feedback/Status'
import { Layout } from '../../components/layout/Layout'
import { TaskEditForm } from './TaskEditForm'
import { TaskTagsForm } from './TaskTagsForm'
import { TaskComments } from './TaskComments'
import type { taskDetailsLoader } from './editableTaskDetailsLoader'
import { TaskActions, TaskSections } from '../../components/layout/FeatureSlots'

export function EditableTaskDetailsPage() {
  const { id } = useParams()
  const result = useLoaderData<typeof taskDetailsLoader>()
  const { revalidate } = useRevalidator()
  const [editing, setEditing] = useState(false)
  const [editingTags, setEditingTags] = useState(false)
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

  const { task, project, column, actions } = result
  const due = task.dueDate ? new Date(task.dueDate) : null
  const deadlineClass = taskDeadlineClass(due)
  const tagColors = new Map(result.tags.map(({ name, color }) => [name, color]))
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
            {actions.edit ? (
              !editing && (
                <button
                  type="button"
                  className="secondary"
                  onClick={() => setEditing(true)}
                >
                  <Pencil size={14} aria-hidden="true" />
                  Редактировать задачу
                </button>
              )
            ) : (
              <span className="task-readonly">Только просмотр</span>
            )}
          </div>
          {editing ? (
            <TaskEditForm
              key={`edit-${task.id}`}
              task={task}
              assignees={result.assignees}
              canSave={actions.edit}
              onClose={() => setEditing(false)}
            />
          ) : (
            <>
              <h2>Описание</h2>
              <p
                className={task.description ? 'task-description-text' : 'muted'}
              >
                {task.description || 'Описание не добавлено.'}
              </p>
            </>
          )}
          <TaskSections
            key={task.id}
            projectId={id}
            taskId={task.id}
            comments={
              <TaskComments
                key={'comments-' + task.id}
                comments={result.comments}
                offset={result.offset}
                userId={result.userId}
                canComment={actions.comment}
                admin={result.admin}
              />
            }
          />
          <TaskActions project={project} task={task} />
        </article>
        <aside className="panel task-properties">
          <h2>Свойства задачи</h2>
          <dl>
            <dt>
              <Layers aria-hidden="true" />
              Статус
            </dt>
            <dd>{column ?? 'Колонка недоступна'}</dd>
            <dt>
              <Users aria-hidden="true" />
              Исполнители
            </dt>
            <dd>
              {task.assignees.map((person) => person.name).join(', ') ||
                'Не назначены'}
            </dd>
            <dt>
              <Flag aria-hidden="true" />
              Приоритет
            </dt>
            <dd>
              <span className="task-priority" data-priority={task.priority}>
                {taskPriorities[task.priority]}
              </span>
            </dd>
            <dt>
              <CalendarDays aria-hidden="true" />
              Срок
            </dt>
            <dd>
              {dueLabel && task.dueDate ? (
                <div className="task-deadline">
                  <time
                    className={
                      deadlineClass === 'task-due-overdue'
                        ? deadlineClass
                        : undefined
                    }
                    dateTime={task.dueDate}
                  >
                    {dueLabel}
                  </time>
                  {deadlineClass && (
                    <span className={deadlineClass}>
                      {deadlineClass === 'task-due-overdue'
                        ? 'Просрочено'
                        : 'Сегодня'}
                    </span>
                  )}
                </div>
              ) : (
                'Не указан'
              )}
            </dd>
          </dl>
          <div className="task-tags-heading">
            <h3>Теги</h3>
            {actions.tags && !editingTags && (
              <button
                type="button"
                className="secondary task-tags-button"
                onClick={() => setEditingTags(true)}
              >
                <Plus size={14} aria-hidden="true" />
                Изменить теги
              </button>
            )}
          </div>
          {task.tags.length ? (
            <ul className="task-tags">
              {task.tags.map((tag) => (
                <li key={tag}>
                  <i
                    className="task-tag-color"
                    aria-hidden="true"
                    style={{ backgroundColor: tagColors.get(tag) }}
                  />
                  {tag}
                </li>
              ))}
            </ul>
          ) : (
            <p className="muted">Тегов нет.</p>
          )}
          {editingTags && (
            <TaskTagsForm
              key={task.id}
              task={task}
              catalogue={result.tags}
              canSave={actions.tags}
              onClose={() => setEditingTags(false)}
            />
          )}
          <dl className="task-timestamps">
            <dt>Создана</dt>
            <dd>
              <TaskTimestamp value={task.createdAt} />
            </dd>
            <dt>Обновлена</dt>
            <dd>
              <TaskTimestamp value={task.updatedAt} />
            </dd>
          </dl>
        </aside>
      </div>
    </Layout>
  )
}

function TaskTimestamp({ value }: { value: string }) {
  return (
    <time dateTime={value}>
      {new Date(value).toLocaleString('ru-RU', {
        dateStyle: 'medium',
        timeStyle: 'short',
      })}
    </time>
  )
}
