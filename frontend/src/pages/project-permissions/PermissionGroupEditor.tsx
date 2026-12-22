import { Plus } from 'lucide-react'
import {
  actionLabels,
  permissionGroups,
  permissionRuleKey,
  scopesFor,
  type PermissionAction,
  type PermissionGroup,
  type PermissionMember,
  type PermissionRule,
  type PermissionScope,
  type ScopeKind,
} from '../../api/projectPermissions'
import type { Board } from '../../api/projects'
import { MemberPicker } from '../../components/people/MemberPicker'

const scopeLabels = {
  PROJECT: 'Проект',
  COLUMN: 'Колонка',
  TASK: 'Задача',
  TRANSITION: 'Переход',
}

export function PermissionGroupEditor({
  group,
  board,
  members,
  pending,
  rules,
  onChange,
  canEdit,
}: {
  group: PermissionGroup
  board: Board
  members: PermissionMember[]
  pending: boolean
  rules: PermissionRule[]
  onChange: (rules: PermissionRule[]) => void
  canEdit: (scope: PermissionScope) => boolean
}) {
  const definition = permissionGroups[group]
  const columnName = (id: string) =>
    board.columns.find((column) => column.id === id)?.name ?? id
  const options = {
    PROJECT: [board.project],
    COLUMN: board.columns,
    TASK: board.tasks.map(({ id, title }) => ({ id, name: title })),
    TRANSITION: board.transitions.flatMap(({ id, sourceId, targetId }) =>
      id
        ? [
            {
              id,
              name: columnName(sourceId) + ' → ' + columnName(targetId),
            },
          ]
        : [],
    ),
  }
  function available(action: PermissionAction, scopeType: ScopeKind) {
    return options[scopeType].filter(
      ({ id }) =>
        scopesFor(action).includes(scopeType) &&
        (action !== 'CREATE_TASK' ||
          scopeType !== 'COLUMN' ||
          id === board.startColumnId) &&
        canEdit({ scopeType, scopeId: id }),
    )
  }

  function firstScope(
    action: PermissionAction,
    kind?: ScopeKind,
  ): PermissionScope | undefined {
    for (const scopeType of kind ? [kind] : scopesFor(action)) {
      const item = available(action, scopeType)[0]
      if (item) return { scopeType, scopeId: item.id }
    }
  }

  const editableActions = definition.actions.flatMap((action) => {
    const scope = firstScope(action)
    return scope ? [{ action, ...scope }] : []
  })
  const keys = new Set(rules.map(permissionRuleKey))
  const unusedRule = definition.actions
    .flatMap((action) =>
      scopesFor(action).flatMap((scopeType) =>
        available(action, scopeType).map(({ id }) => ({
          action,
          scopeType,
          scopeId: id,
          userRestrictions: [],
        })),
      ),
    )
    .find((rule) => !keys.has(permissionRuleKey(rule)))
  const hasEditableRules = editableActions.length > 0 || rules.some(canEdit)

  function update(index: number, patch: Partial<PermissionRule>) {
    onChange(
      rules.map((rule, position) =>
        position === index ? { ...rule, ...patch } : rule,
      ),
    )
  }

  return (
    <div className="permission-editor">
      {rules.length === 0 && <p className="muted">Правил в этой группе нет.</p>}
      {rules.map((rule, index) => {
        const disabled = pending || !canEdit(rule)
        const actions = new Set([
          rule.action,
          ...editableActions.map(({ action }) => action),
        ])
        const kinds = new Set([
          rule.scopeType,
          ...scopesFor(rule.action).filter(
            (kind) => available(rule.action, kind).length > 0,
          ),
        ])
        const scopeItems = new Map(
          available(rule.action, rule.scopeType).map(({ id, name }) => [
            id,
            name,
          ]),
        )
        if (!scopeItems.has(rule.scopeId)) {
          scopeItems.set(
            rule.scopeId,
            options[rule.scopeType].find(({ id }) => id === rule.scopeId)
              ?.name ?? rule.scopeId,
          )
        }
        return (
          <fieldset className="permission-rule" key={index} disabled={disabled}>
            <legend>Правило {index + 1}</legend>
            <label>
              Действие
              <select
                value={rule.action}
                onChange={(event) => {
                  const action = event.target.value as PermissionAction
                  const scope = firstScope(action)
                  if (scope) update(index, { action, ...scope })
                }}
              >
                {[...actions].map((action) => (
                  <option key={action} value={action}>
                    {actionLabels[action]}
                  </option>
                ))}
              </select>
            </label>
            <label>
              Область действия
              <select
                value={rule.scopeType}
                onChange={(event) => {
                  const scope = firstScope(
                    rule.action,
                    event.target.value as ScopeKind,
                  )
                  if (scope) update(index, scope)
                }}
              >
                {[...kinds].map((kind) => (
                  <option key={kind} value={kind}>
                    {scopeLabels[kind]}
                  </option>
                ))}
              </select>
            </label>
            <label>
              {scopeLabels[rule.scopeType]}
              <select
                value={rule.scopeId}
                onChange={(event) =>
                  update(index, { scopeId: event.target.value })
                }
              >
                {[...scopeItems].map(([id, name]) => (
                  <option key={id} value={id}>
                    {name}
                  </option>
                ))}
              </select>
            </label>
            <div className="permission-members">
              <MemberPicker
                key={permissionRuleKey(rule)}
                members={members}
                selected={rule.userRestrictions}
                disabled={disabled}
                onToggle={(id) =>
                  update(index, {
                    userRestrictions: rule.userRestrictions.includes(id)
                      ? rule.userRestrictions.filter((value) => value !== id)
                      : [...rule.userRestrictions, id],
                  })
                }
              />
            </div>
            <button
              type="button"
              className="secondary permission-remove"
              aria-label={`Удалить правило ${index + 1}`}
              onClick={() =>
                onChange(rules.filter((_, position) => position !== index))
              }
            >
              Удалить правило
            </button>
          </fieldset>
        )
      })}
      {hasEditableRules && (
        <div className="permission-actions">
          <button
            type="button"
            className="secondary"
            disabled={pending || !unusedRule}
            onClick={() => unusedRule && onChange([...rules, unusedRule])}
          >
            <Plus size={16} aria-hidden="true" />
            Добавить правило
          </button>
        </div>
      )}
    </div>
  )
}
