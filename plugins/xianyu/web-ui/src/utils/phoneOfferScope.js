// Scope is the item being sold, not the presence of the word “盒”. Never emit a fraud signal here.
export function phoneOfferScope(title, description, requirement) {
  const text = `${title}。${description}`;
  // Require an explicit handset need: “手机壳”/“手机包装盒” alone is not a handset request.
  const wantPhone = /手机(?:本体|整机)|(?:求购|购买|想买|只买|只要|要买|需要|买|收|求|要)(?:一[台部个]|个)?(?:二手)?(?:手机|iPhone)(?!壳|膜|盒|包装|配件|原装盒|空盒)|^iPhone\s*\d+$/i.test(requirement);
  const wantsParts = /(?:不要|不买|不需要)(?:手机|整机)|(?:求|买|收|找|需要|只要)(?:个|一个)?(?:手机|iPhone)?(?:原装)?(?:空盒|盒子|包装盒|手机壳)|(?:只要|只买)配件/i.test(requirement);
  if (!wantPhone || wantsParts) return null;
  if (!/(?:原装盒|包装盒|空盒|盒子)/.test(text)) return null;
  const hasPhone = /(?:手机|整机|机身)(?:附带|带有|带|含|附|配|连同)(?:原装)?(?:包装)?盒|(?:含|包含)(?:手机本体|整机)/.test(text.replace(/(?:不含|不包含)(?:手机本体|整机)/g,''));
  const partsOnly = text.split(/[，。；;！!\n]/).some(s => !/[?？]|是否|并非|不是|并不|并未|不只|不仅|不单|不要|不买/.test(s) && /(?:仅售|仅卖|只卖|只售)(?:手机)?(?:原装)?(?:包装盒|空盒|盒子|盒)|(?:不含|不包含)(?:手机本体|手机整机|手机|整机)(?!\s*(?:保护|原装)?(?:壳|膜|套|包装|盒|配件|支架|充电器|数据线))/.test(s));
  if (hasPhone && !partsOnly) return null;
  return partsOnly && !hasPhone ? {status:'mismatch', note:'你要的是手机，文案明确只卖盒子或不含手机。这是交付物不匹配。'} : {status:'unknown',note:'标题或描述提到了盒子，当前标价是否包含手机还需确认。'};
}
