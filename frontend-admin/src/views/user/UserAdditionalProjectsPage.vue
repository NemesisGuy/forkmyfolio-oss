<template>
  <div class="user-additional-projects-page py-5 flex-grow-1">
    <div class="container">
      <!-- Header with Add Button -->
      <div class="d-flex flex-wrap justify-content-between align-items-center mb-4 gap-3 animate-fade-in-up">
        <div>
          <h2 class="mb-1 glass-text">Additional Projects</h2>
          <p class="glass-subtitle mb-0">
            Compact extra projects shown under "More projects" on your public portfolio's
            Projects page.
          </p>
        </div>
        <button class="btn btn-primary interactive-lift" @click="openAddForm">
          <PlusCircle class="me-2" />Add Additional Project
        </button>
      </div>

      <!-- Modals -->
      <LoadingModal :visible="isLoading" />
      <ErrorModal :message="error || ''" :visible="!!error" title="An Error Occurred"
                  @close="error = null" />
      <SuccessModal :message="successMessage || ''" :visible="!!successMessage" title="Success"
                    @close="successMessage = null" />
      <ConfirmModal
        ref="confirmModalRef"
        message="Are you sure you want to delete this additional project? This action cannot be undone."
        title="Confirm Deletion"
        type="danger"
        @close="projectToDelete = null"
        @confirm="handleDeleteProject"
      />

      <!-- Add / Edit form (inline, following the CRUD pages' modal-form pattern) -->
      <div class="card glass-card mb-4 animate-fade-in-up">
        <div class="card-header">
          <h5 class="mb-0">{{ editingUuid ? 'Edit Additional Project' : 'Add Additional Project' }}</h5>
        </div>
        <div class="card-body p-4">
          <form @submit.prevent="handleSubmit">
            <div class="row g-3">
              <div class="col-12">
                <label class="form-label" for="additional-project-name">
                  Name <span class="text-danger">*</span>
                </label>
                <input id="additional-project-name" v-model="form.name" class="form-control"
                       placeholder="e.g. Weekend side project" required type="text">
              </div>
              <div class="col-12">
                <label class="form-label" for="additional-project-summary">Summary</label>
                <textarea id="additional-project-summary" v-model="form.summary" class="form-control"
                          placeholder="One or two sentences about this project..." rows="3"></textarea>
              </div>
              <div class="col-12">
                <label class="form-label" for="additional-project-tech-stack">Tech stack</label>
                <input id="additional-project-tech-stack" v-model="form.techStack" class="form-control"
                       placeholder="e.g. Vue, Spring Boot, PostgreSQL" type="text">
              </div>
              <div class="col-md-6">
                <label class="form-label" for="additional-project-live-url">Live URL</label>
                <input id="additional-project-live-url" v-model="form.liveUrl" class="form-control"
                       placeholder="https://..." type="url">
              </div>
              <div class="col-md-6">
                <label class="form-label" for="additional-project-repo-url">Repository URL</label>
                <input id="additional-project-repo-url" v-model="form.repoUrl" class="form-control"
                       placeholder="https://github.com/..." type="url">
              </div>
              <div class="col-md-6">
                <label class="form-label" for="additional-project-blog-url">Blog Post / Article URL</label>
                <input id="additional-project-blog-url" v-model="form.blogPostUrl" class="form-control"
                       placeholder="https://yourblog.com/writeup" type="url">
              </div>
              <div class="col-12">
                <hr class="my-2">
                <label class="form-label fw-semibold">Project details (optional)</label>
              </div>
              <div class="col-md-4">
                <label class="form-label" for="additional-project-status">Status</label>
                <select id="additional-project-status" v-model="form.status" class="form-select">
                  <option value="">Not specified</option>
                  <option value="PLANNED">Planned</option>
                  <option value="ONGOING">Ongoing</option>
                  <option value="PROTOTYPE">Prototype</option>
                  <option value="BETA">Beta</option>
                  <option value="COMPLETED">Completed</option>
                  <option value="ARCHIVED">Archived</option>
                </select>
              </div>
              <div class="col-md-4">
                <label class="form-label" for="additional-project-ownership">Ownership</label>
                <select id="additional-project-ownership" v-model="form.ownershipType" class="form-select">
                  <option value="">Not specified</option>
                  <option value="PERSONAL">Personal project</option>
                  <option value="EMPLOYER">Employer</option>
                  <option value="CLIENT">Client work</option>
                  <option value="COMMUNITY">Community / open source</option>
                </select>
              </div>
              <div class="col-md-4">
                <label class="form-label" for="additional-project-license">License</label>
                <select id="additional-project-license" v-model="form.licenseType" class="form-select">
                  <option value="">Not specified</option>
                  <option value="MIT">MIT</option>
                  <option value="APACHE_2">Apache 2.0</option>
                  <option value="GPL_V3">GPL-3.0</option>
                  <option value="BSD">BSD</option>
                  <option value="ISC">ISC</option>
                  <option value="PROPRIETARY">Proprietary / closed source</option>
                  <option value="ALL_RIGHTS_RESERVED">All rights reserved</option>
                  <option value="OTHER">Other</option>
                </select>
              </div>
              <div class="col-md-6">
                <label class="form-label" for="additional-project-license-url">License URL</label>
                <input id="additional-project-license-url" v-model="form.licenseUrl" class="form-control"
                       placeholder="https://github.com/you/project/blob/main/LICENSE" type="url">
              </div>
              <div class="col-md-6">
                <label class="form-label" for="additional-project-active-users">Active users</label>
                <input id="additional-project-active-users" v-model="form.activeUsers" class="form-control"
                       placeholder="Measured figure, e.g. 50k+ weekly (estimates marked ~)" type="text">
              </div>
              <div class="col-md-3">
                <label class="form-label" for="additional-project-started-at">Started</label>
                <input id="additional-project-started-at" v-model="form.startedAt" class="form-control" type="date">
              </div>
              <div class="col-md-3">
                <label class="form-label" for="additional-project-ended-at">Ended</label>
                <input id="additional-project-ended-at" v-model="form.endedAt" class="form-control" type="date">
              </div>
              <div class="col-md-3">
                <label class="form-label" for="additional-project-test-count">Test count</label>
                <input id="additional-project-test-count" v-model="form.testCount" class="form-control" min="0" type="text" inputmode="numeric">
              </div>
              <div class="col-md-3">
                <label class="form-label" for="additional-project-coverage">Coverage %</label>
                <input id="additional-project-coverage" v-model="form.coveragePercent" class="form-control" type="text" inputmode="numeric">
              </div>
              <div class="col-md-6">
                <label class="form-label" for="additional-project-performance">Performance</label>
                <input id="additional-project-performance" v-model="form.performanceNote" class="form-control"
                       placeholder="e.g. p95 &lt; 200ms at 1k RPS" type="text">
              </div>
              <div class="col-md-6">
                <label class="form-label" for="additional-project-architecture">Architecture</label>
                <input id="additional-project-architecture" v-model="form.architectureNote" class="form-control"
                       placeholder="e.g. Spring Boot + PostgreSQL + Redis" type="text">
              </div>
              <div class="col-12">
                <label class="form-label">Architecture styles</label>
                <div class="d-flex flex-wrap gap-3">
                  <div v-for="option in ARCHITECTURE_STYLE_OPTIONS" :key="option.value" class="form-check">
                    <input :id="`additional-project-arch-${option.value}`" v-model="form.architectureStyles"
                           class="form-check-input" type="checkbox" :value="option.value">
                    <label class="form-check-label" :for="`additional-project-arch-${option.value}`">{{ option.label }}</label>
                  </div>
                </div>
                <div class="form-text">How the system is structured (not the tech stack — tick all that apply).</div>
              </div>
              <div class="col-md-6">
                <label class="form-label" for="additional-project-display-order">Display order</label>
                <input id="additional-project-display-order" v-model.number="form.displayOrder"
                       class="form-control" min="0" type="number">
              </div>
              <div class="col-md-6 d-flex align-items-end">
                <div class="form-check form-switch">
                  <input id="additional-project-visible" v-model="form.visible" class="form-check-input"
                         role="switch" type="checkbox">
                  <label class="form-check-label" for="additional-project-visible">
                    Visible on public portfolio
                  </label>
                </div>
              </div>
            </div>
            <div class="mt-4 text-end">
              <button v-if="editingUuid" class="btn btn-secondary me-2" type="button" @click="openAddForm">
                Cancel Edit
              </button>
              <button class="btn btn-primary" type="submit">
                {{ editingUuid ? 'Save Changes' : 'Add Additional Project' }}
              </button>
            </div>
          </form>
        </div>
      </div>

      <!-- Additional projects list -->
      <div v-if="!isLoading && additionalProjects.length > 0" class="card glass-card animate-fade-in-up">
        <ul class="list-group list-group-flush">
          <li v-for="project in additionalProjects" :key="project.uuid"
              class="list-group-item d-flex flex-wrap justify-content-between align-items-center gap-3">
            <div class="me-auto">
              <span class="fw-bold">{{ project.name }}</span>
              <span class="badge bg-secondary ms-2">{{ project.visible ? 'Visible' : 'Hidden' }}</span>
              <p v-if="project.summary" class="small text-muted mb-0 mt-1">{{ project.summary }}</p>
              <p v-if="project.techStack" class="small mb-0 mt-1">{{ project.techStack }}</p>
              <div class="d-flex align-items-center gap-2 mt-1">
                <span class="small text-muted">Order {{ project.displayOrder }}</span>
                <a v-if="project.liveUrl" :href="project.liveUrl" class="btn btn-sm btn-outline-secondary"
                   target="_blank" title="Live Demo">
                  <ExternalLink />
                </a>
                <a v-if="project.repoUrl" :href="project.repoUrl" class="btn btn-sm btn-outline-secondary"
                   target="_blank" title="Source Code">
                  <Github />
                </a>
                <a v-if="project.blogPostUrl" :href="project.blogPostUrl" class="btn btn-sm btn-outline-secondary"
                   target="_blank" title="Blog Post / Article">
                  <FileText />
                </a>
              </div>
            </div>
            <div class="actions d-flex align-items-center">
              <div class="form-check form-switch me-3" title="Toggle Visibility">
                <input
                  :id="`visible-${project.uuid}`"
                  :checked="project.visible"
                  :disabled="!!project.isVisibilityLoading"
                  class="form-check-input"
                  role="switch"
                  type="checkbox"
                  @change="handleVisibilityToggle(project)"
                >
              </div>
              <button class="btn btn-sm btn-outline-primary me-2" title="Edit Additional Project"
                      @click="openEditForm(project)">
                <Pencil />
              </button>
              <button class="btn btn-sm btn-outline-danger" title="Delete Additional Project"
                      @click="openDeleteConfirm(project)">
                <Trash2 />
              </button>
            </div>
          </li>
        </ul>
      </div>

      <!-- Empty State -->
      <div v-else-if="!isLoading" class="text-center p-5 glass-card animate-fade-in-up">
        <div class="empty-state-icon mb-4"><Layers /></div>
        <h4 class="glass-title">No Additional Projects Yet</h4>
        <p class="glass-subtitle">Use the form above to add compact extras for your public
          Projects page.</p>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { PlusCircle, Pencil, Trash2, ExternalLink, Github, Layers, FileText } from 'lucide-vue-next';
import {
  additionalProjectsApi,
  type AdditionalProject,
  type CreateAdditionalProjectRequest,
} from '@/services/api/additionalProjects.api';
import { ARCHITECTURE_STYLE_OPTIONS } from '@/utils/projectFacts';
import { usePublicPortfolioStore } from '@/stores/publicPortfolioStore.js';
import { authService } from '@/services/authService.js';
import LoadingModal from '@/components/common/modals/LoadingModal.vue';
import ErrorModal from '@/components/common/modals/ErrorModal.vue';
import SuccessModal from '@/components/common/modals/SuccessModal.vue';
import ConfirmModal from '@/components/common/modals/ConfirmModal.vue';
import type { User } from '@/types';

interface AdditionalProjectWithLoading extends AdditionalProject {
  isVisibilityLoading?: boolean;
}

interface AdditionalProjectForm {
  name: string;
  summary: string;
  techStack: string;
  liveUrl: string;
  repoUrl: string;
  blogPostUrl: string;
  status: string;
  startedAt: string;
  endedAt: string;
  licenseType: string;
  licenseUrl: string;
  ownershipType: string;
  activeUsers: string;
  testCount: string;
  coveragePercent: string;
  performanceNote: string;
  architectureNote: string;
  architectureStyles: string[];
  displayOrder: number;
  visible: boolean;
}

// --- Component State ---
const additionalProjects = ref<AdditionalProjectWithLoading[]>([]);
const isLoading = ref(true);
const error = ref<string | null>(null);
const successMessage = ref<string | null>(null);

const confirmModalRef = ref<InstanceType<typeof ConfirmModal> | null>(null);
const projectToDelete = ref<AdditionalProjectWithLoading | null>(null);
const editingUuid = ref<string | null>(null);

const form = reactive<AdditionalProjectForm>({
  name: '',
  summary: '',
  techStack: '',
  liveUrl: '',
  repoUrl: '',
  blogPostUrl: '',
  status: '',
  startedAt: '',
  endedAt: '',
  licenseType: '',
  licenseUrl: '',
  ownershipType: '',
  activeUsers: '',
  testCount: '',
  coveragePercent: '',
  performanceNote: '',
  architectureNote: '',
  architectureStyles: [],
  displayOrder: 0,
  visible: true,
});

// --- Store ---
const portfolioStore = usePublicPortfolioStore();

const refreshPublicData = async () => {
  const userSlug = (authService.user.value as User | null)?.slug;
  if (userSlug) {
    // The 'true' forces a refetch, bypassing the cache (same as My Projects).
    await portfolioStore.fetchPortfolio(userSlug, true);
  }
};

// Blank optional fields are omitted (undefined) rather than sent as "".
// Null-safe (§27i): API nulls must never reach .trim().
const omitBlank = (value: unknown) => {
  if (value === null || value === undefined) return undefined;
  const t = String(value).trim();
  return t === '' ? undefined : t;
};
const blankToUndefined = (value: string) => (value.trim() === '' ? undefined : value.trim());
const numericOrUndefined = (value: string) => {
  const trimmed = value.trim();
  if (trimmed === '') return undefined;
  const n = Number(trimmed);
  return Number.isNaN(n) ? undefined : n;
};

const buildPayload = (values: AdditionalProjectForm): CreateAdditionalProjectRequest => ({
  name: values.name.trim(),
  summary: omitBlank(values.summary),
  techStack: omitBlank(values.techStack),
  liveUrl: omitBlank(values.liveUrl),
  repoUrl: omitBlank(values.repoUrl),
  blogPostUrl: omitBlank(values.blogPostUrl),
  status: blankToUndefined(values.status),
  startedAt: omitBlank(values.startedAt),
  endedAt: omitBlank(values.endedAt),
  licenseType: blankToUndefined(values.licenseType),
  licenseUrl: omitBlank(values.licenseUrl),
  ownershipType: blankToUndefined(values.ownershipType),
  activeUsers: omitBlank(values.activeUsers),
  testCount: numericOrUndefined(values.testCount),
  coveragePercent: numericOrUndefined(values.coveragePercent),
  performanceNote: omitBlank(values.performanceNote),
  architectureNote: omitBlank(values.architectureNote),
  architectureStyles: values.architectureStyles?.length ? values.architectureStyles : undefined,
  displayOrder: values.displayOrder,
  visible: values.visible,
});

const resetForm = () => {
  editingUuid.value = null;
  form.name = '';
  form.summary = '';
  form.techStack = '';
  form.liveUrl = '';
  form.repoUrl = '';
  form.blogPostUrl = '';
  form.status = '';
  form.startedAt = '';
  form.endedAt = '';
  form.licenseType = '';
  form.licenseUrl = '';
  form.ownershipType = '';
  form.activeUsers = '';
  form.testCount = '';
  form.coveragePercent = '';
  form.performanceNote = '';
  form.architectureNote = '';
  form.architectureStyles = [];
  // New entries append after the current list by default.
  form.displayOrder = additionalProjects.value.length;
  form.visible = true;
};

const openAddForm = () => {
  resetForm();
};

const openEditForm = (project: AdditionalProjectWithLoading) => {
  editingUuid.value = project.uuid;
  form.name = project.name || '';
  form.summary = project.summary || '';
  form.techStack = project.techStack || '';
  form.liveUrl = project.liveUrl || '';
  form.repoUrl = project.repoUrl || '';
  form.blogPostUrl = project.blogPostUrl || '';
  form.status = project.status || '';
  form.startedAt = project.startedAt || '';
  form.endedAt = project.endedAt || '';
  form.licenseType = project.licenseType || '';
  form.licenseUrl = project.licenseUrl || '';
  form.ownershipType = project.ownershipType || '';
  form.activeUsers = project.activeUsers || '';
  form.testCount = project.testCount != null ? String(project.testCount) : '';
  form.coveragePercent = project.coveragePercent != null ? String(project.coveragePercent) : '';
  form.performanceNote = project.performanceNote || '';
  form.architectureNote = project.architectureNote || '';
  form.architectureStyles = project.architectureStyles ? [...project.architectureStyles] : [];
  form.displayOrder = project.displayOrder ?? 0;
  form.visible = project.visible ?? false;
};

const openDeleteConfirm = (project: AdditionalProjectWithLoading) => {
  projectToDelete.value = project;
  confirmModalRef.value?.show();
};

// --- Lifecycle ---
onMounted(async () => {
  await fetchAdditionalProjects();
  resetForm();
});

// --- API Operations ---
const fetchAdditionalProjects = async () => {
  try {
    isLoading.value = true;
    const fetched = await additionalProjectsApi.getAll() as AdditionalProject[];
    additionalProjects.value = fetched
      .map(p => ({ ...p, isVisibilityLoading: false }) as AdditionalProjectWithLoading)
      .sort((a, b) => (a.displayOrder ?? 999) - (b.displayOrder ?? 999));
  } catch (err: unknown) {
    console.error('Failed to fetch additional projects:', err);
    error.value = err instanceof Error ? err.message : 'An unexpected error occurred while fetching additional projects.';
  } finally {
    isLoading.value = false;
  }
};

const handleSubmit = async () => {
  if (!form.name.trim()) return;
  isLoading.value = true;
  error.value = null;
  try {
    const payload = buildPayload(form);
    if (editingUuid.value) {
      await additionalProjectsApi.update(editingUuid.value, payload);
      successMessage.value = 'Additional project updated successfully!';
    } else {
      await additionalProjectsApi.create(payload);
      successMessage.value = 'Additional project created successfully!';
    }
    await fetchAdditionalProjects();
    resetForm();
    await refreshPublicData();
  } catch (err: unknown) {
    console.error('Failed to save additional project:', err);
    error.value = err instanceof Error ? err.message : 'An error occurred while saving the additional project.';
  } finally {
    isLoading.value = false;
  }
};

const handleVisibilityToggle = async (project: AdditionalProjectWithLoading) => {
  project.isVisibilityLoading = true;
  const originalVisibility = project.visible;
  project.visible = !project.visible; // Optimistic update
  try {
    await additionalProjectsApi.update(project.uuid, buildPayload({
      name: project.name,
      summary: project.summary || '',
      techStack: project.techStack || '',
      liveUrl: project.liveUrl || '',
      repoUrl: project.repoUrl || '',
      blogPostUrl: project.blogPostUrl || '',
      status: project.status || '',
      startedAt: project.startedAt || '',
      endedAt: project.endedAt || '',
      licenseType: project.licenseType || '',
      licenseUrl: project.licenseUrl || '',
      ownershipType: project.ownershipType || '',
      activeUsers: project.activeUsers || '',
      testCount: project.testCount != null ? String(project.testCount) : '',
      coveragePercent: project.coveragePercent != null ? String(project.coveragePercent) : '',
      performanceNote: project.performanceNote || '',
      architectureNote: project.architectureNote || '',
      architectureStyles: project.architectureStyles ? [...project.architectureStyles] : [],
      displayOrder: project.displayOrder ?? 0,
      visible: project.visible,
    }));
    successMessage.value = `Visibility for '${project.name}' updated.`;
    await refreshPublicData();
  } catch (err: unknown) {
    project.visible = originalVisibility; // Revert on error
    console.error('Failed to update additional project visibility:', err);
    error.value = err instanceof Error ? err.message : 'Failed to update visibility.';
  } finally {
    project.isVisibilityLoading = false;
  }
};

const handleDeleteProject = async () => {
  if (!projectToDelete.value) return;
  // Capture before the modal's @close handler clears the ref.
  const target = projectToDelete.value;
  isLoading.value = true;
  error.value = null;
  confirmModalRef.value?.hide();
  try {
    await additionalProjectsApi.remove(target.uuid);
    successMessage.value = 'Additional project deleted successfully.';
    additionalProjects.value = additionalProjects.value.filter(p => p.uuid !== target.uuid);
    if (editingUuid.value === target.uuid) {
      resetForm();
    }
    await refreshPublicData();
  } catch (err: unknown) {
    console.error('Failed to delete additional project:', err);
    error.value = err instanceof Error ? err.message : 'An error occurred while deleting the additional project.';
  } finally {
    isLoading.value = false;
  }
};
</script>

<style scoped>
.list-group-item {
  background-color: transparent;
  border-bottom: 1px solid var(--glass-border);
  color: var(--glass-text);
}

.list-group-item:last-child {
  border-bottom: none;
}

.empty-state-icon {
  font-size: 4rem;
  color: var(--glass-text);
}

.form-check-input {
  cursor: pointer;
}
</style>
