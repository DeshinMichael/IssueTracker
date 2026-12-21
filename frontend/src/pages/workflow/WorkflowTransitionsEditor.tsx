import { useEffect, useState } from 'react'
import type { WorkflowEdge, WorkflowRole } from '../../api/workflow'
import {
  inheritedRoleIds,
  localId,
  predecessors,
  type WorkflowDraft,
} from './workflowDraft'

export function WorkflowTransitionsEditor({
  mode,
  draft,
  edge,
  initialSource,
  roles,
  projectId,
  canConfigure,
  canManage,
  disabled,
  change,
  close,
  onPreview,
}: {
  mode: 'create' | 'edge' | 'return'
  draft: WorkflowDraft
  edge?: WorkflowEdge
  initialSource?: string
  roles: WorkflowRole[]
  projectId: string
  canConfigure: boolean
  canManage: (source: string, edgeId?: string) => boolean
  disabled: boolean
  change: (draft: WorkflowDraft, selectedId?: string) => void
  close: () => void
  onPreview: (edges: WorkflowEdge[]) => void
}) {
  const [sourceId, setSource] = useState(initialSource ?? draft.startColumnId)
  const [selectedTarget, setTarget] = useState(edge?.targetId ?? '')
  const [kind, setKind] = useState(edge?.kind ?? 'FORWARD')
  const [mass, setMass] = useState(
    () =>
      mode === 'return' &&
      draft.massReturns.some((item) => item.sourceId === sourceId),
  )
  const [roleIds, setRoleIds] = useState(
    () =>
      edge?.allowedRoleIds ??
      draft.massReturns.find((item) => item.sourceId === sourceId)
        ?.allowedRoleIds,
  )
  const returning = mode === 'return'
  const editing = mode === 'edge'
  const targets =
    returning || kind === 'BACKWARD'
      ? predecessors(sourceId, draft.transitions)
      : []
  const candidates = draft.columns.filter(
    ({ id }) =>
      id !== sourceId &&
      ((!returning && kind === 'FORWARD') || targets.includes(id)),
  )
  const targetId = editing
    ? (edge?.targetId ?? '')
    : candidates.some(({ id }) => id === selectedTarget)
      ? selectedTarget
      : (candidates[0]?.id ?? '')
  const columnName = (id: string) =>
    draft.columns.find((item) => item.id === id)?.name ?? ''
  const activeTargets = mass ? targets : targetId ? [targetId] : []
  const findEdge = (target: string) =>
    draft.transitions.find(
      (item) => item.sourceId === sourceId && item.targetId === target,
    )
  const existing = edge ?? findEdge(targetId)
  const effective = inheritedRoleIds(roles, projectId, sourceId)
  const selected =
    roleIds ??
    (returning && !mass ? existing?.allowedRoleIds : undefined) ??
    effective
  const editable =
    !disabled && (canConfigure || (editing && canManage(sourceId, edge?.id)))
  const rolesEditable =
    editable &&
    activeTargets.length > 0 &&
    activeTargets.every((id) => canManage(sourceId, findEdge(id)?.id))
  const duplicate = mode === 'create' && Boolean(existing)
  const invalidReturn =
    (returning || kind === 'BACKWARD') &&
    (mass ? targets.length === 0 : !targets.includes(targetId))
  const ready =
    editable && activeTargets.length > 0 && !duplicate && !invalidReturn

  useEffect(() => {
    if (editing || duplicate || invalidReturn) {
      onPreview([])
      return
    }
    const destinations = mass
      ? predecessors(sourceId, draft.transitions)
      : targetId
        ? [targetId]
        : []
    onPreview(
      destinations.map((targetId) => ({
        id: `preview-${sourceId}-${targetId}`,
        sourceId,
        targetId,
        kind: returning ? 'BACKWARD' : kind,
        allowedRoleIds: roleIds,
      })),
    )
    return () => onPreview([])
  }, [
    draft.transitions,
    duplicate,
    editing,
    invalidReturn,
    kind,
    mass,
    onPreview,
    returning,
    roleIds,
    sourceId,
    targetId,
  ])

  function apply() {
    if (!ready) return
    if (mass) {
      const saved = draft.massReturns.find((item) => item.sourceId === sourceId)
      const update = {
        sourceId,
        allowedRoleIds: rolesEditable ? roleIds : saved?.allowedRoleIds,
      }
      const massReturns = saved
        ? draft.massReturns.map((item) => (item === saved ? update : item))
        : [...draft.massReturns, update]
      change({ ...draft, massReturns })
      return
    }
    const id = existing?.id ?? localId()
    const update: WorkflowEdge = {
      id,
      sourceId,
      targetId,
      kind: returning ? 'BACKWARD' : kind,
      allowedRoleIds:
        (rolesEditable ? roleIds : undefined) ?? existing?.allowedRoleIds,
    }
    const transitions = existing
      ? draft.transitions.map((item) => (item.id === id ? update : item))
      : [...draft.transitions, update]
    change({ ...draft, transitions }, id)
  }

  return (
    <form
      className="workflow-inspector-form"
      onSubmit={(event) => {
        event.preventDefault()
        apply()
      }}
    >
      <header>
        <h2>
          {returning
            ? 'Возврат на доработку'
            : editing
              ? 'Настройки перехода'
              : 'Создание перехода'}
        </h2>
        <p className="muted">
          {returning
            ? `Из колонки «${columnName(sourceId)}»`
            : editing
              ? `${columnName(sourceId)} → ${columnName(targetId)}`
              : 'Укажите направление и роли, которым разрешено перемещать задачи.'}
        </p>
      </header>
      {!editing && (
        <label className="workflow-field">
          Из колонки
          <select
            value={sourceId}
            disabled={!editable}
            onChange={(event) => {
              const id = event.target.value
              const existing = draft.massReturns.find(
                (item) => item.sourceId === id,
              )
              setSource(id)
              setRoleIds(returning ? existing?.allowedRoleIds : undefined)
              setMass(returning && Boolean(existing))
            }}
          >
            {draft.columns.map(({ id, name }) => (
              <option key={id} value={id}>
                {name}
              </option>
            ))}
          </select>
        </label>
      )}
      {returning ? (
        <fieldset
          className="workflow-options workflow-choices"
          disabled={!editable}
        >
          <legend>Тип возврата</legend>
          <label>
            <input
              type="radio"
              name="return-mode"
              checked={!mass}
              onChange={() => {
                setMass(false)
                setRoleIds(undefined)
              }}
            />
            Точечный возврат
          </label>
          <label>
            <input
              type="radio"
              name="return-mode"
              checked={mass}
              onChange={() => {
                setMass(true)
                setRoleIds(
                  draft.massReturns.find((item) => item.sourceId === sourceId)
                    ?.allowedRoleIds,
                )
              }}
            />
            В любую предыдущую колонку
          </label>
        </fieldset>
      ) : (
        <label className="workflow-field">
          Вид перехода
          <select
            value={kind}
            disabled={disabled || !canConfigure}
            onChange={(event) =>
              setKind(
                event.target.value === 'BACKWARD' ? 'BACKWARD' : 'FORWARD',
              )
            }
          >
            <option value="FORWARD">Прямой</option>
            <option value="BACKWARD">Возврат</option>
          </select>
        </label>
      )}
      {mass ? (
        <div>
          <h3>Целевые колонки</h3>
          <p className="muted">
            {targets.map(columnName).join(', ') || 'Нет предшествующих колонок'}
          </p>
        </div>
      ) : (
        !editing && (
          <label className="workflow-field">
            В колонку
            <select
              value={targetId}
              disabled={!editable || !candidates.length}
              onChange={(event) => {
                setTarget(event.target.value)
                if (returning) setRoleIds(undefined)
              }}
            >
              {candidates.length === 0 && (
                <option value="">Нет доступных колонок</option>
              )}
              {candidates.map(({ id, name }) => (
                <option key={id} value={id}>
                  {name}
                </option>
              ))}
            </select>
          </label>
        )
      )}
      <fieldset className="workflow-options workflow-choices">
        <legend>Разрешённые роли</legend>
        {roles.map(({ id, name, hasAllPermissions }) => {
          const inherited = hasAllPermissions || effective.includes(id)
          return (
            <label key={id}>
              <input
                type="checkbox"
                checked={inherited || selected.includes(id)}
                disabled={!rolesEditable || inherited}
                onChange={(event) =>
                  setRoleIds(
                    event.target.checked
                      ? [...new Set([...effective, ...selected, id])]
                      : selected.filter((item) => item !== id),
                  )
                }
              />
              <span>
                {name}
                {inherited && (
                  <small>
                    {hasAllPermissions
                      ? 'Полный доступ'
                      : 'Право проекта или колонки'}
                  </small>
                )}
              </span>
            </label>
          )
        })}
        <p className="muted">
          {mass && roleIds === undefined
            ? 'Существующие возвраты сохранят свои права. Новые унаследуют права проекта и колонки.'
            : 'Права проекта и исходной колонки распространяются на этот переход.'}
        </p>
      </fieldset>
      {duplicate && (
        <p className="error" role="alert">
          Этот переход уже есть. Его можно выбрать на графе.
        </p>
      )}
      {invalidReturn && (
        <p className="error" role="alert">
          Возврат возможен в колонку, из которой есть прямой путь до исходной.
        </p>
      )}
      <div className="workflow-actions workflow-panel-actions">
        {(canConfigure || (editing && canManage(sourceId, edge?.id))) && (
          <button type="submit" className="primary" disabled={!ready}>
            {mode === 'create' ? 'Создать переход' : 'Применить'}
          </button>
        )}
        <button
          type="button"
          className="workflow-text-button"
          disabled={disabled}
          onClick={close}
        >
          Отмена
        </button>
        {editing && edge && canConfigure && (
          <button
            className="workflow-text-button workflow-danger"
            type="button"
            disabled={disabled}
            onClick={() =>
              change({
                ...draft,
                transitions: draft.transitions.filter(
                  (item) => item.id !== edge.id,
                ),
              })
            }
          >
            Удалить переход
          </button>
        )}
        {returning &&
          mass &&
          draft.massReturns.some((item) => item.sourceId === sourceId) && (
            <button
              className="workflow-text-button workflow-danger"
              type="button"
              disabled={!editable}
              onClick={() =>
                change({
                  ...draft,
                  massReturns: draft.massReturns.filter(
                    (item) => item.sourceId !== sourceId,
                  ),
                })
              }
            >
              Убрать массовый возврат
            </button>
          )}
      </div>
    </form>
  )
}
