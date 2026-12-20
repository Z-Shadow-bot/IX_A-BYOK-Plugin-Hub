export interface ProductInput { requirement?: string; productType: import('./productType.js').ProductType; title: string; description: string; price: string; marketPrice: string; sellerCredit: string; reviewCount: string; sellerTenure: string; imageObservation: string; tradeText: string }
export interface RiskSignal { requirement?: string; productType: import('./productType.js').ProductType; title: string; evidence: string; advice: string }
export interface ProductAssessment { offerScope: {status:string;note:string}|null; level: string; recommendation: string; positives: string[]; signals: RiskSignal[]; checks: string[]; warningTitle: string; questions: string[]; serious: boolean }
export function evaluateProduct(product: ProductInput): ProductAssessment;
