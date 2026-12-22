import { useEffect, useState } from 'react'
import { useFetcher, useRevalidator, useSearchParams } from 'react-router-dom'
import { commentPageSize, type TaskComment } from '../../api/taskDetails'
import { Status } from '../../components/feedback/Status'
import { TaskCommentItem } from './TaskCommentItem'
import type { taskDetailsAction } from './taskDetailsAction'

type Comments =
  | { status: 'ready'; items: TaskComment[]; total: number }
  | { status: 'error'; message: string }

export function TaskComments({
  comments,
  offset,
  userId,
  canComment,
  admin,
}: {
  comments: Comments
  offset: number
  userId: string
  canComment: boolean
  admin: boolean
}) {
  const [text, setText] = useState('')
  const [params, setParams] = useSearchParams()
  const { Form, data, state } = useFetcher<typeof taskDetailsAction>()
  const { revalidate } = useRevalidator()
  const pending = state !== 'idle'

  useEffect(() => {
    if (data?.success && state === 'idle') setText('')
  }, [data, state])

  function show(next: number) {
    const query = new URLSearchParams(params)
    if (next === 0) query.delete('commentsOffset')
    else query.set('commentsOffset', String(next))
    setParams(query)
  }

  return (
    <section className="task-comments" aria-labelledby="task-comments-title">
      <h2 id="task-comments-title">
        Комментарии
        {comments.status === 'ready' && (
          <span className="count">{comments.total}</span>
        )}
      </h2>
      {comments.status === 'error' ? (
        <Status message={comments.message} retry={() => void revalidate()} />
      ) : (
        <>
          {comments.total === 0 && (
            <p className="muted">Комментариев пока нет.</p>
          )}
          <ul className="task-comment-list">
            {comments.items.map((item) => {
              const editable = canComment && item.author.id === userId
              return (
                <TaskCommentItem
                  key={item.id}
                  item={item}
                  editable={editable}
                  deletable={editable || admin}
                />
              )
            })}
          </ul>
          {(offset > 0 || offset + commentPageSize < comments.total) && (
            <div className="task-edit-actions">
              <button
                type="button"
                className="secondary"
                disabled={offset === 0 || pending}
                onClick={() => show(Math.max(0, offset - commentPageSize))}
              >
                Предыдущие
              </button>
              <button
                type="button"
                className="secondary"
                disabled={offset + commentPageSize >= comments.total || pending}
                onClick={() => show(offset + commentPageSize)}
              >
                Следующие
              </button>
            </div>
          )}
        </>
      )}
      {canComment || text ? (
        <Form method="post" className="task-edit-form task-comment-compose">
          <label>
            Новый комментарий
            <textarea
              name="text"
              value={text}
              onChange={(event) => setText(event.target.value)}
              required
              maxLength={5000}
              disabled={pending}
              readOnly={!canComment}
            />
          </label>
          {data?.error && !pending && (
            <p className="error" role="alert">
              {data.error}
            </p>
          )}
          <button
            className="primary"
            name="intent"
            value="add-comment"
            disabled={!canComment || pending || !text.trim()}
          >
            {pending ? 'Отправляем…' : 'Отправить комментарий'}
          </button>
          {!canComment && (
            <p className="muted">
              У вашей роли нет права оставлять комментарии.
            </p>
          )}
        </Form>
      ) : (
        <p className="muted">У вашей роли нет права оставлять комментарии.</p>
      )}
    </section>
  )
}
