import { useEffect, useRef, useState } from 'react'
import {
  useActionData,
  useFetcher,
  useLoaderData,
  useNavigation,
  useRevalidator,
} from 'react-router-dom'
import {
  allows,
  canDeletePermissionRole,
  groupKeys,
  permissionGroups,
  type PermissionGroup,
  type PermissionRule,
} from '../../api/projectPermissions'
import { Status } from '../../components/feedback/Status'
import { Layout } from '../../components/layout/Layout'
import {
  PermissionNote,
  roleKind,
  roleMemberCount,
  RolePermissionsEditor,
} from './RolePermissionsEditor'
import type { permissionsAction, permissionsLoader } from './permissionsRoute'
import { DeleteRoleDialog, ProjectSettingsSummary } from './SettingsActions'

const settingsTabs = {
  general: 'Общие',
  roles: 'Роли',
  comments: 'Комментарии',
  tasks: 'Управление задачами',
} as const
type SettingsTab = keyof typeof settingsTabs

export function ProjectPermissionsPage() {
  const data = useLoaderData<typeof permissionsLoader>()
  const { revalidate } = useRevalidator()

  if (data.status === 'error') {
    return (
      <Layout page="Настройки проекта">
        <Status message={data.message} retry={() => void revalidate()} />
      </Layout>
    )
  }

  return <PermissionSettings key={data.board.project.id} data={data} />
}

function PermissionSettings({
  data,
}: {
  data: Extract<
    Awaited<ReturnType<typeof permissionsLoader>>,
    { status: 'ready' }
  >
}) {
  const action = useActionData<typeof permissionsAction>()
  const [tab, selectTab] = useState<SettingsTab>('general')
  const [selection, selectRole] = useState('')
  const [showRole, setShowRole] = useState(false)
  const [createRole, setCreateRole] = useState(false)
  const [deleteRole, setDeleteRole] = useState<{ id: string; name: string }>()
  const [roleGroup, selectRoleGroup] =
    useState<PermissionGroup>('projectAndMembers')
  const [commentGroup, selectCommentGroup] =
    useState<PermissionGroup>('commentsAndHistory')
  const [drafts, setDrafts] = useState<Record<string, PermissionRule[]>>({})
  const [closedFeedback, setClosedFeedback] = useState<typeof action>()
  const pending = useNavigation().state !== 'idle'

  useEffect(() => {
    if (pending || !action || !('success' in action) || !action.success) return
    const key = action.roleId + ':' + action.group
    setDrafts((previous) => {
      if (!Object.hasOwn(previous, key)) return previous
      const next = { ...previous }
      delete next[key]
      return next
    })
  }, [action, pending])

  const project = data.board.project
  const role =
    data.roles.find(({ id }) => selection === id) ??
    data.roles.find(({ hasAllPermissions }) => !hasAllPermissions) ??
    data.roles[0]
  const group =
    tab === 'tasks' ? 'tasks' : tab === 'comments' ? commentGroup : roleGroup
  const editorKey = role ? role.id + ':' + group : ''
  const feedback =
    !pending &&
    action &&
    action !== closedFeedback &&
    !('intent' in action) &&
    (!action.roleId || (action.roleId === role?.id && action.group === group))
      ? action
      : undefined
  const tabs = (
    <nav className="permission-tabs" aria-label="Разделы настроек проекта">
      {(Object.keys(settingsTabs) as SettingsTab[]).map((key) => (
        <button
          key={key}
          type="button"
          aria-pressed={tab === key}
          disabled={pending}
          onClick={() => {
            selectTab(key)
            if (key === 'roles') setShowRole(false)
            setClosedFeedback(action)
          }}
        >
          {settingsTabs[key]}
        </button>
      ))}
    </nav>
  )

  function openRole(id: string) {
    selectRole(id)
    selectRoleGroup('projectAndMembers')
    setClosedFeedback(action)
    setShowRole(true)
  }

  const canCreate = allows(data.access, 'CREATE_ROLE', [
    { scopeType: 'PROJECT', scopeId: project.id },
  ])

  return (
    <Layout page="Настройки проекта" project={project}>
      {tab === 'general' ? (
        <>
          <header className="page-heading permission-heading">
            <div>
              <h1>Настройки проекта</h1>
              <p className="subtitle">
                Управляйте параметрами рабочего пространства.
              </p>
            </div>
          </header>
          {tabs}
          <ProjectSettingsSummary
            project={project}
            canEdit={data.access.role.hasAllPermissions}
          />
        </>
      ) : tab === 'roles' && !showRole ? (
        <>
          <header className="page-heading permission-heading">
            <div>
              <h1>Роли проекта</h1>
              <p className="subtitle">
                Создавайте кастомные роли и управляйте полномочиями участников.
              </p>
            </div>
            {canCreate && (
              <button
                type="button"
                className="primary"
                onClick={() => setCreateRole(true)}
              >
                Создать роль
              </button>
            )}
          </header>
          {tabs}
          {data.roles.length > 0 ? (
            <div className="permission-table-scroll">
              <table className="permission-role-table">
                <thead>
                  <tr>
                    <th scope="col">Роль</th>
                    <th scope="col">Участники</th>
                    <th scope="col">Область доступа</th>
                    <th scope="col">Действие</th>
                  </tr>
                </thead>
                <tbody>
                  {data.roles.map((item) => {
                    const granted = groupKeys.filter(
                      (key) => item.permissions[key].rules.length > 0,
                    )
                    return (
                      <tr key={item.id}>
                        <th scope="row">
                          {item.name}
                          <small>
                            {roleKind(item)}
                            {item.hasAllPermissions && ' · полный доступ'}
                          </small>
                        </th>
                        <td>{roleMemberCount(data.members, item.id)}</td>
                        <td className="muted">
                          {item.hasAllPermissions
                            ? 'Все права'
                            : granted.length
                              ? granted
                                  .map((key) => permissionGroups[key].label)
                                  .join(', ')
                              : 'Только просмотр'}
                        </td>
                        <td>
                          <div className="permission-role-actions">
                            <button
                              type="button"
                              className="permission-link"
                              aria-label={
                                (item.hasAllPermissions
                                  ? 'Просмотреть'
                                  : 'Настроить') +
                                ' роль «' +
                                item.name +
                                '»'
                              }
                              onClick={() => openRole(item.id)}
                            >
                              {item.hasAllPermissions
                                ? 'Просмотреть'
                                : 'Настроить'}
                            </button>
                            {canDeletePermissionRole(
                              data.board,
                              data.access,
                              item,
                            ) && (
                              <button
                                type="button"
                                className="permission-link permission-delete-role"
                                aria-label={'Удалить роль «' + item.name + '»'}
                                onClick={() => setDeleteRole(item)}
                              >
                                Удалить
                              </button>
                            )}
                          </div>
                        </td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>
          ) : (
            <p className="muted">В проекте пока нет ролей.</p>
          )}
          {data.roles.some(({ hasAllPermissions }) => hasAllPermissions) && (
            <PermissionNote title="Системная роль">
              Роль с полным доступом имеет все права в проекте. Её полномочия
              фиксированы.
            </PermissionNote>
          )}
          {deleteRole && (
            <DeleteRoleDialog
              role={deleteRole}
              onClose={() => setDeleteRole(undefined)}
            />
          )}
          {createRole && (
            <CreateRoleDialog
              onClose={() => setCreateRole(false)}
              onCreated={(id) => {
                setCreateRole(false)
                openRole(id)
              }}
            />
          )}
        </>
      ) : role ? (
        <RolePermissionsEditor
          key={editorKey}
          group={group}
          role={role}
          access={data.access}
          board={data.board}
          members={data.members}
          pending={pending}
          rules={drafts[editorKey] ?? role.permissions[group].rules}
          onChange={(rules) => {
            setClosedFeedback(action)
            setDrafts((previous) => ({ ...previous, [editorKey]: rules }))
          }}
          onCancel={() => {
            setDrafts((previous) => {
              const next = { ...previous }
              delete next[editorKey]
              return next
            })
            setClosedFeedback(action)
            selectTab('roles')
            setShowRole(false)
          }}
          rolePicker={
            <label className="permission-field">
              Роль
              <select
                value={role.id}
                disabled={pending}
                onChange={(event) => {
                  setClosedFeedback(action)
                  selectRole(event.target.value)
                }}
              >
                {data.roles.map(({ id, name }) => (
                  <option key={id} value={id}>
                    {name}
                  </option>
                ))}
              </select>
            </label>
          }
          tabs={tabs}
          feedback={
            feedback?.error ? (
              <p className="error permission-feedback" role="alert">
                {feedback.error}
              </p>
            ) : feedback?.success ? (
              <p className="permission-feedback" role="status">
                {feedback.success}
              </p>
            ) : null
          }
          groupPicker={
            tab === 'roles' || tab === 'comments' ? (
              <label className="permission-field permission-group-picker">
                Группа прав
                <select
                  value={group}
                  disabled={pending}
                  onChange={(event) => {
                    setClosedFeedback(action)
                    if (tab === 'roles')
                      selectRoleGroup(event.target.value as PermissionGroup)
                    else
                      selectCommentGroup(event.target.value as PermissionGroup)
                  }}
                >
                  {tab === 'roles' ? (
                    <>
                      <option value="projectAndMembers">
                        Проект и участники
                      </option>
                      <option value="workflow">
                        {permissionGroups.workflow.label}
                      </option>
                    </>
                  ) : (
                    <>
                      <option value="commentsAndHistory">Комментарии</option>
                      <option value="projectAccess">
                        {permissionGroups.projectAccess.label}
                      </option>
                    </>
                  )}
                </select>
              </label>
            ) : null
          }
        />
      ) : (
        <>
          {tabs}
          <p className="muted">В проекте пока нет ролей.</p>
        </>
      )}
    </Layout>
  )
}

function CreateRoleDialog({
  onClose,
  onCreated,
}: {
  onClose: () => void
  onCreated: (id: string) => void
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const { Form, data, state } = useFetcher<typeof permissionsAction>()
  const pending = state !== 'idle'
  const createdRoleId =
    data && 'createdRoleId' in data ? data.createdRoleId : undefined

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  useEffect(() => {
    if (!pending && createdRoleId) onCreated(createdRoleId)
  }, [createdRoleId, onCreated, pending])

  return (
    <dialog
      className="panel permission-dialog"
      aria-labelledby="create-permission-role"
      ref={dialog}
      onCancel={(event) => {
        event.preventDefault()
        if (!pending) onClose()
      }}
    >
      <h2 id="create-permission-role">Создать роль</h2>
      <Form method="post" aria-busy={pending}>
        <input type="hidden" name="intent" value="create-role" />
        <label className="permission-field">
          Название роли
          <input
            name="name"
            autoFocus
            required
            maxLength={60}
            disabled={pending}
          />
        </label>
        <label className="permission-field">
          Описание роли
          <textarea
            name="description"
            rows={3}
            maxLength={500}
            disabled={pending}
          />
        </label>
        {!pending && data?.error && (
          <p className="error" role="alert">
            {data.error}
          </p>
        )}
        <div className="permission-heading-actions">
          <button
            type="button"
            className="secondary"
            disabled={pending}
            onClick={onClose}
          >
            Отмена
          </button>
          <button type="submit" className="primary" disabled={pending}>
            Создать роль
          </button>
        </div>
      </Form>
    </dialog>
  )
}
