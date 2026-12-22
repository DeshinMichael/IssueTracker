import { useEffect, useRef, useState } from 'react'
import { useFetcher } from 'react-router-dom'
import type { Project } from '../../api/projects'
import { ProjectRemoval } from '../../components/layout/FeatureSlots'
import type { permissionsAction } from './permissionsRoute'

export function ProjectSettingsSummary({
  project,
  canEdit,
}: {
  project: Project
  canEdit: boolean
}) {
  const fetcher = useFetcher<typeof permissionsAction>()
  const [name, setName] = useState(project.name)
  const [description, setDescription] = useState(project.description ?? '')
  const pending = fetcher.state !== 'idle'
  const data = fetcher.data
  const result =
    data && 'intent' in data && data.intent === 'update-project'
      ? data
      : undefined
  const nameChanged = name.trim() !== project.name
  const descriptionChanged = description.trim() !== (project.description ?? '')

  return (
    <div className="permission-general">
      <section className="panel permission-panel">
        <h2>Основные данные</h2>
        <fetcher.Form
          method="post"
          aria-busy={pending}
          onSubmit={(event) => {
            event.preventDefault()
            if (!canEdit || pending || (!nameChanged && !descriptionChanged))
              return
            const form = new FormData()
            form.set('intent', 'update-project')
            if (nameChanged) form.set('name', name)
            if (descriptionChanged) form.set('description', description)
            void fetcher.submit(form, { method: 'post' })
          }}
        >
          <label className="permission-field">
            Название проекта
            <input
              name="name"
              value={name}
              onChange={(event) => setName(event.target.value)}
              readOnly={!canEdit || pending}
              required
            />
          </label>
          <label className="permission-field">
            Описание
            <textarea
              name="description"
              value={description}
              onChange={(event) => setDescription(event.target.value)}
              readOnly={!canEdit || pending}
              rows={3}
              placeholder="Описание отсутствует"
            />
          </label>
          {!pending && result?.error && (
            <p className="error" role="alert">
              {result.error}
            </p>
          )}
          {!pending &&
            result?.projectUpdated &&
            !nameChanged &&
            !descriptionChanged && (
              <p className="permission-feedback" role="status">
                Изменения сохранены.
              </p>
            )}
          {canEdit && (
            <div className="permission-summary-actions">
              <button
                type="submit"
                className="primary"
                disabled={
                  pending ||
                  !name.trim() ||
                  (!nameChanged && !descriptionChanged)
                }
              >
                {pending ? 'Сохраняем…' : 'Сохранить'}
              </button>
            </div>
          )}
        </fetcher.Form>
      </section>
      <ProjectRemoval project={project} />
    </div>
  )
}

export function DeleteRoleDialog({
  role,
  onClose,
}: {
  role: { id: string; name: string }
  onClose: () => void
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const { Form, data, state } = useFetcher<typeof permissionsAction>()
  const pending = state !== 'idle'
  const result =
    data && 'intent' in data && data.intent === 'delete-role' ? data : undefined

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  useEffect(() => {
    if (!pending && result?.roleDeleted) onClose()
  }, [pending, result, onClose])

  return (
    <dialog
      className="panel permission-dialog"
      ref={dialog}
      aria-labelledby="delete-role-title"
      onCancel={(event) => {
        event.preventDefault()
        if (!pending) onClose()
      }}
    >
      <h2 id="delete-role-title">Удалить «{role.name}»?</h2>
      <Form method="post" aria-busy={pending}>
        <input type="hidden" name="intent" value="delete-role" />
        <input type="hidden" name="roleId" value={role.id} />
        <p className="muted">Будут удалены разрешения этой роли.</p>
        {!pending && result?.error && (
          <p className="error" role="alert">
            {result.error}
          </p>
        )}
        <div className="permission-heading-actions">
          <button
            type="button"
            className="secondary"
            autoFocus
            disabled={pending}
            onClick={onClose}
          >
            Отмена
          </button>
          <button
            type="submit"
            className="secondary permission-role-remove-button"
            disabled={pending}
          >
            {pending ? 'Удаляем…' : 'Удалить роль'}
          </button>
        </div>
      </Form>
    </dialog>
  )
}
