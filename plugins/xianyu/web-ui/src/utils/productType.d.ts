import type { ResultItem } from '../types/result';
export type ProductType = 'physical'|'voucher'|'order'|'digital'|'unknown';
export const types: Record<ProductType,string>;
export function detectType(text?:string): ProductType;
export function resultType(item?:ResultItem|null): ProductType;
export const fitLabels: Record<'match'|'mismatch'|'unknown',string>;
export const riskLabels: Record<'flagged'|'no_signal'|'unknown',string>;
