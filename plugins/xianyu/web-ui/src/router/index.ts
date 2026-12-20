import { watch } from 'vue'
import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import MainLayout from '@/layouts/MainLayout.vue'
import { initializeAuth, setLoginRedirectHandler, useAuth } from '@/composables/useAuth'
import { i18n, t } from '@/i18n'

const routes: RouteRecordRaw[] = [
  // The IX plugin has no BYOK portal or product pages: it opens directly on
  // this device's workspace. Keep `/` as a redirect for old bookmarks.
  { path: '/', redirect: '/app/dashboard' },
  {
    path: '/app/login',
    name: 'Login',
    component: () => import('@/views/LoginView.vue'),
    meta: { titleKey: 'routes.login' },
  },
  {
    path: '/app/help',
    name: 'Help',
    component: () => import('@/views/HelpView.vue'),
    meta: { titleKey: 'routes.help' },
  },
  {
    path: '/app',
    component: MainLayout,
    redirect: '/app/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/DashboardView.vue'),
        meta: { titleKey: 'routes.dashboard', requiresAuth: true },
      },
      {
        path: 'tasks',
        name: 'Tasks',
        component: () => import('@/views/TasksView.vue'),
        meta: { titleKey: 'routes.tasks', requiresAuth: true },
      },
      {
        path: 'accounts',
        name: 'Accounts',
        component: () => import('@/views/AccountsView.vue'),
        meta: { titleKey: 'routes.accounts', requiresAuth: true },
      },
      {
        path: 'results',
        name: 'Results',
        component: () => import('@/views/ResultsView.vue'),
        meta: { titleKey: 'routes.results', requiresAuth: true },
      },
      {
        path: 'buyer-rights',
        name: 'BuyerRights',
        component: () => import('@/views/BuyerRightsView.vue'),
        meta: { titleKey: 'routes.buyerRights', requiresAuth: true },
      },
      {
        path: 'logs',
        name: 'Logs',
        component: () => import('@/views/LogsView.vue'),
        meta: { titleKey: 'routes.logs', requiresAuth: true },
      },
      {
        path: 'settings',
        name: 'Settings',
        component: () => import('@/views/SettingsView.vue'),
        meta: { titleKey: 'routes.settings', requiresAuth: true },
      },
    ],
  },

  // Backward-compatible redirects for links/bookmarks from the single-app era.
  { path: '/login', redirect: (to) => ({ path: '/app/login', query: to.query, hash: to.hash }) },
  { path: '/help', redirect: (to) => ({ path: '/app/help', query: to.query, hash: to.hash }) },
  { path: '/dashboard', redirect: (to) => ({ path: '/app/dashboard', query: to.query, hash: to.hash }) },
  { path: '/tasks', redirect: (to) => ({ path: '/app/tasks', query: to.query, hash: to.hash }) },
  { path: '/accounts', redirect: (to) => ({ path: '/app/accounts', query: to.query, hash: to.hash }) },
  { path: '/results', redirect: (to) => ({ path: '/app/results', query: to.query, hash: to.hash }) },
  { path: '/buyer-rights', redirect: (to) => ({ path: '/app/buyer-rights', query: to.query, hash: to.hash }) },
  { path: '/logs', redirect: (to) => ({ path: '/app/logs', query: to.query, hash: to.hash }) },
  { path: '/settings', redirect: (to) => ({ path: '/app/settings', query: to.query, hash: to.hash }) },

  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    redirect: '/',
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, _from, savedPosition) {
    if (savedPosition) return savedPosition
    if (to.hash) return { el: to.hash, top: 84, behavior: 'smooth' }
    return { top: 0 }
  },
})

setLoginRedirectHandler(async ({ redirect }) => {
  if (redirect) {
    await router.replace({ name: 'Login', query: { redirect } })
  } else {
    await router.replace({ name: 'Login' })
  }
})

function updateDocumentTitle() {
  const currentRoute = router.currentRoute.value
  const titleKey = typeof currentRoute.meta.titleKey === 'string'
    ? currentRoute.meta.titleKey
    : null
  const brandKey = typeof currentRoute.meta.brandKey === 'string'
    ? currentRoute.meta.brandKey
    : null
  const brand = brandKey ? t(brandKey) : t('app.name')
  document.title = titleKey ? `${t(titleKey)} - ${brand}` : brand
}

export function afterLogin(target: unknown) {
  if (typeof target !== 'string') return '/app/dashboard'
  const raw = target.trim()
  if (
    !raw.startsWith('/')
    || raw.startsWith('//')
    || raw.includes('\\')
    || !/^\/[A-Za-z0-9_?=&%#./-]+$/.test(raw)
  ) {
    return '/app/dashboard'
  }
  const resolved = router.resolve(raw)
  return resolved.meta.requiresAuth ? resolved.fullPath : '/app/dashboard'
}

router.beforeEach(async to => {
  await initializeAuth()
  const { isAuthenticated } = useAuth()
  if (to.meta.requiresAuth && !isAuthenticated.value) {
    return { name: 'Login', query: { redirect: to.fullPath }, replace: true }
  }
  if (to.name === 'Login' && isAuthenticated.value) {
    const target = router.resolve(afterLogin(to.query.redirect))
    return { path: target.path, query: target.query, hash: target.hash, replace: true }
  }
})

router.afterEach(() => {
  updateDocumentTitle()
})

watch(
  () => i18n.global.locale.value,
  () => {
    updateDocumentTitle()
  },
)

export default router
