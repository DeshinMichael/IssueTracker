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

export async function getCsrfToken(signal: AbortSignal): Promise<string> {
  const data = await requestJson('/api/auth/csrf', { signal })
  if (isRecord(data) && typeof data.token === 'string' && data.token)
    return data.token
  throw new ApiError('Не удалось получить токен безопасности.')
}

export async function login(
  input: LoginInput,
  signal: AbortSignal,
): Promise<UserSummary> {
  const token = await getCsrfToken(signal)
  return parseUser(
    await requestJson('/api/auth/login', {
      method: 'POST',
      signal,
      headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': token },
      body: JSON.stringify(input),
    }),
  )
}
