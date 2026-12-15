
import { fetchWithAuth } from '@/services/api/apiClient';
import type { JobApplication, CreateJobApplicationRequest, UpdateJobApplicationRequest, JobApplicationNote, NoteCategory } from '@/types';

const BASE_URL = '/me/job-applications';

class JobApplicationService {
  async getAll(): Promise<JobApplication[]> {
    return await fetchWithAuth(BASE_URL);
  }

  async getByUuid(uuid: string): Promise<JobApplication> {
    return await fetchWithAuth(`${BASE_URL}/${uuid}`);
  }

  async create(data: CreateJobApplicationRequest): Promise<JobApplication> {
    return await fetchWithAuth(BASE_URL, {
      method: 'POST',
      body: data
    });
  }

  async update(uuid: string, data: UpdateJobApplicationRequest): Promise<JobApplication> {
    return await fetchWithAuth(`${BASE_URL}/${uuid}`, {
      method: 'PUT',
      body: data
    });
  }

  async delete(uuid: string): Promise<void> {
    await fetchWithAuth(`${BASE_URL}/${uuid}`, {
      method: 'DELETE'
    });
  }

  async addNote(applicationUuid: string, content: string, category: NoteCategory = 'GENERAL'): Promise<JobApplicationNote> {
    // §27d: JSON body {content, category} (backend defaults GENERAL when absent).
    return await fetchWithAuth(`${BASE_URL}/${applicationUuid}/notes`, {
      method: 'POST',
      body: { content, category }
    });
  }

  async deleteNote(applicationUuid: string, noteUuid: string): Promise<void> {
    await fetchWithAuth(`${BASE_URL}/${applicationUuid}/notes/${noteUuid}`, {
      method: 'DELETE'
    });
  }
}

export const jobApplicationService = new JobApplicationService();
