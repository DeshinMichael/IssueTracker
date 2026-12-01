import { isRecord } from './request'

export const taskPriorities = {
  LOW: 'Низкий',
  NORMAL: 'Обычный',
  HIGH: 'Высокий',
  CRITICAL: 'Критический',
}

export type TaskPriority = keyof typeof taskPriorities

export interface Assignee {
  id: string
  name: string
}

export interface TaskCardData {
  id: string
  title: string
  columnId: string
  position: number
  priority: TaskPriority
  assignees: Assignee[]
  tags: string[]
  dueDate: string | null
  createdAt: string
}

function isAssignee(value: unknown): value is Assignee {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.name === 'string'
  )
}

export function isTaskPriority(value: unknown): value is TaskPriority {
  return typeof value === 'string' && Object.hasOwn(taskPriorities, value)
}

export function isTaskCard(value: unknown): value is TaskCardData {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.title === 'string' &&
    typeof value.columnId === 'string' &&
    typeof value.position === 'number' &&
    isTaskPriority(value.priority) &&
    Array.isArray(value.assignees) &&
    value.assignees.every(isAssignee) &&
    Array.isArray(value.tags) &&
    value.tags.every((tag) => typeof tag === 'string') &&
    (value.dueDate === null || typeof value.dueDate === 'string') &&
    typeof value.createdAt === 'string'
  )
}
