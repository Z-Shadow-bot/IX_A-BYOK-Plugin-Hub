<script setup lang="ts">
import { computed, ref } from 'vue'
import { ChevronDown, Columns2, ExternalLink, Sparkles, SlidersHorizontal } from 'lucide-vue-next'
import { types } from '@/utils/productType.js'
import type { Shortlist, ShortlistItem } from '@/types/result'
import { handleXianyuItemClick, xianyuItemUrl } from '@/lib/native'

const props = defineProps<{ groups: Shortlist[]; loading: boolean }>()
defineEmits<{ compare: [items: ShortlistItem[]]; settings: [taskId: number] }>()
const groupKey = (group: Shortlist) => JSON.stringify([group.task_id, group.task_name, group.kind])
const selected = ref('')
const active = computed(() => props.groups.find(g => groupKey(g) === selected.value) ?? props.groups[0])
const storageKey = 'buyer-shortlist-expanded'
const expanded = ref(true)
try {
  expanded.value = (localStorage.getItem(storageKey) ?? (window.innerWidth < 640 ? 'no' : 'yes')) === 'yes'
} catch { /* Storage may be disabled. */ }
function toggle() {
  expanded.value = !expanded.value
  try { localStorage.setItem(storageKey, expanded.value ? 'yes' : 'no') } catch { /* Optional preference */ }
}
</script>

<template>
  <section v-if="active" class="app-surface mb-2 min-w-0 overflow-hidden px-4 sm:px-5" :aria-busy="loading" aria-label="AI 精选">
    <div class="flex flex-wrap items-center justify-between gap-x-2 py-2">
      <button type="button" class="flex min-h-10 items-center gap-2 text-sm font-semibold text-slate-800"
        :aria-expanded="expanded" aria-controls="shortlist-content" @click="toggle">
        <Sparkles class="size-4 text-teal-700" />AI 精选
        <span class="text-xs font-normal text-slate-600">先问这 {{ active.items.length }} 件</span>
        <ChevronDown class="size-4 text-slate-500 transition-transform" :class="{ 'rotate-180': expanded }" />
      </button>
      <div class="flex flex-wrap items-center gap-2">
      <button type="button" :disabled="loading" @click="$emit('settings', active.task_id)" class="flex min-h-9 items-center gap-1.5 px-1 text-xs font-medium text-slate-600 hover:text-teal-800">
        <SlidersHorizontal class="size-3.5"/>评分与提醒
      </button>
      <button v-if="active.items.length > 1" type="button" :disabled="loading" @click="$emit('compare', active.items)"
        class="flex min-h-9 items-center gap-1.5 rounded-md bg-teal-50 px-3 text-xs font-semibold text-teal-800 hover:bg-teal-100 disabled:opacity-50">
        <Columns2 class="size-4" />对比这 {{ active.items.length }} 件
      </button>
      </div>
    </div>
    <div v-show="expanded" id="shortlist-content" class="border-t border-slate-100 pb-3">
      <select v-if="groups.length > 1" aria-label="选择对比组" class="mt-3 max-w-full rounded-md border bg-white p-1.5 text-sm"
        :value="groupKey(active)" @change="selected = ($event.target as HTMLSelectElement).value">
        <option v-for="group in groups" :key="groupKey(group)" :value="groupKey(group)">
          {{ group.task_name }} · {{ types[group.kind] }}
        </option>
      </select>
      <ol class="grid divide-y divide-slate-100 md:divide-x md:divide-y-0"
        :class="{ 'md:grid-cols-3': active.items.length === 3, 'md:grid-cols-2': active.items.length === 2 }">
        <li v-for="(item, index) in active.items" :key="item._record_id" class="min-w-0 py-3 md:px-4 md:first:pl-0 md:last:pr-0">
          <div class="flex items-center gap-x-2">
            <span class="grid size-5 place-items-center rounded-md bg-teal-700 text-xs font-bold text-white">{{ index + 1 }}</span>
            <strong class="text-base tabular-nums text-slate-900">{{ item.listed }}</strong>
            <span v-if="item.score != null" class="rounded-md bg-teal-50 px-1.5 py-0.5 text-xs font-bold tabular-nums text-teal-800">{{ item.score }} 分</span>
            <span class="min-w-0 flex-1 truncate text-xs text-slate-600" :title="item.cost">{{ item.cost }}</span>
            <a v-if="item.item_id && !loading" :href="xianyuItemUrl(null, item.item_id)"
              class="ml-auto inline-flex min-h-7 shrink-0 items-center gap-1 text-xs font-medium text-teal-800 hover:underline"
              target="_blank" rel="noopener noreferrer" :aria-label="'在闲鱼查看第 ' + (index + 1) + ' 件商品'"
              @click="handleXianyuItemClick($event, xianyuItemUrl(null, item.item_id))">
              看商品<ExternalLink class="size-3" />
            </a>
          </div>
          <button type="button" class="my-1.5 block w-full text-left text-sm font-medium leading-5 text-slate-800 hover:text-teal-800 hover:underline"
            :title="'查看价格与变化 · ' + item.title" :disabled="loading" @click="$emit('compare', [item])">
            <span class="line-clamp-2 break-words">{{ item.title }}</span>
          </button>
          <p class="break-words text-xs leading-5 text-slate-600">{{ item.reason }}</p>
          <p class="mt-1 break-words text-xs leading-5 text-amber-900"><strong>{{ item.label }}</strong>　{{ item.check }}</p>
        </li>
      </ol>
      <p class="text-xs leading-5 text-slate-500">按 AI 综合分排出询问顺序。分数越高越值得先问，原装等条件仍需核实。</p>
    </div>
  </section>
</template>
