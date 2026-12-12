import { fetchWithAuth } from './api/apiClient';

/**
 * Public analytics tracking for SPA-served pages (audit hill climb, §27).
 *
 * The Nuxt public site injects the tracker per slug page, but portfolios
 * served by this SPA (slugs starting with `admin`, the SPA landing page)
 * previously had NO tracking anywhere. This service mirrors the Nuxt
 * behaviour: fetch the non-credential tracking config (per-slug or platform
 * for slug-less pages) and inject the provider script(s) into <head> once.
 *
 * The Umami tags carry `data-host-url` = the configured instance origin so
 * the collect endpoint never depends on tracker-build defaults (the cloud
 * build otherwise posts to gateway.umami.is).
 *
 * Known limitation (shared with the Nuxt injection): soft-navigating to a
 * DIFFERENT owner's portfolio keeps the first website bound in `window.umami`
 * until a full page load; we replace the script tag, but an already-loaded
 * tracker cannot be re-pointed. Same-owner soft navigation tracks correctly
 * (the tracker patches pushState itself).
 */
export interface PublicTrackingConfig {
  provider: 'NONE' | 'UMAMI' | 'GA4';
  enabled: boolean;
  scriptUrl: string | null;
  websiteId: string | null;
  recorderEnabled: boolean;
  recorderUrl: string | null;
}

const TRACKER_ID = 'fmf-umami-tracker';
const RECORDER_ID = 'fmf-umami-recorder';
const GA4_ID = 'fmf-ga4-gtag';
const GA4_CONFIG_ID = 'fmf-ga4-config';

const configCache = new Map<string, Promise<PublicTrackingConfig | null>>();
let injectedFor: string | null = null;

function fetchConfig(slug: string | null): Promise<PublicTrackingConfig | null> {
  const key = slug ?? '__platform__';
  const cached = configCache.get(key);
  if (cached) return cached;
  const path = slug
    ? `/public/analytics/${slug}/tracking-config`
    : '/public/analytics/tracking-config';
  const promise = fetchWithAuth<PublicTrackingConfig>(path, { method: 'GET' }, false)
    .catch(() => null);
  configCache.set(key, promise);
  return promise;
}

function removeInjected() {
  for (const id of [TRACKER_ID, RECORDER_ID, GA4_ID, GA4_CONFIG_ID]) {
    document.getElementById(id)?.remove();
  }
  injectedFor = null;
}

function hostUrlOf(scriptUrl: string): string {
  try {
    return new URL(scriptUrl).origin;
  } catch {
    return '';
  }
}

function inject(cfg: PublicTrackingConfig, key: string) {
  removeInjected();
  if (cfg.provider === 'GA4') {
    const gtag = document.createElement('script');
    gtag.id = GA4_ID;
    gtag.src = cfg.scriptUrl as string;
    gtag.async = true;
    document.head.appendChild(gtag);
    const inline = document.createElement('script');
    inline.id = GA4_CONFIG_ID;
    inline.textContent =
      `window.dataLayer=window.dataLayer||[];` +
      `function gtag(){dataLayer.push(arguments);}` +
      `gtag('js',new Date());` +
      `gtag('config','${cfg.websiteId}');`;
    document.head.appendChild(inline);
  } else {
    const script = document.createElement('script');
    script.id = TRACKER_ID;
    script.src = cfg.scriptUrl as string;
    script.defer = true;
    script.dataset.websiteId = cfg.websiteId as string;
    script.dataset.hostUrl = hostUrlOf(cfg.scriptUrl as string);
    script.dataset.doNotTrack = 'true';
    document.head.appendChild(script);
    if (cfg.recorderEnabled && cfg.recorderUrl) {
      const recorder = document.createElement('script');
      recorder.id = RECORDER_ID;
      recorder.src = cfg.recorderUrl;
      recorder.defer = true;
      recorder.dataset.websiteId = cfg.websiteId as string;
      recorder.dataset.hostUrl = hostUrlOf(cfg.recorderUrl);
      document.head.appendChild(recorder);
    }
  }
  injectedFor = key;
}

/**
 * Ensures the tracker for `slug` (or the platform config when slug is null)
 * is injected. Idempotent per slug+website; fails soft (never throws) like
 * the Nuxt composable — tracking must never affect public rendering.
 */
export async function ensureAnalyticsTracking(slug: string | null): Promise<void> {
  try {
    const cfg = await fetchConfig(slug);
    if (!cfg || !cfg.enabled || !cfg.scriptUrl || !cfg.websiteId) return;
    const key = `${slug ?? '__platform__'}|${cfg.provider}|${cfg.websiteId}|${cfg.scriptUrl}`;
    if (injectedFor === key) return;
    inject(cfg, key);
  } catch {
    // Fails soft by design (mirrors Nuxt useAnalyticsTracking).
  }
}
