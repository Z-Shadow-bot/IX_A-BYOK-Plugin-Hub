import { computed, ref } from 'vue'
import { wsService } from '@/services/websocket'

export interface AuthUser {
  id: number
  username: string
  is_admin: boolean
}

export interface RegistrationConfig {
  registration_enabled: boolean
  invite_required: boolean
  site_name: string
}

export interface AuthSession {
  user: AuthUser
  csrf_token: string
}

export class AuthError extends Error {
  status = 0

  constructor(message: string, status = 0) {
    super(message)
    this.name = 'AuthError'
    this.status = status
  }
}

const user = ref<AuthUser | null>(null)
const csrfToken = ref<string | null>(null)
const registrationConfig = ref<RegistrationConfig>({
  registration_enabled: false,
  invite_required: false,
  site_name: '',
})
// The session contract no longer exposes desktop auto-entry; keep the flag for
// existing UI branches that still read `isDesktop`.
const desktop = ref(false)

let initialized: Promise<void> | undefined
let redirectingToLogin = false

interface LoginRedirectOptions {
  redirect?: string
}

type LoginRedirectHandler = (options: LoginRedirectOptions) => void | Promise<void>

let loginRedirectHandler: LoginRedirectHandler | null = null

// Registered by the router module so this composable can navigate without a
// circular runtime dependency.
export function setLoginRedirectHandler(handler: LoginRedirectHandler | null) {
  loginRedirectHandler = handler
}

function parseSession(payload: unknown): AuthSession | null {
  if (!payload || typeof payload !== 'object') return null
  const candidate = payload as { user?: unknown; csrf_token?: unknown }
  if (!candidate.user || typeof candidate.user !== 'object') return null
  if (typeof candidate.csrf_token !== 'string') return null

  const rawUser = candidate.user as { id?: unknown; username?: unknown; is_admin?: unknown }
  if (typeof rawUser.username !== 'string' || !rawUser.username) return null

  return {
    user: {
      id: typeof rawUser.id === 'number' ? rawUser.id : 0,
      username: rawUser.username,
      is_admin: rawUser.is_admin === true,
    },
    csrf_token: candidate.csrf_token,
  }
}

function parseRegistrationConfig(payload: unknown): RegistrationConfig | null {
  if (!payload || typeof payload !== 'object') return null
  const candidate = payload as Partial<RegistrationConfig>
  return {
    registration_enabled: candidate.registration_enabled === true,
    invite_required: candidate.invite_required === true,
    site_name: typeof candidate.site_name === 'string' ? candidate.site_name : '',
  }
}

export function extractApiErrorDetail(payload: unknown): string {
  if (!payload || typeof payload !== 'object') return ''
  const detail = (payload as { detail?: unknown }).detail
  if (typeof detail === 'string') return detail
  if (Array.isArray(detail)) {
    return detail
      .map(item => {
        if (typeof item === 'string') return item
        if (item && typeof item === 'object') {
          const msg = (item as { msg?: unknown }).msg
          return typeof msg === 'string' ? msg : ''
        }
        return ''
      })
      .filter(Boolean)
      .join('; ')
  }
  return ''
}

function setSession(session: AuthSession) {
  user.value = session.user
  csrfToken.value = session.csrf_token
  wsService.start()
}

export function clearSession() {
  user.value = null
  csrfToken.value = null
  wsService.stop()
}

async function readRegistrationConfig(): Promise<void> {
  try {
    const response = await fetch('/api/auth/config', {
      method: 'GET',
      credentials: 'same-origin',
      cache: 'no-store',
      headers: { Accept: 'application/json' },
    })
    if (!response.ok) return
    const payload: unknown = await response.json().catch(() => null)
    const config = parseRegistrationConfig(payload)
    if (config) {
      registrationConfig.value = config
    }
  } catch (error) {
    console.error('Failed to load registration config', error)
  }
}

async function readCurrentSession(): Promise<void> {
  try {
    const response = await fetch('/api/auth/me', {
      method: 'GET',
      credentials: 'same-origin',
      cache: 'no-store',
      headers: { Accept: 'application/json' },
    })
    if (!response.ok) {
      clearSession()
      return
    }
    const payload: unknown = await response.json().catch(() => null)
    const session = parseSession(payload)
    if (!session) {
      clearSession()
      return
    }
    setSession(session)
  } catch (error) {
    console.error('Failed to restore session', error)
    clearSession()
  }
}

async function readAccess(): Promise<void> {
  await Promise.all([readRegistrationConfig(), readCurrentSession()])
}

export function initializeAuth(): Promise<void> {
  if (!initialized) {
    initialized = readAccess()
  }
  return initialized
}

async function requestSession(path: string, body: Record<string, unknown>): Promise<AuthSession> {
  let response: Response
  try {
    response = await fetch(path, {
      method: 'POST',
      credentials: 'same-origin',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify(body),
    })
  } catch (error) {
    console.error('Auth request failed', error)
    throw new AuthError('')
  }

  const payload: unknown = await response.json().catch(() => null)
  if (!response.ok) {
    throw new AuthError(extractApiErrorDetail(payload), response.status)
  }

  const session = parseSession(payload)
  if (!session) {
    throw new AuthError('', response.status)
  }
  return session
}

async function redirectToLogin(keepRedirect: boolean): Promise<void> {
  if (window.location.pathname === '/app/login' || redirectingToLogin) return
  redirectingToLogin = true
  const current = `${window.location.pathname}${window.location.search}${window.location.hash}`
  const options: LoginRedirectOptions = keepRedirect && current ? { redirect: current } : {}
  try {
    if (loginRedirectHandler) {
      await loginRedirectHandler(options)
    } else {
      const query = options.redirect ? `?redirect=${encodeURIComponent(options.redirect)}` : ''
      window.location.replace(`/app/login${query}`)
    }
  } catch (error) {
    console.error('Failed to redirect to login', error)
      window.location.replace('/app/login')
  } finally {
    redirectingToLogin = false
  }
}

async function login(username: string, password: string): Promise<boolean> {
  const session = await requestSession('/api/auth/login', { username, password })
  setSession(session)
  return true
}

async function register(username: string, password: string, inviteCode?: string): Promise<boolean> {
  const body: Record<string, unknown> = { username, password }
  const invite = inviteCode?.trim()
  if (invite) {
    body.invite_code = invite
  }
  const session = await requestSession('/api/auth/register', body)
  setSession(session)
  return true
}

async function logout(): Promise<void> {
  const token = csrfToken.value
  try {
    await fetch('/api/auth/logout', {
      method: 'POST',
      credentials: 'same-origin',
      headers: {
        Accept: 'application/json',
        ...(token ? { 'X-CSRF-Token': token } : {}),
      },
    })
  } catch (error) {
    console.error('Logout request failed', error)
  } finally {
    clearSession()
  }
  await redirectToLogin(true)
}

// Called by the HTTP layer when an authenticated request returns 401.
export async function handleUnauthorized(): Promise<void> {
  clearSession()
  await redirectToLogin(true)
}

const isDesktop = computed(() => desktop.value)

export function useAuth() {
  const isAuthenticated = computed(() => user.value !== null)
  const username = computed(() => user.value?.username ?? null)

  return {
    user,
    username,
    csrfToken,
    isAuthenticated,
    registrationConfig,
    isDesktop,
    initializeAuth,
    login,
    register,
    logout,
    clearSession,
  }
}
