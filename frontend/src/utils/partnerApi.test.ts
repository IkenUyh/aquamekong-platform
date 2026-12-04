import { describe, expect, it } from 'vitest';
import {
  buildPartnerCurlExamples,
  normalizeBaseUrl,
  quotaUsagePercent,
  validateWebhookUrlInput,
} from './partnerApi';

describe('partnerApi utils', () => {
  it('normalizes trailing slashes and builds curl examples', () => {
    expect(normalizeBaseUrl('https://aquamekong.vn///')).toBe('https://aquamekong.vn');
    const examples = buildPartnerCurlExamples({
      baseUrl: 'https://api.aquamekong.vn/',
      stationId: 7,
      from: '2026-04-01',
      to: '2026-04-07',
    });
    expect(examples).toHaveLength(5);
    expect(examples[0].command).toContain('https://api.aquamekong.vn/api/partner/v1/stations');
    expect(examples[3].command).toContain('exports/measurements.csv?stationId=7&from=2026-04-01&to=2026-04-07');
  });

  it('rejects non-https and local webhook URLs', () => {
    expect(validateWebhookUrlInput('http://partner.vn/hook')).toContain('https://');
    expect(validateWebhookUrlInput('https://localhost/hook')).toContain('nội bộ');
    expect(validateWebhookUrlInput('https://127.0.0.1:8443/hook')).toContain('nội bộ');
    expect(validateWebhookUrlInput('https://service.internal/hook')).toContain('nội bộ');
    expect(validateWebhookUrlInput('https://hooks.partner.vn/salinity')).toBeNull();
  });

  it('computes daily quota percentage capped at 100', () => {
    expect(quotaUsagePercent(250, 1000)).toBe(25);
    expect(quotaUsagePercent(1500, 1000)).toBe(100);
    expect(quotaUsagePercent(10, 0)).toBe(0);
  });
});

