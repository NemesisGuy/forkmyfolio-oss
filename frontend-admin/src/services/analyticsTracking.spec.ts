import { describe, it, expect, vi, beforeEach } from 'vitest';
import { fetchWithAuth } from './api/apiClient';

/**
 * Audit hill climb (§27): SPA-served public pages previously had NO analytics
 * tracking. The service fetches the non-credential tracking config and
 * injects the tracker once (idempotent per slug+website), pinning
 * `data-host-url` to the configured instance origin.
 */
vi.mock('./api/apiClient', () => ({
  fetchWithAuth: vi.fn(),
}));

const UMAMI_CFG = {
  provider: 'UMAMI',
  enabled: true,
  scriptUrl: 'https://umami.example.com/script.js',
  websiteId: '11111111-2222-3333-4444-555555555555',
  recorderEnabled: false,
  recorderUrl: null,
};

async function loadService() {
  vi.resetModules();
  return import('./analyticsTracking');
}

describe('analyticsTracking (SPA public pages)', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    document.head.innerHTML = '';
  });

  it('injects the Umami tracker for a slug with host-url pinned, once', async () => {
    vi.mocked(fetchWithAuth).mockResolvedValue(UMAMI_CFG as never);
    const { ensureAnalyticsTracking } = await loadService();

    await ensureAnalyticsTracking('someone');

    expect(fetchWithAuth).toHaveBeenCalledWith('/public/analytics/someone/tracking-config', { method: 'GET' }, false);
    const script = document.getElementById('fmf-umami-tracker') as HTMLScriptElement;
    expect(script).not.toBeNull();
    expect(script.src).toBe('https://umami.example.com/script.js');
    expect(script.dataset.websiteId).toBe('11111111-2222-3333-4444-555555555555');
    expect(script.dataset.hostUrl).toBe('https://umami.example.com');
    expect(script.dataset.doNotTrack).toBe('true');

    // Idempotent: a second navigation for the same slug does not re-inject
    // or refetch.
    await ensureAnalyticsTracking('someone');
    expect(document.querySelectorAll('#fmf-umami-tracker')).toHaveLength(1);
    expect(fetchWithAuth).toHaveBeenCalledTimes(1);
  });

  it('uses the platform endpoint for slug-less pages (landing)', async () => {
    vi.mocked(fetchWithAuth).mockResolvedValue(UMAMI_CFG as never);
    const { ensureAnalyticsTracking } = await loadService();

    await ensureAnalyticsTracking(null);

    expect(fetchWithAuth).toHaveBeenCalledWith('/public/analytics/tracking-config', { method: 'GET' }, false);
    expect(document.getElementById('fmf-umami-tracker')).not.toBeNull();
  });

  it('injects GA4 gtag + config when the provider is GA4', async () => {
    vi.mocked(fetchWithAuth).mockResolvedValue({
      provider: 'GA4',
      enabled: true,
      scriptUrl: 'https://www.googletagmanager.com/gtag/js?id=G-TEST123',
      websiteId: 'G-TEST123',
      recorderEnabled: false,
      recorderUrl: null,
    } as never);
    const { ensureAnalyticsTracking } = await loadService();

    await ensureAnalyticsTracking('someone');

    expect(document.getElementById('fmf-ga4-gtag')).not.toBeNull();
    expect(document.getElementById('fmf-ga4-config')?.textContent).toContain("gtag('config','G-TEST123')");
    expect(document.getElementById('fmf-umami-tracker')).toBeNull();
  });

  it('fails soft: disabled config injects nothing and never throws', async () => {
    vi.mocked(fetchWithAuth).mockResolvedValue({
      provider: 'NONE', enabled: false, scriptUrl: null, websiteId: null,
      recorderEnabled: false, recorderUrl: null,
    } as never);
    const { ensureAnalyticsTracking } = await loadService();

    await expect(ensureAnalyticsTracking('someone')).resolves.toBeUndefined();
    expect(document.head.querySelectorAll('script')).toHaveLength(0);
  });

  it('fails soft on fetch errors', async () => {
    vi.mocked(fetchWithAuth).mockRejectedValue(new Error('backend down'));
    const { ensureAnalyticsTracking } = await loadService();

    await expect(ensureAnalyticsTracking('someone')).resolves.toBeUndefined();
    expect(document.head.querySelectorAll('script')).toHaveLength(0);
  });
});
