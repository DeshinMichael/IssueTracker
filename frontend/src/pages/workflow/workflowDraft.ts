import type {
  Workflow,
  WorkflowEdge,
  WorkflowOperation,
  WorkflowRole,
} from '../../api/workflow'
import { isRecord } from '../../api/request'
import type { WorkflowColors } from './workflowColors'

export type WorkflowDraft = Workflow & {
  colors: WorkflowColors
  moveOnDelete: Record<string, string>
  massReturns: { sourceId: string; allowedRoleIds?: string[] }[]
}

type Scope = readonly [kind: 'PROJECT' | 'COLUMN' | 'TRANSITION', id: string]

export function canChangeWorkflow(
  role: WorkflowRole,
  userId: string,
  action: 'CONFIGURE_WORKFLOW' | 'MANAGE_COLUMN_PERMISSIONS',
  scopes: Scope[],
) {
  const block = role.permissions.projectAndMembers
  return (
    role.hasAllPermissions ||
    (isRecord(block) &&
      Array.isArray(block.rules) &&
      block.rules.some(
        (rule) =>
          isRecord(rule) &&
          rule.action === action &&
          scopes.some(
            ([kind, id]) => rule.scopeType === kind && rule.scopeId === id,
          ) &&
          Array.isArray(rule.userRestrictions) &&
          (rule.userRestrictions.length === 0 ||
            rule.userRestrictions.includes(userId)),
      ))
  )
}

export function workflowDraft(
  workflow: Workflow,
  colors: WorkflowColors = {},
): WorkflowDraft {
  return { ...workflow, colors, moveOnDelete: {}, massReturns: [] }
}

export function localId() {
  return 'new-' + crypto.randomUUID()
}

export function isLocal(id: string) {
  return id.startsWith('new-')
}

export function inheritedRoleIds(
  roles: WorkflowRole[],
  projectId: string,
  sourceId: string,
) {
  return roles
    .filter((role) => {
      const block = role.permissions.workflow
      return (
        !role.hasAllPermissions &&
        isRecord(block) &&
        Array.isArray(block.rules) &&
        block.rules.some(
          (rule) =>
            isRecord(rule) &&
            rule.action === 'MOVE_TASK' &&
            ((rule.scopeType === 'PROJECT' && rule.scopeId === projectId) ||
              (rule.scopeType === 'COLUMN' && rule.scopeId === sourceId)),
        )
      )
    })
    .map(({ id }) => id)
}

export function predecessors(sourceId: string, edges: WorkflowEdge[]) {
  const incoming = new Map<string, string[]>()
  for (const { kind, sourceId, targetId } of edges) {
    if (kind !== 'FORWARD') continue
    const sources = incoming.get(targetId) ?? []
    sources.push(sourceId)
    incoming.set(targetId, sources)
  }
  const visited = new Set([sourceId])
  const queue = [sourceId]
  for (const target of queue) {
    for (const source of incoming.get(target) ?? []) {
      if (visited.has(source)) continue
      visited.add(source)
      queue.push(source)
    }
  }
  return queue.slice(1)
}

export function analyzeWorkflowDraft(draft: WorkflowDraft) {
  let edges = draft.transitions
  const emptyMassReturns: string[] = []
  const massReturnEdges = new Set<string>()
  for (const { sourceId, allowedRoleIds } of draft.massReturns) {
    const targets = predecessors(sourceId, edges)
    if (targets.length === 0) {
      emptyMassReturns.push(sourceId)
      continue
    }
    const affected = edges.filter(
      (edge) => edge.sourceId === sourceId && targets.includes(edge.targetId),
    )
    edges = [
      ...edges.filter((edge) => !affected.includes(edge)),
      ...targets.map((targetId): WorkflowEdge => {
        const existing = affected.find((edge) => edge.targetId === targetId)
        const id = existing?.id ?? `mass-${sourceId}-${targetId}`
        massReturnEdges.add(id)
        return {
          id,
          sourceId,
          targetId,
          kind: 'BACKWARD',
          allowedRoleIds: allowedRoleIds ?? existing?.allowedRoleIds,
        }
      }),
    ]
  }
  const predecessorsBySource = new Map<string, Set<string>>()
  const invalidReturns = edges.filter(({ sourceId, targetId, kind }) => {
    if (kind !== 'BACKWARD') return false
    let parents = predecessorsBySource.get(sourceId)
    if (!parents) {
      parents = new Set(predecessors(sourceId, edges))
      predecessorsBySource.set(sourceId, parents)
    }
    return !parents.has(targetId)
  })
  return { edges, invalidReturns, emptyMassReturns, massReturnEdges }
}

function columnReference(field: string, id: string) {
  return isLocal(id) ? { [field + 'Ref']: id } : { [field + 'Id']: id }
}

export function columnNameKey(name: string) {
  return name.trim().toLowerCase()
}

function freeReusedColumnNames(
  saved: Workflow,
  draft: WorkflowDraft,
): WorkflowOperation[] {
  const owners = new Map(
    draft.columns.map(({ id, name }) => [columnNameKey(name), id]),
  )
  const occupied = new Set([
    ...owners.keys(),
    ...saved.columns.map(({ name }) => columnNameKey(name)),
  ])
  let suffix = 0

  // The API checks names after each operation, but commits the batch atomically.
  return saved.columns.flatMap(({ id, name }) => {
    const newOwner = owners.get(columnNameKey(name))
    if (!newOwner || newOwner === id) return []
    let placeholder = ''
    do {
      placeholder = `__workflow_${++suffix}__`
    } while (occupied.has(placeholder))
    occupied.add(placeholder)
    return [
      { type: 'UPDATE_COLUMN', data: { columnId: id, name: placeholder } },
    ]
  })
}

function sameRoles(left: string[] | undefined, right: string[] | undefined) {
  return (
    JSON.stringify(left?.slice().sort()) ===
    JSON.stringify(right?.slice().sort())
  )
}

function newEdge(edge: WorkflowEdge): WorkflowOperation {
  return {
    type: 'CREATE_TRANSITION',
    data: {
      ...columnReference('source', edge.sourceId),
      ...columnReference('target', edge.targetId),
      kind: edge.kind,
      allowedRoleIds: edge.allowedRoleIds,
    },
  }
}

export function workflowOperations(
  saved: Workflow,
  draft: WorkflowDraft,
): WorkflowOperation[] {
  const operations = freeReusedColumnNames(saved, draft)
  const previousColumns = new Map(
    saved.columns.map((column) => [column.id, column]),
  )
  const positions = saved.columns.map(({ id }) => id)
  for (const column of draft.columns) {
    if (previousColumns.has(column.id)) continue
    operations.push({
      type: 'CREATE_COLUMN',
      ref: column.id,
      data: { name: column.name },
    })
    positions.push(column.id)
  }

  for (const [position, column] of draft.columns.entries()) {
    const previousPosition = positions.indexOf(column.id)
    const data: Record<string, unknown> = columnReference('column', column.id)
    const previous = previousColumns.get(column.id)
    if (previous && previous.name !== column.name) data.name = column.name
    if (previousPosition !== position) {
      data.position = position
      positions.splice(previousPosition, 1)
      positions.splice(position, 0, column.id)
    }
    if (Object.keys(data).length > 1)
      operations.push({ type: 'UPDATE_COLUMN', data })
  }

  if (saved.startColumnId !== draft.startColumnId)
    operations.push({
      type: 'SET_START_COLUMN',
      data: columnReference('startColumn', draft.startColumnId),
    })

  const columns = new Set(draft.columns.map(({ id }) => id))
  const nextEdges = new Map(draft.transitions.map((edge) => [edge.id, edge]))
  const savedEdges = new Map(saved.transitions.map((edge) => [edge.id, edge]))
  for (const edge of saved.transitions) {
    if (
      !nextEdges.has(edge.id) &&
      columns.has(edge.sourceId) &&
      columns.has(edge.targetId)
    )
      operations.push({
        type: 'DELETE_TRANSITION',
        data: { transitionId: edge.id },
      })
  }

  for (const edge of draft.transitions) {
    const before = savedEdges.get(edge.id)
    if (!before) {
      operations.push(newEdge(edge))
      continue
    }
    const data: Record<string, unknown> = { transitionId: edge.id }
    if (before.kind !== edge.kind) data.kind = edge.kind
    if (!sameRoles(before.allowedRoleIds, edge.allowedRoleIds))
      data.allowedRoleIds = edge.allowedRoleIds
    if (Object.keys(data).length > 1)
      operations.push({ type: 'UPDATE_TRANSITION', data })
  }

  for (const { id } of saved.columns) {
    if (columns.has(id)) continue
    const targetColumnId = draft.moveOnDelete[id]
    const data: Record<string, unknown> = { columnId: id }
    if (targetColumnId) {
      if (isLocal(targetColumnId)) data.targetRef = targetColumnId
      else data.targetColumnId = targetColumnId
    }
    operations.push({ type: 'DELETE_COLUMN', data })
  }

  for (const { sourceId, allowedRoleIds } of draft.massReturns) {
    operations.push({
      type: 'CONFIGURE_RETURN',
      data: { ...columnReference('source', sourceId), allowedRoleIds },
    })
  }
  return operations
}
