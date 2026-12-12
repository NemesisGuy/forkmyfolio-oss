import { describe, it, expect } from 'vitest';
import { buildTrackingHead, trackingHostUrl } from '../../app/composables/useAnalyticsTracking';

/**
 * Audit hill climb (§27): the Umami script tags must pin `data-host-url` to
 * the configured instance origin — without it, the modern cloud-built
 * tracker posts pageviews to gateway.umami.is instead of the owner's
 * instance (verified live on DEV 2026-12-12).
 */
describe('buildTrackingHead (umami host-url pinning)', () => {
  const umamiCfg = {
    provider: 'UMAMI' as const,
    enabled: true,
    scriptUrl: 'https://umami.example.com/script.js',
    websiteId: '11111111-2222-3333-4444-555555555555',
    recorderEnabled: false,
    recorderUrl: null,
  };

  it('pins data-host-url to the script origin on the tracker tag', () => {
    const head = buildTrackingHead(umamiCfg) as { script: Array<Record<string, unknown>> };
    expect(head.script).toHaveLength(1);
    expect(head.script[0]['data-host-url']).toBe('https://umami.example.com');
    expect(head.script[0]['data-website-id']).toBe('11111111-2222-3333-4444-555555555555');
    expect(head.script[0]['data-do-not-track']).toBe('true');
  });

  it('pins data-host-url on the recorder tag too', () => {
    const head = buildTrackingHead({
      ...umamiCfg,
      recorderEnabled: true,
      recorderUrl: 'https://umami.example.com/recorder.js',
    }) as { script: Array<Record<string, unknown>> };
    expect(head.script).toHaveLength(2);
    expect(head.script[1]['data-host-url']).toBe('https://umami.example.com');
  });

  it('returns no scripts when disabled or incomplete', () => {
    expect(buildTrackingHead(null)).toEqual({});
    expect(buildTrackingHead({ ...umamiCfg, enabled: false })).toEqual({});
    expect(buildTrackingHead({ ...umamiCfg, scriptUrl: null })).toEqual({});
    expect(buildTrackingHead({ ...umamiCfg, websiteId: null })).toEqual({});
  });

  it('GA4 head carries gtag + config and no host-url', () => {
    const head = buildTrackingHead({
      provider: 'GA4',
      enabled: true,
      scriptUrl: 'https://www.googletagmanager.com/gtag/js?id=G-TEST123',
      websiteId: 'G-TEST123',
      recorderEnabled: false,
      recorderUrl: null,
    }) as { script: Array<Record<string, unknown>> };
    expect(head.script).toHaveLength(2);
    expect(head.script[0].src).toContain('googletagmanager');
    expect(head.script[0]['data-host-url']).toBeUndefined();
    expect(String(head.script[1].innerHTML)).toContain("gtag('config','G-TEST123')");
  });

  it('trackingHostUrl extracts the origin and fails soft', () => {
    expect(trackingHostUrl('https://umami.example.com:8443/script.js')).toBe('https://umami.example.com:8443');
    expect(trackingHostUrl('not a url')).toBe('');
  });
});
