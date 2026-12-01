import { getCsrfToken } from './csrf'
import { ApiError, isRecord, requestJson } from './request'

interface UserSummary {
  id: string
  email: string
  name: string
  createdAt: string
}

interface LoginInput {
  email: string
  password: string
}

type RegisterInput = LoginInput & { name: string }

function parseUser(data: unknown): UserSummary {
  if (
    isRecord(data) &&
    typeof data.id === 'string' &&
    typeof data.email === 'string' &&
    typeof data.name === 'string' &&
    typeof data.createdAt === 'string'
  ) {
    return {
      id: data.id,
      email: data.email,
      name: data.name,
      createdAt: data.createdAt,
    }
  }
  throw new ApiError('Не удалось прочитать данные пользователя.')
}

export async function getCurrentUser(
  signal: AbortSignal,
): Promise<UserSummary> {
  return parseUser(await requestJson('/api/auth/me', { signal }))
}

async function submitCredentials(
  path: string,
  input: LoginInput | RegisterInput,
  signal: AbortSignal,
  expectedStatus: number,
): Promise<UserSummary> {
  const token = await getCsrfToken(signal)
  return parseUser(
    await requestJson(
      path,
      {
        method: 'POST',
        signal,
        headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': token },
        body: JSON.stringify(input),
      },
      expectedStatus,
    ),
  )
}

export function login(input: LoginInput, signal: AbortSignal) {
  return submitCredentials('/api/auth/login', input, signal, 200)
}

export function register(input: RegisterInput, signal: AbortSignal) {
  return submitCredentials('/api/auth/register', input, signal, 201)
}

export async function logout(signal: AbortSignal) {
  const token = await getCsrfToken(signal)
  await requestJson(
    '/api/auth/logout',
    { method: 'POST', signal, headers: { 'X-CSRF-Token': token } },
    204,
  )
}
