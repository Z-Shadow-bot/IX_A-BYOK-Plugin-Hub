<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { Check, Copy, MessageCircle, ShieldAlert } from 'lucide-vue-next'
import { getAllTasks } from '@/api/tasks'
import { types, detectType, type ProductType } from '@/utils/productType.js'
import { currentType, setMark } from '@/utils/buyerFeedback'
import { evaluateProduct } from '@/utils/productRisk.js'
import { productInputFromResult } from '@/utils/resultRiskAdapter.js'
import type { ResultItem } from '@/types/result'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'

const props = defineProps<{ open: boolean; item: ResultItem | null }>()
const emit = defineEmits<{ (e: 'update:open', value: boolean): void }>()
const source = computed(() => productInputFromResult(props.item))
const pastedListing = ref(''), reply = ref(''), manualType = ref<ProductType | ''>('')
const requirement = ref(''), taskStatus = ref('正在读取当前任务需求…')
onMounted(async () => {
  if (!props.item) return
  try {
    const matches = (await getAllTasks()).filter(t => t.task_name === props.item?.任务名称)
    if (matches.length === 1) requirement.value = matches[0]!.description?.trim() || ''
    taskStatus.value = '未找到对应的任务需求，已按商品信息整理。'
  } catch { taskStatus.value = '暂时读不到任务需求，已按商品信息整理。' }
})
const kind = computed<ProductType>(() => props.item ? currentType(props.item) : manualType.value || detectType(pastedListing.value))
function changeType(e: Event) {
  const type = (e.target as HTMLSelectElement).value as ProductType
  if (props.item) setMark(props.item, { type }); else manualType.value = type
}
const form = computed(() => ({ ...source.value, title: props.item ? source.value.title : pastedListing.value, productType: kind.value, tradeText: reply.value, requirement: requirement.value }))
const assessment = computed(() => evaluateProduct(form.value))
const ready = computed(() => !!props.item || !!pastedListing.value.trim() || !!manualType.value || !!reply.value.trim())
const message = computed(() => assessment.value.questions.join('\n'))
const copyStatus = ref('')
watch(message, () => { copyStatus.value = '' })
async function copyQuestions() {
  try { await navigator.clipboard.writeText(message.value); copyStatus.value = '已复制' }
  catch { copyStatus.value = '请选中上面的问句手动复制。' }
}
</script>
<template>
  <Dialog :open="open" @update:open="emit('update:open', $event)">
    <DialogContent class="block max-h-[90dvh] w-[calc(100%-1.25rem)] max-w-[640px] overflow-y-auto rounded-2xl border-0 bg-white p-0 shadow-xl">
      <DialogHeader class="border-b border-teal-100 bg-gradient-to-br from-teal-50 to-white px-5 py-5 pr-12 text-left sm:px-7">
        <div class="mb-1 flex items-center gap-2 text-xs font-semibold text-teal-700"><MessageCircle class="size-4"/> 买家核实清单 <span aria-hidden="true">·</span> {{ types[kind] }}</div>
        <DialogTitle class="text-2xl font-bold text-slate-950">下单前问什么</DialogTitle>
        <DialogDescription>{{ item ? '已带入这件商品的信息。挑还没确认的问题，发给卖家即可。' : '粘贴闲鱼商品文案，即可看到适合这件商品的问题。' }}</DialogDescription>
      </DialogHeader>
      <div class="space-y-4 px-5 py-5 sm:px-7">
        <label v-if="!item" class="block text-sm font-semibold">商品文案<textarea v-model="pastedListing" maxlength="5000" rows="3" class="mt-2 w-full rounded-xl border p-3 font-normal" placeholder="粘贴标题或描述，无需拆开填写"></textarea></label>
        <p v-if="ready && assessment.offerScope" class="rounded-lg bg-slate-50 p-3 text-sm"><b>{{assessment.offerScope.status==='mismatch'?'不符合购买需求':'交付物待核实'}}</b>：{{assessment.offerScope.note}}</p>
        <section v-if="ready && message" class="rounded-2xl border border-teal-200 p-4" aria-labelledby="seller-question-heading">
          <div class="mb-3 flex items-center justify-between gap-2"><h3 id="seller-question-heading" class="font-bold text-slate-900">可以直接问卖家</h3><Button type="button" size="sm" class="shrink-0 rounded-full bg-teal-700 text-white hover:bg-teal-800" @click="copyQuestions"><Check v-if="copyStatus==='已复制'" class="mr-1 size-4"/><Copy v-else class="mr-1 size-4"/>{{ copyStatus==='已复制' ? '已复制' : '复制问句' }}</Button></div>
          <ol class="space-y-3"><li v-for="(q,i) in assessment.questions" :key="q" class="flex gap-3 text-sm leading-6 text-slate-800"><span class="mt-0.5 flex size-5 shrink-0 items-center justify-center rounded-full bg-teal-50 text-xs font-bold text-teal-800">{{ i+1 }}</span>{{ q }}</li></ol>
          <p role="status" class="text-xs text-teal-700">{{ copyStatus }}</p>
        </section>
        <section v-else-if="ready" class="rounded-xl border border-amber-300 bg-amber-50 p-4" aria-live="polite"><h3 class="flex items-center gap-2 font-semibold"><ShieldAlert class="size-4"/>{{ assessment.warningTitle }}</h3><p class="mt-2 text-sm">{{ assessment.recommendation }}</p></section>
        <div v-if="assessment.signals.length" class="space-y-2 text-sm text-amber-900"><p v-for="s in assessment.signals" :key="s.title+s.evidence"><b>{{ s.title }}</b>：匹配到“{{ s.evidence }}”。{{ s.advice }}</p></div>
        <div v-if="item" class="rounded-xl bg-slate-50 p-3 text-sm"><p class="line-clamp-2 font-medium text-slate-800">{{ source.title }}</p><div class="mt-2 flex flex-wrap gap-x-3 text-xs text-slate-600"><b v-if="source.price">¥{{ source.price }}</b><span v-if="source.sellerCredit">{{ source.sellerCredit }}</span><span v-if="source.reviewCount">{{ source.reviewCount }} 条评价</span></div>
          <details class="mt-2"><summary class="cursor-pointer text-xs font-medium text-teal-800">查看任务需求和商品资料</summary><dl class="mt-2 space-y-1 text-xs leading-5"><dt class="font-semibold">当前任务需求</dt><dd>{{ requirement || taskStatus }}</dd><dt class="font-semibold">商品描述</dt><dd class="whitespace-pre-wrap">{{ source.description || '这条历史记录未单独保存描述，已使用上方商品文案。' }}</dd></dl></details>
        </div>
        <details class="rounded-xl border px-4 py-3"><summary class="cursor-pointer text-sm font-medium">补充卖家回复或纠正类型 <span class="text-xs text-slate-500">（可选）</span></summary>
          <label class="mt-3 block text-sm">交付类型<select :value="kind" @change="changeType" class="mt-1 w-full rounded-lg border bg-white p-2"><option v-for="(label,id) in types" :key="id" :value="id">{{label}}</option></select></label>
          <label class="mt-3 block text-sm">卖家回复<textarea v-model="reply" rows="2" maxlength="5000" class="mt-1 w-full rounded-lg border p-2" placeholder="可粘贴聊天原话，自动检查可疑话术"></textarea></label><p v-if="reply.trim() && assessment.serious" role="alert" class="my-2 rounded-lg bg-amber-50 px-3 py-2 text-sm font-semibold text-amber-900">{{ assessment.warningTitle }}。{{ assessment.recommendation }}</p><p class="text-xs text-slate-500">回复只在本浏览器内分析。</p>
        </details>
      </div>
    </DialogContent>
  </Dialog>
</template>
