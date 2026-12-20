import { phoneOfferScope } from './phoneOfferScope.js';
import { detectType } from './productType.js';
import { assessRisk } from './risk.js';

const numeric = value => value !== '' && value != null && Number.isFinite(Number(value));

// 只陈述已提供的证据，不将经验阈值解释为购买概率。
export function evaluateProduct(p) {
  const title = (p.title || '').trim();
  const description = (p.description || '').trim();
  const tradeText = (p.tradeText || '').trim();
  const textHits = assessRisk([title, description].filter(Boolean).join('。'));
  const tradeHits = assessRisk(tradeText);
  const extra = Array.from(tradeText.matchAll(/不走平台|绕开平台|脱离平台|先(?:付钱|付款|打钱|转账).{0,8}(?:看货|看实物|验货|看图)/g)).find(m => !/(?:不要|请勿|拒绝|禁止)$/.test(tradeText.slice(Math.max(0, m.index - 5), m.index)));
  const kind = p.productType || detectType(title + ' ' + description);
  // 限定品类和同一陈述：未履约仍拒退才提示。问句和单独“售出不退”不当作拒退事实。
  const failureRefusal = (kind === 'voucher' || kind === 'order') && [tradeText, title, description]
    .flatMap(text => text.split(/(?<=[。！？!?；;\n])/))
    .filter(sentence => !/[?？]|(?:请问|是否|能否)|不退(?:款)?吗/.test(sentence))
    .map(sentence => sentence.match(/(?:券码无效|券码失效|无法核销|不能核销|下单失败|门店无法接单)[，,、\s]*(?:且未使用|未使用|未核销)?[，,、\s]*(?:也|照样|一律|仍然|仍)(?:不退(?:款)?|拒绝退款)/)?.[0])
    .find(Boolean);
  const serious = Boolean(failureRefusal) || textHits.some(m => m.level === 'high') || tradeHits.some(m => m.level === 'high') || Boolean(extra);
  const signals = [...textHits, ...tradeHits].map(m => ({ title: m.title, evidence: m.evidence, advice: m.advice }));
  if (extra && !signals.some(x => x.evidence === extra[0])) signals.push({ title: '可能要求绕开平台或付款后才看货', evidence: extra[0], advice: '暂停付款，在平台内核实交易流程。' });
  if (failureRefusal) signals.push({ title: '未能交付仍明确拒退', evidence: failureRefusal, advice: '对方明确把履约失败也列为不退，不建议按此条件下单。' });
  const positives = [];
  const sellerCredit = (p.sellerCredit || '').trim();
  const reviewCount = (p.reviewCount || '').trim();
  const tenure = (p.sellerTenure || '').trim();
  if (sellerCredit && /极好|优秀|良好/.test(sellerCredit)) positives.push(`平台显示：${sellerCredit}。这是信用线索，不能证明该商品真伪。`);
  if (reviewCount) positives.push(`平台记录的评价总数：${reviewCount}。需结合评价内容及来源核实。`);
  if (tenure && !/^(?:未知|不详|暂无|未提供|N\/A|[-—]+)$/i.test(tenure)) positives.push(`平台显示的注册时长：${tenure}。`);
  if ((p.productType || detectType(title + ' ' + description)) === 'physical' && p.imageObservation === 'consistent') positives.push('你观察到多图实物与背景相对一致；这是正面线索，但不能证明图片原创或商品真伪。');
  const physical = kind === 'physical';
  const checks = [];
  if (kind === 'voucher') checks.push('核对券的适用门店、地区、有效期、最低消费和核销方式，以及无效券如何退款。');
  if (kind === 'order') checks.push('核对实际门店、规格、实付、下单时间、订单凭证及下单失败能否退款。门店名和取餐号可用于履约。');
  if (kind === 'digital') checks.push('核对使用平台、授权范围、交付方式、有效期和无法使用时的退款约定。');
  if (kind === 'unknown') checks.push('交付类型尚不明确；先确认实际交付的是实物、券码还是服务。');
  if (!sellerCredit) checks.push('卖家信用资料未提供；可查看平台信用和近期评价。');
  if (physical && (!p.imageObservation || p.imageObservation === 'unknown')) checks.push('图片真实性和细节尚未核实；可要求多角度实物图。');
  if (physical && p.imageObservation === 'unclear') checks.push('图片细节或一致性尚不清楚，建议要求补充实物图。');
  if (!tradeText) checks.push('交易要求尚未提供，付款前确认在平台内交易。');
  const comparable = physical ? '容量、规格及状态' : '适用范围、交付方式及实付金额';
  if (numeric(p.price) && numeric(p.marketPrice) && Number(p.marketPrice) > 0) {
    const ratio = Number(p.price) / Number(p.marketPrice);
    if (ratio < 0.7) checks.push(`售价约为填写参考价的 ${Math.round(ratio * 100)}%；请确认参考商品的${comparable}相同，低价本身不证明欺诈。`);
    else checks.push(`已填写参考价；请确认比较商品的${comparable}相同。`);
  } else checks.push('缺少可比较的参考价格，暂不判断价格高低。');
  if (physical && /粉底|化妆品|小样|雅诗兰黛/i.test(`${title} ${description}`)) checks.push('购买前核实是否原厂包装、未拆封、规格色号、有效期、购买来源及用户要求的防伪码；仅凭照片或信用无法确认。');
  const level = serious ? '发现需要重点核实的交易信号' : positives.length ? '有正面线索，可继续核实' : '线索不足，请补充信息';
  const expired = kind === 'voucher' && /(?:此券|本券|券码|优惠券|兑换券)(?:已过期|已经过期)(?:[，。！!\s]|$)/.exec(`${title}。${description}`);
  const earlyReceipt = [...tradeHits, ...textHits].some(hit => hit.id === 'early-receipt');
  const mandate = [...tradeHits, ...textHits].find(hit => hit.id === 'debit-mandate');
  const refundRedirect = [...tradeHits, ...textHits].find(hit => hit.id === 'refund-repurchase');
  const privateBalance = [...tradeHits, ...textHits].find(hit => hit.id === 'separate-payment');
  const warningTitle = earlyReceipt ? '先别确认收货' : mandate ? '先别同意扣款授权' : refundRedirect ? '先保留原单售后' : privateBalance ? '先别另行转账' : failureRefusal ? '履约失败也拒退' : '先别付款';
  const recommendation = earlyReceipt ? '对方把确认收货作为交付条件。先确认实际收到商品或服务，再操作订单；若对方坚持，暂停交易。' : mandate ? mandate.advice : refundRedirect ? refundRedirect.advice : privateBalance ? privateBalance.advice : failureRefusal ? '卖家明确表示履约失败也不退。先在原订单确认可兑现或可退款的条件，不要仅凭卖家信用付款。' : serious ? '暂停付款，通过平台官方入口独立核实。' : expired ? `若需要可用券，不建议购买：原文“${expired[0].trim()}”。` : '请结合任务要求和下列信息决定是否购买。';
  const questions = sellerQuestions(kind, [title,description].join(' '), p.price, serious, Boolean(expired), p.requirement || '');
  if (!serious && [...tradeHits, ...textHits].some(hit => hit.id === 'nominal-swap')) {
    questions.splice(0, questions.length, '这两笔订单能分别写清实际交换的物品、成色和价值吗？只记一元和我们实际交换的内容对不上。');
  }
  const offerScope = ['physical','unknown'].includes(kind) ? phoneOfferScope(title, description, p.requirement || '') : null;
  if (offerScope && !serious && questions.length) questions.splice(0, 1, '这个标价包含手机本体吗？具体会寄哪些东西？');
  return { offerScope, level, warningTitle, recommendation, positives, signals, checks, serious, questions };

}

function sellerQuestions(kind, title, price, serious, expired, requirement) {
  if (serious || expired) return [];
  const listed = numeric(price) && Number(price) > 0 ? `标价 ${price} 元` : '标价';
  if (kind === 'voucher') {
    const inStore = /门店|到店|自取|取餐|餐券|饮品券|汉堡|柠檬水|蜜雪冰城/.test(title);
    const drink = /柠檬水/.test(title + ' ' + requirement) ? '柠檬水' : '这款商品';
    return [inStore ? `你好，这张券在我想去的门店，核销页现在能直接选${drink}吗？` : '你好，这张券可以在哪里用，哪些商品能用？',
      `按${listed}拍下还要补差价或凑最低消费吗？最晚哪天能用？`, inStore ? '如果核销页没有我想要的单品，我还没用券，能在原订单退款吗？' : '如果券码无法核销且尚未使用，可以在原订单退款吗？'];
  }
  if (kind === 'order') return ['你好，我把门店名和想要的规格发你，可以先确认这家店能下单吗？', `按${listed}拍下还要补差价吗？下单后多久能收到订单凭证？`, '如果门店缺货或下单失败，可以在闲鱼订单里退款吗？'];
  if (kind === 'physical' && /粉底|化妆品|雅诗兰黛/.test(title)) return ['你好，这件具体是什么色号、多少毫升，是原厂未拆封的吗？','方便拍一下实物底标、批号和封口吗？不用拆封。',requirement.includes('防伪') ? '能在不拆封的情况下核对防伪标识和有效期吗？' : '有效期到什么时候，有能核对来源的购买记录吗？'];
  if (kind === 'physical' && /在保|店保|官保|保修/.test(title)) return ['实际交付的是哪个型号、什么成色？','你说的保修是品牌保修还是店保？我作为二手买家可以凭什么送保，到哪天为止？'];
  if (kind === 'physical') return ['你好，实际发的是哪个规格，包含哪些配件？','有没有使用痕迹、损坏或维修过的地方？方便拍张细节图吗？'];
  if (kind === 'digital' && /通行证|会员|订阅|赠礼/.test(title)) return ['你好，这项权益是直接到我自己的账号，还是需要共用别人的账号？','有效期到哪天？如果到账后在有效期内被收回，原订单怎么处理？'];
  if (kind === 'digital') return ['你好，购买后怎么交付，在哪个平台使用？','使用期限和设备数量有限制吗？如果无法使用，可以在闲鱼订单里退款吗？'];
  return ['你好，拍下后我收到的是实物、券码，还是由你代下单？','标价包含哪些内容，还有其他费用吗？'];
}
