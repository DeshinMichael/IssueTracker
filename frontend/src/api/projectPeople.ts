import { getCsrfToken } from './csrf'
import { ApiError, isRecord, requestJson } from './request'

interface Named {
  id: string
  name: string
}

export interface ProjectRole extends Named {
  description: string | null
  hasAllPermissions: boolean
  permissions: Record<string, unknown>
}

export interface ProjectMember {
  user: Named & { email: string }
  role: Named & { hasAllPermissions: boolean }
}

export function peoplePath(projectId: string) {
  return '/api/projects/' + encodeURIComponent(projectId)
}

function isNamed(value: unknown): value is Named {
  return (
    isRecord(value) &&
    typeof value.id === 'string' &&
    typeof value.name === 'string'
  )
}

function hasPermissionsFlag(
  value: unknown,
): value is Named & { hasAllPermissions: boolean } {
  return (
    isNamed(value) &&
    isRecord(value) &&
    typeof value.hasAllPermissions === 'boolean'
  )
}

function isRole(value: unknown): value is ProjectRole {
  return (
    hasPermissionsFlag(value) &&
    isRecord(value) &&
    (value.description === null || typeof value.description === 'string') &&
    isRecord(value.permissions)
  )
}

function isMember(value: unknown): value is ProjectMember {
  return (
    isRecord(value) &&
    isNamed(value.user) &&
    isRecord(value.user) &&
    typeof value.user.email === 'string' &&
    hasPermissionsFlag(value.role)
  )
}

export function readPeopleList<T>(
  data: unknown,
  validate: (item: unknown) => item is T,
  message: string,
): T[] {
  if (isRecord(data) && Array.isArray(data.items) && data.items.every(validate))
    return data.items
  throw new ApiError(message)
}

export async function getProjectMembers(
  projectId: string,
  signal: AbortSignal,
) {
  return readPeopleList(
    await requestJson(peoplePath(projectId) + '/members', { signal }),
    isMember,
    'Не удалось прочитать состав проекта.',
  )
}

export async function getProjectRoles(projectId: string, signal: AbortSignal) {
  return readPeopleList(
    await requestJson(peoplePath(projectId) + '/roles', { signal }),
    isRole,
    'Не удалось прочитать роли проекта.',
  )
}

export async function updatePeople(
  path: string,
  method: 'POST' | 'PATCH' | 'DELETE',
  body: object | undefined,
  signal: AbortSignal,
  status = 200,
) {
  const token = await getCsrfToken(signal)
  return requestJson(
    path,
    {
      method,
      signal,
      headers: body
        ? { 'X-CSRF-Token': token, 'Content-Type': 'application/json' }
        : { 'X-CSRF-Token': token },
      body: body && JSON.stringify(body),
    },
    status,
  )
}

export function canManagePeople(
  roles: ProjectRole[],
  members: ProjectMember[],
  projectId: string,
  userId: string,
  action: 'CREATE_ROLE' | 'MANAGE_PROJECT_PERMISSIONS' | 'INVITE_MEMBER',
) {
  const membership = members.find(({ user }) => user.id === userId)
  if (membership?.role.hasAllPermissions) return true
  const block = roles.find(({ id }) => id === membership?.role.id)?.permissions
    .projectAndMembers
  return (
    isRecord(block) &&
    Array.isArray(block.rules) &&
    block.rules.some(
      (rule) =>
        isRecord(rule) &&
        rule.action === action &&
        rule.scopeType === 'PROJECT' &&
        rule.scopeId === projectId &&
        Array.isArray(rule.userRestrictions) &&
        (rule.userRestrictions.length === 0 ||
          rule.userRestrictions.includes(userId)),
    )
  )
}
