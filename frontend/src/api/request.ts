type FieldError = { field: string; message: string; code?: string }

export class ApiError extends Error {
  constructor(
    message: string,
    readonly fieldErrors: FieldError[] = [],
    readonly status?: number,
    readonly code?: string,
  ) {
    super(message)
  }
}

export function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

function isFieldError(value: unknown): value is FieldError {
  return (
    isRecord(value) &&
    typeof value.field === 'string' &&
    typeof value.message === 'string' &&
    (value.code === undefined || typeof value.code === 'string')
  )
}

type ErrorMessages = {
  network?: string
  unavailable?: string
  notFound?: string
  unexpectedSuffix?: string
}

export async function requestJson(
  url: string,
  options: RequestInit,
  expectedStatus = 200,
  messages: ErrorMessages = {},
): Promise<unknown> {
  const response = await requestResponse(url, options, messages)
  return readResponse(response, options.signal, expectedStatus, messages)
}

export async function requestResponse(
  url: string,
  options: RequestInit,
  messages: ErrorMessages = {},
) {
  try {
    return await fetch(url, options)
  } catch (error) {
    if (options.signal?.aborted) throw error
    throw new ApiError(messages.network ?? 'Не удалось связаться с сервером.')
  }
}

export async function readResponse(
  response: Response,
  signal: AbortSignal | null | undefined,
  expectedStatus: number,
  messages: ErrorMessages = {},
): Promise<unknown> {
  if (response.status === 204 && expectedStatus === 204) return null

  const data: unknown = await response.json().catch((error: unknown) => {
    if (signal?.aborted) throw error
    return null
  })
  if (response.status === expectedStatus && data !== null) return data
  if (isRecord(data) && typeof data.message === 'string' && !response.ok) {
    throw new ApiError(
      data.message,
      Array.isArray(data.fieldErrors)
        ? data.fieldErrors.filter(isFieldError)
        : [],
      response.status,
      typeof data.code === 'string' ? data.code : undefined,
    )
  }
  if ([502, 503, 504].includes(response.status)) {
    throw new ApiError(
      messages.unavailable ?? 'Сервер API недоступен. Попробуйте позже.',
      [],
      response.status,
    )
  }
  if (response.status === 404 && messages.notFound)
    throw new ApiError(messages.notFound, [], response.status)
  throw new ApiError(
    `Не удалось обработать ответ сервера (HTTP ${response.status}).` +
      (messages.unexpectedSuffix ?? ''),
    [],
    response.status,
  )
}
