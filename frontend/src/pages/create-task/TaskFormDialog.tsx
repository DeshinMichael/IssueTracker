import { X } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import {
  Form,
  useActionData,
  useNavigate,
  useNavigation,
} from 'react-router-dom'
import { taskPriorities, type Assignee } from '../../api/tasks'
import { boardPath } from '../../app/paths'
import { TaskAssigneePicker } from '../../components/people/TaskAssigneePicker'
import type { createTaskAction } from './createTaskAction'

export function TaskFormDialog({
  projectId,
  assignees,
  assigneeError,
  retryAssignees,
}: {
  projectId: string
  assignees: Assignee[]
  assigneeError?: string
  retryAssignees: () => void
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [selected, setSelected] = useState(() => new Set<string>())
  const result = useActionData<typeof createTaskAction>()
  const fields = result?.fields
  const pending = useNavigation().state !== 'idle'
  const navigate = useNavigate()

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  function toggleAssignee(id: string) {
    setSelected((previous) => {
      const next = new Set(previous)
      if (!next.delete(id)) next.add(id)
      return next
    })
  }

  function close() {
    if (!pending) void navigate(boardPath(projectId), { replace: true })
  }

  return (
    <dialog
      ref={dialog}
      className="panel task-dialog"
      aria-labelledby="create-task-title"
      onCancel={(event) => {
        event.preventDefault()
        close()
      }}
    >
      <header className="task-dialog-heading">
        <div>
          <h1 id="create-task-title">Новая задача</h1>
          <p className="subtitle">Задача появится в стартовой колонке.</p>
        </div>
        <button
          type="button"
          className="secondary task-close"
          aria-label="Закрыть"
          disabled={pending}
          onClick={close}
        >
          <X size={17} aria-hidden="true" />
        </button>
      </header>
      <Form method="post" aria-busy={pending}>
        <fieldset className="form-fields" disabled={pending}>
          <label htmlFor="task-title">Название задачи *</label>
          <input
            id="task-title"
            name="title"
            required
            aria-invalid={Boolean(fields?.title)}
            aria-describedby={fields?.title ? 'task-title-error' : undefined}
          />
          {fields?.title && (
            <small className="error" id="task-title-error">
              {fields.title}
            </small>
          )}
          <label htmlFor="task-description">Описание</label>
          <textarea
            id="task-description"
            name="description"
            rows={4}
            aria-invalid={Boolean(fields?.description)}
            aria-describedby={
              fields?.description ? 'task-description-error' : undefined
            }
          />
          {fields?.description && (
            <small className="error" id="task-description-error">
              {fields.description}
            </small>
          )}
          <TaskAssigneePicker
            assignees={assignees}
            selected={selected}
            onToggle={toggleAssignee}
            disabled={pending || Boolean(assigneeError)}
          />
          {assignees
            .filter(({ id }) => selected.has(id))
            .map(({ id }) => (
              <input type="hidden" name="assigneeIds" value={id} key={id} />
            ))}
          {assigneeError && (
            <p className="error" role="alert">
              {assigneeError}{' '}
              <button
                type="button"
                className="secondary"
                onClick={retryAssignees}
              >
                Повторить
              </button>
            </p>
          )}
          {fields?.assigneeIds && (
            <small className="error" role="alert">
              {fields.assigneeIds}
            </small>
          )}
          <div className="task-form-grid">
            <div>
              <label htmlFor="task-priority">Приоритет</label>
              <select
                id="task-priority"
                name="priority"
                defaultValue="NORMAL"
                aria-invalid={Boolean(fields?.priority)}
                aria-describedby={
                  fields?.priority ? 'task-priority-error' : undefined
                }
              >
                {Object.entries(taskPriorities).map(([priority, label]) => (
                  <option value={priority} key={priority}>
                    {label}
                  </option>
                ))}
              </select>
              {fields?.priority && (
                <small className="error" id="task-priority-error">
                  {fields.priority}
                </small>
              )}
            </div>
            <div>
              <label htmlFor="task-due">Срок выполнения</label>
              <input
                id="task-due"
                name="dueDate"
                type="datetime-local"
                min="0001-01-01T00:00"
                max="9999-12-31T23:59"
                aria-invalid={Boolean(fields?.dueDate)}
                aria-describedby={
                  fields?.dueDate ? 'task-due-error' : undefined
                }
              />
              {fields?.dueDate && (
                <small className="error" id="task-due-error">
                  {fields.dueDate}
                </small>
              )}
            </div>
            <div className="task-form-tags">
              <label htmlFor="task-tags">Теги</label>
              <input
                id="task-tags"
                name="tags"
                placeholder="Через запятую"
                aria-invalid={Boolean(fields?.tags)}
                aria-describedby={fields?.tags ? 'task-tags-error' : undefined}
              />
              {fields?.tags && (
                <small className="error" id="task-tags-error">
                  {fields.tags}
                </small>
              )}
            </div>
          </div>
        </fieldset>
        {result?.message && !pending && (
          <p className="error" role="alert">
            {result.message}
          </p>
        )}
        <div className="task-dialog-actions">
          <button
            type="button"
            className="secondary"
            disabled={pending}
            onClick={close}
          >
            Отмена
          </button>
          <button type="submit" className="primary" disabled={pending}>
            {pending ? 'Сохраняем…' : 'Сохранить задачу'}
          </button>
        </div>
      </Form>
    </dialog>
  )
}
