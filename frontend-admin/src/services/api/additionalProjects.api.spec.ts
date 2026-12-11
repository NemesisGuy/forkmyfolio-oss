import { beforeEach, describe, expect, it, vi } from 'vitest';

/**
 * Additional Projects API-contract pins: every call is authenticated and
 * owner-scoped under `/me/additional-projects` (never a portfolio slug path),
 * with the documented methods (GET/POST on the collection, GET/PUT/DELETE
 * on an item).
 */
vi.mock('@/services/api/apiClient', () => ({ fetchWithAuth: vi.fn() }));

import { fetchWithAuth } from '@/services/api/apiClient';
import {
  additionalProjectsApi,
  createAdditionalProject,
  deleteAdditionalProject,
  getAdditionalProjects,
  updateAdditionalProject,
  type CreateAdditionalProjectRequest,
} from './additionalProjects.api';

const mockedFetch = vi.mocked(fetchWithAuth);

beforeEach(() => {
  vi.clearAllMocks();
  mockedFetch.mockResolvedValue({} as never);
});

describe('additionalProjects.api.ts', () => {
  it('GETs the owner-scoped collection', async () => {
    await getAdditionalProjects();
    expect(mockedFetch).toHaveBeenCalledTimes(1);
    expect(mockedFetch).toHaveBeenCalledWith('/me/additional-projects', { method: 'GET' }, true);
  });

  it('POSTs a new additional project to the collection', async () => {
    const data: CreateAdditionalProjectRequest = {
      name: 'Side Project',
      summary: 'A small thing',
      techStack: 'Vue, TypeScript',
      liveUrl: 'https://example.com/live',
      repoUrl: 'https://github.com/example/side',
      displayOrder: 3,
      visible: true,
    };
    await createAdditionalProject(data);
    expect(mockedFetch).toHaveBeenCalledWith(
      '/me/additional-projects',
      { method: 'POST', body: data },
      true,
    );
  });

  it('PUTs updates to the item path', async () => {
    const data = { name: 'Renamed', visible: false };
    await updateAdditionalProject('uuid-1', data);
    expect(mockedFetch).toHaveBeenCalledWith(
      '/me/additional-projects/uuid-1',
      { method: 'PUT', body: data },
      true,
    );
  });

  it('DELETEs the item path', async () => {
    await deleteAdditionalProject('uuid-1');
    expect(mockedFetch).toHaveBeenCalledWith(
      '/me/additional-projects/uuid-1',
      { method: 'DELETE' },
      true,
    );
  });

  it('exposes the same helpers on the additionalProjectsApi object', async () => {
    await additionalProjectsApi.getAll();
    await additionalProjectsApi.create({ name: 'X' });
    await additionalProjectsApi.update('uuid-2', { visible: false });
    await additionalProjectsApi.remove('uuid-2');
    await additionalProjectsApi.delete('uuid-3');

    const calls = mockedFetch.mock.calls.map((c) => [c[0], (c[1] as { method?: string })?.method]);
    expect(calls).toEqual([
      ['/me/additional-projects', 'GET'],
      ['/me/additional-projects', 'POST'],
      ['/me/additional-projects/uuid-2', 'PUT'],
      ['/me/additional-projects/uuid-2', 'DELETE'],
      ['/me/additional-projects/uuid-3', 'DELETE'],
    ]);
  });

  it('never sends a foreign slug or a public portfolio path', async () => {
    await getAdditionalProjects();
    await createAdditionalProject({ name: 'X' });
    await updateAdditionalProject('uuid-9', { name: 'Y' });
    await deleteAdditionalProject('uuid-9');

    for (const call of mockedFetch.mock.calls) {
      const path = call[0] as string;
      expect(path.startsWith('/me/additional-projects'), `${path} is owner-scoped`).toBe(true);
      expect(path).not.toContain('/portfolios/');
      expect(call[2]).toBe(true);
    }
  });
});
