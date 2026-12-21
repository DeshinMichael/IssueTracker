import { getCsrfToken } from './csrf'
import { ApiError, isRecord, requestJson } from './request'

export function projectResource(projectId: string) {
  return '/api/projects/' + encodeURIComponent(projectId)
}

interface Member {
  user: { id: string; name: string; email: string }
  role: { name: string; hasAllPermissions: boolean }
}

function isMember(value: unknown): value is Member {
  return (
    isRecord(value) &&
    isRecord(value.user) &&
    typeof value.user.id === 'string' &&
    typeof value.user.name === 'string' &&
    typeof value.user.email === 'string' &&
    isRecord(value.role) &&
    typeof value.role.name === 'string' &&
    typeof value.role.hasAllPermissions === 'boolean'
  )
}

export async function listProjectMembers(
  projectId: string,
  signal: AbortSignal,
): Promise<Member[]> {
  const data = await requestJson(projectResource(projectId) + '/members', {
    signal,
  })
  if (isRecord(data) && Array.isArray(data.items) && data.items.every(isMember))
    return data.items
  throw new ApiError('Не удалось прочитать список участников.')
}

export async function getRemovalRights(
  projectId: string,
  roleId: string,
  userId: string,
  signal: AbortSignal,
  task?: { id: string; columnId: string },
) {
  const data = await requestJson(projectResource(projectId) + '/roles', {
    signal,
  })
  if (!isRecord(data) || !Array.isArray(data.items))
    throw new ApiError('Не удалось прочитать права проекта.')
  const role: unknown = data.items.find(
    (item: unknown) => isRecord(item) && item.id === roleId,
  )
  if (!isRecord(role) || !isRecord(role.permissions)) return false
  const group = role.permissions[task ? 'tasks' : 'projectAndMembers']
  return (
    isRecord(group) &&
    Array.isArray(group.rules) &&
    group.rules.some((rule: unknown) => {
      if (
        !isRecord(rule) ||
        rule.action !== (task ? 'DELETE_TASK' : 'REMOVE_MEMBER') ||
        !Array.isArray(rule.userRestrictions) ||
        (rule.userRestrictions.length > 0 &&
          !rule.userRestrictions.includes(userId))
      )
        return false
      return (
        (rule.scopeType === 'PROJECT' && rule.scopeId === projectId) ||
        (task &&
          ((rule.scopeType === 'COLUMN' && rule.scopeId === task.columnId) ||
            (rule.scopeType === 'TASK' && rule.scopeId === task.id)))
      )
    })
  )
}

export async function removeResource(
  path: string,
  signal: AbortSignal,
  confirmationName?: string,
) {
  const token = await getCsrfToken(signal)
  return requestJson(
    path,
    {
      method: 'DELETE',
      signal,
      headers:
        confirmationName === undefined
          ? { 'X-CSRF-Token': token }
          : { 'X-CSRF-Token': token, 'Content-Type': 'application/json' },
      body:
        confirmationName === undefined
          ? undefined
          : JSON.stringify({ confirmationName }),
    },
    204,
  )
}
