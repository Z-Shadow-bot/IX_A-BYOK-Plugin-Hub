// The scraper stores Xianyu CDN links as `http://img.alicdn.com/...`.
// The workspace is served over HTTPS and images are loaded inside an HTTPS
// WebView, so cleartext image URLs are blocked as mixed content and the card
// shows a broken image. The CDN serves the same object over HTTPS.
export function toSecureImageUrl(value?: string | null): string {
  const raw = (value || '').trim()
  if (!raw) return ''
  if (raw.startsWith('//')) return `https:${raw}`
  if (/^http:\/\//i.test(raw)) return `https://${raw.slice(7)}`
  return raw
}
