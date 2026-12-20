<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Scale, Sparkles, Save, History, LoaderCircle } from 'lucide-vue-next'
import { Dialog, DialogContent, DialogTitle, DialogDescription, DialogHeader } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import ScoreSettings from './ScoreSettings.vue'
import { http } from '@/lib/http'
import { getAllTasks } from '@/api/tasks'
import { transfer } from '@/utils/rightsTransfer'
import type { Task } from '@/types/task'
import type { ResultItem } from '@/types/result'

const props=defineProps<{items:Pick<ResultItem, '_record_id'>[],filename:string|null}>()
const emit=defineEmits<{close:[];scored:[]}>()
const tuning = ref(false)
const router=useRouter()
type Snapshot={time:string,title:string,price:string,description?:string}
type Column={name:string,fields:Record<string,string>,history:Snapshot[],warning:string|null,watching:boolean,record:number}
type Plan={terms:string[],preference:string,shared:Record<string,string>,stats:string,revision:string,skipped:{id:string,title:string,reason:string}[]}
type Review={missing:number,checks:number,unknown:number,positives:number,wrong_hide:number,missed_hide:number,false_alarm:number,missed_alarm:number}
const report=ref<Record<string,Review>>()
const scopes={all:'所有商品',physical:'实物',voucher:'券码',order:'代下单',digital:'数字商品'}
const scope=ref('all'), shared=ref<Record<string,string>>({})
const changed=computed(()=>JSON.stringify(shared.value)!==JSON.stringify(plan.value?.shared||{}))
async function review(){report.value=await http('/api/buyer-desk/review')}
const columns=ref<Column[]>([]), tasks=ref<Task[]>([]), task=ref<number>(), plan=ref<Plan>()
const terms=ref(''), preference=ref(''), prompt=ref(''), message=ref(''), error=ref(''), busy=ref(false)
const current=computed(()=>tasks.value.find(t=>t.id===task.value))
const fields=computed(()=>Array.from(new Set(columns.value.flatMap(c=>Object.keys(c.fields)))))
const detailFields = computed(() => fields.value.filter(key =>
  !['标价','信用','整单与交付','下一步','研判','AI 综合分'].includes(key)))
const selection={ids:props.items.map(item=>item._record_id),filename:props.filename}
const post=(path:string,body:unknown)=>http('/api/buyer-desk/'+path,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)})
async function run(action:()=>Promise<void>){
  if(busy.value)return
  busy.value=true;message.value='';error.value=''
  try{await action()}catch(e){error.value=(e as Error).message}finally{busy.value=false}
}
async function load(){
  plan.value=undefined;prompt.value=''
  if(task.value==null)return
  const data:Plan=await http('/api/buyer-desk/plan/'+task.value)
  plan.value=data;terms.value=data.terms.join('，');preference.value=data.preference
  shared.value={...data.shared};scope.value='all'
}
onMounted(()=>run(async()=>{
  if(props.items.length){columns.value=await post('compare',selection);return}
  tasks.value=await getAllTasks()
  const matches=tasks.value.filter(t=>t.keyword.replace(/ /g,'_')+'_full_data.jsonl'===props.filename)
  task.value=matches.length===1?matches[0]?.id:tasks.value.length===1?tasks.value[0]?.id:undefined
  await load()
}))
async function suggest(){
  const data=await post('suggest',{task_id:task.value,request:prompt.value})
  terms.value=data.terms.join('，');message.value=data.note
}
async function save(){
  const words=terms.value.split(/[，,\n]/).map(v=>v.trim()).filter(Boolean)
  if(words.length>2 || words.some(w=>w.length>48))throw new Error('最多追加两个词，每个不超过 48 字。')
  await post('plan/'+task.value,{revision:plan.value?.revision,terms:words,preference:preference.value,shared:changed.value?shared.value:undefined})
  await load();message.value='已保存，下次运行任务时生效。'
}
async function restore(id:string){
  await post('restore',{task_id:task.value,item_id:id})
  if(plan.value)plan.value.skipped=plan.value.skipped.filter(x=>x.id!==id)
  message.value='下次搜到这件商品时将跳过标题过滤。'
}
async function toggle(column:Column){
  const data=await post('watch',{filename:props.filename,record:column.record,enabled:!column.watching})
  column.watching=data.watching
  message.value=data.watching?'下次任务再次搜到时记录价格和描述变化。':'已停止追踪，保留已有记录。'
}
function rights(column:Column){
  transfer.text=('本地商品快照，标价并非订单实付。请帮我整理需要核实的变化：\n'+column.history.map(s=>`${s.time} ${s.title} ${s.price} ${s.description||''}`).join('\n')).slice(0,3800)
  void router.push({name:'BuyerRights'})
}
</script>
<template>
  <Dialog :open="true" @update:open="v=>{if(!v)emit('close')}">
    <DialogContent class="max-h-[88dvh] w-[94vw] min-w-0 overflow-y-auto rounded-lg p-4 sm:p-6" :class="items.length>1?'sm:max-w-4xl':'sm:max-w-xl'">
      <DialogHeader><DialogTitle>{{items.length>1?'商品对比':items.length?'价格与变化':'搜索方案'}}</DialogTitle>
        <DialogDescription>{{items.length?'来自已保存的商品资料，费用按卖家说明估算，以订单为准。':'原关键词保留，最多追加两个搜索词。'}}</DialogDescription>
      </DialogHeader>
      <div v-if="columns.length" class="min-w-0 divide-y sm:hidden">
        <article v-for="(column,index) in columns" :key="column.record" class="min-w-0 space-y-1.5 py-3 text-sm">
          <div class="flex flex-wrap items-baseline gap-2">
            <strong class="text-base text-teal-800">{{ index + 1 }} · {{ column.fields['标价'] }}</strong>
            <span v-if="column.fields['AI 综合分']" class="text-xs font-bold text-teal-800">{{ column.fields['AI 综合分'] }}</span>
            <span class="text-xs text-slate-600">{{ column.fields['整单与交付'] }}</span>
          </div>
          <h3 class="line-clamp-2 break-words font-semibold">{{ column.name }}</h3>
          <p class="text-xs text-slate-600">{{ column.fields['信用'] }}</p>
          <p v-if="column.warning" class="break-words text-sm font-semibold text-red-700">{{ column.warning }}</p>
          <p class="break-words text-xs leading-5 text-slate-700">
            <strong>{{ column.fields['研判'] || '下一步' }}</strong>　{{ column.fields['下一步'] }}
          </p>
          <details class="text-xs leading-5">
            <summary class="cursor-pointer py-1 font-medium text-teal-800">查看完整依据</summary>
            <p v-for="field in detailFields" :key="field" class="break-words">
              <strong>{{ field }}</strong>　{{ column.fields[field] || '未说明' }}
            </p>
          </details>
        </article>
      </div>
      <div v-if="columns.length" class="hidden min-w-0 overflow-x-auto sm:block">
        <table class="w-full table-fixed text-left text-sm" :style="{minWidth:(84+columns.length*148)+'px'}">
          <thead><tr><th class="w-[84px]">商品</th><th v-for="(c,i) in columns" :key="i"><span class="line-clamp-3" :title="c.name">{{c.name}}</span></th></tr></thead>
          <tbody><tr v-for="key in fields" :key="key"><th>{{key}}</th><td v-for="(c,i) in columns" :key="i" :class="{'font-semibold text-teal-700':key==='标价'||key==='AI 综合分','text-red-700':key==='交易'&&c.warning}">{{c.fields[key]||'未说明'}}</td></tr></tbody>
        </table>
      </div>
      <template v-if="items.length">
        <details v-for="(c,i) in columns" :key="i" class="min-w-0 border-t pt-3 text-sm" :open="columns.length===1">
          <summary class="cursor-pointer break-words"><History class="mr-1 inline size-4"/>{{ columns.length > 1 ? '商品 ' + (i+1) + ' · ' + c.fields['标价'] : c.name }} · {{c.history.length}} 条记录</summary>
          <ol class="my-3 space-y-3"><li v-for="(s,n) in c.history" :key="n" class="break-words"><span class="mr-3 text-xs text-slate-500">{{s.time}}</span><strong>{{s.price}}</strong><p>{{s.title}}</p><p v-if="s.description" class="text-slate-600">{{s.description}}</p></li></ol>
          <div class="flex flex-wrap gap-2"><Button variant="outline" :disabled="busy" :aria-pressed="c.watching" @click="run(()=>toggle(c))"><History/>{{c.watching?'停止追踪':'追踪变化'}}</Button><Button variant="outline" :disabled="!c.history.length" @click="rights(c)"><Scale/>带入维权草稿</Button></div>
        </details>
        <div v-if="columns.length>1" class="flex flex-wrap items-center gap-2">
          <Button :disabled="busy||columns.some(c=>c.warning!==null)" @click="run(async()=>{message=(await post('advice',selection)).note})"><Sparkles/>AI 比较优缺点</Button>
          <small class="text-slate-500">{{columns.some(c=>c.warning!==null)?'请先处理交易风险':'点击将调用配置的模型，可能产生费用'}}</small>
        </div>
      </template>
      <fieldset v-else class="grid min-w-0 gap-3 text-sm" :disabled="busy">
        <label>任务<select v-model="task" @change="run(load)"><option :value="undefined" disabled>{{tasks.length?'选择任务':'暂无任务'}}</option><option v-for="t in tasks" :key="t.id" :value="t.id">{{t.task_name}} · {{t.keyword}}</option></select></label>
        <template v-if="plan && current">
          <div class="flex items-end gap-2"><label class="min-w-0 flex-1">想找什么<input v-model="prompt" maxlength="600" :placeholder="current.description||current.keyword"/></label><Button variant="outline" @click="run(suggest)"><Sparkles/>生成草案</Button></div>
          <label>追加搜索词<input v-model="terms" placeholder="用逗号隔开，留空只搜原词"/></label>
          <label v-if="current.decision_mode==='ai'">本任务购买偏好<textarea v-model="preference" maxlength="400" rows="2" placeholder="例如：轻微划痕可以接受"/></label>
          <button v-if="current.decision_mode==='ai'" type="button" class="border-t pt-3 text-left font-medium text-teal-800" @click="tuning=true">评分与提醒 ›</button>
          <ScoreSettings v-if="tuning && task != null" :task-id="task" @close="tuning=false" @applied="revision => { if (plan) plan.revision = revision; emit('scored') }" />
          <details v-if="current.decision_mode==='ai'" class="min-w-0 border-t pt-3"><summary class="cursor-pointer">跨任务偏好</summary>
            <select v-model="scope" aria-label="偏好适用范围"><option v-for="(name,k) in scopes" :key="k" :value="k">{{name}}</option></select>
            <textarea v-model="shared[scope]" aria-label="跨任务偏好" rows="2" maxlength="300" placeholder="适用于所有相关 AI 任务，清空后保存即可取消"/>
          </details>
          <details class="border-t pt-3"><summary class="cursor-pointer">过滤记录与分析用量</summary><p class="my-2 text-slate-600">{{plan.stats}}</p>
            <p v-if="!plan.skipped.length">暂无跳过记录</p><div v-for="s in plan.skipped" :key="s.id" class="flex items-center justify-between gap-2 border-t py-2"><p class="min-w-0 break-words">{{s.title}}<br/><small>{{s.reason}}</small></p><Button variant="outline" @click="run(()=>restore(s.id))">恢复</Button></div>
          </details>
          <details class="min-w-0 border-t pt-3"><summary class="cursor-pointer">规则复核</summary>
            <Button class="my-2" variant="outline" @click="run(review)"><Scale/>复核本地留出样本</Button>
            <p v-if="report&&!Object.keys(report).length">本地未安装样本索引</p>
            <div v-for="(r,k) in report" :key="k" class="py-2 leading-6"><strong>{{k}}</strong> · {{r.checks}} 项可判，{{r.unknown}} 项未标注，缺少 {{r.missing}} 条记录<br/>误清 {{r.wrong_hide}} · 漏清 {{r.missed_hide}} · 误报 {{r.false_alarm}} · 漏报 {{r.positives?r.missed_alarm:'无风险正例，无法评估'}}</div>
          </details>
          <Button @click="run(save)"><Save/>{{changed?'保存方案及跨任务偏好':'确认保存'}}</Button>
        </template>
      </fieldset>
      <p v-if="busy" role="status" class="text-sm"><LoaderCircle class="inline size-4 animate-spin"/> 处理中</p>
      <p v-if="error" role="alert" class="break-words text-sm text-red-700">{{error}}</p>
      <p v-if="message" role="status" class="whitespace-pre-wrap break-words text-sm leading-6">{{message}}</p>
    </DialogContent>
  </Dialog>
</template>
<style scoped>
th,td{padding:10px 6px;vertical-align:top;overflow-wrap:anywhere;border-bottom:1px solid #e2e8f0}
th:first-child{position:sticky;left:0;background:white;color:#475569;font-weight:500}
input,select,textarea{display:block;width:100%;min-width:0;margin-top:5px;border:1px solid #cbd5e1;border-radius:6px;background:white;padding:8px}
label{min-width:0}
</style>
