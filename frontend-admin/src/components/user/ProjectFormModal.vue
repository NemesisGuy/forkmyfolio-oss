<template>
  <div id="projectFormModal" ref="modalRef" aria-hidden="true" aria-labelledby="projectFormModalLabel" class="modal fade"
       tabindex="-1">
    <div class="modal-dialog modal-dialog-centered modal-lg">
      <div class="modal-content glass-modal">
        <div class="modal-header">
          <h5 id="projectFormModalLabel" class="modal-title">
            {{ isEditing ? 'Edit Project' : 'Add New Project' }}</h5>
          <button aria-label="Close" class="btn-close" data-bs-dismiss="modal" type="button"></button>
        </div>
        <div class="modal-body" style="max-height: 75vh; overflow-y: auto;">
          <form class="row g-3" @submit.prevent="submitForm">

            <!-- Project Title -->
            <div class="col-12">
              <label class="form-label" for="projectTitle">Project Title</label>
              <input id="projectTitle" v-model="formState.title" class="form-control" required
                     type="text">
            </div>

            <!-- Project Description -->
            <div class="col-12">
              <label class="form-label" for="projectDescription">Description</label>
              <textarea id="projectDescription" v-model="formState.description" class="form-control"
                        rows="4"></textarea>
            </div>

            <!-- URLs -->
            <div class="col-md-12">
              <label class="form-label" for="projectImageUrl">Image URLs</label>
              <textarea id="projectImageUrl" v-model="formState.imageUrl" class="form-control" rows="3"
                        placeholder="One image URL per line — first is the cover"></textarea>
              <div class="form-text">Add as many as you like; they become a carousel on the project page.</div>
            </div>
            <div class="col-md-12">
              <label class="form-label" for="projectMediaUrl">Media URL (Video/YouTube/Vimeo)</label>
              <input id="projectMediaUrl" v-model="formState.mediaUrl" class="form-control"
                     placeholder="https://www.youtube.com/watch?v=..."
                     type="url">
            </div>
            <div class="col-md-6">
              <label class="form-label" for="projectLiveUrl">Live Demo URL</label>
              <input id="projectLiveUrl" v-model="formState.liveUrl" class="form-control"
                     placeholder="https://..."
                     type="url">
            </div>
            <div class="col-md-6">
              <label class="form-label" for="projectRepoUrl">Repository URL</label>
              <input id="projectRepoUrl" v-model="formState.repoUrl" class="form-control"
                     placeholder="https://github.com/..."
                     type="url">
            </div>
            <div class="col-md-6">
              <label class="form-label" for="projectBlogPostUrl">Blog Post / Article URL</label>
              <input id="projectBlogPostUrl" v-model="formState.blogPostUrl" class="form-control"
                     placeholder="https://yourblog.com/my-project-writeup"
                     type="url">
            </div>

            <!-- §27f attribute groups (all optional) -->
            <div class="col-12">
              <hr class="my-3">
              <label class="form-label fw-semibold">Project details (optional)</label>
            </div>
            <div class="col-md-4">
              <label class="form-label" for="projectStatus">Status</label>
              <select id="projectStatus" v-model="formState.status" class="form-select">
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
              <label class="form-label" for="projectOwnership">Ownership</label>
              <select id="projectOwnership" v-model="formState.ownershipType" class="form-select">
                <option value="">Not specified</option>
                <option value="PERSONAL">Personal project</option>
                <option value="EMPLOYER">Employer</option>
                <option value="CLIENT">Client work</option>
                <option value="COMMUNITY">Community / open source</option>
              </select>
            </div>
            <div class="col-md-4">
              <label class="form-label" for="projectLicense">License</label>
              <select id="projectLicense" v-model="formState.licenseType" class="form-select">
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
              <label class="form-label" for="projectLicenseUrl">License URL</label>
              <input id="projectLicenseUrl" v-model="formState.licenseUrl" class="form-control"
                     placeholder="https://github.com/you/project/blob/main/LICENSE" type="url">
            </div>
            <div class="col-md-6">
              <label class="form-label" for="projectActiveUsers">Active users</label>
              <input id="projectActiveUsers" v-model="formState.activeUsers" class="form-control"
                     placeholder="Measured figure, e.g. 50k+ weekly (estimates marked ~)" type="text">
            </div>
            <div class="col-md-3">
              <label class="form-label" for="projectStartedAt">Started</label>
              <input id="projectStartedAt" v-model="formState.startedAt" class="form-control" type="date">
            </div>
            <div class="col-md-3">
              <label class="form-label" for="projectEndedAt">Ended</label>
              <input id="projectEndedAt" v-model="formState.endedAt" class="form-control" type="date">
            </div>
            <div class="col-md-3">
              <label class="form-label" for="projectTestCount">Test count</label>
              <input id="projectTestCount" v-model.number="formState.testCount" class="form-control" min="0" type="number">
            </div>
            <div class="col-md-3">
              <label class="form-label" for="projectCoverage">Coverage %</label>
              <input id="projectCoverage" v-model.number="formState.coveragePercent" class="form-control" max="100" min="0" type="number">
            </div>
            <div class="col-md-6">
              <label class="form-label" for="projectPerformanceNote">Performance</label>
              <input id="projectPerformanceNote" v-model="formState.performanceNote" class="form-control"
                     placeholder="e.g. p95 &lt; 200ms at 1k RPS" type="text">
            </div>
            <div class="col-md-6">
              <label class="form-label" for="projectArchitectureNote">Architecture</label>
              <input id="projectArchitectureNote" v-model="formState.architectureNote" class="form-control"
                     placeholder="e.g. Spring Boot + PostgreSQL + Redis" type="text">
            </div>
            <div class="col-12">
              <label class="form-label">Architecture styles</label>
              <div class="d-flex flex-wrap gap-3">
                <div v-for="option in ARCHITECTURE_STYLE_OPTIONS" :key="option.value" class="form-check">
                  <input :id="`project-arch-${option.value}`" v-model="formState.architectureStyles"
                         class="form-check-input" type="checkbox" :value="option.value">
                  <label class="form-check-label" :for="`project-arch-${option.value}`">{{ option.label }}</label>
                </div>
              </div>
              <div class="form-text">How the system is structured (not the tech stack — tick all that apply).</div>
            </div>

            <!-- Key Features (Phase 7.4 §6): ordered structured bullets -->
            <div class="col-12">
              <hr class="my-3">
              <label class="form-label">Key Features</label>
              <div class="small text-muted mb-2">Short bullet points shown next to the project (max 12). The list order
                is the display order.</div>
              <div v-for="(feature, index) in formState.keyFeatures" :key="'kf-' + index"
                   class="d-flex align-items-center gap-1 mb-2">
                <input v-model="formState.keyFeatures[index]" class="form-control form-control-sm"
                       :aria-label="`Key feature ${index + 1}`" maxlength="255" type="text">
                <button class="btn btn-sm btn-outline-secondary" type="button" title="Move up"
                        :disabled="index === 0" @click="moveFeature(index, -1)">&#8593;</button>
                <button class="btn btn-sm btn-outline-secondary" type="button" title="Move down"
                        :disabled="index === formState.keyFeatures.length - 1"
                        @click="moveFeature(index, 1)">&#8595;</button>
                <button class="btn btn-sm btn-outline-danger" type="button" title="Remove"
                        @click="removeFeature(index)">&times;</button>
              </div>
              <div v-if="formState.keyFeatures.length === 0" class="text-muted small mb-2">
                No key features yet — the public pages will use the description, as before.
              </div>
              <button class="btn btn-sm btn-outline-primary" type="button" :disabled="formState.keyFeatures.length >= 12"
                      @click="addFeature">+ Add Key Feature</button>
            </div>

            <!-- Display Order -->
            <div class="col-md-6">
              <label class="form-label" for="projectDisplayOrder">Display Order</label>
              <input id="projectDisplayOrder" v-model.number="formState.displayOrder"
                     class="form-control"
                     type="number">
            </div>

            <!-- REFACTOR: Use the standardized SkillTagInput component -->
            <div class="col-12">
              <hr class="my-3">
              <label class="form-label">Skills</label>
              <SkillTagInput v-model="formState.skills" :available-skills="userSkills"/>
            </div>

            <!-- Visibility Toggle -->
            <div class="col-12">
              <hr class="my-3">
              <div class="form-check form-switch">
                <input id="projectVisible" v-model="formState.visible" class="form-check-input"
                       role="switch"
                       type="checkbox">
                <label class="form-check-label" for="projectVisible">Visible on public
                  portfolio</label>
              </div>
              <div class="form-check form-switch mt-2">
                <input id="projectFeatured" v-model="formState.featured" class="form-check-input"
                       role="switch"
                       type="checkbox">
                <label class="form-check-label" for="projectFeatured">Featured project</label>
                <div class="form-text">Featured projects show as full cards on your public projects page;
                  the rest collapse into the compact “More projects” list (only applies when at least one project is featured).</div>
              </div>
            </div>

          </form>
        </div>
        <div class="modal-footer">
          <button class="btn btn-secondary" data-bs-dismiss="modal" type="button">Close</button>
          <button class="btn btn-primary" data-bs-dismiss="modal" type="button" @click="submitForm">
            {{ isEditing ? 'Save Changes' : 'Add Project' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import {onMounted, reactive, ref, watch} from 'vue';
import {Modal} from 'bootstrap';
// REFACTOR: Import the reusable SkillTagInput component.
import SkillTagInput from '@/components/user/SkillTagInput.vue';
import type { Skill } from '@/types';
import { ARCHITECTURE_STYLE_OPTIONS } from '@/utils/projectFacts';

// --- Props and Emits ---
const props = defineProps({
  project: {
    type: Object,
    default: null,
  },
  userSkills: {
    type: Array,
    required: true,
  },
});
const emit = defineEmits(['save']);

// --- Component State ---
const modalRef = ref<HTMLElement | null>(null);
let modalInstance: Modal | null = null;
const isEditing = ref(false);

const getInitialFormState = () => ({
  uuid: null,
  title: '',
  description: '',
  repoUrl: '',
  liveUrl: '',
  blogPostUrl: '',
  status: '',
  startedAt: '',
  endedAt: '',
  licenseType: '',
  licenseUrl: '',
  ownershipType: '',
  activeUsers: '',
  testCount: null as number | null,
  coveragePercent: null as number | null,
  performanceNote: '',
  architectureNote: '',
  architectureStyles: [] as string[],
  imageUrl: '',
  mediaUrl: '',
  displayOrder: 100,
  skills: [] as string[], // Holds an array of skill NAMES
  // Phase 7.4 §6: structured key-features bullets (list order = display order)
  keyFeatures: [] as string[],
  visible: true,
  featured: false,
});
const formState = reactive(getInitialFormState());

// --- Lifecycle and Watchers ---
onMounted(() => {
  if (modalRef.value) {
    modalInstance = new Modal(modalRef.value);
  }
});

watch(() => props.project, (newProject) => {
  if (newProject) {
    isEditing.value = true;
    Object.assign(formState, {
      ...newProject,
      // §27l: show the ordered image list one-per-line (legacy joined fallback).
      imageUrl: newProject.images?.length ? newProject.images.join('\n') : (newProject.imageUrl ?? ''),
      // Ensure skills are an array of names, not objects
      skills: newProject.skills ? newProject.skills.map((s: Skill) => s.name) : [],
      // Phase 7.4 §6: plain string list (defensive copy, never share the prop's array)
      keyFeatures: Array.isArray(newProject.keyFeatures) ? [...newProject.keyFeatures] : [],
    });
  } else {
    isEditing.value = false;
    Object.assign(formState, getInitialFormState());
  }
}, {deep: true});

// --- Key feature list helpers (Phase 7.4 §6) ---
const moveFeature = (index: number, delta: number) => {
  const target = index + delta;
  if (target < 0 || target >= formState.keyFeatures.length) return;
  const features = formState.keyFeatures;
  [features[index], features[target]] = [features[target], features[index]];
};

const removeFeature = (index: number) => {
  formState.keyFeatures.splice(index, 1);
};

const addFeature = () => {
  if (formState.keyFeatures.length >= 12) return;
  formState.keyFeatures.push('');
};

const submitForm = () => {
  // Trim + drop blank entries (the API rejects blank items with 400)
  const cleanedFeatures = formState.keyFeatures
      .map((f) => (f ?? '').trim())
      .filter((f) => f.length > 0);
  // §27f: empty numeric inputs must not serialize as ""/NaN for Integer fields.
  const numOrUndefined = (v: unknown) =>
    v === '' || v === null || v === undefined || (typeof v === 'number' && Number.isNaN(v))
      ? undefined : Number(v);
  // §27g follow-up: "Not specified" selects/dates submit "" — omit empty
  // optionals entirely (backend also tolerates "" now, but clean payloads
  // keep the contract obvious and never send "" to enum/date fields).
  // Null-safe (§27i): the API returns null for unset fields and the edit
  // watcher copies those nulls into formState — calling .trim() on them
  // crashed every save with TypeError before the payload was emitted.
  const textOrUndefined = (v: unknown) => {
    if (v === null || v === undefined) return undefined;
    const t = String(v).trim();
    return t === '' ? undefined : t;
  };
  // §27l: textarea lines (or legacy comma/semicolon joins) -> ordered list.
  const imageList = typeof formState.imageUrl === 'string'
    ? formState.imageUrl.split(/[\n,;]+/).map((s) => s.trim()).filter(Boolean)
    : [];
  emit('save', {
    ...formState,
    images: imageList,
    imageUrl: imageList.length ? imageList.join(',') : undefined,
    keyFeatures: cleanedFeatures,
    testCount: numOrUndefined(formState.testCount),
    coveragePercent: numOrUndefined(formState.coveragePercent),
    status: textOrUndefined(formState.status),
    licenseType: textOrUndefined(formState.licenseType),
    ownershipType: textOrUndefined(formState.ownershipType),
    licenseUrl: textOrUndefined(formState.licenseUrl),
    activeUsers: textOrUndefined(formState.activeUsers),
    performanceNote: textOrUndefined(formState.performanceNote),
    architectureNote: textOrUndefined(formState.architectureNote),
    startedAt: textOrUndefined(formState.startedAt),
    endedAt: textOrUndefined(formState.endedAt),
    blogPostUrl: textOrUndefined(formState.blogPostUrl),
  });
};

/**
 * Bootstrap's Modal.hide() early-returns while the SHOW transition is running.
 * A fast Save click right after opening therefore left this modal stuck open
 * (flaky critical-path e2e under parallel load). Fall back to the same forced
 * cleanup used by SuccessModal when hide() no-ops.
 */
let dismissGeneration = 0;

const forceCleanup = (el: HTMLElement) => {
  el.classList.remove('show');
  el.setAttribute('aria-hidden', 'true');
  el.removeAttribute('aria-modal');
  el.style.display = 'none';
  document.querySelectorAll('.modal-backdrop').forEach((backdrop) => backdrop.remove());
  document.body.classList.remove('modal-open');
  document.body.style.overflow = '';
  document.body.style.paddingRight = '';
};

const dismiss = () => {
  const generation = ++dismissGeneration;
  try {
    modalInstance?.hide();
  } catch {
    // Instance may be tearing down; forced cleanup below still runs.
  }
  const el = modalRef.value;
  if (el && el.classList.contains('show')) {
    forceCleanup(el);
  }
  // Bootstrap may finish its show transition after this dismiss and re-add
  // `.show`; re-check once settled, unless show() was called again meanwhile.
  if (el) {
    setTimeout(() => {
      if (generation === dismissGeneration && document.contains(el) && el.classList.contains('show')) {
        forceCleanup(el);
      }
    }, 450);
  }
};

defineExpose({
  show: () => {
    dismissGeneration++;
    modalInstance?.show();
  },
  hide: dismiss,
});
</script>

<style scoped>
/* All skill input styles are now encapsulated in the SkillTagInput component. */
</style>
