import { useEffect, useState, type FormEvent } from 'react'
import { useFetcher } from 'react-router-dom'
import {
  taskPriorities,
  type Assignee,
  type TaskDetails,
} from '../../api/tasks'
import type { taskDetailsAction } from './taskDetailsAction'
import { TaskAssigneePicker } from '../../components/people/TaskAssigneePicker'

export function TaskEditForm({
  task,
  assignees,
  canSave,
  onClose,
}: {
  task: TaskDetails
  assignees: Assignee[]
  canSave: boolean
  onClose: () => void
}) {
  const [original] = useState(task)
  const [originalAssignees] = useState(assignees)
  const [selected, setSelected] = useState(
    () => new Set(task.assignees.map(({ id }) => id)),
  )
  const [expectedUpdatedAt, setExpectedUpdatedAt] = useState(original.updatedAt)
  const { Form, data, state, submit } = useFetcher<typeof taskDetailsAction>()
  const pending = state !== 'idle'
  const availableAssignees = [
    ...new Map(
      [...original.assignees, ...(canSave ? assignees : originalAssignees)].map(
        (person) => [person.id, person],
      ),
    ).values(),
  ]
  const due = original.dueDate ? new Date(original.dueDate) : null
  const localDue =
    due && Number.isFinite(due.getTime())
      ? new Date(due.getTime() - due.getTimezoneOffset() * 60_000)
          .toISOString()
          .slice(0, 16)
      : ''

  useEffect(() => {
    if (data?.success && state === 'idle') onClose()
  }, [data, onClose, state])

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!canSave || pending || expectedUpdatedAt !== task.updatedAt) return
    const form = new FormData(event.currentTarget)
    if (String(form.get('title')).trim() === original.title)
      form.delete('title')
    if (String(form.get('description')).trim() === (original.description ?? ''))
      form.delete('description')
    if (form.get('priority') === original.priority) form.delete('priority')
    const dueInput = String(form.get('dueDate') ?? '')
    if (dueInput === localDue) form.delete('dueDate')
    if (
      selected.size !== original.assignees.length ||
      original.assignees.some(({ id }) => !selected.has(id))
    ) {
      form.set('assigneesChanged', '1')
      for (const id of selected) form.append('assigneeIds', id)
    }
    void submit(form, { method: 'post' })
  }

  return (
    <Form method="post" className="task-edit-form" onSubmit={save}>
      <input type="hidden" name="intent" value="edit" />
      <input type="hidden" name="expectedUpdatedAt" value={expectedUpdatedAt} />
      <label>
        Название
        <input
          name="title"
          defaultValue={original.title}
          required
          maxLength={200}
          disabled={pending}
        />
      </label>
      <label>
        Описание
        <textarea
          name="description"
          rows={5}
          defaultValue={original.description ?? ''}
          maxLength={5000}
          disabled={pending}
        />
      </label>
      <div className="task-edit-grid">
        <label>
          Приоритет
          <select
            name="priority"
            defaultValue={original.priority}
            disabled={pending}
          >
            {Object.entries(taskPriorities).map(([priority, label]) => (
              <option value={priority} key={priority}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <label>
          Срок выполнения
          <input
            type="datetime-local"
            name="dueDate"
            step="60"
            defaultValue={localDue}
            disabled={pending}
          />
        </label>
      </div>
      <TaskAssigneePicker
        assignees={availableAssignees}
        selected={selected}
        disabled={pending || !canSave}
        onToggle={(id) => {
          setSelected((previous) => {
            const next = new Set(previous)
            if (next.has(id)) next.delete(id)
            else next.add(id)
            return next
          })
        }}
      />
      {data?.error && !pending && (
        <p className="error" role="alert">
          {data.error}
        </p>
      )}
      {!canSave && (
        <p className="error" role="alert">
          Право редактирования задачи больше недоступно.
        </p>
      )}
      {expectedUpdatedAt !== task.updatedAt && (
        <>
          {(task.description ?? '') !== (original.description ?? '') && (
            <details className="task-edit-conflict">
              <summary>Сохранённое описание</summary>
              <p>{task.description || 'Описание не добавлено.'}</p>
            </details>
          )}
          <button
            type="button"
            className="secondary"
            disabled={!canSave || pending}
            onClick={() => setExpectedUpdatedAt(task.updatedAt)}
          >
            Применить черновик к текущей версии
          </button>
        </>
      )}
      <div className="task-edit-actions">
        <button
          type="button"
          className="secondary"
          disabled={pending}
          onClick={onClose}
        >
          Отмена
        </button>
        <button
          className="primary"
          type="submit"
          disabled={!canSave || pending || expectedUpdatedAt !== task.updatedAt}
        >
          Сохранить задачу
        </button>
      </div>
    </Form>
  )
}
