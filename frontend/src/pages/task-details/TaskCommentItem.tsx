import { Pencil, Trash2 } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useFetcher } from 'react-router-dom'
import type { TaskComment } from '../../api/taskDetails'
import type { taskDetailsAction } from './taskDetailsAction'

export function TaskCommentItem({
  item,
  editable,
  deletable,
}: {
  item: TaskComment
  editable: boolean
  deletable: boolean
}) {
  const [editing, setEditing] = useState(false)
  const { Form, data, state } = useFetcher<typeof taskDetailsAction>()
  const pending = state !== 'idle'

  useEffect(() => {
    if (data?.success && state === 'idle') setEditing(false)
  }, [data, state])

  return (
    <li className="task-comment">
      <header>
        <div className="task-comment-meta">
          <strong>{item.author.name}</strong>
          <time dateTime={item.createdAt}>
            {new Date(item.createdAt).toLocaleString('ru-RU')}
          </time>
          {item.isEdited && <small className="muted">Изменён</small>}
        </div>
        {!editing && (editable || deletable) && (
          <Form
            method="post"
            className="task-comment-actions"
            onSubmit={(event) => {
              if (!window.confirm('Удалить комментарий?'))
                event.preventDefault()
            }}
          >
            <input type="hidden" name="commentId" value={item.id} />
            {editable && (
              <button
                type="button"
                className="secondary"
                disabled={pending}
                aria-label="Редактировать комментарий"
                title="Редактировать комментарий"
                onClick={() => setEditing(true)}
              >
                <Pencil size={16} aria-hidden="true" />
              </button>
            )}
            {deletable && (
              <button
                type="submit"
                className="secondary task-comment-delete"
                name="intent"
                value="delete-comment"
                aria-label="Удалить комментарий"
                title="Удалить комментарий"
                disabled={pending}
              >
                <Trash2 size={16} aria-hidden="true" />
              </button>
            )}
          </Form>
        )}
      </header>
      {editing ? (
        <Form method="post" className="task-edit-form">
          <input type="hidden" name="commentId" value={item.id} />
          <label>
            Текст комментария
            <textarea
              name="text"
              defaultValue={item.text}
              required
              maxLength={5000}
              disabled={pending}
              readOnly={!editable}
            />
          </label>
          <div className="task-edit-actions">
            <button
              type="button"
              className="secondary"
              disabled={pending}
              onClick={() => setEditing(false)}
            >
              Отмена
            </button>
            <button
              className="primary"
              name="intent"
              value="edit-comment"
              disabled={!editable || pending}
            >
              Сохранить комментарий
            </button>
          </div>
        </Form>
      ) : (
        <p className="task-comment-text">{item.text}</p>
      )}
      {data?.error && !pending && (
        <p className="error" role="alert">
          {data.error}
        </p>
      )}
    </li>
  )
}
