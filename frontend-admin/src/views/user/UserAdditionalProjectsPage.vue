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
import { PlusCircle, Pencil, Trash2, ExternalLink, Github, Layers } from 'lucide-vue-next';
import {
  additionalProjectsApi,
  type AdditionalProject,
  type CreateAdditionalProjectRequest,
} from '@/services/api/additionalProjects.api';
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
const omitBlank = (value: string) => (value.trim() === '' ? undefined : value.trim());

const buildPayload = (values: AdditionalProjectForm): CreateAdditionalProjectRequest => ({
  name: values.name.trim(),
  summary: omitBlank(values.summary),
  techStack: omitBlank(values.techStack),
  liveUrl: omitBlank(values.liveUrl),
  repoUrl: omitBlank(values.repoUrl),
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
