<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Button } from '@/components/ui/button'
import DashboardTaskSearch from '@/components/layout/DashboardTaskSearch.vue'
import LocaleToggle from '@/components/layout/LocaleToggle.vue'
import { 
  Zap, 
  Bell, 
  Search, 
  UserCircle,
  HelpCircle,
  LogOut
} from 'lucide-vue-next'
import Badge from '@/components/ui/badge/Badge.vue'
import { useAuth } from '@/composables/useAuth'
import { useI18n } from 'vue-i18n'

const router = useRouter()
const route = useRoute()
const inactiveSearchValue = ref('')
const isLoggingOut = ref(false)
const { t } = useI18n()
const { user, isDesktop, logout } = useAuth()

const isDashboard = computed(() => route.name === 'Dashboard')
const currentUsername = computed(() => user.value?.username ?? '')
const displayName = computed(() => currentUsername.value || t('header.currentUser'))
const userInitial = computed(() => {
  const name = displayName.value.trim()
  const first = Array.from(name)[0]
  return first ? first.toUpperCase() : '?'
})

function goAccounts() {
  router.push('/app/accounts')
}

function goNotifications() {
  router.push({ name: 'Settings', query: { tab: 'notifications' } })
}

function goHelp() {
  router.push('/app/help')
}

async function handleLogout() {
  if (isLoggingOut.value) return
  isLoggingOut.value = true
  try {
    await logout()
  } finally {
    isLoggingOut.value = false
  }
}
</script>

<template>
  <header class="hidden md:flex items-center justify-between px-3 sm:px-6 h-[48px] md:h-16 bg-white/80 backdrop-blur-md border-b border-slate-200/60 sticky top-0 z-40">
    <!-- Brand Logo -->
    <RouterLink
      to="/app/dashboard"
      class="flex items-center gap-2 group rounded-xl focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
      :aria-label="t('header.goHome')"
    >
      <div class="w-8 h-8 rounded-lg bg-primary flex items-center justify-center shadow-lg shadow-primary/20 transition-transform group-hover:rotate-12">
        <Zap class="w-5 h-5 text-white fill-white" />
      </div>
      <h1 class="text-sm sm:text-lg font-bold text-slate-800 tracking-tight">
        <span class="md:hidden">闲鱼助手</span>
        <span class="hidden md:inline">AI <span class="text-primary">Xianyu</span> Hunter</span>
      </h1>
      <Badge variant="outline" class="ml-2 text-[10px] font-bold border-primary/20 text-primary bg-primary/5 uppercase tracking-widest hidden sm:flex">
        PRO
      </Badge>
    </RouterLink>

    <!-- Search & Navigation -->
    <div class="hidden md:flex flex-grow max-w-md mx-8">
      <DashboardTaskSearch v-if="isDashboard" />
      <div v-else class="relative w-full group">
        <Search class="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 transition-colors" />
        <input 
          type="text" 
          v-model="inactiveSearchValue"
          readonly
          aria-disabled="true"
          :placeholder="t('header.searchUnavailable')"
          class="w-full h-10 pl-10 pr-4 bg-slate-100/50 border border-slate-200/50 rounded-xl text-sm transition-all focus:outline-none focus:ring-2 focus:ring-primary/20 focus:bg-white focus:border-primary/50"
        />
        <kbd class="absolute right-3 top-1/2 -translate-y-1/2 px-1.5 py-0.5 rounded border border-slate-300 bg-white text-[10px] text-slate-400 font-sans shadow-sm pointer-events-none">
          /
        </kbd>
      </div>
    </div>

    <!-- Actions -->
    <div class="hidden items-center gap-1 md:flex sm:gap-2">
      <div class="hidden sm:flex items-center gap-2">
        <LocaleToggle />
      </div>

      <div class="hidden items-center gap-1 sm:flex">
        <Button
          variant="ghost"
          size="icon"
          class="rounded-full text-slate-500 hover:text-primary hover:bg-primary/10"
          :aria-label="t('header.openNotifications')"
          @click="goNotifications"
        >
          <Bell class="w-5 h-5" />
        </Button>
        <Button
          variant="ghost"
          size="icon"
          class="rounded-full text-slate-500 hover:text-primary hover:bg-primary/10"
          :aria-label="t('header.openHelp')"
          :title="t('header.openHelp')"
          @click="goHelp"
        >
          <HelpCircle class="w-5 h-5" />
        </Button>
      </div>

      <div class="h-6 w-px bg-slate-200 mx-1 hidden lg:block"></div>

      <Button
        variant="ghost"
        class="hidden sm:flex items-center gap-2 pl-2 pr-3 lg:pr-4 rounded-full hover:bg-slate-100 transition-all active:scale-95"
        :aria-label="t('header.openAccounts')"
        @click="goAccounts"
      >
        <div class="w-8 h-8 rounded-full bg-slate-200 flex items-center justify-center overflow-hidden border border-slate-300 shadow-sm">
          <UserCircle class="w-6 h-6 text-slate-500" />
        </div>
        <div class="text-left hidden lg:block">
          <p class="text-xs font-black text-slate-700 leading-none mb-0.5">{{ isDesktop ? t('header.localDesktop') : t('header.xianyuAccount') }}</p>
          <p class="text-[10px] text-slate-400 font-medium">{{ t('header.accountManagement') }}</p>
        </div>
      </Button>

      <!-- Current user + logout -->
      <div
        class="flex items-center gap-1 rounded-full border border-slate-200/80 bg-white/80 py-1 pl-1.5 pr-1 shadow-sm backdrop-blur sm:pl-2"
        :title="t('header.signedInAs', { username: displayName })"
      >
        <span
          class="hidden h-7 w-7 items-center justify-center rounded-full bg-primary/10 text-[11px] font-black uppercase text-primary md:flex"
          aria-hidden="true"
        >
          {{ userInitial }}
        </span>
        <span class="max-w-[4rem] truncate text-[11px] font-bold text-slate-700 sm:max-w-[6rem] sm:text-xs md:max-w-[8rem]">
          {{ displayName }}
        </span>
        <Button
          variant="ghost"
          size="icon"
          class="h-7 w-7 rounded-full text-slate-500 hover:bg-red-50 hover:text-red-600 sm:h-8 sm:w-8 lg:w-auto lg:px-2"
          :aria-label="t('header.logout')"
          :title="t('header.logout')"
          :disabled="isLoggingOut"
          @click="handleLogout"
        >
          <LogOut class="h-4 w-4" />
          <span class="hidden text-xs font-semibold lg:inline">
            {{ isLoggingOut ? t('header.loggingOut') : t('header.logout') }}
          </span>
        </Button>
      </div>


    </div>
  </header>
</template>
