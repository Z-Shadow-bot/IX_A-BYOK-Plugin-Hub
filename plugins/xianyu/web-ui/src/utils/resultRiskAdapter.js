import { resultType } from './productType.js';
export function productInputFromResult(item) {
  const info = item?.商品信息 || {};
  const seller = item?.卖家信息 || {};
  const raw = String(info.当前售价 ?? '').trim().replace(/^[¥￥]\s*/, '').replace(/\s*元$/, '');
  const validPrice = /^\d+(?:\.\d+)?$/.test(raw) && Number.isFinite(Number(raw));
  const value = v => v == null ? '' : String(v).trim();
  return {
    title: typeof info.商品标题 === 'string' ? info.商品标题 : '',
    productType: resultType(item), description: typeof info.商品描述 === 'string' ? info.商品描述 : '', price: validPrice ? raw : '', marketPrice: '',
    sellerCredit: value(seller.卖家信用等级), reviewCount: value(seller.卖家收到的评价总数),
    sellerTenure: value(seller.卖家注册时长), imageObservation: 'unknown', tradeText: '',
  };
}
