import { getCsrfToken } from './csrf'
import type { Column } from './projects'
import { ApiError, isRecord, requestJson } from './request'

export type TransitionKind = 'FORWARD' | 'BACKWARD'

export type WorkflowEdge = {
  id: string
  sourceId: string
  targetId: string
  kind: TransitionKind
  allowedRoleIds?: string[]
}

export type Workflow = {
  id: string
  startColumnId: string
  columns: Column[]
  transitions: WorkflowEdge[]
}

export type WorkflowRole = {
  id: string
  name: string
  hasAllPermissions: boolean
  permissions: Record<string, unknown>
}

export type WorkflowOperation = {
  type:
    | 'CREATE_COLUMN'
    | 'UPDATE_COLUMN'
    | 'DELETE_COLUMN'
    | 'SET_START_COLUMN'
    | 'CREATE_TRANSITION'
    | 'UPDATE_TRANSITION'
    | 'DELETE_TRANSITION'
    | 'CONFIGURE_RETURN'
  ref?: string
  data: Record<string, unknown>
}

function isColumn(value: unknown): value is Column {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.name === 'string' &&
    typeof value.position === 'number'
  )
}

function isEdge(value: unknown): value is WorkflowEdge {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.sourceId === 'string' &&
    typeof value.targetId === 'string' &&
    (value.kind === 'FORWARD' || value.kind === 'BACKWARD') &&
    Array.isArray(value.allowedRoleIds) &&
    value.allowedRoleIds.every((id) => typeof id === 'string')
  )
}

function isRole(value: unknown): value is WorkflowRole {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.name === 'string' &&
    typeof value.hasAllPermissions === 'boolean' &&
    isRecord(value.permissions)
  )
}

function readWorkflow(data: unknown): Workflow {
  if (
    isRecord(data) &&
    typeof data.id === 'string' &&
    typeof data.startColumnId === 'string' &&
    Array.isArray(data.columns) &&
    data.columns.every(isColumn) &&
    Array.isArray(data.transitions) &&
    data.transitions.every(isEdge)
  ) {
    return {
      id: data.id,
      startColumnId: data.startColumnId,
      columns: data.columns.slice().sort((a, b) => a.position - b.position),
      transitions: data.transitions,
    }
  }
  throw new ApiError('Не удалось прочитать граф переходов.')
}

function projectApiPath(id: string) {
  return '/api/projects/' + encodeURIComponent(id)
}

export async function getWorkflow(id: string, signal: AbortSignal) {
  return readWorkflow(
    await requestJson(projectApiPath(id) + '/workflow', { signal }),
  )
}

export async function getWorkflowRoles(id: string, signal: AbortSignal) {
  const data = await requestJson(projectApiPath(id) + '/roles', { signal })
  if (isRecord(data) && Array.isArray(data.items) && data.items.every(isRole))
    return data.items
  throw new ApiError('Не удалось прочитать роли проекта.')
}

export async function saveWorkflow(
  projectId: string,
  operations: WorkflowOperation[],
  signal: AbortSignal,
) {
  const token = await getCsrfToken(signal)
  return readWorkflow(
    await requestJson(projectApiPath(projectId) + '/workflow/batch', {
      method: 'POST',
      signal,
      headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': token },
      body: JSON.stringify({ operations }),
    }),
  )
}
