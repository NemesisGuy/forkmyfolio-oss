import { describe, it, expect } from 'vitest';
import {
  projectFactRows,
  projectStatusLabel,
  formatProjectPeriod,
  truncateWords,
  splitFeaturedProjects,
} from './projectFacts';

/** §27f: optional project attribute facts — mirror of the Nuxt spec. */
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
    expect(split.featured.map((p: { title: string }) => p.title)).toEqual(['A', 'B']);
    expect(split.overflow).toEqual([]);
  });

  it('splitFeaturedProjects: featured subset → cards, rest overflow', () => {
    const split = splitFeaturedProjects([
      { title: 'A', featured: true },
      { title: 'B' },
      { title: 'C', featured: true },
      { title: 'D', featured: false },
    ]);
    expect(split.featured.map((p: { title: string }) => p.title)).toEqual(['A', 'C']);
    expect(split.overflow.map((p: { title: string }) => p.title)).toEqual(['B', 'D']);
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

  // §27k: completed/archived projects without an end date must not claim
  // "– Present" (or a duration running to today) — start month only.
  it('terminal statuses without end date show start month only', () => {
    const now = new Date('2026-12-15T00:00:00');
    expect(formatProjectPeriod('2026-05-01', null, now, 'COMPLETED')).toBe('May 2026');
    expect(formatProjectPeriod('2026-05-01', null, now, 'ARCHIVED')).toBe('May 2026');
    expect(formatProjectPeriod('2026-05-01', null, now, 'ONGOING')).toBe('May 2026 – Present (7 months)');
    expect(formatProjectPeriod('2026-05-01', '2026-09-01', now, 'COMPLETED')).toBe('May 2026 – Sep 2026 (4 months)');
    // Row-level pin: a completed project fact row carries no "Present".
    const rows = projectFactRows({ status: 'COMPLETED', startedAt: '2026-05-01' });
    expect(rows).toEqual([
      { label: 'Status', value: 'Completed' },
      { label: 'Period', value: 'May 2026' },
    ]);
  });

  // §27k: excerpts clamp at word boundaries, never mid-word.
  it('truncateWords cuts at a word boundary and collapses whitespace', () => {
    expect(truncateWords('Built with Spring Boot and Java on the backend', 12)).toBe('Built with…');
    expect(truncateWords('short text', 140)).toBe('short text');
    expect(truncateWords('line one\nline   two\t tabbed', 140)).toBe('line one line two tabbed');
    expect(truncateWords(null, 10)).toBe('');
    expect(truncateWords(undefined, 10)).toBe('');
    expect(truncateWords('TorqueBooks - Workshop Management Platform', 10)).toBe('TorqueBook…');
  });
});
