<script setup lang="ts">
import { currentType, markFor } from '@/utils/buyerFeedback'
import { types } from '@/utils/productType.js'
import { computed, ref, watch } from 'vue'
import { Search, Columns2, X, ListFilter, ShieldCheck } from 'lucide-vue-next'
import ScoreSettings from '@/components/results/ScoreSettings.vue'
import BuyerDesk from '@/components/results/BuyerDesk.vue'
import { useI18n } from 'vue-i18n'
import { useResults } from '@/composables/useResults'
import IntentCleanupDialog from '@/components/results/IntentCleanupDialog.vue'
import ResultsFilterBar from '@/components/results/ResultsFilterBar.vue'
import ResultsGrid from '@/components/results/ResultsGrid.vue'
import BuyerShortlist from '@/components/results/BuyerShortlist.vue'
import ProductRiskDialog from '@/components/results/ProductRiskDialog.vue'
import TaskAgentDialog from '@/components/tasks/TaskAgentDialog.vue'
import { getAllTasks } from '@/api/tasks'
import { useAnalysisRetry } from '@/composables/useAnalysisRetry'
import type { Task } from '@/types/task.d.ts'
import type { ResultItem } from '@/types/result.d.ts'
import ResultsInsightsPanel from '@/components/results/ResultsInsightsPanel.vue'
import { Button } from '@/components/ui/button'
import { Textarea } from '@/components/ui/textarea'
import { toast } from '@/components/ui/toast'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

const { t } = useI18n()

const {
  files,
  imageTaskIds,
  selectedFile,
  results,
  shortlists,
  fetchResults,
  insights,
  filters,
  isLoading,
  error,
  refreshResults,
  exportSelectedResults,
  deleteSelectedFile,
  toggleItemBlock,
  blacklistKeywords,
  isSavingBlacklist,
  saveBlacklistRules,
  fileOptions,
  isFileOptionsReady,
} = useResults()

const { retrying, pending, progress, failed, photoRows, reviewing, openRetry, startRetry, stopRetry } =
  useAnalysisRetry(results, selectedFile, imageTaskIds, fetchResults)

const agentOpen = ref(false)
const agentTask = ref<Task | null>(null)
const agentMessage = ref('')
const focusRecordId = ref<number|null>(null)
async function discussItem(item: ResultItem) {
  try {
    const matches = (await getAllTasks()).filter(task => (item._task_id != null ? task.id===item._task_id : task.task_name === item.任务名称) && task.keyword.replace(/ /g,'_') + '_full_data.jsonl' === selectedFile.value && task.decision_mode === 'ai')
    if (matches.length !== 1) {
      toast({ title: '无法确定对应的 AI 任务', description: '请前往任务管理打开相应任务的 AI 需求助手。', variant: 'destructive' })
      return
    }
    focusRecordId.value = item._record_id ?? null
    agentTask.value = matches[0] || null
    const info = item.商品信息
    const seller = item.卖家信息 || {}
    agentMessage.value = `请帮助我纠正以下商品可能存在的误判，并分析如何修改当前任务标准，避免误伤其他信用好、交易记录较多、描述相似的卖家。不要对特定卖家设白名单；区分实物、代下单和虚拟商品，保留真实风险和用户明确要求。我的反馈：${markFor(item).feedback || '尚未填写，请先询问'}；当前交付类型：${types[currentType(item)]}。若原因不清楚请向我核实。\n商品标题：${info.商品标题 || '未知'}\n标价：${info.当前售价 || '未知'}\n卖家信用：${seller.卖家信用等级 || '未知'}\n评价总数：${seller.卖家收到的评价总数 || '未知'}\n卖家在售/已售商品数（不可视为单独的已售数）：${seller['卖家在售/已售商品数'] || '未知'}\n卖家注册时长：${seller.卖家注册时长 || '未知'}\n历史 AI 判断：${item.ai_analysis?.reason || '未知'}\n注：以上未提供商品图片，请不要声称已查看图片。`.slice(0, 3000)
    agentOpen.value = true
  } catch (e) { toast({ title: '无法打开 AI 需求助手', description: (e as Error).message, variant: 'destructive' }) }
}

const scoring = ref<{taskId: number; focus?: number}>()
function tuneItem(item: ResultItem) {
  if (item._task_id != null && item._task_id >= 0) scoring.value = {taskId: item._task_id, focus: item._record_id}
}
watch(selectedFile, () => { scoring.value = undefined })
const cleanupOpen = ref(false)
const picked = ref<ResultItem[]>([])
const desk = ref<Pick<ResultItem, '_record_id'>[]|null>(null)
watch(selectedFile,()=>{picked.value=[];desk.value=null;cleanupOpen.value=false})
watch(results,list=>{
  picked.value=list.filter(i=>i._record_id!=null && picked.value.some(p=>p._record_id===i._record_id))
})
function pick(item:ResultItem){
  if(picked.value.includes(item)) picked.value=picked.value.filter(i=>i!==item)
  else if(picked.value.some(p=>p.任务名称!==item.任务名称 || p._task_id!==item._task_id)) toast({title:'请选择同一任务中的商品'})
  else if(picked.value.length>=4) toast({title:'一次最多对比 4 件商品'})
  else picked.value.push(item)
}
const cleanupItem = ref<ResultItem|null>(null)
function openCleanup(item:ResultItem|null=null){cleanupItem.value=item;cleanupOpen.value=true}
const riskOpen = ref(false)
const riskItem = ref<ResultItem | null>(null)
function openRisk(item: ResultItem | null = null) { riskItem.value = item; riskOpen.value = true }

const isDeleteDialogOpen = ref(false)
const isBlacklistDialogOpen = ref(false)
const blacklistDraft = ref('')

const selectedTaskLabel = computed(() => {
  if (!selectedFile.value || fileOptions.value.length === 0) return null
  const match = fileOptions.value.find((option) => option.value === selectedFile.value)
  if (!match) return null
  return match.taskName || null
})

const deleteConfirmText = computed(() => {
  return selectedTaskLabel.value
    ? t('results.filters.deleteDialogWithTask', { task: selectedTaskLabel.value })
    : t('results.filters.deleteDialogFallback')
})

function openDeleteDialog() {
  if (!selectedFile.value) {
    toast({
      title: t('results.filters.noResultToDelete'),
      variant: 'destructive',
    })
    return
  }
  isDeleteDialogOpen.value = true
}

function openBlacklistDialog() {
  if (!selectedFile.value) {
    toast({
      title: t('results.filters.noResultSelected'),
      variant: 'destructive',
    })
    return
  }
  blacklistDraft.value = blacklistKeywords.value.join('\n')
  isBlacklistDialogOpen.value = true
}

function handleExportResults() {
  if (!selectedFile.value) {
    toast({
      title: t('results.filters.noResultToExport'),
      variant: 'destructive',
    })
    return
  }
  exportSelectedResults()
}

async function handleDeleteResults() {
  if (!selectedFile.value) return
  try {
    await deleteSelectedFile(selectedFile.value)
    toast({ title: t('results.filters.resultDeleted') })
  } catch (e) {
    toast({
      title: t('results.filters.deleteFailed'),
      description: (e as Error).message,
      variant: 'destructive',
    })
  } finally {
    isDeleteDialogOpen.value = false
  }
}

function parseBlacklistKeywords(input: string) {
  return input
    .split(/[\n,，]+/)
    .map((item) => item.trim())
    .filter(Boolean)
}

async function handleSaveBlacklistRules() {
  try {
    await saveBlacklistRules(parseBlacklistKeywords(blacklistDraft.value))
    toast({ title: t('results.filters.blacklistSaved') })
    isBlacklistDialogOpen.value = false
  } catch (e) {
    toast({
      title: t('results.filters.blacklistSaveFailed'),
      description: (e as Error).message,
      variant: 'destructive',
    })
  }
}
</script>

<template>
  <div>
    <div class="mb-3 flex flex-wrap items-center justify-between gap-2 sm:mb-6">
      <h1 class="text-2xl font-bold text-gray-800">{{ t('results.title') }}</h1>
      <div class="flex flex-wrap gap-2 max-sm:[&_button]:h-9 max-sm:[&_button]:px-2 max-sm:[&_button]:text-xs"><Button @click="desk=[]"><Search/>搜索方案</Button><Button variant="outline" :disabled="!selectedFile" @click="openCleanup()"><ListFilter/>批量清理</Button><Button variant="outline" title="手动评估商品风险" aria-label="手动评估商品风险" @click="openRisk()"><ShieldCheck/></Button></div>
    </div>

    <div v-if="error" class="app-alert-error mb-4" role="alert">
      <strong class="font-bold">{{ t('common.error') }}</strong>
      <span class="block sm:inline">{{ error.message }}</span>
    </div>

    <ResultsFilterBar
      :files="files"
      :file-options="fileOptions"
      :is-ready="isFileOptionsReady"
      v-model:selectedFile="selectedFile"
      v-model:aiRecommendedOnly="filters.ai_recommended_only"
      v-model:keywordRecommendedOnly="filters.keyword_recommended_only"
      v-model:includeHidden="filters.include_hidden"
      v-model:sortBy="filters.sort_by"
      v-model:sortOrder="filters.sort_order"
      :is-loading="isLoading"
      @refresh="refreshResults"
      @manage-blacklist="openBlacklistDialog"
      @export="handleExportResults"
      @delete="openDeleteDialog"
    />

    <BuyerShortlist v-if="shortlists.length && !progress" :key="selectedFile || ''"
      :groups="shortlists" :loading="isLoading" @compare="desk = $event" @settings="scoring = {taskId: $event}" />
    <details v-if="insights" class="mb-4 text-sm text-slate-600">
      <summary class="w-fit cursor-pointer py-2 hover:text-teal-800">
        查看价格走势
        <span v-if="insights.market_summary.sample_count" class="ml-2 text-xs">
          {{ insights.market_summary.sample_count }} 条挂牌样本 · 均价 ¥{{ insights.market_summary.avg_price ?? '—' }}
        </span>
      </summary>
      <ResultsInsightsPanel :insights="insights" :selected-task-label="selectedTaskLabel" />
    </details>

    <div v-if="picked.length" class="comparison-toolbar sticky z-30 mx-auto mb-3 flex w-full items-center justify-between gap-2 rounded-xl border bg-white p-2 text-sm shadow-md"><span aria-live="polite">已选 {{picked.length}} / 4</span><Button @click="desk=[...picked]"><Columns2/>{{picked.length>1?'对比商品':'价格与变化'}}</Button><button class="p-2" aria-label="清空选择" title="清空选择" @click="picked=[]"><X :size="17"/></button></div>
    <div v-if="progress || (failed.length > 1 && !isLoading)" class="mb-4 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-slate-600" role="status">
      <template v-if="progress">
        <span>已处理 {{ progress.done }} / {{ progress.total }} 件</span>
        <button v-if="progress.total > 1" class="font-medium text-teal-800" :disabled="progress.stopped" @click="stopRetry">
          {{ progress.stopped ? '当前这件完成后停止' : '停止后续补评' }}
        </button>
      </template>
      <template v-else>
        <span>本页有 {{ failed.length }} 件商品分析失败</span>
        <button class="font-medium text-teal-800 hover:underline" @click="openRetry()">批量补评</button>
      </template>
    </div>
    <Dialog :open="pending.length > 0" @update:open="open => { if (!open) pending = [] }">
      <DialogContent class="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{{ reviewing ? '用商品图复核' : '补评 ' + pending.length + ' 件商品' }}</DialogTitle>
          <DialogDescription class="break-words">{{ pending.length === 1 ? pending[0]?.商品信息.商品标题 : pending[0]?.任务名称 }}</DialogDescription>
        </DialogHeader>
        <div class="space-y-2 text-sm leading-relaxed text-slate-600">
          <p>按当前任务标准，将商品文字和卖家资料发给已配置的 AI，可能产生费用。{{ reviewing ? '复核成功会更新原文字判断。' : '只处理分析失败的商品。' }}</p>
          <p v-if="photoRows.length">图文模式会一并发送可读取的商品图。没有可用图片的商品会跳过。</p>
        </div>
        <DialogFooter class="gap-2">
          <Button v-if="!reviewing" variant="outline" @click="startRetry('text')">文字补评 {{ pending.length }} 件</Button>
          <Button v-if="photoRows.length" @click="startRetry(reviewing ? 'review' : 'images')">
            {{ reviewing ? '确认图文复核' : '图文补评 ' + photoRows.length + ' 件' }}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
    <ResultsGrid @settings="tuneItem" :results="results" :image-task-ids="imageTaskIds" :picked="picked" :retrying="retrying" @retry="openRetry" @pick="pick" @history="desk=[$event]" :is-loading="isLoading" @toggle-block="toggleItemBlock" @assess-risk="openRisk" @discuss-item="discussItem" @cleanup="openCleanup" />
    <ScoreSettings v-if="scoring" v-bind="scoring" @close="scoring=undefined" @applied="fetchResults(true)" />
    <BuyerDesk @scored="fetchResults(true)" v-if="desk" :items="desk" :filename="selectedFile" @close="desk=null" />
    <TaskAgentDialog v-if="agentOpen && agentTask" v-model:open="agentOpen" :task="agentTask" :initial-message="agentMessage" :focus-record-id="focusRecordId" @scored="fetchResults(true)" />
    <IntentCleanupDialog v-if="cleanupOpen && selectedFile" :key="selectedFile" :filename="selectedFile" :item="cleanupItem" @close="cleanupOpen=false" @applied="refreshResults" />
    <ProductRiskDialog v-if="riskOpen" v-model:open="riskOpen" :item="riskItem" />

    <Dialog v-model:open="isDeleteDialogOpen">
      <DialogContent class="sm:max-w-[420px]">
        <DialogHeader>
          <DialogTitle>{{ t('results.filters.deleteDialogTitle') }}</DialogTitle>
          <DialogDescription>
            {{ deleteConfirmText }}
          </DialogDescription>
        </DialogHeader>
        <DialogFooter>
          <Button variant="outline" @click="isDeleteDialogOpen = false">{{ t('common.cancel') }}</Button>
          <Button variant="destructive" :disabled="isLoading" @click="handleDeleteResults">
            {{ t('results.filters.confirmDelete') }}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>

    <Dialog v-model:open="isBlacklistDialogOpen">
      <DialogContent class="sm:max-w-[520px]">
        <DialogHeader>
          <DialogTitle>{{ t('results.filters.blacklistDialogTitle') }}</DialogTitle>
          <DialogDescription>
            {{ t('results.filters.blacklistDialogDescription') }}
          </DialogDescription>
        </DialogHeader>
        <div class="space-y-2">
          <label class="text-sm font-medium text-slate-700">
            {{ t('results.filters.blacklistRulesLabel') }}
          </label>
          <Textarea
            v-model="blacklistDraft"
            class="min-h-[180px]"
            :placeholder="t('results.filters.blacklistRulesPlaceholder')"
          />
          <p class="text-xs leading-5 text-slate-500">
            {{ t('results.filters.blacklistRulesHint') }}
          </p>
        </div>
        <DialogFooter>
          <Button variant="outline" @click="isBlacklistDialogOpen = false">{{ t('common.cancel') }}</Button>
          <Button :disabled="isSavingBlacklist" @click="handleSaveBlacklistRules">
            {{ t('results.filters.confirmBlacklistSave') }}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  </div>
</template>

<style scoped>
.comparison-toolbar { top: var(--workspace-sticky-top, 72px); }
.comparison-toolbar :deep(button) { min-height: 44px; }
</style>
