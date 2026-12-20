<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ArrowRight, RotateCcw, SlidersHorizontal } from 'lucide-vue-next'
import { Dialog, DialogContent, DialogTitle, DialogDescription, DialogHeader } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import { http } from '@/lib/http'
import { types, type ProductType } from '@/utils/productType.js'
import type { ScoreWeights, ScorePolicy } from '@/types/result'

const props = defineProps<{ taskId: number; focus?: number | null; suggestion?: ScoreWeights }>()
const emit = defineEmits<{close: []; applied: [revision: string]}>()
type Settings = {task_name: string; current: ScorePolicy; previous: ScorePolicy | null; defaults: ScorePolicy; revision: string}
type Sample = {id: number; title: string; price: string; kind: ProductType; reason: string; focus: boolean;
  old_rank: number | null; new_rank: number | null; old_score: number | null; new_score: number | null}
type Preview = {rows: Sample[]; scored: number; visible: number; moved: number; before_alerts: number; after_alerts: number; preview_id: string}
const url = '/api/buyer-desk/scores/' + props.taskId
const settings = ref<Settings>()
const draft = ref<ScorePolicy>()
const result = ref<Preview>()
const busy = ref(false)
const error = ref('')
const notice = ref('')
const labels = {fit: '需求匹配', evidence: '商品依据', seller: '卖家信用', value: '性价比', terms: '交易条件'}
const presets: Record<string, ScoreWeights> = {
  '原装优先': {fit: 30, evidence: 35, seller: 20, value: 5, terms: 10},
  '价格优先': {fit: 30, evidence: 15, seller: 10, value: 35, terms: 10},
  '信用优先': {fit: 30, evidence: 15, seller: 35, value: 10, terms: 10},
}
const sum = computed(() => Object.values(draft.value?.weights || {}).reduce((n, v) => n + Number(v), 0))
const valid = computed(() => sum.value === 100 && draft.value && Object.values(draft.value.weights)
  .every(n => Number.isInteger(n) && n > 0))
const changed = computed(() => !!draft.value && !!settings.value &&
  (draft.value.threshold !== settings.value.current.threshold ||
    (Object.keys(labels) as (keyof ScoreWeights)[]).some(k => draft.value!.weights[k] !== settings.value!.current.weights[k])))
const body = computed(() => ({policy: draft.value, revision: settings.value?.revision, focus_record_id: props.focus ?? undefined}))
watch(draft, () => { result.value = undefined; error.value = ''; notice.value = '' }, {deep: true, flush: 'sync'})
function setDraft(p: ScorePolicy) { draft.value = {threshold: p.threshold, weights: {...p.weights}} }
async function run(action: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try { await action() } catch (e) { error.value = (e as Error).message } finally { busy.value = false }
}
function post(path: string, data: unknown) {
  return http(url + path, {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(data)})
}
onMounted(() => run(async () => {
  const data: Settings = await http(url)
  settings.value = data
  setDraft({...data.current, weights: props.suggestion || data.current.weights})
  if (props.suggestion) notice.value = '已填入 AI 建议的权重，提醒门槛保持原设置。'
}))
async function preview() {
  result.value = undefined
  result.value = await post('/preview', body.value)
}
async function apply() {
  if (!result.value || !valid.value || !changed.value) return
  const next: Settings = await post('/apply', {...body.value, preview_id: result.value.preview_id})
  settings.value = next
  setDraft(next.current)
  notice.value = '本任务的评分已更新。新提醒设置从下次运行起生效。'
  emit('applied', next.revision)
}
</script>
<template>
  <Dialog :open="true" @update:open="v => { if (!v && !busy) emit('close') }">
    <DialogContent class="max-h-[90dvh] w-[94vw] min-w-0 gap-3 overflow-y-auto rounded-xl p-4 sm:max-w-xl sm:p-6">
      <DialogHeader class="min-w-0 text-left">
        <DialogTitle class="flex items-center gap-2"><SlidersHorizontal class="size-4 text-teal-700" />评分与提醒</DialogTitle>
        <DialogDescription class="break-words text-xs">{{ settings?.task_name }} · 只调整本任务的询问顺序和新品提醒。</DialogDescription>
      </DialogHeader>
      <fieldset v-if="draft && settings" class="grid min-w-0 gap-3 text-sm" :disabled="busy">
        <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
          <button v-for="(preset,name) in presets" :key="name" class="rounded-md bg-teal-50 px-2.5 py-2 text-xs font-semibold text-teal-800 hover:bg-teal-100"
            @click="draft.weights = {...preset}">{{ name }}</button>
          <button class="py-2 text-xs text-slate-600 hover:underline" @click="draft.weights = {...settings.defaults.weights}">默认权重</button>
        </div>
        <div class="grid grid-cols-5 gap-1.5 sm:gap-3">
          <label v-for="(label,key) in labels" :key="key" class="min-w-0 text-center text-xs text-slate-600">
            {{ label }}
            <input v-model.number="draft.weights[key]" type="number" min="1" max="96" step="1" inputmode="numeric"
              class="mt-1 w-full rounded-md border border-slate-200 bg-white py-2 text-center text-sm font-semibold tabular-nums text-slate-800 focus:border-teal-600"/>
          </label>
        </div>
        <p class="text-xs leading-5" :class="valid ? 'text-slate-500' : 'text-amber-800'">
          合计 {{ sum }} / 100 · {{ valid ? '实物看图文与来源，券码看核销范围与期限，代下单看实付与取单，数字商品看交付与期限。' : '每项至少 1 分，用整数凑满 100 分。' }}
        </p>
        <div class="border-y border-slate-100 py-3">
          <label class="flex items-center gap-2 font-medium">
            <input type="checkbox" class="size-4 accent-teal-700" :checked="draft.threshold != null"
              @change="draft.threshold = ($event.target as HTMLInputElement).checked ? 75 : null"/>
            限制新品提醒最低分
            <strong v-if="draft.threshold != null" class="ml-auto tabular-nums text-teal-800">{{ draft.threshold }} 分</strong>
          </label>
          <input v-if="draft.threshold != null" v-model.number="draft.threshold" type="range" min="1" max="100" class="mt-3 w-full accent-teal-700" aria-label="新品提醒最低分"/>
          <p class="mt-1 text-xs leading-5 text-slate-500">{{ draft.threshold == null ? '沿用原有推荐提醒。' : '只提醒已推荐且达到分数的新品。' }}待核实商品不会触发推荐提醒，所有搜索结果照常保留。</p>
        </div>
        <div v-if="result" class="min-w-0 text-xs leading-5 text-slate-600" aria-live="polite">
          <p class="font-medium text-slate-800">可评分 {{ result.scored }} / {{ result.visible }} 件 · 同类排名变化 {{ result.moved }} 件</p>
          <p>按历史结果估算，符合提醒条件 {{ result.before_alerts }} → {{ result.after_alerts }} 件。</p>
          <p v-if="!result.scored">暂无可评分的商品，新设置仍可用于后续搜索。</p>
          <ol class="mt-1 divide-y divide-slate-100">
            <li v-for="row in result.rows" :key="row.id" class="flex min-w-0 items-center justify-between gap-2 py-2">
              <div class="min-w-0">
                <strong v-if="row.focus" class="mr-2 text-teal-800">当前商品</strong>
                {{ types[row.kind] }} · {{ row.price }}
                <span class="block truncate" :title="row.title">{{ row.title }}</span>
              </div>
              <div v-if="row.new_score != null" class="shrink-0 text-right tabular-nums">
                <strong class="flex items-center justify-end gap-1 text-sm text-teal-800">{{ row.old_score }} <ArrowRight class="size-3"/> {{ row.new_score }} 分</strong>
                第 {{ row.old_rank }} → {{ row.new_rank }} 名
              </div>
              <span v-else>暂不评分 · {{ row.reason }}</span>
            </li>
          </ol>
          <p v-if="result.scored > 6">最多展示 6 件，优先看名次变化。排名按本任务内的品类分别计算。</p>
        </div>
        <p v-if="notice" class="text-xs text-teal-800" role="status">{{ notice }}</p>
        <div class="sticky -bottom-4 z-10 flex flex-wrap items-center justify-end gap-2 border-t border-slate-100 bg-white py-2 sm:-bottom-6">
          <button v-if="settings.previous" class="mr-auto flex items-center gap-1 py-2 text-xs text-slate-600 hover:underline"
            @click="setDraft(settings.previous)"><RotateCcw class="size-3.5"/>恢复上一版</button>
          <Button variant="outline" size="sm" :disabled="!valid" @click="run(preview)">预演排名</Button>
          <Button size="sm" class="bg-teal-700 hover:bg-teal-800" :disabled="!result || !valid || !changed" @click="run(apply)">确认应用</Button>
        </div>
        <p class="text-xs text-slate-500">预演只用本地资料，确认后才生效，可恢复上一版。</p>
      </fieldset>
      <p v-if="busy" role="status" class="text-xs text-slate-500">处理中…</p>
      <p v-if="error" role="alert" class="break-words text-sm text-red-700">{{ error }}</p>
    </DialogContent>
  </Dialog>
</template>
