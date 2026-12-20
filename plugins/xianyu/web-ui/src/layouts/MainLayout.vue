<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import TheHeader from '@/components/layout/TheHeader.vue'
import TheSidebar from '@/components/layout/TheSidebar.vue'

const { t } = useI18n()
</script>

<template>
  <div class="workspace relative min-h-screen w-full flex flex-col bg-background selection:bg-primary/15">
    <a
      href="#main-content"
      class="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-[120] focus:rounded-lg focus:bg-primary focus:px-4 focus:py-2 focus:text-sm focus:font-semibold focus:text-primary-foreground"
    >
      {{ t('common.skipToContent') }}
    </a>

    <!-- 背景装饰渐变 -->
    <div aria-hidden="true" class="fixed inset-0 pointer-events-none overflow-hidden">
      <div class="absolute -top-[10%] -left-[10%] h-[40%] w-[40%] rounded-full bg-primary/5 blur-[120px]"></div>
      <div class="absolute top-[20%] -right-[5%] w-[30%] h-[35%] rounded-full bg-blue-400/5 blur-[100px]"></div>
      <div class="absolute -bottom-[10%] left-[20%] w-[35%] h-[35%] rounded-full bg-emerald-400/5 blur-[100px]"></div>
    </div>

    <!-- Header -->
    <TheHeader class="sticky top-0 z-40 glass" />

    <nav class="mobile-module-nav grid grid-cols-4 md:hidden" aria-label="闲鱼功能模块">
      <RouterLink v-for="item in [
        {path:'tasks',label:'任务管理'},{path:'accounts',label:'账号管理'},
        {path:'results',label:'结果查验'},{path:'dashboard',label:'监控概览'},
        {path:'buyer-rights',label:'买家维权'},{path:'logs',label:'运行日志'},
        {path:'settings',label:'系统设置'},{path:'help',label:'使用帮助'}]"
        :key="item.path" :to="'/app/'+item.path">{{item.label}}</RouterLink>
    </nav>

    <div class="flex flex-grow relative z-10">
      <!-- Sidebar -->
      <aside class="hidden md:block w-64 flex-shrink-0 border-r border-slate-200/60 bg-white/70 backdrop-blur-sm">
        <TheSidebar class="sticky top-16 h-[calc(100vh-4rem)] p-4" />
      </aside>

      <!-- Main Content Area -->
      <main id="main-content" tabindex="-1" class="min-w-0 flex-grow overflow-x-clip p-3 focus:outline-none md:p-8">
        <div class="max-w-7xl mx-auto animate-fade-in">
          <RouterView v-slot="{ Component }">
            <transition name="page" mode="out-in">
              <component :is="Component" />
            </transition>
          </RouterView>
        </div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.workspace { --workspace-sticky-top: 72px; }
.mobile-module-nav { position: sticky; top: 0; z-index: 35; background: #fff; border-bottom: 1px solid #e2e8f0; padding: 6px 10px; }
.mobile-module-nav a { display: grid; place-items: center; min-height: 44px; font-size: 12px; color: #526176; border: 1px solid transparent; border-radius: 8px; }
.mobile-module-nav a.router-link-active { color: #2563eb; background: #eaf1ff; border-color: #d7e5ff; font-weight: 700; }
@media (max-width: 767px) { .workspace { --workspace-sticky-top: 108px; } }

.page-enter-active,
.page-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.page-enter-from {
  opacity: 0;
  transform: translateY(10px);
}

.page-leave-to {
  opacity: 0;
  transform: translateY(-10px);
}

.mobile-nav-enter-active,
.mobile-nav-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.mobile-nav-enter-from,
.mobile-nav-leave-to {
  opacity: 0;
  transform: translateX(-12px);
}

@media (prefers-reduced-motion: reduce) {
  .page-enter-active,
  .page-leave-active,
  .mobile-nav-enter-active,
  .mobile-nav-leave-active {
    transition: none;
  }

  .page-enter-from,
  .page-leave-to,
  .mobile-nav-enter-from,
  .mobile-nav-leave-to {
    opacity: 1;
    transform: none;
  }
}
</style>
