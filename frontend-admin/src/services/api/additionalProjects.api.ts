import { fetchWithAuth } from './apiClient';

/**
 * @file src/services/api/additionalProjects.api.ts
 * @description Owner-scoped API helpers for Additional Projects
 *              (`/me/additional-projects`). These are the compact "More
 *              projects" entries shown beneath the main projects on the
 *              public portfolio; ownership is resolved from the authenticated
 *              principal, so no caller-supplied slug is ever sent.
 */

export interface AdditionalProject {
  uuid: string;
  name: string;
  summary?: string;
  techStack?: string;
  liveUrl?: string;
  repoUrl?: string;
  /** §27f: blog post / article / write-up about this project. */
  blogPostUrl?: string;
  /** §27f attribute groups (all optional). */
  status?: string;
  startedAt?: string;
  endedAt?: string;
  licenseType?: string;
  licenseUrl?: string;
  ownershipType?: string;
  activeUsers?: string;
  testCount?: number;
  coveragePercent?: number;
  performanceNote?: string;
  architectureNote?: string;
  architectureStyles?: string[];
  displayOrder: number;
  visible: boolean;
}

export interface CreateAdditionalProjectRequest {
  name: string;
  summary?: string;
  techStack?: string;
  liveUrl?: string;
  repoUrl?: string;
  blogPostUrl?: string;
  status?: string;
  startedAt?: string;
  endedAt?: string;
  licenseType?: string;
  licenseUrl?: string;
  ownershipType?: string;
  activeUsers?: string;
  testCount?: number;
  coveragePercent?: number;
  performanceNote?: string;
  architectureNote?: string;
  architectureStyles?: string[];
  displayOrder?: number;
  visible?: boolean;
}

export type UpdateAdditionalProjectRequest = Partial<CreateAdditionalProjectRequest> & {
  name?: string;
};

const BASE_PATH = '/me/additional-projects';

/** GET /api/v1/me/additional-projects — all of the current user's entries. */
export const getAdditionalProjects = (): Promise<AdditionalProject[]> =>
  fetchWithAuth<AdditionalProject[]>(BASE_PATH, { method: 'GET' }, true);

/** GET /api/v1/me/additional-projects/{uuid} */
export const getAdditionalProject = (uuid: string): Promise<AdditionalProject> =>
  fetchWithAuth<AdditionalProject>(`${BASE_PATH}/${uuid}`, { method: 'GET' }, true);

/** POST /api/v1/me/additional-projects */
export const createAdditionalProject = (
  data: CreateAdditionalProjectRequest,
): Promise<AdditionalProject> =>
  fetchWithAuth<AdditionalProject>(BASE_PATH, { method: 'POST', body: data }, true);

/** PUT /api/v1/me/additional-projects/{uuid} */
export const updateAdditionalProject = (
  uuid: string,
  data: UpdateAdditionalProjectRequest,
): Promise<AdditionalProject> =>
  fetchWithAuth<AdditionalProject>(`${BASE_PATH}/${uuid}`, { method: 'PUT', body: data }, true);

/** DELETE /api/v1/me/additional-projects/{uuid} */
export const deleteAdditionalProject = (uuid: string): Promise<void> =>
  fetchWithAuth<void>(`${BASE_PATH}/${uuid}`, { method: 'DELETE' }, true);

export const additionalProjectsApi = {
  getAll: getAdditionalProjects,
  getById: getAdditionalProject,
  create: createAdditionalProject,
  update: updateAdditionalProject,
  remove: deleteAdditionalProject,
  delete: deleteAdditionalProject,
};
