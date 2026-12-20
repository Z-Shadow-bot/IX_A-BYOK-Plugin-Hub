import { extractApiErrorDetail, handleUnauthorized, useAuth } from '@/composables/useAuth'

interface FetchOptions extends RequestInit {
  params?: Record<string, string | number | boolean | undefined>;
}

export async function http(url: string, options: FetchOptions = {}) {
  const { csrfToken } = useAuth()

  const { params, ...fetchOptions } = options
  const headers = new Headers(fetchOptions.headers)
  const method = (fetchOptions.method ?? 'GET').toUpperCase()

  // Every state-changing API request must carry the CSRF token of the current session.
  if (method !== 'GET' && csrfToken.value) {
    headers.set('X-CSRF-Token', csrfToken.value)
  }

  // Handle Query Params
  let fullUrl = url
  if (params) {
    const searchParams = new URLSearchParams()
    Object.entries(params).forEach(([key, value]) => {
      if (value !== undefined && value !== null) {
        searchParams.append(key, String(value))
      }
    })
    const queryString = searchParams.toString()
    if (queryString) {
      fullUrl += (url.includes('?') ? '&' : '?') + queryString
    }
  }

  const config: RequestInit = {
    ...fetchOptions,
    headers,
    credentials: 'same-origin',
  }

  const response = await fetch(fullUrl, config)

  if (response.status === 401) {
    // Session expired or missing: clear local auth state and route to /login.
    await handleUnauthorized()
    throw new Error('Unauthorized')
  }

  if (!response.ok) {
    const errorData: unknown = await response.json().catch(() => ({}))
    throw new Error(extractApiErrorDetail(errorData) || `HTTP error! status: ${response.status}`)
  }

  // Handle 204 No Content
  if (response.status === 204) {
    return null
  }

  return response.json()
}
