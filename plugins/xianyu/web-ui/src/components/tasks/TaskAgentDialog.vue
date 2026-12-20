<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import { Sparkles, MessageCircle, FileText, ShieldCheck, Send, WandSparkles, Check, LoaderCircle } from 'lucide-vue-next'
import type { Task } from '@/types/task.d.ts'
import ScoreSettings from '@/components/results/ScoreSettings.vue'
import type { ScoreWeights } from '@/types/result'
import { http } from '@/lib/http'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'

const props = defineProps<{ open: boolean; task: Task; initialMessage?: string; focusRecordId?: number|null }>()
const emit = defineEmits<{ (e: 'update:open', value: boolean): void; (e: 'applied'): void; (e: 'scored'): void }>()
const weights = ref<ScoreWeights>()
const tuning = ref(false)
type ChatMessage = { role: 'user' | 'assistant'; content: string }
const history = ref<ChatMessage[]>([])
const message = ref(props.initialMessage || '')
const busy = ref(false)
const error = ref('')
const notice = ref('')
const currentDescription = ref('')
const currentCriteria = ref('')
const draft = ref<{ description: string; criteria: string; revision: string } | null>(null)
type CompareRow = {id:number; is_focus?:boolean; old_reason?:string; title:string; old:boolean; new:boolean; reason:string}
const comparison=ref<CompareRow[]|null>(null)
const undo=ref<typeof draft.value>(null)
const undoKey=`buyer-policy-undo:${props.task.id}`
try { undo.value=JSON.parse(localStorage.getItem(undoKey) || 'null') } catch { /* unavailable */ }
watch(draft,()=>{comparison.value=null},{deep:true,flush:'sync'})
async function preview() {
  if(!draft.value) return
  comparison.value=null
  if(props.focusRecordId===null){error.value='当前商品缺少已保存的记录编号，请刷新结果后再试；不会用其他商品代替。';return}
  const body=JSON.stringify({...draft.value,focus_record_id:props.focusRecordId})
  busy.value=true; error.value=''; comparison.value=null
  try { const response=await http(`/api/task-agent/${props.task.id}/preview`,{method:'POST',headers:{'Content-Type':'application/json'},body}); if(body===JSON.stringify({...draft.value,focus_record_id:props.focusRecordId})) comparison.value=response.rows }
  catch(e) {error.value=(e as Error).message} finally {busy.value=false}
}
async function restore() {
  if(!undo.value) return
  busy.value=true; error.value=''
  try { await http(`/api/task-agent/${props.task.id}/apply`,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(undo.value)}); undo.value=null; try {localStorage.removeItem(undoKey)} catch {} draft.value=null; notice.value='已恢复前一版需求与标准。'; await loadContext(); emit('applied') }
  catch(e) {error.value=(e as Error).message} finally {busy.value=false}
}
const draftNeedsRefresh = ref(false)
const inputStyle = 'w-full rounded-xl border border-slate-200 bg-white px-4 py-3 text-sm text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-400/50 focus:border-blue-400'
const conversation = ref<HTMLElement | null>(null)
watch(() => [history.value.length, busy.value], async () => { await nextTick(); if (conversation.value) conversation.value.scrollTop = conversation.value.scrollHeight })

async function loadContext() {
  try {
    const data = await http(`/api/task-agent/${props.task.id}`)
    currentDescription.value = data.description; currentCriteria.value = data.criteria
  } catch (e) { error.value = (e as Error).message }
}
onMounted(loadContext)

async function send(makeProposal: boolean) {
  const text = message.value.trim() || (makeProposal && history.value.length ? '请根据我们前面的对话生成完整修改草案。' : '')
  if (!text) { error.value = '请先输入问题或希望调整的内容。'; return }
  error.value = ''; notice.value = ''; busy.value = true
  try {
    const response = await http(`/api/task-agent/${props.task.id}/chat`, {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ message: text, history: history.value.slice(-12).map(m => ({ ...m, content: m.content.slice(0, 3000) })), make_proposal: makeProposal, working_draft: draft.value }),
    })
    weights.value = response.score_weights
    history.value.push({ role: 'user', content: text }, { role: 'assistant', content: response.reply })
    message.value = ''
    if (makeProposal) { draft.value = { description: response.description, criteria: response.criteria, revision: response.revision }; draftNeedsRefresh.value = false }
    else if (draft.value) { draftNeedsRefresh.value = true; notice.value = '对话已更新，请重新生成草案后应用。' }
  } catch (e) { error.value = (e as Error).message }
  finally { busy.value = false }
}
async function apply() {
  if (!draft.value || draftNeedsRefresh.value) return
  error.value = ''; notice.value = ''; busy.value = true
  try {
    const data = await http(`/api/task-agent/${props.task.id}/apply`, {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(draft.value),
    })
    undo.value=data.undo || null; try { localStorage.setItem(undoKey,JSON.stringify(undo.value)) } catch {}
    notice.value = data.message; draft.value = null
    await loadContext(); emit('applied')
  } catch (e) { error.value = (e as Error).message }
  finally { busy.value = false }
}
</script>
<template>
  <Dialog :open="open" @update:open="emit('update:open', $event)">
    <DialogContent class="agent-dialog max-h-[92dvh] gap-0 overflow-y-auto border-0 bg-[#f7f9fc] p-0 sm:max-w-[820px] sm:rounded-2xl">
      <DialogHeader class="agent-hero px-5 pb-5 pt-6 text-left sm:px-7 sm:pt-7">
        <div class="mb-4 flex items-center gap-2 text-[11px] font-semibold tracking-[0.12em] text-blue-700"><span class="flex h-7 w-7 items-center justify-center rounded-lg bg-blue-600 text-white"><Sparkles class="h-4 w-4" /></span> AI 需求助手</div>
        <DialogTitle class="pr-8 text-xl font-bold tracking-tight text-slate-900 sm:text-2xl">一起完善你的选购标准</DialogTitle>
        <DialogDescription class="mt-2 max-w-xl text-sm leading-6 text-slate-600">正在为「{{ task.task_name }}」调整需求。先说出你的想法，再检查并应用 AI 生成的草案。</DialogDescription>
      </DialogHeader>
      <div class="space-y-4 px-5 pb-6 sm:px-7 sm:pb-7">
        <div class="flex items-start gap-2.5 rounded-xl border border-blue-100 bg-blue-50/70 px-3.5 py-3 text-xs leading-5 text-slate-600"><ShieldCheck class="mt-0.5 h-4 w-4 shrink-0 text-blue-600" /><p>对话和任务标准会发送至已配置的模型服务，可能产生费用。请勿输入 Cookie、验证码或密码；对话仅在此窗口保留。</p></div>
        <details class="agent-details group rounded-xl border border-slate-200 bg-white px-4 py-3 text-sm"><summary class="flex cursor-pointer items-center gap-2 font-semibold text-slate-700"><FileText class="h-4 w-4 text-slate-400" />查看当前需求与分析标准<span class="ml-auto text-xs font-normal text-slate-400">点击展开</span></summary><p class="mt-3 whitespace-pre-wrap text-slate-700">{{ currentDescription || '正在读取…' }}</p><pre class="mt-3 max-h-52 overflow-auto whitespace-pre-wrap break-words rounded-lg bg-slate-50 p-3 text-xs leading-5 text-slate-600">{{ currentCriteria }}</pre></details>
        <section aria-label="对话记录" class="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div class="flex items-center gap-2 border-b border-slate-100 px-4 py-3 text-sm font-semibold text-slate-700"><MessageCircle class="h-4 w-4 text-blue-600" />对话<span class="ml-auto text-xs font-normal text-slate-400">{{ history.length ? '当前会话' : '从一个想法开始' }}</span></div>
          <div ref="conversation" class="max-h-72 min-h-[150px] space-y-4 overflow-y-auto bg-[#f8faff] p-4" aria-live="polite">
            <div v-if="!history.length" class="flex gap-3 py-2"><div class="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-blue-600 text-white"><Sparkles class="h-4 w-4" /></div><div class="max-w-lg rounded-2xl rounded-tl-sm border border-slate-100 bg-white p-4 text-sm leading-6 text-slate-600 shadow-sm"><p class="mb-1 font-semibold text-slate-800">你好，我可以帮你调整选购标准。</p><p>例如：信用好、交易多的卖家不应被过度怀疑；代下单请重点核对门店、有效期和退款条件。</p></div></div>
            <div v-for="(entry, index) in history" :key="index" class="flex gap-2.5" :class="entry.role === 'user' ? 'justify-end' : 'justify-start'"><div v-if="entry.role === 'assistant'" class="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-blue-600 text-white"><Sparkles class="h-4 w-4" /></div><div class="max-w-[88%] whitespace-pre-wrap break-words rounded-2xl px-4 py-3 text-sm leading-6" :class="entry.role === 'user' ? 'rounded-tr-sm bg-blue-600 text-white' : 'rounded-tl-sm border border-slate-100 bg-white text-slate-700 shadow-sm'"><span class="sr-only">{{ entry.role === 'user' ? '你' : 'AI 助手' }}：</span>{{ entry.content }}</div></div>
            <p v-if="busy" class="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle class="h-4 w-4 animate-spin" />正在处理，请稍候…</p>
          </div>
          <div class="space-y-3 border-t border-slate-100 p-4"><label class="block text-sm font-semibold text-slate-700">你的问题或修改要求<textarea v-model="message" :class="inputStyle" class="mt-2 resize-y" rows="3" maxlength="3000" placeholder="告诉我你想买什么，或哪些判断需要调整…"></textarea></label><div class="flex flex-wrap items-center gap-2"><Button :disabled="busy || !message.trim()" class="rounded-xl px-4" @click="send(false)"><Send class="mr-2 h-4 w-4" />发送消息</Button><Button variant="outline" :disabled="busy || (!message.trim() && !history.length)" class="rounded-xl border-slate-200 bg-white" @click="send(true)"><WandSparkles class="mr-2 h-4 w-4 text-blue-600" />生成修改草案</Button><span class="ml-auto text-xs text-slate-400">草案确认后才会生效</span></div></div>
        </section>
        <div class="flex flex-wrap items-center justify-between gap-1 text-xs">
          <span class="text-slate-600">{{ weights ? 'AI 提出了新权重，预演确认后才会应用。' : '只想改变商品排序？可直接调整权重。' }}</span>
          <button type="button" :disabled="busy" class="py-2 font-semibold text-teal-800 hover:underline" @click="tuning=true">{{ weights ? '预演 AI 评分建议' : '评分与提醒' }} ›</button>
        </div>
        <ScoreSettings v-if="tuning" :task-id="task.id" :focus="focusRecordId" :suggestion="weights" @close="tuning=false" @applied="weights=undefined;emit('scored')" />
        <p v-if="error" role="alert" class="rounded-xl border border-rose-200 bg-rose-50 p-3 text-sm text-rose-700">{{ error }}</p><p v-if="notice" role="status" class="rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-700">{{ notice }}</p>
        <Button v-if="undo" variant="outline" :disabled="busy" @click="restore">撤回上次应用，恢复前一版标准</Button>
        <section v-if="draft" class="space-y-4 rounded-2xl border border-blue-200 bg-white p-4 shadow-sm sm:p-5">
          <div class="flex items-start gap-3"><div class="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-blue-50 text-blue-600"><FileText class="h-4 w-4" /></div><div><h3 class="font-bold text-slate-900">待应用草案</h3><p class="mt-1 text-xs leading-5 text-slate-500">请检查并按需修改，仅更新当前任务的需求与分析标准。</p></div></div>
          <label class="block text-sm font-semibold text-slate-700">购买需求<textarea v-model="draft.description" :class="inputStyle" class="mt-2" rows="4" maxlength="6000"></textarea></label>
          <label class="block text-sm font-semibold text-slate-700">完整分析标准<textarea v-model="draft.criteria" :class="inputStyle" class="mt-2" rows="12" maxlength="30000"></textarea></label>
          <Button variant="outline" :disabled="busy || draftNeedsRefresh || !draft.description.trim() || !draft.criteria.trim()" @click="preview">用历史商品预演</Button>
          <p class="text-xs text-slate-500">会向已配置的 AI 发送本任务最多 6 条商品的文字摘要。本次未复核图片；不会写回历史结果。<span v-if="focusRecordId">当前纠错商品排第一，其余只选相关历史记录。</span></p>
          <div v-if="comparison !== null" class="space-y-2 text-sm" aria-live="polite"><strong>{{ comparison.length ? `历史样本 ${comparison.length} 条，判断改变 ${comparison.filter(r=>r.old!==r.new).length} 条` : '此任务暂无可对比的 AI 商品记录。' }}</strong><div v-for="row in comparison" :key="row.id" class="rounded border p-2"><p v-if="row.is_focus" class="font-semibold text-teal-700">当前纠错商品</p><p class="line-clamp-2">{{ row.title }}</p><div class="grid grid-cols-2 gap-2 font-semibold"><span>原判断：{{row.old?'推荐':'未推荐'}}</span><span>新判断：{{row.new?'推荐':'未推荐'}}</span></div><p v-if="row.old_reason" class="text-slate-600">原判断依据：{{row.old_reason}}</p><p>新判断依据：{{row.reason}}</p></div></div>
          <p class="text-xs leading-5 text-slate-500">新标准在下一次启动任务时生效；正在运行的任务和历史结果不会立即改变。</p><Button :disabled="busy || draftNeedsRefresh || !draft.description.trim() || !draft.criteria.trim()" class="rounded-xl" @click="apply"><Check class="mr-2 h-4 w-4" />应用到当前任务</Button>
        </section>
      </div>
    </DialogContent>
  </Dialog>
</template>
<style scoped>
.agent-hero { background: linear-gradient(120deg, #edf4ff 0%, #f7f9fc 64%, #eefbf7 100%); }
.agent-details summary { list-style: none; }
.agent-details summary::-webkit-details-marker { display: none; }
</style>
