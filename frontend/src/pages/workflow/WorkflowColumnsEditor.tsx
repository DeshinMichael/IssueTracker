import { useState } from 'react'
import type { Column } from '../../api/projects'
import { taskCountLabel } from './WorkflowGraph'
import { columnColors, defaultColumnColor } from './workflowColors'
import { columnNameKey, localId, type WorkflowDraft } from './workflowDraft'

export function WorkflowColumnsEditor({
  mode,
  column,
  draft,
  count,
  canConfigure,
  admin,
  disabled,
  change,
  close,
}: {
  mode: 'add' | 'column' | 'start'
  column?: Column
  draft: WorkflowDraft
  count: number
  canConfigure: boolean
  admin: boolean
  disabled: boolean
  change: (draft: WorkflowDraft, selectedId?: string) => void
  close: () => void
}) {
  const [name, setName] = useState(column?.name ?? '')
  const [position, setPosition] = useState(
    column ? draft.columns.indexOf(column) : draft.columns.length,
  )
  const [color, setColor] = useState(
    column ? draft.colors[column.id] : undefined,
  )
  const [startColumnId, setStartColumn] = useState(draft.startColumnId)
  const [target, setTarget] = useState('')
  const editable = canConfigure && !disabled
  const adding = mode === 'add'
  const start = mode === 'start'
  const nameTaken = draft.columns.some(
    (item) =>
      item.id !== column?.id &&
      columnNameKey(item.name) === columnNameKey(name),
  )
  const canRemove =
    column &&
    column.id !== draft.startColumnId &&
    !Object.values(draft.moveOnDelete).includes(column.id)
  const selectedColor =
    color ?? (column ? defaultColumnColor(position) : columnColors[0][0])

  function apply() {
    if (!editable) return
    if (start) {
      change({ ...draft, startColumnId }, startColumnId)
      return
    }
    if (!name.trim() || nameTaken) return
    const id = column?.id ?? localId()
    const columns = draft.columns.filter((item) => item.id !== id)
    columns.splice(position, 0, {
      id,
      name: name.trim(),
      position,
    })
    change(
      {
        ...draft,
        columns,
        colors:
          adding || color
            ? { ...draft.colors, [id]: selectedColor }
            : draft.colors,
      },
      id,
    )
  }

  function remove() {
    if (!canRemove || !editable || (count > 0 && (!admin || !target))) return
    const id = column.id
    change({
      ...draft,
      columns: draft.columns.filter((item) => item.id !== id),
      transitions: draft.transitions.filter(
        (edge) => edge.sourceId !== id && edge.targetId !== id,
      ),
      massReturns: draft.massReturns.filter((item) => item.sourceId !== id),
      moveOnDelete:
        count > 0
          ? { ...draft.moveOnDelete, [id]: target }
          : draft.moveOnDelete,
    })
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
          {start
            ? 'Стартовая колонка'
            : adding
              ? 'Добавление колонки'
              : 'Настройки колонки'}
        </h2>
        <p className="muted">
          {start
            ? 'В эту колонку будут попадать новые задачи.'
            : adding
              ? 'Новая колонка станет отдельным этапом жизненного цикла задач.'
              : taskCountLabel(count)}
        </p>
      </header>
      {start ? (
        <label className="workflow-field">
          Стартовая колонка
          <select
            value={startColumnId}
            disabled={!editable}
            onChange={(event) => setStartColumn(event.target.value)}
          >
            {draft.columns.map(({ id, name }) => (
              <option key={id} value={id}>
                {name}
              </option>
            ))}
          </select>
        </label>
      ) : (
        <>
          <label className="workflow-field">
            Название колонки
            <input
              value={name}
              onChange={(event) => setName(event.target.value)}
              maxLength={60}
              required
              readOnly={!editable}
              placeholder="Входящие"
              autoFocus={adding}
              aria-invalid={nameTaken}
            />
          </label>
          {nameTaken && (
            <p className="error" role="alert">
              Колонка с таким названием уже есть.
            </p>
          )}
          <fieldset className="workflow-options" disabled={!editable}>
            <legend>Цвет колонки</legend>
            <p className="muted">Цвет сохраняется в этом браузере.</p>
            <div className="workflow-colors">
              {columnColors.map(([value, label]) => (
                <label
                  key={value}
                  title={label}
                  style={{ backgroundColor: value }}
                >
                  <input
                    type="radio"
                    name="color"
                    checked={selectedColor === value}
                    onChange={() => setColor(value)}
                    aria-label={label}
                  />
                </label>
              ))}
            </div>
          </fieldset>
          {adding && (
            <p className="muted">
              Для новой колонки переходы добавляются отдельно.
            </p>
          )}
          {column && canConfigure && (
            <details className="workflow-column-options">
              <summary>Порядок и удаление</summary>
              <label className="workflow-field">
                Позиция на доске
                <select
                  value={position}
                  disabled={!editable}
                  onChange={(event) => setPosition(Number(event.target.value))}
                >
                  {draft.columns.map((item, index) => (
                    <option key={item.id} value={index}>
                      {index + 1}
                    </option>
                  ))}
                </select>
              </label>
              {canRemove && count > 0 && admin && (
                <label className="workflow-field">
                  Куда перенести задачи при удалении
                  <select
                    value={target}
                    disabled={!editable}
                    onChange={(event) => setTarget(event.target.value)}
                  >
                    <option value="">Выберите колонку</option>
                    {draft.columns
                      .filter(({ id }) => id !== column.id)
                      .map(({ id, name }) => (
                        <option key={id} value={id}>
                          {name}
                        </option>
                      ))}
                  </select>
                </label>
              )}
              {canRemove && count > 0 && !admin && (
                <p className="muted">
                  Перенос задач при удалении доступен администратору.
                </p>
              )}
              <button
                type="button"
                className="secondary workflow-danger"
                disabled={
                  !editable || !canRemove || (count > 0 && (!admin || !target))
                }
                onClick={remove}
              >
                Удалить колонку
              </button>
            </details>
          )}
        </>
      )}
      <div className="workflow-actions workflow-panel-actions">
        {canConfigure && (
          <button
            className="primary"
            type="submit"
            disabled={!editable || (!start && (!name.trim() || nameTaken))}
          >
            {adding ? 'Добавить колонку' : 'Применить'}
          </button>
        )}
        <button
          type="button"
          className="workflow-text-button"
          disabled={disabled}
          onClick={close}
        >
          {canConfigure ? 'Отмена' : 'Закрыть'}
        </button>
      </div>
    </form>
  )
}
