import { getCsrfToken } from './csrf'
import type { Board } from './projects'
import { ApiError, isRecord, requestJson } from './request'

export const actionLabels = {
  CREATE_ROLE: 'Создавать роли',
  INVITE_MEMBER: 'Приглашать участников',
  REMOVE_MEMBER: 'Исключать участников',
  CONFIGURE_WORKFLOW: 'Настраивать граф',
  MANAGE_PROJECT_PERMISSIONS: 'Управлять правами проекта',
  MANAGE_COLUMN_PERMISSIONS: 'Управлять правами колонок и переходов',
  MANAGE_COMMENT_PERMISSIONS: 'Управлять правами комментариев',
  MANAGE_TASK_PERMISSIONS: 'Управлять правами задач',
  MOVE_TASK: 'Переносить задачи',
  COMMENT_TASK: 'Комментировать задачи',
  CREATE_TASK: 'Создавать задачи',
  EDIT_TASK: 'Редактировать задачи',
  DELETE_TASK: 'Удалять задачи',
  ADD_TAG: 'Добавлять теги',
  VIEW_PROJECT_HISTORY: 'Просматривать историю проекта',
  VIEW_MEMBER_ACTIVITY: 'Просматривать активность участника',
}

export type PermissionAction = keyof typeof actionLabels

export const permissionGroups = {
  projectAndMembers: {
    label: 'Работа над проектом',
    manage: 'MANAGE_PROJECT_PERMISSIONS',
    actions: [
      'CREATE_ROLE',
      'INVITE_MEMBER',
      'REMOVE_MEMBER',
      'CONFIGURE_WORKFLOW',
      'MANAGE_PROJECT_PERMISSIONS',
      'MANAGE_COLUMN_PERMISSIONS',
      'MANAGE_COMMENT_PERMISSIONS',
      'MANAGE_TASK_PERMISSIONS',
    ],
  },
  workflow: {
    label: 'Колонки и переходы',
    manage: 'MANAGE_COLUMN_PERMISSIONS',
    actions: ['MOVE_TASK'],
  },
  commentsAndHistory: {
    label: 'Коммуникации',
    manage: 'MANAGE_COMMENT_PERMISSIONS',
    actions: ['COMMENT_TASK'],
  },
  tasks: {
    label: 'Работа над задачами',
    manage: 'MANAGE_TASK_PERMISSIONS',
    actions: ['CREATE_TASK', 'EDIT_TASK', 'DELETE_TASK', 'ADD_TAG'],
  },
  projectAccess: {
    label: 'История и активность',
    manage: 'MANAGE_PROJECT_PERMISSIONS',
    actions: ['VIEW_PROJECT_HISTORY', 'VIEW_MEMBER_ACTIVITY'],
  },
} as const satisfies Record<
  string,
  {
    label: string
    manage: PermissionAction
    actions: readonly PermissionAction[]
  }
>

export type PermissionGroup = keyof typeof permissionGroups
export type ScopeKind = 'PROJECT' | 'COLUMN' | 'TASK' | 'TRANSITION'
export type PermissionScope = { scopeType: ScopeKind; scopeId: string }
export type PermissionRule = PermissionScope & {
  action: PermissionAction
  userRestrictions: string[]
}

export type PermissionRole = {
  id: string
  name: string
  description?: string | null
  isSystem?: boolean
  hasAllPermissions: boolean
  permissions: Record<PermissionGroup, { rules: PermissionRule[] }>
}

export type PermissionMember = { id: string; name: string; roleId: string }
export type ProjectAccess = { role: PermissionRole; userId: string }

export function permissionRuleKey(rule: PermissionRule) {
  return JSON.stringify([rule.action, rule.scopeType, rule.scopeId])
}

const scopeKinds: readonly ScopeKind[] = [
  'PROJECT',
  'COLUMN',
  'TASK',
  'TRANSITION',
]
export const groupKeys = Object.keys(permissionGroups) as PermissionGroup[]

export function scopesFor(action: PermissionAction): readonly ScopeKind[] {
  switch (action) {
    case 'MOVE_TASK':
    case 'MANAGE_COLUMN_PERMISSIONS':
      return ['PROJECT', 'COLUMN', 'TRANSITION']
    case 'CREATE_TASK':
      return ['PROJECT', 'COLUMN']
    case 'EDIT_TASK':
    case 'DELETE_TASK':
    case 'ADD_TAG':
    case 'COMMENT_TASK':
      return ['PROJECT', 'COLUMN', 'TASK']
    default:
      return ['PROJECT']
  }
}

export function allows(
  access: ProjectAccess,
  action: PermissionAction,
  scopes: PermissionScope[],
) {
  return (
    access.role.hasAllPermissions ||
    groupKeys.some((key) =>
      access.role.permissions[key].rules.some(
        (rule) =>
          rule.action === action &&
          scopes.some(
            (scope) =>
              rule.scopeType === scope.scopeType &&
              rule.scopeId === scope.scopeId,
          ) &&
          (rule.userRestrictions.length === 0 ||
            rule.userRestrictions.includes(access.userId)),
      ),
    )
  )
}

export function canCreateTaskOnBoard(
  board: Board & { access?: ProjectAccess },
) {
  if (board.project.currentUserRole?.hasAllPermissions) return true
  if (!board.access) return false
  const scopes: PermissionScope[] = [
    { scopeType: 'PROJECT', scopeId: board.project.id },
  ]
  if (board.startColumnId) {
    scopes.push({ scopeType: 'COLUMN', scopeId: board.startColumnId })
  }
  return allows(board.access, 'CREATE_TASK', scopes)
}

export function canGrant(
  access: ProjectAccess,
  grant: PermissionRule,
  scopes: PermissionScope[],
) {
  return (
    access.role.hasAllPermissions ||
    groupKeys.some((key) =>
      access.role.permissions[key].rules.some(
        (rule) =>
          rule.action === grant.action &&
          !(rule.scopeType === 'COLUMN' && grant.scopeType === 'TASK') &&
          scopes.some(
            (scope) =>
              scope.scopeType === rule.scopeType &&
              scope.scopeId === rule.scopeId,
          ) &&
          (rule.userRestrictions.length === 0 ||
            (rule.userRestrictions.includes(access.userId) &&
              grant.userRestrictions.length > 0 &&
              grant.userRestrictions.every((id) =>
                rule.userRestrictions.includes(id),
              ))),
      ),
    )
  )
}

export function isPermissionRule(value: unknown): value is PermissionRule {
  return (
    isRecord(value) &&
    typeof value.action === 'string' &&
    Object.hasOwn(actionLabels, value.action) &&
    typeof value.scopeType === 'string' &&
    scopeKinds.some((kind) => kind === value.scopeType) &&
    typeof value.scopeId === 'string' &&
    Array.isArray(value.userRestrictions) &&
    value.userRestrictions.every((id) => typeof id === 'string')
  )
}

function isRole(value: unknown): value is PermissionRole {
  if (
    !isRecord(value) ||
    typeof value.id !== 'string' ||
    typeof value.name !== 'string' ||
    (value.description != null && typeof value.description !== 'string') ||
    (value.isSystem !== undefined && typeof value.isSystem !== 'boolean') ||
    typeof value.hasAllPermissions !== 'boolean' ||
    !isRecord(value.permissions)
  )
    return false
  const permissions = value.permissions
  return groupKeys.every((group) => {
    const block = permissions[group]
    return (
      isRecord(block) &&
      Array.isArray(block.rules) &&
      block.rules.every(isPermissionRule)
    )
  })
}

function projectApiPath(id: string) {
  return '/api/projects/' + encodeURIComponent(id)
}

export async function getPermissionRoles(id: string, signal: AbortSignal) {
  const data = await requestJson(projectApiPath(id) + '/roles', { signal })
  if (isRecord(data) && Array.isArray(data.items) && data.items.every(isRole))
    return data.items
  throw new ApiError('Не удалось прочитать права проекта.')
}

export async function getPermissionMembers(
  id: string,
  signal: AbortSignal,
): Promise<PermissionMember[]> {
  const data = await requestJson(projectApiPath(id) + '/members', { signal })
  if (!isRecord(data) || !Array.isArray(data.items))
    throw new ApiError('Не удалось прочитать участников проекта.')
  return data.items.map((item: unknown) => {
    if (
      !isRecord(item) ||
      !isRecord(item.user) ||
      !isRecord(item.role) ||
      typeof item.user.id !== 'string' ||
      typeof item.user.name !== 'string' ||
      typeof item.role.id !== 'string'
    )
      throw new ApiError('Не удалось прочитать участников проекта.')
    return { id: item.user.id, name: item.user.name, roleId: item.role.id }
  })
}

export async function savePermissionGroup(
  projectId: string,
  roleId: string,
  group: PermissionGroup,
  rules: PermissionRule[],
  signal: AbortSignal,
) {
  const token = await getCsrfToken(signal)
  const data = await requestJson(
    projectApiPath(projectId) + '/roles/' + encodeURIComponent(roleId),
    {
      method: 'PATCH',
      signal,
      headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': token },
      body: JSON.stringify({ permissions: { [group]: { rules } } }),
    },
  )
  if (isRole(data)) return data
  throw new ApiError('Не удалось подтвердить сохранение правил.')
}

export async function createPermissionRole(
  projectId: string,
  name: string,
  description: string,
  signal: AbortSignal,
) {
  const token = await getCsrfToken(signal)
  const data = await requestJson(
    projectApiPath(projectId) + '/roles',
    {
      method: 'POST',
      signal,
      headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': token },
      body: JSON.stringify({ name, description }),
    },
    201,
  )
  if (isRole(data)) return data
  throw new ApiError(
    'Не удалось подтвердить создание роли. Проверьте список ролей.',
  )
}
export async function updateProjectSettings(
  projectId: string,
  changes: { name?: string; description?: string | null },
  signal: AbortSignal,
) {
  const token = await getCsrfToken(signal)
  await requestJson(projectApiPath(projectId), {
    method: 'PATCH',
    signal,
    headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': token },
    body: JSON.stringify(changes),
  })
}

export async function deletePermissionRole(
  projectId: string,
  roleId: string,
  signal: AbortSignal,
) {
  const token = await getCsrfToken(signal)
  await requestJson(
    projectApiPath(projectId) + '/roles/' + encodeURIComponent(roleId),
    {
      method: 'DELETE',
      signal,
      headers: { 'X-CSRF-Token': token },
    },
    204,
  )
}

export function canDeletePermissionRole(
  board: Board,
  access: ProjectAccess,
  target: PermissionRole,
) {
  if (target.isSystem || target.hasAllPermissions) return false
  const projectScope: PermissionScope = {
    scopeType: 'PROJECT',
    scopeId: board.project.id,
  }
  if (!allows(access, 'CREATE_ROLE', [projectScope])) return false
  return groupKeys.every((group) =>
    target.permissions[group].rules.every((rule) => {
      const manager = permissionGroups[group].manage
      if (manager !== 'MANAGE_COLUMN_PERMISSIONS')
        return allows(access, manager, [projectScope])
      const edge =
        rule.scopeType === 'TRANSITION'
          ? board.transitions.find(({ id }) => id === rule.scopeId)
          : undefined
      return allows(access, manager, [
        projectScope,
        rule,
        ...(edge
          ? [{ scopeType: 'COLUMN' as const, scopeId: edge.sourceId }]
          : []),
      ])
    }),
  )
}
