import { Info } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { Form } from 'react-router-dom'
import {
  actionLabels,
  allows,
  canGrant,
  permissionGroups,
  permissionRuleKey,
  scopesFor,
  type PermissionGroup,
  type PermissionMember,
  type PermissionRole,
  type PermissionRule,
  type PermissionScope,
  type ProjectAccess,
} from '../../api/projectPermissions'
import type { Board } from '../../api/projects'
import { PermissionGroupEditor } from './PermissionGroupEditor'

const groupTitles: Record<PermissionGroup, [string, string]> = {
  projectAndMembers: ['Права работы над проектом', 'Проект, граф и участники'],
  workflow: ['Права на перенос задач', 'Колонки и переходы'],
  commentsAndHistory: ['Права на комментарии', 'Комментарии к задачам'],
  tasks: ['Права над задачами', 'Управление задачами в колонках'],
  projectAccess: [
    'Права на просмотр истории',
    'События проекта и активность участников',
  ],
}

export function roleKind(role: PermissionRole) {
  return (role.isSystem ?? role.hasAllPermissions)
    ? 'Системная роль'
    : 'Кастомная роль'
}

const memberPlural = new Intl.PluralRules('ru')

export function roleMemberCount(members: PermissionMember[], roleId: string) {
  const count = members.filter((member) => member.roleId === roleId).length
  const word = {
    one: 'участник',
    few: 'участника',
    many: 'участников',
    other: 'участника',
  }
  const plural = memberPlural.select(count)
  return count + ' ' + (word[plural as keyof typeof word] ?? word.other)
}

export function PermissionNote({
  title,
  children,
}: {
  title: string
  children: ReactNode
}) {
  return (
    <div className="permission-note">
      <Info size={20} aria-hidden="true" />
      <div>
        <h3>{title}</h3>
        <p>{children}</p>
      </div>
    </div>
  )
}

export function RolePermissionsEditor({
  group,
  role,
  access,
  board,
  members,
  pending,
  rules,
  onChange,
  onCancel,
  rolePicker,
  tabs,
  feedback,
  groupPicker,
}: {
  group: PermissionGroup
  role: PermissionRole
  access: ProjectAccess
  board: Board
  members: PermissionMember[]
  pending: boolean
  rules: PermissionRule[]
  onChange: (rules: PermissionRule[]) => void
  onCancel: () => void
  rolePicker: ReactNode
  tabs: ReactNode
  feedback: ReactNode
  groupPicker?: ReactNode
}) {
  const [columnId, selectColumn] = useState('')
  const definition = permissionGroups[group]
  const [title, subtitle] = groupTitles[group]
  const project = { scopeType: 'PROJECT', scopeId: board.project.id } as const
  const column = board.columns.find(({ id }) => id === columnId)
  const scope: PermissionScope = column
    ? { scopeType: 'COLUMN', scopeId: column.id }
    : project
  const hasColumnScope = definition.actions.some((action) =>
    scopesFor(action).includes('COLUMN'),
  )

  function coveringScopes(target: PermissionScope) {
    const scopes: PermissionScope[] = [project, target]
    const parentColumnId =
      target.scopeType === 'TRANSITION'
        ? board.transitions.find(({ id }) => id === target.scopeId)?.sourceId
        : target.scopeType === 'TASK'
          ? board.tasks.find(({ id }) => id === target.scopeId)?.columnId
          : undefined
    if (parentColumnId)
      scopes.push({ scopeType: 'COLUMN', scopeId: parentColumnId })
    return scopes
  }

  function canEdit(target: PermissionScope) {
    const scopes =
      definition.manage === 'MANAGE_COLUMN_PERMISSIONS'
        ? coveringScopes(target)
        : [project]
    return !role.hasAllPermissions && allows(access, definition.manage, scopes)
  }

  function hasSameRule(rule: PermissionRule, candidates: PermissionRule[]) {
    return candidates.some(
      (candidate) =>
        permissionRuleKey(candidate) === permissionRuleKey(rule) &&
        candidate.userRestrictions.length === rule.userRestrictions.length &&
        rule.userRestrictions.every((id) =>
          candidate.userRestrictions.includes(id),
        ),
    )
  }

  const savedRules = role.permissions[group].rules
  const removed = savedRules.filter((rule) => !hasSameRule(rule, rules))
  const added = rules.filter((rule) => !hasSameRule(rule, savedRules))
  const changed = removed.length > 0 || added.length > 0
  const duplicates = new Set(rules.map(permissionRuleKey)).size !== rules.length
  const outsideGrant =
    removed.some((rule) => !canEdit(rule)) ||
    added.some(
      (rule) => !canEdit(rule) || !canGrant(access, rule, coveringScopes(rule)),
    )
  const readOnly =
    ![project, scope, ...rules].some(canEdit) &&
    !(
      group === 'workflow' &&
      board.columns.some(({ id }) =>
        canEdit({ scopeType: 'COLUMN', scopeId: id }),
      )
    ) &&
    !(
      group === 'workflow' &&
      board.transitions.some(
        ({ id }) => id && canEdit({ scopeType: 'TRANSITION', scopeId: id }),
      )
    )

  return (
    <Form method="post" className="permission-settings" aria-busy={pending}>
      <input type="hidden" name="roleId" value={role.id} />
      <input type="hidden" name="group" value={group} />
      <input type="hidden" name="rules" value={JSON.stringify(rules)} />
      <header className="page-heading permission-heading">
        <div>
          <h1>Разрешения роли</h1>
          <p className="subtitle">
            {group === 'tasks'
              ? 'Настройте операции над задачами и область их применения.'
              : 'Настройте права работы над проектом.'}
          </p>
        </div>
        <div className="permission-heading-actions">
          <button
            type="button"
            className="secondary"
            disabled={pending}
            onClick={onCancel}
          >
            Отмена
          </button>
          <button
            type="submit"
            className="primary"
            disabled={pending || !changed || duplicates || outsideGrant}
          >
            Сохранить
          </button>
        </div>
      </header>
      {tabs}
      {feedback}
      <div className="permission-columns">
        <section className="panel permission-panel">
          <h2>{title}</h2>
          <p className="subtitle">{subtitle}</p>
          {groupPicker}
          <div className="permission-role-picker">{rolePicker}</div>
          <div className="permission-checks">
            {definition.actions.map((action) => {
              const grant = { action, ...scope, userRestrictions: [] }
              const key = permissionRuleKey(grant)
              const direct = rules.find(
                (rule) => permissionRuleKey(rule) === key,
              )
              const inherited =
                column &&
                rules.find(
                  (rule) =>
                    rule.action === action &&
                    rule.scopeType === 'PROJECT' &&
                    rule.scopeId === project.scopeId,
                )
              const global =
                inherited && inherited.userRestrictions.length === 0
              const restricted = Boolean(
                direct?.userRestrictions.length ||
                inherited?.userRestrictions.length,
              )
              const appliesElsewhere =
                !column &&
                rules.some(
                  (rule) =>
                    rule.action === action && rule.scopeType !== 'PROJECT',
                )
              const checked =
                role.hasAllPermissions ||
                Boolean(global) ||
                Boolean(direct && direct.userRestrictions.length === 0)
              const supported =
                scopesFor(action).includes(scope.scopeType) &&
                (action !== 'CREATE_TASK' ||
                  !column ||
                  column.id === board.startColumnId)
              const disabled =
                pending ||
                !supported ||
                !canEdit(scope) ||
                Boolean(global || (!checked && restricted)) ||
                (!direct && !canGrant(access, grant, coveringScopes(scope)))
              return (
                <label key={action} className="permission-check">
                  <input
                    type="checkbox"
                    checked={checked}
                    ref={(input) => {
                      if (input) input.indeterminate = !checked && restricted
                    }}
                    disabled={disabled}
                    onChange={(event) =>
                      onChange(
                        event.currentTarget.checked
                          ? [...rules, grant]
                          : rules.filter(
                              (rule) => permissionRuleKey(rule) !== key,
                            ),
                      )
                    }
                  />
                  <span>
                    {actionLabels[action]}
                    {global && <small>Разрешено для всего проекта</small>}
                    {!checked && restricted && (
                      <small>Доступ ограничен списком участников</small>
                    )}
                    {!checked && appliesElsewhere && (
                      <small>Есть правила для отдельных объектов</small>
                    )}
                    {!supported && action === 'CREATE_TASK' && (
                      <small>
                        Настраивается для проекта или стартовой колонки
                      </small>
                    )}
                  </span>
                </label>
              )
            })}
            {group === 'projectAndMembers' && (
              <label className="permission-check">
                <input
                  type="checkbox"
                  checked={role.hasAllPermissions}
                  disabled
                />
                <span>
                  Удалять проект<small>Только для роли с полным доступом</small>
                </span>
              </label>
            )}
          </div>
          {hasColumnScope && (
            <section className="permission-scope">
              <h3>Область применения</h3>
              <label className="permission-field">
                Колонки
                <select
                  value={column?.id ?? ''}
                  disabled={pending}
                  onChange={(event) => selectColumn(event.target.value)}
                >
                  <option value="">Весь проект</option>
                  {board.columns.map(({ id, name }) => (
                    <option key={id} value={id}>
                      {name}
                    </option>
                  ))}
                </select>
              </label>
            </section>
          )}
          {readOnly && !role.hasAllPermissions && (
            <p className="permission-readonly muted">
              Эта группа доступна только для просмотра.
            </p>
          )}
          {duplicates && (
            <p className="error" role="alert">
              У каждого действия может быть только одно правило для выбранной
              области.
            </p>
          )}
          {outsideGrant && (
            <p className="error" role="alert">
              Некоторые изменения выходят за пределы ваших полномочий. Проверьте
              области и участников.
            </p>
          )}
          {!role.hasAllPermissions && (
            <details className="permission-details">
              <summary>Дополнительные правила</summary>
              <PermissionGroupEditor
                group={group}
                board={board}
                members={members}
                pending={pending}
                rules={rules}
                onChange={onChange}
                canEdit={canEdit}
              />
            </details>
          )}
        </section>
        <aside
          className="panel permission-panel permission-role-card"
          aria-label="Выбранная роль"
        >
          <h2>{role.name}</h2>
          <span className="permission-role-type">{roleKind(role)}</span>
          <p>{roleMemberCount(members, role.id)}</p>
          {role.description && <p className="muted">{role.description}</p>}
          <p className="muted">
            {role.hasAllPermissions
              ? 'У этой роли полный доступ к проекту.'
              : 'Изменения применяются к участникам с этой ролью в пределах выбранных правил.'}
          </p>
          <PermissionNote title="Область действия">
            Права на отдельные переходы можно настроить в группе «Колонки и
            переходы».
          </PermissionNote>
        </aside>
      </div>
    </Form>
  )
}
