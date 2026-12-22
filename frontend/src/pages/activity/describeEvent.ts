import type { ActivityEvent } from '../../api/history'
import { isRecord } from '../../api/request'
import { isTaskPriority, taskPriorities } from '../../api/tasks'

export const eventLabels: Record<string, string> = {
  PROJECT_CREATED: 'Создан проект',
  PROJECT_UPDATED: 'Изменён проект',
  TASK_CREATED: 'Создана задача',
  TASK_UPDATED: 'Изменена задача',
  TASK_MOVED: 'Перемещена задача',
  TASK_DELETED: 'Удалена задача',
  COMMENT_ADDED: 'Добавлен комментарий',
  COMMENT_UPDATED: 'Изменён комментарий',
  COMMENT_DELETED: 'Удалён комментарий',
  WORKFLOW_UPDATED: 'Изменён граф переходов',
  MEMBER_JOINED: 'Добавлен участник',
  MEMBER_ROLE_CHANGED: 'Изменена роль участника',
  MEMBER_REMOVED: 'Удалён участник',
  ROLE_CREATED: 'Создана роль',
  ROLE_UPDATED: 'Изменена роль',
  ROLE_DELETED: 'Удалена роль',
}

const fieldLabels: Record<string, string> = {
  title: 'Название',
  name: 'Название',
  description: 'Описание',
  columnId: 'Статус',
  priority: 'Приоритет',
  dueDate: 'Срок',
  assignees: 'Исполнители',
  tags: 'Теги',
  text: 'Текст',
  roleName: 'Роль',
  permissions: 'Права роли',
  position: 'Позиция в колонке',
  startColumnId: 'Стартовая колонка',
  columns: 'Колонки',
  transitions: 'Переходы',
  transitionRestrictions: 'Ограничения переходов',
}

const summaryFields = new Set([
  'permissions',
  'position',
  'startColumnId',
  'columns',
  'transitions',
  'transitionRestrictions',
])

function displayValue(field: string, value: unknown): string {
  if (value === undefined || value === null || value === '') return '—'
  if (Array.isArray(value))
    return value.map((entry) => displayValue(field, entry)).join(', ') || '—'
  if (isRecord(value)) return typeof value.name === 'string' ? value.name : '—'
  if (field === 'priority' && isTaskPriority(value))
    return taskPriorities[value]
  if (
    field === 'dueDate' &&
    typeof value === 'string' &&
    Number.isFinite(Date.parse(value))
  )
    return fullDate.format(new Date(value))
  return String(value)
}

export function describeEvent(event: ActivityEvent) {
  const label = Object.hasOwn(eventLabels, event.eventType)
    ? eventLabels[event.eventType]
    : 'Изменение в проекте'
  const details = event.changes.flatMap(({ field, oldValue, newValue }) => {
    if (!Object.hasOwn(fieldLabels, field)) return []
    const name = fieldLabels[field]
    if (summaryFields.has(field)) return [name]
    const before = displayValue(field, oldValue)
    const after = displayValue(field, newValue)
    if (field === 'columnId' && event.eventType === 'TASK_MOVED')
      return [before + ' → ' + after]
    if (before === after) return [name + ' · ' + after]
    if (before === '—' || after === '—')
      return [name + ' · ' + (before === '—' ? after : before + ' → ' + after)]
    return [name + ' · ' + before + ' → ' + after]
  })

  return { label, details }
}

const dayFormat = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'medium' })
const timeFormat = new Intl.DateTimeFormat('ru-RU', { timeStyle: 'short' })
const fullDate = new Intl.DateTimeFormat('ru-RU', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

export function eventTime(timestamp: string, now: Date) {
  const date = new Date(timestamp)
  const day = dayFormat.format(date)
  const yesterday = new Date(
    now.getFullYear(),
    now.getMonth(),
    now.getDate() - 1,
  )
  const heading =
    day === dayFormat.format(now)
      ? 'Сегодня'
      : day === dayFormat.format(yesterday)
        ? 'Вчера'
        : day
  const time = timeFormat.format(date)
  return { heading, time, full: heading + ', ' + time }
}

export function initials(name: string) {
  return name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((word) => Array.from(word)[0] ?? '')
    .join('')
    .toLocaleUpperCase('ru-RU')
}
