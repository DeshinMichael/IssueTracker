import { peoplePath, readPeopleList, updatePeople } from './projectPeople'
import { ApiError, isRecord, requestJson } from './request'

export const invitationStatus = {
  PENDING: 'Ожидает ответа',
  ACCEPTED: 'Принято',
  DECLINED: 'Отклонено',
  REVOKED: 'Отозвано',
  EXPIRED: 'Истекло',
}

export const deliveryStatus = {
  PENDING: 'Ожидает отправки',
  SENT: 'Письмо отправлено',
  FAILED: 'Письмо не отправлено',
}

interface Named {
  id: string
  name: string
}

interface InvitationDetails {
  id: string
  project: Named
  role: Named
  expiresAt: string
}

interface IncomingInvitation extends InvitationDetails {
  invitedBy: Named
}

interface InvitationPreview extends InvitationDetails {
  status: keyof typeof invitationStatus
}

interface SentInvitation {
  id: string
  email: string
  role: Named
  status: keyof typeof invitationStatus
  deliveryStatus: keyof typeof deliveryStatus
}

function isNamed(item: unknown): item is Named {
  return (
    isRecord(item) &&
    typeof item.id === 'string' &&
    typeof item.name === 'string'
  )
}

function isInvitationDetails(item: unknown): item is InvitationDetails {
  return (
    isRecord(item) &&
    typeof item.id === 'string' &&
    isNamed(item.project) &&
    isNamed(item.role) &&
    typeof item.expiresAt === 'string'
  )
}

function isIncoming(item: unknown): item is IncomingInvitation {
  return isRecord(item) && isInvitationDetails(item) && isNamed(item.invitedBy)
}

function isPreview(item: unknown): item is InvitationPreview {
  return (
    isRecord(item) &&
    isInvitationDetails(item) &&
    typeof item.status === 'string' &&
    Object.hasOwn(invitationStatus, item.status)
  )
}

function isSent(item: unknown): item is SentInvitation {
  return (
    isRecord(item) &&
    typeof item.id === 'string' &&
    typeof item.email === 'string' &&
    isNamed(item.role) &&
    typeof item.status === 'string' &&
    Object.hasOwn(invitationStatus, item.status) &&
    typeof item.deliveryStatus === 'string' &&
    Object.hasOwn(deliveryStatus, item.deliveryStatus)
  )
}

export async function getIncomingInvitations(signal: AbortSignal) {
  return readPeopleList(
    await requestJson('/api/invitations', { signal }),
    isIncoming,
    'Не удалось прочитать приглашения.',
  )
}

export async function getSentInvitations(
  projectId: string,
  signal: AbortSignal,
) {
  return readPeopleList(
    await requestJson(peoplePath(projectId) + '/invitations', { signal }),
    isSent,
    'Не удалось прочитать отправленные приглашения.',
  )
}

export async function getInvitation(token: string, signal: AbortSignal) {
  const data = await requestJson(
    '/api/invitations/' + encodeURIComponent(token),
    { signal },
  )
  if (isPreview(data)) return data
  throw new ApiError('Не удалось прочитать приглашение.')
}

export async function replyToInvitation(
  key: { id: string } | { token: string },
  reply: 'accept' | 'decline',
  signal: AbortSignal,
) {
  const invitation =
    'id' in key
      ? 'by-id/' + encodeURIComponent(key.id)
      : encodeURIComponent(key.token)
  const result = await updatePeople(
    '/api/invitations/' + invitation + '/' + reply,
    'POST',
    undefined,
    signal,
    reply === 'accept' ? 200 : 204,
  )
  if (reply === 'decline') return null
  if (isNamed(result)) return result.id
  throw new ApiError('Не удалось прочитать проект из ответа на приглашение.')
}
