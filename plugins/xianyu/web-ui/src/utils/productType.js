export const types = {physical:'实物', voucher:'券码', order:'代下单', digital:'其他虚拟商品', unknown:'类型待确认'};
export function detectType(text = '') {
  const clean = text.replace(/不(?:接|支持|做)?代\s*下\s*单/g,'');
  const order = /代\s*下\s*单|代点单|代点餐|下单后.{0,6}(?:取餐号|取餐码)/.test(clean);
  const voucher = /优惠[券劵]|代金券|兑换券|直充券|兑换码|券码|电子券/.test(clean);
  if (order && voucher) return 'unknown';
  if (order) return 'order';
  if (voucher) return 'voucher';
  if (/电子资源|虚拟商品|电子书|数字下载|激活码/.test(clean)) return 'digital';
  if (/粉底|小样|化妆品|手机壳|笔记本电脑|蓝牙耳机|手表|手机整机|实物发货/.test(clean)) return 'physical';
  return 'unknown';
}
export function resultType(item) {
  const ai = item?.ai_analysis?.product_type;
  return Object.hasOwn(types,ai) ? ai : detectType(item?.商品信息?.商品标题);
}
export const fitLabels = {match:'符合需求', mismatch:'不符合需求', unknown:'需求待核实'};
export const riskLabels = {flagged:'发现交易风险', no_signal:'未见明确风险信号', unknown:'风险信息不足'};
