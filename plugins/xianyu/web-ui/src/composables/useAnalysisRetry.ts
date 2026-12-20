import { computed, onBeforeUnmount, ref, watch, type Ref } from 'vue'
import { retryAnalysis, type RetryMode } from '@/api/results'
import { toast } from '@/components/ui/toast'
import type { ResultItem } from '@/types/result'

function canRetry(row: ResultItem) {
  return row._task_id != null && row._task_id >= 0 && row._record_id != null &&
    !row._observed_at && !row._effective_hidden && (!row._status || row._status === 'active') &&
    row.ai_analysis?.decision?.code === 'unassessed' && row.ai_analysis.analysis_source === 'ai' &&
    !!row.ai_analysis.error && !row.ai_analysis.is_recommended
}

export function useAnalysisRetry(results: Ref<ResultItem[]>, selected: Ref<string | null>, imageTasks: Ref<Set<number>>, refresh?: () => Promise<void>) {
  const retrying = ref(new Set<number>())
  const pending = ref<ResultItem[]>([])
  const progress = ref<{ total: number; done: number; stopped: boolean } | null>(null)
  const failed = computed(() => {
    const list = results.value.filter(canRetry)
    return new Set(list.map(row => row._task_id)).size === 1 ? list : []
  })
  const photoRows = computed(() => pending.value.filter(row =>
    row._task_id != null && imageTasks.value.has(row._task_id)
      && (row.商品信息.商品图片列表?.length || row.商品信息.商品主图链接)))
  const reviewing = computed(() => pending.value.length === 1 && !!pending.value[0]?.ai_analysis?.text_only_retry)

  function openRetry(item?: ResultItem) {
    if (progress.value) return
    pending.value = item ? [item] : [...failed.value]
  }

  function stopRetry() {
    pending.value = []
    if (progress.value) progress.value.stopped = true
  }
  watch(selected, stopRetry)
  onBeforeUnmount(stopRetry)

  async function startRetry(mode: RetryMode) {
    const queue = mode === 'text' ? pending.value : photoRows.value
    const file = selected.value
    if (progress.value || !file || !queue.length || (mode === 'review') !== reviewing.value) return
    pending.value = []
    progress.value = { total: queue.length, done: 0, stopped: false }
    let success = 0
    let failure = ''
    try {
      for (const item of queue) {
        if (progress.value.stopped || selected.value !== file) break
        const { _task_id: task, _record_id: id } = item
        const current = results.value.find(row => row._record_id === id && row._task_id === task)
        if (id == null || task == null || !current || (mode !== 'review' && !canRetry(current))) {
          progress.value.done++
          continue
        }
        retrying.value.add(id)
        try {
          const analysis = await retryAnalysis(task, id, mode)
          success++
          if (selected.value === file) {
            results.value = results.value.map(row =>
              row._record_id === id && row._task_id === task && !row._observed_at
                ? { ...row, ai_analysis: analysis, contact: undefined } : row)
          }
        } catch (error) {
          failure = (error as Error).message
        } finally {
          progress.value.done++
          retrying.value.delete(id)
        }
      }
      if (file === selected.value) {
        if (success) await refresh?.()
        if (file !== selected.value) return
        toast({
          title: success === queue.length ? `已完成 ${success} 件补评` : `已完成 ${success} 件，${queue.length - success} 件未更新`,
          description: failure || undefined,
          variant: failure ? 'destructive' : 'default',
        })
      }
    } finally {
      progress.value = null
    }
  }
  return { retrying, pending, progress, failed, photoRows, reviewing, openRetry, startRetry, stopRetry }
}
