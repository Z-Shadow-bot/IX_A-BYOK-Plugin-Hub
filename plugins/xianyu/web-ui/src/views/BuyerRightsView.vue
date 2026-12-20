<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ShieldCheck, ClipboardList, Send, Copy, LoaderCircle } from 'lucide-vue-next'
import { Button } from '@/components/ui/button'
import { http } from '@/lib/http'
type Guide={ stages:Record<string,[string,string]>;goods:Record<string,[string,string]>;sources:{label:string;kind:string;url:string;note:string}[] }
type Advice={reply:string;timeline:string[];next_steps:string[];missing:string[];draft:string}
type Turn={user:string; stage:string; goal:string; answer:Advice}
const guide=ref<Guide>(), stage=ref('received'), goods=ref('physical'), goal=ref('退货退款')
const goals=['退货退款','换货或补发','未交付退款','协商部分退款','提交平台说明','先了解怎么办']
const text=ref(''), turns=ref<Turn[]>([]), busy=ref(false), error=ref(''), copyStatus=ref(''), draft=ref(''), confirmClear=ref(false)
const latest=computed(()=>turns.value[turns.value.length-1]?.answer)
async function load(){error.value='';try{guide.value=await http('/api/buyer-rights/guide')}catch{error.value='流程指引加载失败，请重试。'}}
import { transfer } from '@/utils/rightsTransfer'
onMounted(()=>{text.value=transfer.text;transfer.text='';void load()})
async function send(){
 const user=text.value.trim();if(!user||busy.value)return
 error.value='';copyStatus.value='';busy.value=true
 try{const history=turns.value.slice(-6).flatMap(t=>[{role:'user',content:`[${t.stage}；${t.goal}] ${t.user}`.slice(0,4000)},{role:'assistant',content:[t.answer.reply,...t.answer.timeline,...t.answer.missing,'上轮草稿：'+t.answer.draft].join('\n').slice(0,4000)}]);const a=await http('/api/buyer-rights/chat',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({stage:stage.value,goods:goods.value,goal:goal.value,message:user,history})}) as Advice
 turns.value.push({user,stage:guide.value?.stages[stage.value]?.[0]||stage.value,goal:goal.value,answer:a});draft.value=a.draft; text.value=''
 }catch(e){error.value=(e as Error).message}finally{busy.value=false}
}
async function copy(){try{await navigator.clipboard.writeText(draft.value);copyStatus.value='已复制，可回到本人闲鱼订单核对后提交。'}catch{copyStatus.value='请手动选择草稿并复制。'}}
function clear(){turns.value=[];text.value='';draft.value='';error.value='';copyStatus.value='';confirmClear.value=false}
const field='mt-1.5 w-full rounded-xl border border-slate-200 bg-white p-2.5 text-sm text-slate-900'
</script>
<template><main class="mx-auto max-w-5xl space-y-5 pb-8">
<header class="rounded-2xl border border-teal-100 bg-gradient-to-r from-teal-50 to-white p-5 sm:p-7"><div class="flex items-center gap-2 text-sm font-semibold text-teal-700"><ShieldCheck class="h-5 w-5"/> 买家售后</div><h1 class="mt-2 text-2xl font-bold tracking-tight">买家维权助手</h1><p class="mt-2 text-sm text-slate-600">把订单经过说清楚，我帮你整理已有事实、待补证据和可编辑的沟通稿。</p></header>
<p v-if="error" role="alert" class="rounded-xl bg-rose-50 p-3 text-sm text-rose-800">{{error}} <button v-if="!guide" class="underline" @click="load">重新加载</button></p>
<template v-if="guide"><section class="rounded-2xl border bg-white p-5"><h2 class="font-semibold">这笔交易到哪一步了？</h2><fieldset class="mt-3 grid gap-3 sm:grid-cols-3" :disabled="busy"><label class="text-sm">订单阶段<select v-model="stage" :class="field"><option v-for="(v,k) in guide.stages" :key="k" :value="k">{{v[0]}}</option></select></label><label class="text-sm">商品类型<select v-model="goods" :class="field"><option v-for="(v,k) in guide.goods" :key="k" :value="k">{{v[0]}}</option></select></label><label class="text-sm">希望怎么处理<select v-model="goal" :class="field"><option v-for="g in goals" :key="g">{{g}}</option></select></label></fieldset>
<div class="mt-4 rounded-xl bg-teal-50 p-3 text-sm leading-6 text-teal-950"><b>现在可以做</b><p>{{guide.stages[stage]?.[1]}}</p><p class="mt-1">{{guide.goods[goods]?.[1]}}</p></div></section>
<section class="space-y-4 rounded-2xl border bg-white p-5"><div class="flex items-center justify-between"><h2 class="flex items-center gap-2 font-semibold"><ClipboardList class="h-5 w-5"/> 我的维权记录</h2><button v-if="turns.length || text" :disabled="busy" class="text-xs underline" @click="confirmClear=true">清空本次记录</button></div>
<div v-if="confirmClear" class="rounded-xl bg-amber-50 p-3 text-sm">清空本页的对话和草稿？ <button class="mx-2 underline" @click="clear">确认清空</button><button @click="confirmClear=false">取消</button></div>
<div v-for="(t,i) in turns" :key="i" class="space-y-2 text-sm"><div class="ml-auto max-w-[90%] whitespace-pre-wrap break-words rounded-xl bg-slate-100 p-3"><span class="block text-xs text-slate-500">我 · {{t.stage}}</span>{{t.user}}</div><p class="whitespace-pre-wrap rounded-xl border p-3">{{t.answer.reply}}</p><details v-if="i<turns.length-1"><summary class="cursor-pointer text-xs">查看这轮整理</summary><p v-for="v in [...t.answer.timeline,...t.answer.next_steps,...t.answer.missing]" :key="v" class="text-xs">· {{v}}</p></details></div>
<div v-if="latest" class="grid gap-3 text-sm md:grid-cols-3"><div v-for="(group,k) in { '已陈述的经过':latest.timeline, '下一步':latest.next_steps, '待补材料':latest.missing }" :key="k" class="rounded-xl bg-slate-50 p-3"><h3 class="font-semibold">{{k}}</h3><ol class="mt-2 list-decimal space-y-1 pl-4"><li v-for="v in group" :key="v">{{v}}</li></ol><p v-if="!group.length" class="text-xs text-slate-500">目前没有可列出的内容。</p></div></div>
<div v-if="latest?.draft" class="rounded-xl border border-teal-200 p-3"><label class="text-sm font-semibold">可编辑的沟通 / 申诉草稿<textarea v-model="draft" rows="5" :class="field" @input="copyStatus=''"/></label><Button variant="outline" size="sm" :disabled="!draft.trim()" @click="copy"><Copy class="mr-1 h-4 w-4"/>复制草稿</Button><span role="status" class="ml-2 text-xs">{{copyStatus}}</span></div>
<form @submit.prevent="send"><label class="text-sm font-semibold">{{turns.length?'补充进展或追问':'描述发生了什么'}}<textarea v-model="text" :disabled="busy" maxlength="3000" rows="4" :class="field" placeholder="例如：买的是可兑柠檬水的券，指定门店核销页却没有该选项。券未使用，卖家拒退。我有商品页和核销页截图。"/></label><p class="my-2 text-xs leading-5 text-slate-500">只写经过和材料说明，不上传原件。点击发送会把文字及近期对话交给已配置的 AI；请先删去姓名、地址、订单号、券码等隐私。离开页面不保留记录，请及时复制需要的草稿。</p><Button :disabled="busy || !text.trim() || confirmClear"><component :is="busy?LoaderCircle:Send" class="mr-2 h-4 w-4"/>{{busy?'正在整理…':'发送给维权助手'}}</Button></form></section>
<details class="rounded-xl border bg-white p-4"><summary class="cursor-pointer text-sm font-semibold">方法和依据：平台协议与视频案例</summary><div v-for="s in guide.sources" :key="s.url" class="mt-3 text-sm"><a :href="s.url" target="_blank" rel="noopener noreferrer" class="font-medium text-teal-700 underline">{{s.label}}</a> · {{s.kind}}<p class="text-xs text-slate-600">{{s.note}}</p></div></details></template></main></template>
