import { reactive } from 'vue'
import type { ResultItem } from '@/types/result'
import { types, resultType, type ProductType } from '@/utils/productType.js'
export type Feedback = '判严了'|'判松了'|'类型错了'
type Mark = { type?: ProductType; feedback?: Feedback }
const prefix = 'buyer-review-v1:'
const cache = reactive<Record<string,Mark>>({})
function key(item:ResultItem) { return prefix + JSON.stringify([item.任务名称,item.商品信息.商品ID || item.商品信息.商品链接]) }
export function markFor(item:ResultItem):Mark {
  const k=key(item)
  if (!(k in cache)) {
    let value:Mark = {}
    try { const s=JSON.parse(localStorage.getItem(k) || '{}'); if(s && Object.prototype.hasOwnProperty.call(types,s.type)) value.type=s.type; if(['判严了','判松了','类型错了'].includes(s?.feedback)) value.feedback=s.feedback } catch { /* storage unavailable */ }
    cache[k]=value
  }
  return cache[k]!
}
export function setMark(item:ResultItem, patch:Mark) {
  const k=key(item); cache[k]={...markFor(item),...patch}
  try { localStorage.setItem(k,JSON.stringify(cache[k])) } catch { /* keep session edits */ }
}
export function currentType(item:ResultItem) { return markFor(item).type ?? resultType(item) }
