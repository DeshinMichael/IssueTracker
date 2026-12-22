import { useEffect, useState } from 'react'
import { useFetcher } from 'react-router-dom'
import type { TaskDetails } from '../../api/tasks'
import type { getTaskTagOptions } from '../../api/taskDetails'
import type { taskDetailsAction } from './taskDetailsAction'

export function TaskTagsForm({
  task,
  catalogue,
  canSave,
  onClose,
}: {
  task: TaskDetails
  catalogue: Awaited<ReturnType<typeof getTaskTagOptions>>
  canSave: boolean
  onClose: () => void
}) {
  const [tags, setTags] = useState(task.tags)
  const [baseTags, setBaseTags] = useState(task.tags)
  const [newTag, setNewTag] = useState('')
  const [version, setVersion] = useState(task.updatedAt)
  const { Form, data, state } = useFetcher<typeof taskDetailsAction>()
  const pending = state !== 'idle'
  const trimmed = newTag.trim()
  const choices = [
    ...new Set([...catalogue.map(({ name }) => name), ...baseTags, ...tags]),
  ]

  useEffect(() => {
    if (data?.success && state === 'idle') onClose()
  }, [data, onClose, state])

  return (
    <Form
      method="post"
      className="task-edit-form"
      onSubmit={(event) => {
        if (!canSave || pending || version !== task.updatedAt)
          event.preventDefault()
      }}
    >
      <input type="hidden" name="intent" value="tags" />
      <input type="hidden" name="expectedUpdatedAt" value={version} />
      <fieldset className="task-edit-assignees" disabled={pending}>
        <legend>Теги проекта</legend>
        {choices.map((tag) => (
          <label key={tag}>
            <input
              type="checkbox"
              name="tags"
              value={tag}
              checked={tags.includes(tag)}
              disabled={tags.length >= 10 && !tags.includes(tag)}
              onChange={(event) =>
                setTags(
                  event.target.checked
                    ? [...tags, tag]
                    : tags.filter((item) => item !== tag),
                )
              }
            />
            {tag}
          </label>
        ))}
      </fieldset>
      <label>
        Новый тег
        <input
          value={newTag}
          maxLength={30}
          disabled={pending || tags.length >= 10}
          onChange={(event) => setNewTag(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Enter') event.preventDefault()
          }}
        />
      </label>
      <button
        type="button"
        className="secondary"
        disabled={
          pending || tags.length >= 10 || !trimmed || tags.includes(trimmed)
        }
        onClick={() => {
          setTags([...tags, trimmed])
          setNewTag('')
        }}
      >
        Добавить тег
      </button>
      {data?.error && !pending && (
        <p className="error" role="alert">
          {data.error}
        </p>
      )}
      {!canSave && (
        <p className="error" role="alert">
          Право изменять теги больше недоступно.
        </p>
      )}
      {version !== task.updatedAt && (
        <button
          type="button"
          className="secondary"
          disabled={!canSave || pending}
          onClick={() => {
            const removed = new Set(
              baseTags.filter((tag) => !tags.includes(tag)),
            )
            const added = tags.filter((tag) => !baseTags.includes(tag))
            setTags([
              ...new Set([
                ...task.tags.filter((tag) => !removed.has(tag)),
                ...added,
              ]),
            ])
            setBaseTags(task.tags)
            setVersion(task.updatedAt)
          }}
        >
          Применить черновик к текущей версии
        </button>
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
          disabled={!canSave || pending || version !== task.updatedAt}
        >
          Сохранить теги
        </button>
      </div>
    </Form>
  )
}
