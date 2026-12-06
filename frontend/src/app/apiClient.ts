import type { ApiErrorPayload } from '@/shared/types/system'

export class ApiClientError extends Error {
  readonly status: number
  readonly code: string
  readonly fieldErrors: Record<string, string>

  constructor(status: number, code: string, message: string, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiClientError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

let tokenProvider: () => string | null = () => null
let unauthorizedHandler: (() => void) | null = null

export function configureApiClient(
  getToken: () => string | null,
  onUnauthorized: () => void,
): void {
  tokenProvider = getToken
  unauthorizedHandler = onUnauthorized
}

export async function apiRequest<T>(
  path: string,
  options: {
    method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
    body?: unknown
    skipAuth?: boolean
  } = {},
): Promise<T> {
  const headers: Record<string, string> = {
    Accept: 'application/json',
  }

  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }

  if (!options.skipAuth) {
    const token = tokenProvider()
    if (token) {
      headers['Authorization'] = `Bearer ${token}`
    }
  }

  const response = await fetch(path, {
    method: options.method ?? 'GET',
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  })

  if (response.status === 204) {
    return undefined as T
  }

  const contentType = response.headers.get('content-type') ?? ''
  const isJson = contentType.includes('application/json')

  if (!response.ok) {
    let payload: Partial<ApiErrorPayload> = {}
    if (isJson) {
      try {
        payload = (await response.json()) as Partial<ApiErrorPayload>
      } catch {
        // Fallback to HTTP status message
      }
    }

    if (response.status === 401 && !options.skipAuth && unauthorizedHandler) {
      unauthorizedHandler()
    }

    throw new ApiClientError(
      response.status,
      payload.code ?? `HTTP_${response.status}`,
      payload.message ?? response.statusText,
      payload.fieldErrors ?? {},
    )
  }

  if (!isJson) {
    return undefined as T
  }
  return (await response.json()) as T
}
