<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { afterLogin } from '@/router'
import { AuthError, useAuth } from '@/composables/useAuth'
import LocaleToggle from '@/components/layout/LocaleToggle.vue'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { BookOpen } from 'lucide-vue-next'
import { useI18n } from 'vue-i18n'

const activeTab = ref('login')
const username = ref('')
const password = ref('')
const confirmPassword = ref('')
const inviteCode = ref('')
const isLoading = ref(false)
const error = ref('')

const { login, register, registrationConfig } = useAuth()
const router = useRouter()
const route = useRoute()
const { t } = useI18n()

const registrationEnabled = computed(() => registrationConfig.value.registration_enabled)
const inviteRequired = computed(() => registrationConfig.value.invite_required)
const siteName = computed(() => registrationConfig.value.site_name.trim())
const isRegisterTab = computed(() => activeTab.value === 'register')

const cardTitle = computed(() => (
  isRegisterTab.value ? t('login.register.title') : t('login.title')
))
const cardDescription = computed(() => (
  isRegisterTab.value ? t('login.register.description') : t('login.description')
))
const submitLabel = computed(() => {
  if (isRegisterTab.value) {
    return isLoading.value ? t('login.register.submitting') : t('login.register.submit')
  }
  return isLoading.value ? t('login.submitting') : t('login.submit')
})

watch(activeTab, () => {
  error.value = ''
})

watch(registrationEnabled, enabled => {
  if (!enabled) {
    activeTab.value = 'login'
  }
})

function resolveAuthError(err: unknown): string {
  if (err instanceof AuthError) {
    if (err.message) return err.message
    if (!isRegisterTab.value && err.status === 401) return t('login.errors.invalidCredentials')
  }
  return t(isRegisterTab.value ? 'login.errors.registerFailed' : 'login.errors.unexpected')
}

async function finishAuthentication() {
  await router.replace(afterLogin(route.query.redirect))
}

async function handleLogin() {
  error.value = ''
  const trimmedUsername = username.value.trim()
  if (!trimmedUsername || !password.value) {
    error.value = t('login.errors.missingCredentials')
    return
  }

  isLoading.value = true
  try {
    await login(trimmedUsername, password.value)
    await finishAuthentication()
  } catch (err) {
    error.value = resolveAuthError(err)
  } finally {
    isLoading.value = false
  }
}

async function handleRegister() {
  error.value = ''
  const trimmedUsername = username.value.trim()
  const trimmedInvite = inviteCode.value.trim()

  if (!trimmedUsername || !password.value || !confirmPassword.value) {
    error.value = t('login.errors.missingRegisterFields')
    return
  }
  if (password.value.length < 8) {
    error.value = t('login.errors.passwordTooShort')
    return
  }
  if (password.value !== confirmPassword.value) {
    error.value = t('login.errors.passwordMismatch')
    return
  }
  if (inviteRequired.value && !trimmedInvite) {
    error.value = t('login.errors.inviteRequired')
    return
  }

  isLoading.value = true
  try {
    await register(trimmedUsername, password.value, trimmedInvite || undefined)
    await finishAuthentication()
  } catch (err) {
    error.value = resolveAuthError(err)
  } finally {
    isLoading.value = false
  }
}

async function handleSubmit() {
  if (isLoading.value) return
  if (isRegisterTab.value && registrationEnabled.value) {
    await handleRegister()
  } else {
    await handleLogin()
  }
}
</script>

<template>
  <div class="relative flex min-h-screen flex-col items-center justify-center overflow-hidden bg-slate-100 px-4 py-10">
    <div aria-hidden="true" class="absolute inset-0">
      <div class="absolute left-[-10%] top-[-10%] h-72 w-72 rounded-full bg-primary/10 blur-3xl"></div>
      <div class="absolute bottom-[-10%] right-[-5%] h-72 w-72 rounded-full bg-blue-300/10 blur-3xl"></div>
    </div>
    <div class="absolute right-6 top-6">
      <LocaleToggle />
    </div>
    <!-- No "back to portal" pill: the IX host toolbar already provides the
         single way back, and there is no BYOK portal in the plugin. -->
    <Card class="app-surface relative z-10 w-full max-w-md border-none">
      <CardHeader>
        <p
          v-if="siteName"
          class="mb-1 text-center text-[11px] font-black uppercase tracking-[0.2em] text-primary"
        >
          {{ siteName }}
        </p>
        <CardTitle class="text-center text-2xl">{{ cardTitle }}</CardTitle>
        <CardDescription class="text-center">
          {{ cardDescription }}
        </CardDescription>
      </CardHeader>
      <form @submit.prevent="handleSubmit">
        <CardContent class="grid gap-4">
          <Tabs v-model="activeTab" class="w-full">
            <TabsList
              v-if="registrationEnabled"
              class="grid w-full grid-cols-2 rounded-xl bg-slate-100 p-1"
            >
              <TabsTrigger value="login">{{ t('login.tabs.login') }}</TabsTrigger>
              <TabsTrigger value="register">{{ t('login.tabs.register') }}</TabsTrigger>
            </TabsList>

            <TabsContent value="login" class="mt-3 grid gap-4">
              <div class="grid gap-2">
                <Label for="login-username">{{ t('login.username') }}</Label>
                <Input
                  id="login-username"
                  v-model="username"
                  type="text"
                  autocomplete="username"
                  :placeholder="t('login.username')"
                  required
                />
              </div>
              <div class="grid gap-2">
                <Label for="login-password">{{ t('login.password') }}</Label>
                <Input
                  id="login-password"
                  v-model="password"
                  type="password"
                  autocomplete="current-password"
                  :placeholder="t('login.password')"
                  required
                />
              </div>
            </TabsContent>

            <TabsContent v-if="registrationEnabled" value="register" class="mt-3 grid gap-4">
              <div class="grid gap-2">
                <Label for="register-username">{{ t('login.username') }}</Label>
                <Input
                  id="register-username"
                  v-model="username"
                  type="text"
                  autocomplete="username"
                  :placeholder="t('login.username')"
                  required
                />
              </div>
              <div class="grid gap-2">
                <Label for="register-password">{{ t('login.password') }}</Label>
                <Input
                  id="register-password"
                  v-model="password"
                  type="password"
                  autocomplete="new-password"
                  :placeholder="t('login.passwordPlaceholder')"
                  required
                />
                <p class="text-[11px] font-medium text-slate-400">{{ t('login.passwordHint') }}</p>
              </div>
              <div class="grid gap-2">
                <Label for="register-confirm-password">{{ t('login.confirmPassword') }}</Label>
                <Input
                  id="register-confirm-password"
                  v-model="confirmPassword"
                  type="password"
                  autocomplete="new-password"
                  :placeholder="t('login.confirmPasswordPlaceholder')"
                  required
                />
              </div>
              <div v-if="inviteRequired" class="grid gap-2">
                <Label for="register-invite-code">{{ t('login.inviteCode') }}</Label>
                <Input
                  id="register-invite-code"
                  v-model="inviteCode"
                  type="text"
                  autocomplete="off"
                  :placeholder="t('login.inviteCodePlaceholder')"
                />
              </div>
            </TabsContent>
          </Tabs>

          <div v-if="error" class="text-sm font-medium text-red-500" role="alert">
            {{ error }}
          </div>
        </CardContent>
        <CardFooter>
          <Button class="w-full" type="submit" :disabled="isLoading">
            {{ submitLabel }}
          </Button>
        </CardFooter>
      </form>
    </Card>
    <RouterLink
      to="/app/help"
      class="relative z-10 mt-4 inline-flex items-center gap-1.5 rounded-full border border-slate-200/80 bg-white/70 px-3.5 py-1.5 text-xs font-semibold text-slate-500 shadow-sm backdrop-blur transition hover:border-primary/30 hover:text-primary"
    >
      <BookOpen class="h-3.5 w-3.5" />
      {{ t('login.helpLink') }}
    </RouterLink>
  </div>
</template>
