// Based on the data structure from web_server.py and scraper.py

export interface ProductInfo {
  商品描述?: string;
  "商品标题": string;
  "当前售价": string;
  "商品原价"?: string;
  "“想要”人数"?: string | number;
  "商品标签"?: string[];
  "发货地区"?: string;
  "卖家昵称"?: string;
  "商品链接": string;
  "发布时间"?: string;
  "商品ID": string;
  "商品图片列表"?: string[];
  "商品主图链接"?: string;
  "浏览量"?: string | number;
}

export interface SellerInfo {
  "卖家昵称"?: string;
  "卖家头像链接"?: string;
  "卖家个性签名"?: string;
  "卖家在售/已售商品数"?: string;
  "卖家收到的评价总数"?: string;
  "卖家信用等级"?: string;
  "买家信用等级"?: string;
  "卖家芝麻信用"?: string;
  "卖家注册时长"?: string;
  "作为卖家的好评数"?: string;
  "作为卖家的好评率"?: string;
  "作为买家的好评数"?: string;
  "作为买家的好评率"?: string;
  "卖家发布的商品列表"?: any[]; // Define more strictly if needed
  "卖家收到的评价列表"?: any[]; // Define more strictly if needed
}

export interface AiAnalysis {
  text_only_retry?: boolean;
  retry_image_count?: number;
  analysis_image_count?: number;
  retry_image_total?: number;
  retry_image_positions?: number[];
  image_evidence?: string;
  decision?: {
    version: number;
    code: 'pause' | 'verify' | 'mismatch' | 'consider' | 'priority' | 'unassessed';
    label: string;
    evidence: Record<string, string>;
    model_reason?: string | null;
    model_recommended?: boolean | null;
  };
  product_type?: import('../utils/productType.js').ProductType;
  demand_fit?: 'match'|'mismatch'|'unknown';
  transaction_risk?: 'flagged'|'no_signal'|'unknown';
  fit_evidence?: string;
  risk_evidence?: string;
  next_step?: string;
  is_recommended: boolean;
  reason: string;
  analysis_source?: 'ai' | 'keyword';
  keyword_hit_count?: number;
  value_score?: number;
  value_summary?: string;
  prompt_version?: string;
  risk_tags?: string[];
  criteria_analysis?: Record<string, any>;
  matched_keywords?: string[];
  error?: string;
}

export interface PriceInsight {
  observation_count: number;
  current_price?: number | null;
  avg_price?: number | null;
  median_price?: number | null;
  min_price?: number | null;
  max_price?: number | null;
  market_avg_price?: number | null;
  market_median_price?: number | null;
  price_change_amount?: number | null;
  price_change_percent?: number | null;
  deal_score?: number | null;
  deal_label?: string;
  first_seen_at?: string | null;
  last_seen_at?: string | null;
}

export interface ResultInsights {
  market_summary: {
    sample_count: number;
    avg_price: number | null;
    median_price: number | null;
    min_price: number | null;
    max_price: number | null;
    snapshot_time?: string | null;
  };
  history_summary: {
    unique_items: number;
    sample_count: number;
    avg_price: number | null;
    median_price: number | null;
    min_price: number | null;
    max_price: number | null;
  };
  daily_trend: Array<{
    day: string;
    sample_count: number;
    avg_price: number | null;
    median_price: number | null;
    min_price: number | null;
    max_price: number | null;
  }>;
  latest_snapshot_at?: string | null;
}

export type ResultSort = 'crawl_time' | 'publish_time' | 'price' | 'keyword_hit_count' | 'contact'

export type ScoreWeights = Record<'fit' | 'evidence' | 'seller' | 'value' | 'terms', number>
export interface ScorePolicy { weights: ScoreWeights; threshold: number | null }
export interface DecisionScore {
  total: number
  band: string
  parts: {key: keyof ScoreWeights; label: string; points: number; weight: number; note: string}[]
}

export interface ShortlistItem {
  score?: number
  _record_id: number
  item_id?: string | null
  title: string
  listed: string
  cost: string
  reason: string
  check: string
  label: string
}

export interface Shortlist {
  task_id: number
  task_name: string
  kind: import('../utils/productType.js').ProductType
  items: ShortlistItem[]
}

export interface ResultItem {
  decision_score?: DecisionScore
  contact?: { rank?: number; reason: string; check: string; seller: string }
  order_cost?: {
    summary: string
    evidence: string[]
    package: string
    shipping: string
    subtotal: string | null
    estimated_total: string | null
  }
  _task_id?: number|null
  _record_id?: number
  _observed_at?: string
  "爬取时间": string;
  "搜索关键字": string;
  "任务名称": string;
  "商品信息": ProductInfo;
  "卖家信息": SellerInfo;
  ai_analysis: AiAnalysis;
  price_insight?: PriceInsight;
  _status?: 'active' | 'hidden' | 'expired';
  _effective_hidden?: boolean;
  _hidden_reason?: 'manual' | 'rule' | 'expired' | null;
  _matched_blacklist_keywords?: string[];
}
