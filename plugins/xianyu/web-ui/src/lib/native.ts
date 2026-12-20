// Bridge exposed by the IX Android shell (WebScreen.kt) through
// `WebView.addJavascriptInterface(..., "XianyuNative")`.
//
// The same web-ui bundle is also served to desktop browsers, so every entry
// point must degrade to the normal web behaviour when the bridge is absent.

export interface XianyuNativeBridge {
  /** Open a goofish.com item link in the Xianyu app, falling back to the browser. */
  openItem?: (url: string) => void
  /** Open the native server/token/model-key setup screen. */
  openServerSettings?: () => void
  /** Current server base URL (empty string when not configured). */
  getServerUrl?: () => string
  /**
   * JSON of the bundled default Xianyu login state, or an empty string when
   * the build did not inject one. The real cookie never lives in git.
   */
  getDefaultAccount?: () => string
}

declare global {
  interface Window {
    XianyuNative?: XianyuNativeBridge
  }
}

export function nativeBridge(): XianyuNativeBridge | null {
  if (typeof window === 'undefined') return null
  const bridge = window.XianyuNative
  return bridge && typeof bridge === 'object' ? bridge : null
}

export function isIxPlugin(): boolean {
  return nativeBridge() !== null
}

/** Prefer the scraped item link; rebuild it from the item id when missing. */
export function xianyuItemUrl(link?: string | null, itemId?: string | number | null): string {
  const raw = (link || '').trim()
  if (raw) return raw
  const id = itemId === undefined || itemId === null ? '' : String(itemId).trim()
  return id ? `https://www.goofish.com/item?id=${encodeURIComponent(id)}` : ''
}

/**
 * Click handler for "view on Xianyu" links.
 * - Inside IX: hand the link to the native shell so the Xianyu app opens.
 * - In a browser: do nothing and let the anchor (`target="_blank"`) work as usual.
 */
export function handleXianyuItemClick(event: MouseEvent, url: string): void {
  if (!url) {
    event.preventDefault()
    return
  }
  const bridge = nativeBridge()
  if (bridge?.openItem) {
    event.preventDefault()
    bridge.openItem(url)
  }
}
