import { ApiError, isRecord, requestJson } from './request'

export async function getCsrfToken(signal: AbortSignal): Promise<string> {
  const data = await requestJson('/api/auth/csrf', { signal })
  if (isRecord(data) && typeof data.token === 'string' && data.token)
    return data.token
  throw new ApiError('Не удалось получить токен безопасности.')
}
