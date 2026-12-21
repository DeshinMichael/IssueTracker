import { Check, X } from 'lucide-react'
import { useEffect, useId, useRef, useState } from 'react'
import type { Assignee } from '../../api/tasks'

export function TaskAssigneePicker({
  assignees,
  selected,
  onToggle,
  disabled,
}: {
  assignees: Assignee[]
  selected: ReadonlySet<string>
  onToggle: (id: string) => void
  disabled: boolean
}) {
  const id = useId()
  const listId = id + '-options'
  const root = useRef<HTMLDivElement>(null)
  const chips = useRef<HTMLDivElement>(null)
  const input = useRef<HTMLInputElement>(null)
  const [open, setOpen] = useState(false)
  const [query, setQuery] = useState('')
  const [activeId, setActiveId] = useState<string>()
  const search = query.trim().toLocaleLowerCase('ru-RU')
  const matches = assignees.filter(({ name }) =>
    name.toLocaleLowerCase('ru-RU').includes(search),
  )
  const visible = open && !disabled
  const activeIndex = matches.findIndex(({ id }) => id === activeId)
  const optionId = (assigneeId: string) => listId + '-' + assigneeId
  const activeOption =
    visible && activeIndex >= 0 ? optionId(matches[activeIndex].id) : undefined

  useEffect(() => {
    if (!visible) return
    function dismiss(event: PointerEvent) {
      if (
        event.target instanceof Node &&
        !root.current?.contains(event.target)
      ) {
        setOpen(false)
      }
    }

    document.addEventListener('pointerdown', dismiss)
    return () => document.removeEventListener('pointerdown', dismiss)
  }, [visible])

  useEffect(() => {
    if (activeOption)
      document
        .getElementById(activeOption)
        ?.scrollIntoView({ block: 'nearest' })
  }, [activeOption])

  useEffect(() => {
    if (chips.current && input.current === document.activeElement) {
      chips.current.scrollLeft = chips.current.scrollWidth
    }
  }, [selected])

  const selectedAssignees = assignees.filter(({ id }) => selected.has(id))

  function choose(id: string) {
    onToggle(id)
    input.current?.focus()
  }

  return (
    <div
      className="task-assignee-picker"
      ref={root}
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget)) setOpen(false)
      }}
    >
      <label htmlFor={id}>Исполнители</label>
      <div className="task-assignee-field">
        {selectedAssignees.length > 0 && (
          <div className="task-assignee-chips" ref={chips}>
            {selectedAssignees.map(({ id, name }) => (
              <span key={id} className="task-assignee-chip">
                <span title={name}>{name}</span>
                <button
                  type="button"
                  aria-label={`Убрать: ${name}`}
                  disabled={disabled}
                  onClick={() => {
                    onToggle(id)
                    input.current?.focus()
                  }}
                >
                  <X size={14} aria-hidden="true" />
                </button>
              </span>
            ))}
          </div>
        )}
        <input
          ref={input}
          id={id}
          type="text"
          role="combobox"
          aria-autocomplete="list"
          aria-expanded={visible}
          aria-controls={visible ? listId : undefined}
          aria-activedescendant={activeOption}
          autoComplete="off"
          placeholder="Найти по имени"
          value={query}
          disabled={disabled}
          onClick={() => setOpen(true)}
          onFocus={() => setOpen(true)}
          onChange={(event) => {
            setQuery(event.target.value)
            setActiveId(undefined)
            setOpen(true)
          }}
          onKeyDown={(event) => {
            if (event.key === 'Escape' && visible) {
              event.preventDefault()
              setOpen(false)
              setActiveId(undefined)
            } else if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
              event.preventDefault()
              setOpen(true)
              if (!matches.length) return
              const next =
                event.key === 'ArrowDown'
                  ? (activeIndex + 1) % matches.length
                  : activeIndex > 0
                    ? activeIndex - 1
                    : matches.length - 1
              setActiveId(matches[next].id)
            } else if (event.key === 'Enter' && visible) {
              event.preventDefault()
              const match = matches[activeIndex >= 0 ? activeIndex : 0]
              if (match) choose(match.id)
            }
          }}
        />
      </div>
      {visible && (
        <div className="task-assignee-dropdown">
          <ul
            id={listId}
            role="listbox"
            aria-label="Участники проекта"
            aria-multiselectable="true"
          >
            {matches.map(({ id, name }) => (
              <li
                key={id}
                id={optionId(id)}
                role="option"
                aria-selected={selected.has(id)}
                data-active={id === activeId}
                onMouseDown={(event) => event.preventDefault()}
                onClick={() => choose(id)}
              >
                <span>{name}</span>
                {selected.has(id) && <Check size={16} aria-hidden="true" />}
              </li>
            ))}
          </ul>
          {!matches.length && (
            <p className="muted" role="status">
              Исполнители не найдены.
            </p>
          )}
        </div>
      )}
    </div>
  )
}
