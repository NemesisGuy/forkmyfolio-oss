/**
 * @file src/services/api/presentation.api.ts
 * @description Owner-scoped API helpers for the multi-format presentation
 *              admin page. All endpoints live under `/me/presentation`, so
 *              the backend resolves ownership from the authenticated
 *              principal — no caller-supplied slug (no IDOR surface).
 *
 * `fetchWithAuth` attaches the Authorization header and unwraps the
 * `ApiResponseWrapper`; the PDF preview asks for a raw Blob so the UI can
 * render the real generator output inline without leaving the app.
 */
import { fetchWithAuth } from './apiClient';
import type {
  PdfPresentationFormat,
  PresentationConfigDto,
  UpdateItemVisibilityRequest,
  UpdateSectionConfigRequest,
} from './presentation.types';

export type {
  ItemVisibilityValue,
  PdfPresentationFormat,
  PresentationConfigDto,
  PresentationFormat,
  PresentationFormatConfig,
  PresentationItemVisibility,
  PresentationSection,
  UpdateItemVisibilityRequest,
  UpdateSectionConfigRequest,
  VisibilityField,
} from './presentation.types';

/** GET the effective configuration for the *current* user only. */
export const getConfig = (): Promise<PresentationConfigDto> =>
  fetchWithAuth<PresentationConfigDto>('/me/presentation', { method: 'GET' }, true);

/**
 * PUT only the section rows that actually changed. The backend returns the
 * full refreshed DTO so the UI can re-sync from an authoritative source.
 */
export const saveSections = (changes: UpdateSectionConfigRequest[]): Promise<PresentationConfigDto> =>
  fetchWithAuth<PresentationConfigDto>('/me/presentation/sections', {
    method: 'PUT',
    body: changes,
  }, true);

/** PUT only the per-item visibility rows that actually changed. */
export const saveItems = (changes: UpdateItemVisibilityRequest[]): Promise<PresentationConfigDto> =>
  fetchWithAuth<PresentationConfigDto>('/me/presentation/items', {
    method: 'PUT',
    body: changes,
  }, true);

/**
 * Fetch a real PDF from the real generator for inline display.
 * With a draft config, POST it so the backend renders the UNSAVED state;
 * without one, GET the saved configuration's PDF. The UI labels which state
 * is being previewed.
 */
export const preview = (
  format: PdfPresentationFormat,
  draft?: PresentationConfigDto | null,
): Promise<Blob> => {
  const path = `/me/presentation/preview/${format.toLowerCase()}`;
  if (draft) {
    return fetchWithAuth<Blob>(path, {
      method: 'POST',
      body: draft,
      responseType: 'blob',
    }, true);
  }
  return fetchWithAuth<Blob>(path, { method: 'GET', responseType: 'blob' }, true);
};

export const presentationApi = { getConfig, saveSections, saveItems, preview };
