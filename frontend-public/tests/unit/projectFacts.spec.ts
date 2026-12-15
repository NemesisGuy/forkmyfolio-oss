import { describe, it, expect } from 'vitest';
import {
  projectFactRows,
  projectStatusLabel,
  formatProjectPeriod,
  splitFeaturedProjects,
} from '../../shared/utils/projectFacts';

/** §27f: optional project attribute facts — only set fields render rows. */
describe('projectFacts', () => {
  it('renders no rows when nothing is set', () => {
    expect(projectFactRows({})).toEqual([]);
    expect(projectStatusLabel({})).toBeNull();
  });

  it('builds rows in lifecycle → ownership → scale order', () => {
    const rows = projectFactRows({
      status: 'ONGOING',
      startedAt: '2024-03-01',
      ownershipType: 'PERSONAL',
      licenseType: 'MIT',
      licenseUrl: 'https://example.com/LICENSE',
      activeUsers: '50k+',
      testCount: 1200,
      coveragePercent: 87,
      performanceNote: 'p95 < 200ms',
      architectureNote: 'Spring Boot + PostgreSQL',
    });
    expect(rows.map((r) => r.label)).toEqual([
      'Status', 'Period', 'Ownership', 'License', 'Active users', 'Tests', 'Coverage', 'Performance', 'Architecture',
    ]);
    expect(rows[0].value).toBe('Ongoing');
    expect(rows[2].value).toBe('Personal project');
    expect(rows[3]).toEqual({ label: 'License', value: 'MIT', href: 'https://example.com/LICENSE' });
    expect(rows[5].value).toBe('1200 tests');
    expect(rows[6].value).toBe('87%');
  });

  it('splitFeaturedProjects: none featured = all cards (legacy)', () => {
    const all = [{ title: 'A' }, { title: 'B', featured: false }];
    const split = splitFeaturedProjects(all);
    expect(split.featured.map((p: any) => p.title)).toEqual(['A', 'B']);
    expect(split.overflow).toEqual([]);
  });

  it('splitFeaturedProjects: featured subset → cards, rest overflow', () => {
    const split = splitFeaturedProjects([
      { title: 'A', featured: true },
      { title: 'B' },
      { title: 'C', featured: true },
      { title: 'D', featured: false },
    ]);
    expect(split.featured.map((p: any) => p.title)).toEqual(['A', 'C']);
    expect(split.overflow.map((p: any) => p.title)).toEqual(['B', 'D']);
  });

  it('architecture row combines styles + note (§27h)', () => {
    const rows = projectFactRows({
      architectureStyles: ['MODULAR_MONOLITH', 'EVENT_DRIVEN', 'ASYNC', 'KUBERNETES'],
      architectureNote: 'Spring Boot + PostgreSQL',
    });
    expect(rows).toEqual([
      { label: 'Architecture', value: 'Modular monolith, Event-driven, Async processing, Kubernetes · Spring Boot + PostgreSQL' },
    ]);
  });

  it('formats periods with duration', () => {
    const now = new Date('2026-12-15T00:00:00');
    expect(formatProjectPeriod('2024-03-01', '2025-06-15', now)).toBe('Mar 2024 – Jun 2025 (1y 3m)');
    expect(formatProjectPeriod('2024-03-01', null, now)).toBe('Mar 2024 – Present (2y 9m)');
    expect(formatProjectPeriod(null, '2025-06-15', now)).toBe('Until Jun 2025');
    expect(formatProjectPeriod(null, null, now)).toBeNull();
  });
});
