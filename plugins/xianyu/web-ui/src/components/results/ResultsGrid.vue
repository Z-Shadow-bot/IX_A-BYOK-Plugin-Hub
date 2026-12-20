<script setup lang="ts">
import type { ResultItem } from '@/types/result.d.ts'
import { useI18n } from 'vue-i18n'
import ResultCard from './ResultCard.vue'

interface Props {
  retrying: Set<number>
  imageTaskIds: Set<number>
  picked: ResultItem[]
  results: ResultItem[]
  isLoading: boolean
}

defineProps<Props>()
const { t } = useI18n()

const emit = defineEmits<{
  (e: 'retry', item: ResultItem): void
  (e:'settings',item:ResultItem):void
  (e:'pick',item:ResultItem):void
  (e:'history',item:ResultItem):void
  (e: 'toggle-block', item: ResultItem): void
  (e: 'assess-risk', item: ResultItem): void
  (e: 'cleanup', item: ResultItem): void
  (e: 'discuss-item', item: ResultItem): void
}>()
const skeletonItems = Array.from({ length: 8 }, (_, index) => index)
</script>

<template>
  <div :aria-busy="isLoading">
    <div
      v-if="isLoading"
      class="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4"
      aria-live="polite"
    >
      <div
        v-for="item in skeletonItems"
        :key="item"
        class="app-surface overflow-hidden"
      >
        <div class="aspect-[4/3] animate-pulse bg-slate-200/70"></div>
        <div class="space-y-3 p-4">
          <div class="h-5 w-4/5 animate-pulse rounded bg-slate-200/70"></div>
          <div class="h-7 w-1/3 animate-pulse rounded bg-slate-200/70"></div>
          <div class="rounded-xl border border-slate-100 bg-slate-50/80 p-3">
            <div class="h-4 w-1/2 animate-pulse rounded bg-slate-200/70"></div>
            <div class="mt-3 h-2 w-full animate-pulse rounded bg-slate-200/70"></div>
            <div class="mt-3 h-4 w-full animate-pulse rounded bg-slate-200/70"></div>
            <div class="mt-2 h-4 w-3/4 animate-pulse rounded bg-slate-200/70"></div>
          </div>
        </div>
      </div>
    </div>
    <div v-else-if="results.length === 0" class="app-surface text-center py-12 text-gray-500">
      {{ t('results.grid.empty') }}
    </div>
    <div v-else class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-6">
      <ResultCard v-for="item in results"
        :key="`${item._record_id ?? item.商品信息.商品ID}:${item._observed_at ?? ''}:${item.ai_analysis?.decision?.code ?? ''}:${item.ai_analysis?.text_only_retry ?? false}:${item.ai_analysis?.retry_image_count ?? 0}`"
        :allow-images="item._task_id != null && imageTaskIds.has(item._task_id)"
        :retry-busy="retrying.size > 0"
        :item="item" :picked="picked.includes(item)" :retrying="item._record_id != null && retrying.has(item._record_id)"
        @settings="emit('settings',$event)" @retry="emit('retry', $event)" @pick="emit('pick',$event)" @history="emit('history',$event)"
        @toggle-block="emit('toggle-block', $event)" @assess-risk="emit('assess-risk', $event)"
        @cleanup="emit('cleanup', $event)" @discuss-item="emit('discuss-item', $event)" />
    </div>
  </div>
</template>
