import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import {
  ArrowDownUp,
  CalendarDays,
  Filter,
  Search,
  Tag,
  Users,
} from 'lucide-react'
import { getBoardFilterOptions } from '../../api/boardFilters'
import { taskPriorities } from '../../api/tasks'
import { useResource } from '../../hooks/useResource'

const sortFields = [
  ['position', 'По умолчанию'],
  ['priority', 'Приоритет'],
  ['dueDate', 'Срок выполнения'],
  ['createdAt', 'Дата создания'],
  ['updatedAt', 'Дата изменения'],
  ['title', 'Название'],
]

export function BoardFilters({
  projectId,
  params,
  onChange,
  disabled,
}: {
  projectId: string
  params: URLSearchParams
  onChange: (params: URLSearchParams) => void
  disabled: boolean
}) {
  const loadOptions = useCallback(
    (signal: AbortSignal) => getBoardFilterOptions(projectId, signal),
    [projectId],
  )
  const { result, retry } = useResource(loadOptions)
  const [dateError, setDateError] = useState('')
  const [formVersion, setFormVersion] = useState(0)
  const formRef = useRef<HTMLFormElement>(null)
  const searchTimer = useRef<number | undefined>(undefined)
  const lastQuery = useRef(params.toString())
  const query = params.toString()

  useEffect(() => {
    if (query === lastQuery.current) return
    lastQuery.current = query
    window.clearTimeout(searchTimer.current)
    setDateError('')
    setFormVersion((current) => current + 1)
  }, [query])

  useEffect(() => {
    function dismissOutside(event: PointerEvent) {
      const menu = formRef.current?.querySelector('details[open]')
      if (
        menu &&
        event.target instanceof Node &&
        !menu.contains(event.target)
      ) {
        menu.removeAttribute('open')
      }
    }

    document.addEventListener('pointerdown', dismissOutside)
    return () => {
      document.removeEventListener('pointerdown', dismissOutside)
      window.clearTimeout(searchTimer.current)
    }
  }, [])
  const selectedAssignees = params.get('assigneeId')?.split(',') ?? []
  const selectedTags = params.getAll('tag')
  const options = result.status === 'ready' ? result.data : null
  const assignees = new Map([
    ...(options?.assignees.map(({ id, name }) => [id, name] as const) ?? []),
    ['unassigned', 'Без исполнителя'],
  ])
  for (const id of selectedAssignees) {
    if (!assignees.has(id)) assignees.set(id, id)
  }
  const tags = new Set([...(options?.tagNames ?? []), ...selectedTags])
  const dateActive = ['dueAfter', 'dueBefore', 'overdue'].some((key) =>
    params.has(key),
  )
  const optionsStatus =
    result.status === 'loading' ? (
      <p className="muted" role="status">
        Загружаем варианты…
      </p>
    ) : result.status === 'error' ? (
      <p className="error" role="alert">
        Не удалось загрузить варианты.{' '}
        <button type="button" className="secondary" onClick={retry}>
          Повторить
        </button>
      </p>
    ) : null

  function apply(formElement: HTMLFormElement) {
    window.clearTimeout(searchTimer.current)
    if (formElement.inert) return
    const form = new FormData(formElement)
    const next = new URLSearchParams()
    const search = String(form.get('search') ?? '').trim()
    const sortBy = String(form.get('sortBy'))
    const sortOrder = String(form.get('sortOrder'))
    const dueAfter = dateToQuery(form.get('dueAfter'))
    const dueBefore = dateToQuery(form.get('dueBefore'))

    if (dueAfter && dueBefore && dueAfter > dueBefore) {
      setDateError(
        'Начало периода должно быть раньше окончания или совпадать с ним.',
      )
      return
    }

    setDateError('')

    if (search) next.set('search', search)
    if (sortBy !== 'position') next.set('sortBy', sortBy)
    if (sortOrder !== 'ASC') next.set('sortOrder', sortOrder)
    for (const key of ['priority', 'assigneeId']) {
      const selected = form.getAll(key).map(String)
      if (selected.length) next.set(key, selected.join(','))
    }
    for (const tag of form.getAll('tag')) next.append('tag', String(tag))
    if (next.has('tag') && form.get('tagMode') === 'ALL')
      next.set('tagMode', 'ALL')
    if (dueAfter) next.set('dueAfter', dueAfter)
    if (dueBefore) next.set('dueBefore', dueBefore)
    if (form.has('overdue')) next.set('overdue', 'true')
    const nextQuery = next.toString()
    if (nextQuery !== lastQuery.current) {
      lastQuery.current = nextQuery
      onChange(next)
    }
  }

  function reset() {
    window.clearTimeout(searchTimer.current)
    setDateError('')
    if (!query) setFormVersion((current) => current + 1)
    if (query || lastQuery.current) onChange(new URLSearchParams())
    if (!query) lastQuery.current = ''
  }

  return (
    <form
      key={formVersion}
      ref={formRef}
      className="board-filters"
      aria-label="Фильтры доски"
      inert={disabled}
      onSubmit={(event) => {
        event.preventDefault()
        apply(event.currentTarget)
      }}
      onChange={(event) => {
        const form = event.currentTarget
        if (
          event.target instanceof HTMLInputElement &&
          event.target.name === 'search'
        ) {
          window.clearTimeout(searchTimer.current)
          searchTimer.current = window.setTimeout(() => apply(form), 300)
        } else {
          apply(form)
        }
      }}
    >
      <div className="board-filter-search">
        <input
          type="search"
          name="search"
          aria-label="Поиск по задачам"
          placeholder="Поиск по задачам"
          maxLength={100}
          defaultValue={params.get('search') ?? ''}
        />
        <button type="submit" aria-label="Найти задачи" disabled={disabled}>
          <Search size={16} aria-hidden="true" />
        </button>
      </div>
      <FilterMenu
        label="Исполнители"
        icon={<Users size={15} />}
        active={Boolean(selectedAssignees.length)}
      >
        <FilterChoices
          title="Исполнители"
          name="assigneeId"
          options={[...assignees]}
          selected={selectedAssignees}
        />
        {optionsStatus}
      </FilterMenu>
      <FilterMenu
        label="Приоритет"
        icon={<Filter size={15} />}
        active={params.has('priority')}
      >
        <FilterChoices
          title="Приоритеты"
          name="priority"
          options={Object.entries(taskPriorities)}
          selected={params.get('priority')?.split(',') ?? []}
        />
      </FilterMenu>
      <FilterMenu
        label="Теги"
        icon={<Tag size={15} />}
        active={Boolean(selectedTags.length)}
      >
        <FilterChoices
          title="Теги"
          name="tag"
          options={[...tags].map((tag) => [tag, tag])}
          selected={selectedTags}
        />
        {optionsStatus}
        <label>
          Совпадение тегов
          <select name="tagMode" defaultValue={params.get('tagMode') ?? 'ANY'}>
            <option value="ANY">Любой из выбранных</option>
            <option value="ALL">Все выбранные</option>
          </select>
        </label>
      </FilterMenu>
      <FilterMenu
        label="Даты"
        icon={<CalendarDays size={15} />}
        active={dateActive}
      >
        <label>
          Срок от (UTC)
          <input
            type="datetime-local"
            name="dueAfter"
            step="1"
            defaultValue={dateFromQuery(params.get('dueAfter'))}
          />
        </label>
        <label>
          Срок до (UTC)
          <input
            type="datetime-local"
            name="dueBefore"
            step="1"
            defaultValue={dateFromQuery(params.get('dueBefore'))}
          />
        </label>
        <label className="board-overdue">
          <input
            type="checkbox"
            name="overdue"
            defaultChecked={params.get('overdue') === 'true'}
          />
          Только просроченные
        </label>
      </FilterMenu>
      <div className="board-filter-actions">
        <FilterMenu
          label="Сортировка"
          icon={<ArrowDownUp size={15} />}
          active={params.has('sortBy') || params.has('sortOrder')}
        >
          <label>
            Сортировка
            <select
              name="sortBy"
              defaultValue={params.get('sortBy') ?? 'position'}
            >
              {sortFields.map(([value, label]) => (
                <option value={value} key={value}>
                  {label}
                </option>
              ))}
            </select>
          </label>
          <label>
            Направление
            <select
              name="sortOrder"
              defaultValue={params.get('sortOrder') ?? 'ASC'}
            >
              <option value="ASC">По возрастанию</option>
              <option value="DESC">По убыванию</option>
            </select>
          </label>
        </FilterMenu>
        <button type="button" className="board-filter-reset" onClick={reset}>
          Сбросить
        </button>
      </div>
      {dateError && (
        <p className="error board-filter-error" role="alert">
          {dateError}
        </p>
      )}
    </form>
  )
}

function FilterMenu({
  label,
  icon,
  active,
  children,
}: {
  label: string
  icon: ReactNode
  active: boolean
  children: ReactNode
}) {
  return (
    <details
      className="board-filter-menu"
      name="board-filters"
      onKeyDown={(event) => {
        if (event.key !== 'Escape' || !event.currentTarget.open) return
        event.stopPropagation()
        event.currentTarget.open = false
        event.currentTarget.querySelector('summary')?.focus()
      }}
    >
      <summary
        aria-label={active ? label + ', применяется' : label}
        data-active={active}
      >
        <span aria-hidden="true">{icon}</span>
        {label}
      </summary>
      <div className="board-filter-fields">{children}</div>
    </details>
  )
}

function FilterChoices({
  title,
  name,
  options,
  selected,
}: {
  title: string
  name: string
  options: [string, string][]
  selected: string[]
}) {
  return (
    <fieldset className="board-filter-choices">
      <legend>{title}</legend>
      <div>
        {options.length ? (
          options.map(([value, label]) => (
            <label key={value}>
              <input
                type="checkbox"
                name={name}
                value={value}
                defaultChecked={selected.includes(value)}
              />
              {label}
            </label>
          ))
        ) : (
          <p className="muted">Нет доступных значений</p>
        )}
      </div>
    </fieldset>
  )
}

function dateToQuery(value: FormDataEntryValue | null) {
  if (typeof value !== 'string' || !value) return null
  const date = new Date(value + 'Z')
  return Number.isNaN(date.getTime()) ? null : date.toISOString()
}

function dateFromQuery(value: string | null) {
  if (!value) return ''
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '' : date.toISOString().slice(0, 19)
}
