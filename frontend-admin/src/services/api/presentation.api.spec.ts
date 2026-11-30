import { beforeEach, describe, expect, it, vi } from 'vitest';

/**
 * Phase 1 API-contract pins (Implementation Plan §5).
 *
 * Every presentation call is authenticated and owner-scoped (`/me/**`): a
 * caller cannot pass somebody else's slug, and the response of a PUT is the
 * authoritative refreshed DTO. PDF previews are requested as Blobs so the
 * admin page can render the real generator output inline.
 */
vi.mock('@/services/api/apiClient', () => ({ fetchWithAuth: vi.fn() }));

import { fetchWithAuth } from '@/services/api/apiClient';
import { getConfig, preview, saveItems, saveSections } from './presentation.api';
import type {
  UpdateItemVisibilityRequest,
  UpdateSectionConfigRequest,
} from './presentation.types';

const mockedFetch = vi.mocked(fetchWithAuth);

beforeEach(() => {
  vi.clearAllMocks();
  mockedFetch.mockResolvedValue({} as never);
});

describe('presentation.api.ts (Phase 1 contract)', () => {
  it('GETs the effective config from the authenticated owner-scoped path', async () => {
    await getConfig();
    expect(mockedFetch).toHaveBeenCalledTimes(1);
    expect(mockedFetch).toHaveBeenCalledWith('/me/presentation', { method: 'GET' }, true);
  });

  it('PUTs changed-only section rows and asks for the refreshed DTO', async () => {
    const changes: UpdateSectionConfigRequest[] = [
      { format: 'BRIEF', sectionKey: 'projects', included: false, sortOrder: 3 },
    ];
    await saveSections(changes);
    expect(mockedFetch).toHaveBeenCalledWith('/me/presentation/sections', {
      method: 'PUT',
      body: changes,
    }, true);
  });

  it('PUTs changed-only item rows with all three tri-state values', async () => {
    const changes: UpdateItemVisibilityRequest[] = [{
      itemType: 'EXPERIENCE',
      itemUuid: '11111111-1111-1111-1111-111111111111',
      website: 'INHERIT',
      brief: 'EXCLUDE',
      full: 'INCLUDE',
    }];
    await saveItems(changes);
    expect(mockedFetch).toHaveBeenCalledWith('/me/presentation/items', {
      method: 'PUT',
      body: changes,
    }, true);
  });

  it('fetches the Brief PDF preview as a blob, lowercase path, no draft query', async () => {
    await preview('BRIEF');
    expect(mockedFetch).toHaveBeenCalledWith('/me/presentation/preview/brief', {
      method: 'GET',
      responseType: 'blob',
    }, true);
  });

  it('POSTs the Full PDF preview with the draft config when the page has unsaved edits', async () => {
    const draft = {
      formats: { FULL: { sections: [], mode: 'FULL', pdfTemplate: null } },
      items: [],
    };
    await preview('FULL', draft);
    expect(mockedFetch).toHaveBeenCalledWith('/me/presentation/preview/full', {
      method: 'POST',
      body: draft,
      responseType: 'blob',
    }, true);
  });

  it('never includes a foreign slug or portfolio path in a presentation request', async () => {
    await getConfig();
    await saveSections([]);
    await saveItems([]);
    await preview('BRIEF');
    for (const call of mockedFetch.mock.calls) {
      const path = call[0] as string;
      expect(path.startsWith('/me/presentation'), `${path} is owner-scoped`).toBe(true);
      expect(path).not.toContain('another-user');
      expect(path).not.toContain('/portfolios/');
      expect(call[2]).toBe(true);
    }
  });
});
