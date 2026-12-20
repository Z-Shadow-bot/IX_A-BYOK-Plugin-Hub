<script setup lang="ts">
import { types, fitLabels, riskLabels } from '@/utils/productType.js'
import { currentType, setMark, markFor, type Feedback } from '@/utils/buyerFeedback'
import { ref, computed } from 'vue'
import { useI18n } from 'vue-i18n'
import type { ResultItem } from '@/types/result.d.ts'
import {
  Card,
  CardContent,
  CardFooter,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import Badge from '@/components/ui/badge/Badge.vue'
import { ExternalLink, TrendingUp, TrendingDown, Info, User, Clock, CheckCircle2, XCircle, AlertCircle, EyeOff, Eye, ImageOff } from 'lucide-vue-next'
import { formatDateTime } from '@/i18n'
import { Columns2, MessageCircle, Ellipsis, History, Check, RefreshCw } from 'lucide-vue-next'
import { assessRisk } from '@/utils/risk.js'
import { toSecureImageUrl } from '@/lib/media'
import { handleXianyuItemClick, xianyuItemUrl } from '@/lib/native'

interface Props {
  item: ResultItem
  picked?: boolean
  retrying?: boolean
  retryBusy?: boolean
  allowImages?: boolean
}

const props = defineProps<Props>()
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
const { t } = useI18n()

const info = props.item.商品信息
const seller = props.item.卖家信息
const hit = props.item.ai_analysis?.decision ? undefined : [info.商品标题,info.商品描述].flatMap(s=>assessRisk(s || '')).find(h=>h.level==='high')
const ai = hit ? {...props.item.ai_analysis,is_recommended:false,transaction_risk:'flagged' as const,risk_evidence:hit.evidence,reason:hit.title+'：'+hit.evidence,next_step:hit.advice} : props.item.ai_analysis
const more = ref(false)
const priceInsight = props.item.price_insight

const decision = props.item.ai_analysis?.decision
const isRecommended = !decision && ai?.analysis_source !== 'keyword' && ai?.is_recommended === true
const recommendationStatus = computed(() => {
  if (decision || hit) {
    const code = decision?.code ?? 'pause'
    const label = decision?.label ?? '暂停交易'
    if (code === 'pause') return { label, color: '', icon: XCircle, text: 'text-rose-700', bg: 'bg-rose-50' }
    if (code === 'verify') return { label, color: '', icon: AlertCircle, text: 'text-amber-800', bg: 'bg-amber-50' }
    if (code === 'priority') return { label, color: '', icon: CheckCircle2, text: 'text-emerald-700', bg: 'bg-emerald-50' }
    if (code === 'consider') return { label, color: '', icon: CheckCircle2, text: 'text-blue-700', bg: 'bg-blue-50' }
    return { label, color: '', icon: Info, text: 'text-slate-700', bg: 'bg-slate-50' }
  }
  if (ai?.analysis_source === 'keyword') return { label: ai.is_recommended ? '关键词命中' : '关键词未命中', color: '', icon: Info, text: 'text-slate-700', bg: 'bg-slate-50' }
  if (ai?.is_recommended === true) return { label: t('results.card.strongRecommend'), color: 'bg-emerald-500', icon: CheckCircle2, text: 'text-emerald-600', bg: 'bg-emerald-50' }
  if (ai?.is_recommended === false) return { label: t('results.card.notRecommended'), color: 'bg-rose-500', icon: XCircle, text: 'text-rose-600', bg: 'bg-rose-50' }
  return { label: t('results.card.pending'), color: 'bg-amber-500', icon: AlertCircle, text: 'text-amber-600', bg: 'bg-amber-50' }
})

// Xianyu CDN links come back as http://; upgrade them so the HTTPS workspace
// does not block them as mixed content.
const imageUrl = computed(() => toSecureImageUrl(info.商品图片列表?.[0] || info.商品主图链接 || ''))
const imageFailed = ref(false)
const itemUrl = computed(() => xianyuItemUrl(info.商品链接, info.商品ID))
function openItem(event: MouseEvent) {
  handleXianyuItemClick(event, itemUrl.value)
}
const crawlTime = props.item.爬取时间
  ? formatDateTime(props.item.爬取时间, { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' })
  : t('common.unknown')
const score = computed(() => props.item.decision_score)
const showNoScore = computed(() => !score.value && decision?.code === 'verify' && !isHidden.value && !props.item._observed_at)
const isHidden = computed(() => props.item._effective_hidden === true || props.item._status === 'hidden')
const failed = decision?.code === 'unassessed' && ai?.analysis_source === 'ai' && !!ai.error
const canRetry = computed(() => failed && !isHidden.value && !props.item._observed_at
  && props.item._task_id != null && props.item._task_id >= 0 && props.item._record_id != null)
const photoCount = ai?.retry_image_count ?? 0
const photoTotal = ai?.retry_image_total ?? photoCount
const canReview = computed(() => props.allowImages && !!imageUrl && ai?.text_only_retry
  && decision?.code === 'verify' && !isHidden.value && !props.item._observed_at && props.item._record_id != null)
const failureReason = ai?.error?.startsWith('AI响应格式')
  ? 'AI 返回格式有误，未能生成判断。' : 'AI 分析失败，商品资料已保存。'
const isRuleHidden = computed(() => props.item._hidden_reason === 'rule')
const canToggleBlock = computed(() => props.item._hidden_reason !== 'rule' && props.item._hidden_reason !== 'expired')
const hiddenLabel = computed(() => {
  if (props.item._hidden_reason === 'rule') return t('results.card.blacklisted')
  if (props.item._hidden_reason === 'expired') return t('results.card.expired')
  return t('results.card.hidden')
})

function feedback(value:Feedback) {
  if(value === '类型错了') { emit('cleanup',props.item); return }
  setMark(props.item,{feedback:value}); emit('discuss-item',props.item)
}
const expanded = ref(false)
</script>

<template>
  <Card class="mobile-result-card group flex flex-col h-full border-none shadow-glass hover:shadow-card-hover transition-all duration-300 rounded-2xl overflow-hidden bg-white/80 backdrop-blur-sm" :class="{ 'opacity-50': isHidden }">
    <!-- Image Header -->
    <div class="relative aspect-[4/3] overflow-hidden">
      <div v-if="!imageUrl || imageFailed" class="absolute inset-0 flex items-center justify-center bg-slate-100 text-slate-400" aria-hidden="true">
        <ImageOff class="w-7 h-7" />
      </div>
      <img
        v-else
        :src="imageUrl"
        :alt="info.商品标题"
        class="w-full h-full object-cover transition-transform duration-500 group-hover:scale-110"
        loading="lazy"
        referrerpolicy="no-referrer"
        @error="imageFailed = true"
      />
      <!-- Hidden overlay -->
      <div v-if="isHidden" class="absolute inset-0 bg-black/30 flex items-center justify-center">
        <span class="text-white/80 text-xs font-semibold uppercase tracking-wider">{{ hiddenLabel }}</span>
      </div>
      <!-- Overlays -->
      <div class="absolute top-3 left-3 flex gap-2">
        <Badge variant="secondary">{{ types[currentType(props.item)] }}</Badge>
        <Badge v-if="item.contact?.rank && !isHidden" class="border-none bg-teal-800 text-white">
          先问 · {{ item.contact.rank }}
        </Badge>
        <Badge v-if="isRecommended && !isHidden" variant="default" class="bg-emerald-500/90 backdrop-blur-md border-none shadow-sm">
          {{ t('results.card.curated') }}
        </Badge>
        <Badge v-if="isRuleHidden" variant="secondary" class="bg-slate-900/75 text-white border-none backdrop-blur-md shadow-sm">
          {{ t('results.card.blacklisted') }}
        </Badge>
      </div>
      <div class="absolute top-3 right-3 flex gap-1.5">
        <button
          v-if="canToggleBlock"
          type="button"
          @click="emit('toggle-block', props.item)"
          :aria-label="isHidden ? t('results.card.unblock') : t('results.card.block')"
          class="flex rounded-full bg-white/30 p-1.5 text-white backdrop-blur-md border border-white/40 shadow-sm opacity-100 transition-opacity sm:opacity-0 sm:group-hover:opacity-100 sm:focus-visible:opacity-100 hover:bg-white/50"
        >
          <EyeOff v-if="!isHidden" class="w-4 h-4" />
          <Eye v-else class="w-4 h-4" />
        </button>
         <a
           :href="itemUrl"
           target="_blank"
           rel="noopener noreferrer"
           :aria-label="t('results.card.detail')"
           class="hidden rounded-full bg-white/30 p-1.5 text-white backdrop-blur-md border border-white/40 shadow-sm opacity-100 transition-opacity sm:flex sm:opacity-0 sm:group-hover:opacity-100 sm:focus-visible:opacity-100"
           @click="openItem"
         >
            <ExternalLink class="w-4 h-4" />
         </a>
      </div>
    </div>

    <CardHeader class="p-4 pb-2">
      <div class="flex justify-between items-start gap-3">
        <CardTitle class="text-base font-semibold text-slate-800 line-clamp-2 leading-snug flex-grow h-10">
          <a :href="itemUrl" target="_blank" rel="noopener noreferrer" class="hover:text-primary transition-colors" @click="openItem">
            {{ info.商品标题 }}
          </a>
        </CardTitle>
      </div>
      <div class="mt-2 flex flex-wrap items-baseline gap-x-2 gap-y-1">
        <span class="text-2xl font-bold text-rose-600 tracking-tight">{{ info.当前售价 }}</span>
        <span v-if="info['商品原价']" class="text-xs text-slate-400 line-through mb-1">{{ info['商品原价'] }}</span>
        <span v-if="item.order_cost?.summary" class="text-xs leading-5"
          :class="item.order_cost.package !== 'single' || ['pickup','conflict','extra'].includes(item.order_cost.shipping)
            ? 'font-medium text-amber-900' : 'text-slate-600'">{{ item.order_cost.summary }}</span>
      </div>
    </CardHeader>

    <CardContent class="p-4 pt-2 flex-grow">
      <!-- AI Insight Section -->
      <div class="rounded-xl p-3 border border-slate-100" :class="recommendationStatus.bg">
        <div class="mb-2 flex flex-wrap items-center justify-between gap-x-1 gap-y-1">
          <div class="flex items-center gap-2">
            <component :is="recommendationStatus.icon" class="w-4 h-4" :class="recommendationStatus.text" />
            <span class="text-sm font-bold" :class="recommendationStatus.text">{{ recommendationStatus.label }}</span>
          </div>
          <button v-if="score" type="button" class="inline-flex items-baseline gap-1 rounded-md bg-white/80 px-2 py-1 text-teal-900 hover:bg-white"
            :aria-expanded="expanded" :aria-label="'AI 综合分 ' + score.total + ' 分，查看评分依据'" @click="expanded = !expanded">
            <span class="text-[11px] font-medium">AI 综合分</span>
            <strong class="text-lg leading-5 tabular-nums">{{ score.total }}</strong>
            <span class="text-[10px] text-slate-500">/100</span>
          </button>
        </div>
        <p v-if="showNoScore" class="mb-1 text-xs text-slate-600">暂不评分 · {{ item.contact?.reason || '资料不足' }}</p>

        <p v-if="decision" class="break-words text-xs leading-relaxed text-slate-700" :class="{ 'line-clamp-2': !expanded && decision.code !== 'pause' }">{{ failed ? failureReason : ai?.reason }}</p>
        <p v-if="ai?.text_only_retry" class="mt-1 text-xs text-slate-500">文字补评 · 未复核图片</p>
        <p v-else-if="photoCount" class="mt-1 text-xs text-slate-500">
          图文补评 · {{ photoCount === photoTotal ? photoCount : photoCount + '/' + photoTotal }} 张图
        </p>
        <p v-else-if="ai?.analysis_image_count" class="mt-1 text-xs text-slate-500">图文分析 · {{ ai.analysis_image_count }} 张图</p>
        <button v-if="canRetry" type="button" class="mt-1 inline-flex min-h-8 items-center gap-1.5 text-xs font-medium text-teal-800 hover:underline disabled:opacity-60" :disabled="retryBusy" :aria-busy="retrying" @click="emit('retry', item)">
          <RefreshCw class="size-3.5" :class="{ 'animate-spin': retrying }" />{{ retrying ? '正在补评…' : 'AI 补评' }}
        </button>
        <button v-if="decision && !failed" type="button" class="mt-1 flex items-center gap-1 py-1 text-xs font-medium text-slate-700" :aria-expanded="expanded" @click="expanded = !expanded">
          <Info class="size-3.5" />{{ expanded ? '收起依据' : score ? '查看评分依据' : '查看研判依据' }}
        </button>
        <div v-if="decision && expanded" class="mt-1 space-y-1.5 break-words border-t border-current/10 pt-2 text-xs leading-relaxed text-slate-700">
          <section v-if="score" class="space-y-2 pb-1" aria-label="综合评分明细">
            <div class="flex flex-wrap items-center justify-between gap-1">
              <strong class="text-teal-900">{{ score.band }} · 询问优先级</strong>
              <button v-if="item._task_id != null && item._task_id >= 0" class="py-1 font-medium text-teal-800 underline underline-offset-2"
                type="button" @click="emit('settings',item)">调整评分</button>
            </div>
            <div v-for="part in score.parts" :key="part.key">
              <div class="flex items-center gap-2 font-semibold">
                <span>{{ part.label }}</span>
                <span class="h-1 min-w-6 flex-1 overflow-hidden rounded-full bg-slate-200/80">
                  <span class="block h-full rounded-full bg-teal-600" :style="{width: 100*part.points/part.weight+'%'}"></span>
                </span>
                <span class="tabular-nums">{{ part.points }} / {{ part.weight }}</span>
              </div>
              <p class="text-slate-600">{{ part.note }}</p>
            </div>
            <p class="border-b border-current/10 pb-2 text-slate-500">按已保存资料估算询问价值，分数不代表正品概率。</p>
          </section>
          <component :is="score ? 'details' : 'div'" class="space-y-1.5">
            <summary v-if="score" class="cursor-pointer py-1 font-medium text-teal-800">查看完整研判依据</summary>
            <p v-if="!score && item.contact?.check"><strong>询问顺序依据</strong>　{{ item.contact.reason }}</p>
          <p v-if="item.contact?.seller && !decision.evidence?.['卖家'] && !item.contact.check">{{ item.contact.seller }}</p>
          <p v-if="item.order_cost?.summary && item.order_cost.evidence.length"><strong>费用线索</strong>　{{ item.order_cost.evidence.join(' … ') }}</p>
          <p v-if="(photoCount || ai?.analysis_image_count) && ai?.image_evidence"><strong>图片依据</strong>　{{ ai.image_evidence }}</p>
          <p v-if="photoCount < photoTotal" class="text-amber-800">仅使用第 {{ ai?.retry_image_positions?.join('、') }} 张图，其余图片未参与判断。</p>
          <p v-if="ai?.fit_evidence && ai.fit_evidence !== ai.reason">需求：{{ ai.fit_evidence }}</p>
          <p v-if="ai?.risk_evidence && ai.risk_evidence !== ai.reason">交易：{{ ai.risk_evidence }}</p>
          <p v-for="(note, key) in decision.evidence" v-show="!score || key !== '卖家'" :key="key">{{ key }}：{{ note }}</p>
          <p v-if="decision.model_reason && decision.model_recommended != null && decision.model_recommended !== ai?.is_recommended" class="text-slate-500">模型初判（已调整）：{{ decision.model_reason }}</p>
          </component>
          <p v-if="ai?.next_step" class="font-medium">下一步：{{ ai.next_step }}</p>
          <button v-if="canReview" type="button" class="flex items-center gap-1 py-1 font-medium text-teal-800 hover:underline disabled:opacity-60" :disabled="retryBusy" :aria-busy="retrying" @click="emit('retry', item)">
            <RefreshCw class="size-3.5" :class="{ 'animate-spin': retrying }" />{{ retrying ? '正在复核…' : '用商品图复核' }}
          </button>
        </div>
        <template v-if="!decision">
        <dl v-if="ai?.demand_fit && fitLabels[ai.demand_fit] && ai?.transaction_risk && riskLabels[ai.transaction_risk]" class="mb-2 space-y-1 text-xs">
          <dt class="font-semibold">需求：{{ fitLabels[ai.demand_fit] }}</dt><dd>{{ ai.fit_evidence }}</dd>
          <dt class="font-semibold">交易：{{ riskLabels[ai.transaction_risk] }}</dt><dd>{{ ai.risk_evidence }}</dd>
          <dt v-if="ai.next_step" class="font-semibold">购买建议</dt><dd>{{ ai.next_step }}</dd>
        </dl><p v-else class="mb-1 text-xs text-slate-500">此记录未分别评估需求与交易风险。</p>
        <p class="mb-2 text-[11px] text-slate-500">筛选结果基于任务要求，不等于真伪或诈骗判断；旧结果不会自动更新。</p>
        <p class="text-xs leading-relaxed text-slate-600" :class="{ 'line-clamp-2': !expanded }">
           {{ ai?.reason || t('results.card.analyzing') }}
        </p>
        
        <button
          type="button"
          v-if="ai?.reason && ai.reason.length > 50"
          @click="expanded = !expanded" 
          class="mt-1 text-[10px] font-bold uppercase text-primary/70 hover:text-primary transition-colors flex items-center gap-1"
        >
          {{ expanded ? t('results.card.collapse') : t('results.card.expand') }}
          <Info class="w-3 h-3" />
        </button>
        </template>
      </div>

      <div class="mt-3 flex flex-wrap gap-1.5 text-xs font-medium">
        <button class="flex min-h-9 flex-1 items-center justify-center gap-1 whitespace-nowrap rounded-md bg-teal-700 px-2 text-white hover:bg-teal-800" @click="emit('assess-risk',item)"><MessageCircle :size="15"/>下单前问什么</button>
        <button class="flex min-h-9 items-center gap-1 rounded-md border px-2 aria-pressed:bg-teal-50 aria-pressed:text-teal-800" :aria-pressed="picked" @click="emit('pick',item)"><component :is="picked?Check:Columns2" :size="15"/>{{picked?'已选':'对比'}}</button>
        <button class="grid size-9 place-items-center rounded-md border hover:bg-slate-50" title="历史、讨论与纠错" aria-label="历史、讨论与纠错" :aria-expanded="more" @click="more=!more"><Ellipsis :size="18"/></button>
      </div>
      <div v-if="more" class="mt-2 border-t pt-2 text-xs">

        <div class="flex flex-wrap gap-3 text-teal-800"><button class="flex items-center gap-1 py-2" @click="emit('history',item)"><History :size="15"/>价格与变化</button><button class="flex items-center gap-1 py-2" @click="emit('discuss-item',item)"><MessageCircle :size="15"/>与 AI 讨论</button></div>

      <div class="mt-2 flex flex-wrap gap-2 text-xs" aria-label="纠正这条判断"><button v-for="v in (['判严了','判松了','类型错了'] as const)" type="button" :key="v" @click="feedback(v)" class="rounded border px-2 py-1" :aria-pressed="v==='类型错了' ? undefined : markFor(item).feedback===v">{{ v==='类型错了' ? '不相关 · 批量清理' : (markFor(item).feedback===v ? '✓ ' : '') + v }}</button></div>
      <!-- Price Stats Grid -->
      <div v-if="priceInsight?.observation_count" class="mt-4 grid grid-cols-2 gap-3">
        <div class="bg-slate-50/50 p-2.5 rounded-xl border border-slate-100/50 group/stat" title="搜索样本可能包含不同型号、容量和规格，不能直接作为同款参考价">
          <div class="flex items-center gap-1.5 text-[10px] font-medium text-slate-400 mb-1">
            <TrendingUp class="w-3 h-3" /> {{ t('results.card.marketAvg') }}
          </div>
          <div class="text-sm font-bold text-slate-700">
            {{ priceInsight.market_avg_price ? `¥${priceInsight.market_avg_price}` : '—' }}
          </div>
        </div>
        <div class="bg-slate-50/50 p-2.5 rounded-xl border border-slate-100/50">
          <div class="flex items-center gap-1.5 text-[10px] font-medium text-slate-400 mb-1">
            <TrendingDown class="w-3 h-3" /> {{ t('results.card.historicalLow') }}
          </div>
          <div class="text-sm font-bold text-slate-700">
            {{ priceInsight.min_price ? `¥${priceInsight.min_price}` : '—' }}
          </div>
        </div>
      </div>
      </div>
    </CardContent>

    <CardFooter class="px-4 py-3 bg-slate-50/30 border-t border-slate-100/60 flex items-center justify-between text-[10px]">
      <div class="flex items-center gap-3 text-slate-400">
        <div class="flex items-center gap-1">
          <User class="w-3 h-3" />
          <span class="truncate max-w-[60px]">{{ seller.卖家昵称 || info.卖家昵称 || t('results.card.anonymous') }}</span>
        </div>
        <div class="flex items-center gap-1">
          <Clock class="w-3 h-3" />
          <span>{{ crawlTime }}</span>
        </div>
      </div>
      <a :href="itemUrl" target="_blank" rel="noopener noreferrer" class="flex min-h-8 items-center gap-1 rounded-full bg-primary/10 px-3 text-xs font-bold text-primary transition-colors hover:bg-primary/15" @click="openItem">
        {{ t('results.card.openInXianyu') }} <ExternalLink class="w-3 h-3" />
      </a>
    </CardFooter>
  </Card>
</template>

<style scoped>
@media (max-width:767px) {
  .mobile-result-card > .relative { max-height: 160px; }
  .mobile-result-card :deep(.p-4) { padding: 12px; }
  .mobile-result-card :deep(.text-base) { font-size: 14px; }
  .mobile-result-card :deep(.text-2xl) { font-size: 21px; }
  .mobile-result-card :deep(button) { min-height: 44px; }
}
</style>
