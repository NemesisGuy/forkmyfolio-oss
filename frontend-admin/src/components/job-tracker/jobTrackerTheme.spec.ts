import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';

/**
 * Regression pin: job-tracker glass surfaces must use the theme variables
 * from assets/glass.css. A hardcoded white background left white text on
 * white in dark mode (blog screenshot, Dec 2026).
 */
describe('job tracker theme-aware glass surfaces', () => {
  const files = ['JobApplicationCard.vue', 'JobApplicationBoard.vue', 'JobTrackerDueWidget.vue'];

  for (const file of files) {
    it(`${file} uses theme variables instead of a hardcoded white background`, () => {
      const source = readFileSync(
        join(process.cwd(), 'src', 'components', 'job-tracker', file),
        'utf8',
      );
      expect(source).not.toContain('rgba(255, 255, 255');
      expect(source).toContain('var(--glass-bg)');
      expect(source).toContain('var(--glass-text)');
    });
  }

  it('JobApplicationDetailsModal uses a theme-aware inner surface for notes and description', () => {
    const source = readFileSync(
      join(process.cwd(), 'src', 'components', 'job-tracker', 'JobApplicationDetailsModal.vue'),
      'utf8',
    );
    expect(source).not.toContain('bg-light bg-opacity-75');
    expect(source).toContain('.detail-card');
    expect(source).toContain('var(--bs-body-bg-rgb)');
    expect(source).toContain('var(--bs-body-color)');
  });
});
