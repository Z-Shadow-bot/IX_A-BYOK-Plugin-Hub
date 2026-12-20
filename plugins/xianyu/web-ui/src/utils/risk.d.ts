export interface RiskMatch { id: string; title: string; level: 'high' | 'medium'; advice: string; evidence: string }
export function assessRisk(input: string): RiskMatch[];
