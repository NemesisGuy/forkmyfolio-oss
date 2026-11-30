/**
 * @file src/services/api/presentation.types.ts
 * @description Shared types and constants for the multi-format presentation
 *              admin UI (Phase 1 of FEATURE_MULTI_FORMAT_PROFILES).
 *
 * Wire contract (Implementation Plan §5):
 *   GET    /api/v1/me/presentation            -> PresentationConfigDto
 *   PUT    /api/v1/me/presentation/sections   -> PresentationConfigDto
 *   PUT    /api/v1/me/presentation/items      -> PresentationConfigDto
 *   GET    /api/v1/me/presentation/preview/{brief|full} -> application/pdf (saved config)
 *   POST   /api/v1/me/presentation/preview/{brief|full} -> application/pdf (draft body)
 *
 * The section keys below mirror `ExportPreferences.SECTION_KEYS` on the
 * backend (canonical render order). All paths are owner-scoped `/me/**`: no
 * slug from another user is ever part of a presentation request.
 */

/** The three independent presentation formats (backed by `PresentationFormat`). */
export const PRESENTATION_FORMATS = ['WEBSITE', 'BRIEF', 'FULL'] as const;
export type PresentationFormat = (typeof PRESENTATION_FORMATS)[number];

/** Only the two document formats have a PDF preview endpoint. */
export const PDF_FORMATS = ['BRIEF', 'FULL'] as const;
export type PdfPresentationFormat = (typeof PDF_FORMATS)[number];

/** Tri-state item visibility (D1/D2: absence means INHERIT). */
export const VISIBILITY_OPTIONS = ['INCLUDE', 'EXCLUDE', 'INHERIT'] as const;
export type ItemVisibilityValue = (typeof VISIBILITY_OPTIONS)[number];

export type VisibilityField = 'website' | 'brief' | 'full';

/** The three visibility columns, in display order. */
export const VISIBILITY_FIELDS: readonly VisibilityField[] = ['website', 'brief', 'full'];

/** Frontend label for every visibility option (INHERIT stays the safe default). */
export const VISIBILITY_LABELS: Record<ItemVisibilityValue, string> = {
  INCLUDE: 'Include',
  EXCLUDE: 'Exclude',
  INHERIT: 'Inherit (existing)',
};

/**
 * Friendly labels for backend itemType values. The backend DTO currently
 * carries only `itemType` + `itemUuid` (no display metadata), so the matrix
 * falls back to these names plus a short UUID instead of printing a raw GUID.
 */
export const ITEM_TYPE_LABELS: Record<string, string> = {
  EXPERIENCE: 'Experience entry',
  PROJECT: 'Project',
  SKILL: 'Skill',
  USERSKILL: 'Skill',
  QUALIFICATION: 'Qualification',
  TESTIMONIAL: 'Testimonial',
};

/** Human-readable labels for the seven canonical section keys. */
export const SECTION_LABELS: Record<string, string> = {
  summary: 'Summary / About',
  experience: 'Experience',
  projects: 'Projects',
  skills: 'Skills',
  qualifications: 'Qualifications / Education',
  testimonials: 'Testimonials',
  contact: 'Contact details',
};

/** Canonical section order, identical to `ExportPreferences.SECTION_KEYS`. */
export const SECTION_KEYS = [
  'summary', 'experience', 'projects', 'skills',
  'qualifications', 'testimonials', 'contact',
] as const;

export interface PresentationSection {
  sectionKey: string;
  included: boolean;
  sortOrder: number;
}

export interface PresentationFormatConfig {
  sections: PresentationSection[];
  /** Effective export mode for the format (BRIEF / FULL). */
  mode: string;
  /** Resolved PDF template name; empty/null means the global default. */
  pdfTemplate: string | null;
}

export interface PresentationItemVisibility {
  itemType: string;
  itemUuid: string;
  website: ItemVisibilityValue;
  brief: ItemVisibilityValue;
  full: ItemVisibilityValue;
  /** Optional display metadata (the Phase 1 backend DTO does not send these). */
  label?: string | null;
  description?: string | null;
}

export interface PresentationConfigDto {
  /** Format-keyed map as returned by the backend (`Map<String, FormatConfigDto>`). */
  formats: Record<string, PresentationFormatConfig>;
  items: PresentationItemVisibility[];
}

export interface UpdateSectionConfigRequest {
  format: PresentationFormat;
  sectionKey: string;
  included: boolean;
  sortOrder: number;
}

export interface UpdateItemVisibilityRequest {
  itemType: string;
  itemUuid: string;
  website: ItemVisibilityValue;
  brief: ItemVisibilityValue;
  full: ItemVisibilityValue;
}
