/**
 * Project attribute facts (§27f) — display rows for detail pages.
 * Mirror of frontend-public/shared/utils/projectFacts.ts (keep in sync).
 * Only fields actually set on the project render a row.
 */
export interface ProjectFactSource {
  status?: string | null;
  startedAt?: string | null;
  endedAt?: string | null;
  licenseType?: string | null;
  licenseUrl?: string | null;
  ownershipType?: string | null;
  activeUsers?: string | null;
  testCount?: number | null;
  coveragePercent?: number | null;
  performanceNote?: string | null;
  architectureNote?: string | null;
  architectureStyles?: string[] | null;
}

export interface ProjectFactRow {
  label: string;
  value: string;
  href?: string;
}

export function prettyEnum(name: string): string {
  const compact = name.replace(/_/g, ' ');
  return compact ? compact.charAt(0).toUpperCase() + compact.slice(1).toLowerCase() : compact;
}

const LICENSE_LABELS: Record<string, string> = {
  MIT: 'MIT',
  APACHE_2: 'Apache 2.0',
  GPL_V3: 'GPL-3.0',
  BSD: 'BSD',
  ISC: 'ISC',
  PROPRIETARY: 'Proprietary',
  ALL_RIGHTS_RESERVED: 'All rights reserved',
  OTHER: 'Other',
};

export function licenseLabel(licenseType: string): string {
  return LICENSE_LABELS[licenseType] ?? prettyEnum(licenseType);
}

const MONTH_FMT = new Intl.DateTimeFormat('en-US', { month: 'short', year: 'numeric' });

function parseDate(value: string): Date | null {
  const d = new Date(value.length === 10 ? `${value}T00:00:00` : value);
  return Number.isNaN(d.getTime()) ? null : d;
}

export function formatDuration(start: Date, end: Date): string {
  const months = Math.max(
    0,
    (end.getFullYear() - start.getFullYear()) * 12 + (end.getMonth() - start.getMonth()),
  );
  if (months === 0) return 'under a month';
  const years = Math.floor(months / 12);
  const rest = months % 12;
  if (years && rest) return `${years}y ${rest}m`;
  if (years) return `${years}y`;
  return `${rest} month${rest === 1 ? '' : 's'}`;
}

export function formatProjectPeriod(startedAt?: string | null, endedAt?: string | null, now = new Date(), status?: string | null): string | null {
  const start = startedAt ? parseDate(startedAt) : null;
  const end = endedAt ? parseDate(endedAt) : null;
  if (!start && !end) return null;
  // §27k: a completed/archived project with no end date is not "still
  // running" — show the start month only, no "– Present", no duration.
  if (start && !end && (status === 'COMPLETED' || status === 'ARCHIVED')) {
    return MONTH_FMT.format(start);
  }
  const left = start ? MONTH_FMT.format(start) : '';
  const right = end ? MONTH_FMT.format(end) : 'Present';
  const base = start && end ? `${left} – ${right}` : start ? `${left} – Present` : `Until ${right}`;
  if (start) {
    return `${base} (${formatDuration(start, end ?? now)})`;
  }
  return base;
}

/**
 * §27k: word-boundary truncation for list/card excerpts. Collapses
 * whitespace, then cuts at the last space before the limit so excerpts
 * never end mid-word ("Built wi…" -> "Built with …"). Falls back to a
 * hard cut only when the first word itself exceeds the limit.
 */
export function truncateWords(text: string | null | undefined, max: number): string {
  if (!text) return '';
  const flat = text.replace(/\s+/g, ' ').trim();
  if (flat.length <= max) return flat;
  const cut = flat.slice(0, max);
  const lastSpace = cut.lastIndexOf(' ');
  const base = lastSpace >= Math.floor(max * 0.5) ? cut.slice(0, lastSpace) : cut;
  return `${base.trimEnd()}…`;
}

const ARCHITECTURE_STYLE_LABELS: Record<string, string> = {
  MONOLITH: 'Monolith',
  MODULAR_MONOLITH: 'Modular monolith',
  MICROSERVICES: 'Microservices',
  DISTRIBUTED_SYSTEMS: 'Distributed systems',
  LAYERED: 'Layered architecture',
  CLEAN_ARCHITECTURE: 'Clean architecture',
  HEXAGONAL: 'Hexagonal architecture',
  EVENT_DRIVEN: 'Event-driven',
  ASYNC: 'Async processing',
  REALTIME: 'Real-time',
  SERVERLESS: 'Serverless',
  SERVICE_ORIENTED: 'Service-oriented (SOA)',
  CLIENT_SERVER: 'Client-server',
  KUBERNETES: 'Kubernetes',
};

export const ARCHITECTURE_STYLE_OPTIONS: Array<{ value: string; label: string }> =
  Object.entries(ARCHITECTURE_STYLE_LABELS).map(([value, label]) => ({ value, label }));

export function architectureStyleLabel(style: string): string {
  return ARCHITECTURE_STYLE_LABELS[style] ?? prettyEnum(style);
}

export function projectFactRows(project: ProjectFactSource): ProjectFactRow[] {
  const rows: ProjectFactRow[] = [];
  if (project.status) rows.push({ label: 'Status', value: prettyEnum(project.status) });
  const period = formatProjectPeriod(project.startedAt, project.endedAt, new Date(), project.status);
  if (period) rows.push({ label: 'Period', value: period });
  if (project.ownershipType) rows.push({ label: 'Ownership', value: `${prettyEnum(project.ownershipType)} project` });
  if (project.licenseType) {
    rows.push({
      label: 'License',
      value: licenseLabel(project.licenseType),
      href: project.licenseUrl || undefined,
    });
  }
  if (project.activeUsers?.trim()) rows.push({ label: 'Active users', value: project.activeUsers.trim() });
  if (project.testCount != null) rows.push({ label: 'Tests', value: `${project.testCount} tests` });
  if (project.coveragePercent != null) rows.push({ label: 'Coverage', value: `${project.coveragePercent}%` });
  if (project.performanceNote?.trim()) rows.push({ label: 'Performance', value: project.performanceNote.trim() });
  const styleLabels = (project.architectureStyles ?? [])
    .map((s) => ARCHITECTURE_STYLE_LABELS[s] ?? prettyEnum(s))
    .filter(Boolean);
  const archParts: string[] = [];
  if (styleLabels.length) archParts.push(styleLabels.join(', '));
  if (project.architectureNote?.trim()) archParts.push(project.architectureNote.trim());
  if (archParts.length) rows.push({ label: 'Architecture', value: archParts.join(' · ') });
  return rows;
}

export function projectStatusLabel(project: ProjectFactSource): string | null {
  return project.status ? prettyEnum(project.status) : null;
}

/**
 * §27g featured curation: when ANY project is featured, featured ones render
 * as full cards and the rest collapse into the compact "More projects" list.
 * With none featured, everything stays a card (legacy behaviour).
 */
export function splitFeaturedProjects<T extends { featured?: boolean | null }>(
  projects: T[],
): { featured: T[]; overflow: T[] } {
  const featured = projects.filter((p) => p.featured);
  if (featured.length === 0) {
    return { featured: [...projects], overflow: [] };
  }
  return { featured, overflow: projects.filter((p) => !p.featured) };
}
