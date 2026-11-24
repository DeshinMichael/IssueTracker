import { useState } from 'react'
import { Form, Link, useActionData, useNavigation } from 'react-router-dom'
import { Columns3 } from 'lucide-react'

import type { createProjectAction } from './createProjectAction'
import { validateProject } from './validateProject'

export function ProjectForm() {
  const [draft, setDraft] = useState({ name: '', description: '' })
  const [nameTouched, setNameTouched] = useState(false)
  const error = useActionData<typeof createProjectAction>()
  const pending = useNavigation().state !== 'idle'
  const errors = validateProject(draft.name, draft.description)
  const invalid = Boolean(errors.name || errors.description)
  const nameError = nameTouched || draft.name ? errors.name : ''
  function serverMessage(field: 'name' | 'description' | 'boardType') {
    if (
      field !== 'boardType' &&
      error?.submitted[field] !== draft[field].trim()
    )
      return
    return error?.fieldErrors?.find((item) => item.field === field)?.message
  }
  const fields = {
    name: nameError || serverMessage('name'),
    description: errors.description || serverMessage('description'),
    boardType: serverMessage('boardType'),
  }
  return (
    <Form method="post" className="panel form-panel" aria-busy={pending}>
      <h2>Основные сведения</h2>
      <p className="muted">
        Название и описание помогают команде найти нужную доску.
      </p>
      <fieldset disabled={pending}>
        <label htmlFor="name">Название проекта *</label>
        <input
          id="name"
          name="name"
          required
          value={draft.name}
          onChange={(e) => setDraft({ ...draft, name: e.target.value })}
          onBlur={() => setNameTouched(true)}
          aria-invalid={Boolean(fields.name)}
          aria-describedby={fields.name ? 'name-error' : undefined}
          placeholder="Введите название проекта"
        />
        {fields.name && (
          <small id="name-error" className="error">
            {fields.name}
          </small>
        )}
        <label htmlFor="description">Описание</label>
        <textarea
          id="description"
          name="description"
          rows={4}
          placeholder="Чем занимается команда?"
          value={draft.description}
          onChange={(e) => setDraft({ ...draft, description: e.target.value })}
          aria-invalid={Boolean(fields.description)}
          aria-describedby={
            fields.description ? 'description-error' : undefined
          }
        />
        {fields.description && (
          <small id="description-error" className="error">
            {fields.description}
          </small>
        )}
        <label htmlFor="board-type">Тип доски</label>
        <div className="type-field">
          <Columns3 aria-hidden="true" />
          <select
            id="board-type"
            name="boardType"
            defaultValue="BASIC"
            aria-invalid={Boolean(fields.boardType)}
            aria-describedby={fields.boardType ? 'board-error' : undefined}
          >
            <option value="BASIC">Доска задач с колонками</option>
          </select>
        </div>
        {fields.boardType && (
          <small id="board-error" className="error">
            {fields.boardType}
          </small>
        )}
      </fieldset>
      {error && !pending && (
        <p className="error" role="alert">
          {error.message} <Link to="/projects">Все проекты</Link>
        </p>
      )}
      <div className="actions">
        {pending ? (
          <button type="button" disabled className="secondary">
            Отмена
          </button>
        ) : (
          <Link to="/projects" className="secondary">
            Отмена
          </Link>
        )}
        <button className="primary" disabled={invalid || pending}>
          {pending ? 'Создаём…' : 'Создать доску'}
        </button>
      </div>
    </Form>
  )
}
