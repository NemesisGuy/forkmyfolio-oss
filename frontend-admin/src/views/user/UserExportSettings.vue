<template>
  <LoadingModal :visible="isLoading"/>

  <div v-show="!isLoading" class="user-export-settings-page py-5 flex-grow-1">
    <div class="container">
      <div class="row justify-content-center">
        <div class="col-lg-10 col-xl-8">
          <h1 class="display-5 mb-4 glass-text">Export Settings</h1>
          <p class="lead glass-subtitle mb-5">
            Choose what goes into the PDF and Markdown files you download of your
            <strong>own</strong> portfolio — and, if you want, what visitors download.
          </p>

          <!-- Error State -->
          <div v-if="error" class="alert alert-danger glass-card-dark">
            <h4 class="alert-heading"><Ban class="me-1" aria-hidden="true"/> Error</h4>
            <p>Could not load your export settings. Please try again later.</p>
            <pre class="small">{{ error.message }}</pre>
          </div>

          <!-- Settings Form -->
          <form v-else class="animate-fade-in-up" @submit.prevent="handleSaveSettings">
            <!-- Privacy note (mirrors the Display Settings page's phrasing) -->
            <p class="text-muted small mb-4">
              <Info class="me-1" aria-hidden="true"/>
              Export Mode below applies to your own downloads while you are logged in.
              The separate <strong>Visitor Download Version</strong> card further down
              chooses what visitors get from your public homepage (Brief or Full).
              Everything else here stays owner-only.
            </p>

            <!-- Export Mode -->
            <div class="card glass-card shadow-sm mb-4">
              <div class="card-header">
                <h5 class="mb-0">Export Mode</h5>
              </div>
              <div class="card-body p-4">
                <div class="form-check mb-3">
                  <input
                    id="mode-full"
                    v-model="selectedMode"
                    :disabled="isSaving"
                    class="form-check-input"
                    name="exportMode"
                    type="radio"
                    value="FULL"
                    @change="isDirty = true"
                  >
                  <label class="form-check-label" for="mode-full">
                    <strong>Full Portfolio</strong>
                    <p class="form-text text-muted mt-0">
                      Every enabled section in its full form — complete descriptions and all
                      bullet points. This is the default.
                    </p>
                  </label>
                </div>
                <div class="form-check">
                  <input
                    id="mode-brief"
                    v-model="selectedMode"
                    :disabled="isSaving"
                    class="form-check-input"
                    name="exportMode"
                    type="radio"
                    value="BRIEF"
                    @change="isDirty = true"
                  >
                  <label class="form-check-label" for="mode-brief">
                    <strong>Brief Resume</strong>
                    <p class="form-text text-muted mt-0">
                      Your short highlighted version: featured projects only (max 6),
                      shown in full detail, with a “See more projects” link to the rest.
                      Use the Brief CV tab in Presentation to fine-tune per item.
                    </p>
                  </label>
                </div>
              </div>
            </div>

            <!-- Visitor Download Version (§27q): what guests receive from
                 the public homepage buttons. Independent of your own
                 Export Mode above; Brief shows your featured shortlist
                 + see-more link, Full shows everything public. -->
            <div class="card glass-card shadow-sm mb-4">
              <div class="card-header">
                <h5 class="mb-0">Visitor Download Version</h5>
              </div>
              <div class="card-body p-4">
                <div class="form-check mb-3">
                  <input
                    id="public-mode-full"
                    v-model="publicMode"
                    :disabled="isSaving"
                    class="form-check-input"
                    name="publicMode"
                    type="radio"
                    value="FULL"
                    @change="isDirty = true"
                  >
                  <label class="form-check-label" for="public-mode-full">
                    <strong>Full CV</strong>
                    <p class="form-text text-muted mt-0">
                      Visitors download the complete portfolio. This is the default —
                      nothing changes for existing visitors.
                    </p>
                  </label>
                </div>
                <div class="form-check">
                  <input
                    id="public-mode-brief"
                    v-model="publicMode"
                    :disabled="isSaving"
                    class="form-check-input"
                    name="publicMode"
                    type="radio"
                    value="BRIEF"
                    @change="isDirty = true"
                  >
                  <label class="form-check-label" for="public-mode-brief">
                    <strong>Brief CV</strong>
                    <p class="form-text text-muted mt-0">
                      Visitors download the short version: your featured projects
                      (max 6) shown in full, with a “See more projects” link to
                      the rest. Content stays public-only — hidden items are
                      never included.
                    </p>
                  </label>
                </div>
              </div>
            </div>

            <!-- Cover Letter (Phase 0.19) -->
            <div class="card glass-card shadow-sm mb-4">
              <div class="card-header">
                <h5 class="mb-0">
                  <FileSignature class="me-1" aria-hidden="true"/> Cover Letter
                </h5>
              </div>
              <div class="card-body p-4">
                <div class="form-check mb-3">
                  <input
                    id="coverletter-off"
                    v-model="coverLetterMode"
                    :disabled="isSaving"
                    class="form-check-input"
                    name="coverLetterMode"
                    type="radio"
                    value="OFF"
                    @change="isDirty = true"
                  >
                  <label class="form-check-label" for="coverletter-off">
                    <strong>Off</strong>
                    <p class="form-text text-muted mt-0">
                      The cover letter is never exported. This is the default.
                    </p>
                  </label>
                </div>
                <div class="form-check mb-3">
                  <input
                    id="coverletter-inpdf"
                    v-model="coverLetterMode"
                    :disabled="isSaving"
                    class="form-check-input"
                    name="coverLetterMode"
                    type="radio"
                    value="IN_PDF"
                    @change="isDirty = true"
                  >
                  <label class="form-check-label" for="coverletter-inpdf">
                    <strong>First page of resume PDF</strong>
                    <p class="form-text text-muted mt-0">
                      Your resume PDF starts with the cover letter (page 1); your resume
                      follows on the next page. Your Markdown export also gains a Cover
                      Letter section. Visitors are unaffected unless you enable the
                      switch below.
                    </p>
                  </label>
                </div>
                <div class="form-check">
                  <input
                    id="coverletter-separate"
                    v-model="coverLetterMode"
                    :disabled="isSaving"
                    class="form-check-input"
                    name="coverLetterMode"
                    type="radio"
                    value="SEPARATE"
                    @change="isDirty = true"
                  >
                  <label class="form-check-label" for="coverletter-separate">
                    <strong>Separate PDF</strong>
                    <p class="form-text text-muted mt-0">
                      Your Data &amp; Exports page gains a Cover Letter tile that downloads the
                      letter as its own PDF. Your resume PDF and Markdown stay untouched.
                    </p>
                  </label>
                </div>
                <hr class="my-4">
                <div class="form-check form-switch">
                  <input
                    id="coverletter-public"
                    v-model="publicCoverLetterInPdf"
                    :disabled="isSaving"
                    class="form-check-input"
                    role="switch"
                    type="checkbox"
                    @change="isDirty = true"
                  >
                  <label class="form-check-label" for="coverletter-public">
                    <strong>Include in visitors' downloads</strong>
                    <p class="form-text text-muted mt-0">
                      When on, anyone downloading from your public portfolio sees the cover
                      letter too: the <em>View Cover Letter</em> button appears on your
                      portfolio page, their resume PDF starts with the letter, and their
                      Markdown gains a Cover Letter section. Off by default — visitors get
                      the resume only and no cover-letter button.
                    </p>
                  </label>
                </div>
                <p class="text-muted small mb-0 mt-3">
                  The letter is formatted as a letter — the same letterhead, fonts and colours
                  as your selected PDF template, but with a date and body text instead of
                  resume sections. The letter text lives in
                  <router-link :to="{ name: 'edit-public-profile', params: { slug: profileSlug } }">
                    Edit Public Profile → Cover Letter
                  </router-link>.
                  Use <code v-pre>{{company}}</code> and
                  <code v-pre>{{role}}</code> placeholders where recipient-specific details
                  belong.
                </p>
              </div>
            </div>

            <!-- Section Toggles -->
            <div class="card glass-card shadow-sm">
              <div class="card-header">
                <h5 class="mb-0">Sections to Include</h5>
              </div>
              <div class="card-body p-4">
                <ul class="list-group list-group-flush">
                  <li v-for="section in sections" :key="section.key"
                      class="list-group-item px-0 d-flex justify-content-between align-items-center">
                    <div>
                      <h6 class="mb-0">{{ section.label }}</h6>
                      <small class="text-muted">{{ section.description }}</small>
                    </div>
                    <div class="form-check form-switch">
                      <input
                        :id="`export-switch-${section.key}`"
                        v-model="section.enabled"
                        :disabled="isSaving"
                        class="form-check-input"
                        role="switch"
                        type="checkbox"
                        @change="isDirty = true"
                      >
                    </div>
                  </li>
                </ul>
              </div>
            </div>

            <div class="mt-4 text-end">
              <button
                :disabled="!isDirty || isSaving"
                class="btn btn-secondary me-2"
                type="button"
                @click="resetChanges"
              >
                Reset
              </button>
              <button
                :disabled="!isDirty || isSaving"
                class="btn btn-primary"
                type="submit"
              >
                <span
                  v-if="isSaving"
                  aria-hidden="true"
                  class="spinner-border spinner-border-sm me-2"
                  role="status"
                ></span>
                {{ isSaving ? 'Saving...' : 'Save Settings' }}
              </button>
            </div>
          </form>
        </div>
      </div>
    </div>

    <SuccessModal
      :visible="showSuccessModal"
      message="Your export settings have been updated successfully."
      title="Settings Saved"
      @close="showSuccessModal = false"
    />
    <ErrorModal
      :message="errorMessage"
      :visible="showErrorModal"
      title="Save Failed"
      @close="showErrorModal = false"
    />
  </div>
</template>

<script setup lang="ts">
import {computed, nextTick, onMounted, ref} from 'vue';
import { Ban, Info, FileSignature } from 'lucide-vue-next';
import {settingsApi} from '@/services/api/user.api.js';
import {settingsService} from '@/services/settingsService.js';
import {ApiError} from '@/services/api/index.js';
import {authService} from '@/services/authService';
import SuccessModal from '@/components/common/modals/SuccessModal.vue';
import ErrorModal from '@/components/common/modals/ErrorModal.vue';
import LoadingModal from '@/components/common/modals/LoadingModal.vue';
import type { AdminSetting, User } from '@/types';

/**
 * Phase 8.3 — Export Settings CMS.
 *
 * Persists the owner's personal export preferences (mode + section toggles)
 * through the existing GET/PUT /api/v1/me/settings mechanism. The backend
 * seeds the global `export.*` settings with safe defaults (FULL + all
 * enabled), so a user who has never configured anything sees the defaults
 * here and their exports behave exactly as before.
 *
 * Phase 0.19 — Cover Letter card: a 3-mode choice (OFF / first page of the
 * resume PDF / separate PDF) persisted as `export.coverletter.mode`, written
 * in Profile & Account → Cover Letter Template. OFF is the safe default.
 * Phase 0.26 — a separate "Include in visitors' downloads" switch
 * (`export.coverletter.public`) controls PUBLIC downloads independently:
 * owner-only preferences never apply to visitors, so exposing the letter is
 * an explicit opt-in and OFF remains the default.
 */

const MODE_SETTING = 'export.mode';
const PUBLIC_MODE_SETTING = 'export.mode.public';
const SECTION_PREFIX = 'export.section.';
const COVER_LETTER_SETTING = 'export.coverletter.mode';
const PUBLIC_COVER_LETTER_SETTING = 'export.coverletter.public';

const profileSlug = computed(() => (authService.user.value as User | null)?.slug ?? '');

/** Section metadata: UserSetting name suffix, label and explanation. */
const sections = ref([
  {key: 'summary', label: 'Summary / About', description: 'Your profile summary paragraph.', enabled: true},
  {key: 'experience', label: 'Experience', description: 'Your work history entries.', enabled: true},
  {key: 'projects', label: 'Projects', description: 'Your project entries and key features.', enabled: true},
  {key: 'skills', label: 'Skills', description: 'Your skills grouped by category.', enabled: true},
  {key: 'qualifications', label: 'Qualifications / Education', description: 'Degrees, certificates and courses.', enabled: true},
  {key: 'testimonials', label: 'Testimonials', description: 'Quotes from colleagues and clients.', enabled: true},
  {key: 'contact', label: 'Contact details', description: 'The email / website / social block at the top.', enabled: true},
]);

const selectedMode = ref('FULL');
// §27q: version visitors download from the public homepage (FULL|BRIEF).
const publicMode = ref<'FULL' | 'BRIEF'>('FULL');
// Phase 0.19: the 3-mode cover letter choice. OFF mirrors the backend's
// fail-closed default; a malformed server value also renders as OFF.
const VALID_COVER_LETTER_MODES = ['OFF', 'IN_PDF', 'SEPARATE'] as const;
const coverLetterMode = ref('OFF');
// Phase 0.26: separate PUBLIC switch (boolean in the UI, IN_PDF/OFF stored).
// Off by default, so visitors keep receiving the resume-only download.
const publicCoverLetterInPdf = ref(false);
const isDirty = ref(false);

const isLoading = ref(true);
const isSaving = ref(false);
const error = ref<{message: string} | null>(null);

const showSuccessModal = ref(false);
const showErrorModal = ref(false);
const errorMessage = ref('');

// Server-side setting objects (uuid + server value) keyed by setting name —
// the save handler only sends settings whose value actually changed.
const serverSettings = ref<Map<string, AdminSetting>>(new Map());
const originalMode = ref('FULL');
const originalPublicMode = ref<'FULL' | 'BRIEF'>('FULL');
const originalCoverLetterMode = ref('OFF');
const originalPublicCoverLetterInPdf = ref(false);
const originalSectionValues = ref<Map<string, boolean>>(new Map());

// Sleep helper to guarantee minimum modal visible time, preventing UI flicker.
const sleep = (ms: number) => new Promise((res) => setTimeout(res, ms));

onMounted(async () => {
  error.value = null;
  const minDelay = sleep(500);

  try {
    const userSettings = await settingsApi.getAll() as AdminSetting[];

    // Index the server list by name so every export.* setting (with its
    // uuid) is available for saving.
    const byName = new Map<string, AdminSetting>();
    for (const setting of userSettings) {
      if (setting.name === MODE_SETTING || setting.name === PUBLIC_MODE_SETTING || setting.name.startsWith(SECTION_PREFIX)
          || setting.name === COVER_LETTER_SETTING
          || setting.name === PUBLIC_COVER_LETTER_SETTING) {
        byName.set(setting.name, setting);
      }
    }
    serverSettings.value = byName;

    // Mode: server value if present and valid, otherwise the safe default.
    const modeSetting = byName.get(MODE_SETTING);
    const serverMode = (modeSetting?.value ?? 'FULL').toUpperCase();
    selectedMode.value = serverMode === 'BRIEF' ? 'BRIEF' : 'FULL';
    originalMode.value = selectedMode.value;

    // §27q: visitor version fails safe to FULL (only explicit BRIEF counts).
    const publicModeSetting = byName.get(PUBLIC_MODE_SETTING);
    const serverPublicMode = (publicModeSetting?.value ?? 'FULL').trim().toUpperCase();
    publicMode.value = serverPublicMode === 'BRIEF' ? 'BRIEF' : 'FULL';
    originalPublicMode.value = publicMode.value;

    // Cover letter: server value if present and valid, otherwise OFF
    // (fail-closed — mirrors the backend's malformed-value handling).
    const coverLetterSetting = byName.get(COVER_LETTER_SETTING);
    const serverCoverLetterMode = (coverLetterSetting?.value ?? 'OFF').trim().toUpperCase();
    coverLetterMode.value = (VALID_COVER_LETTER_MODES as readonly string[]).includes(serverCoverLetterMode)
        ? serverCoverLetterMode : 'OFF';
    originalCoverLetterMode.value = coverLetterMode.value;

    // Phase 0.26: public switch. Fail-closed: only IN_PDF counts as on.
    const publicCoverLetterSetting = byName.get(PUBLIC_COVER_LETTER_SETTING);
    publicCoverLetterInPdf.value = (publicCoverLetterSetting?.value ?? 'OFF')
        .trim().toUpperCase() === 'IN_PDF';
    originalPublicCoverLetterInPdf.value = publicCoverLetterInPdf.value;

    // Sections: server value ("false" disables; anything else enables —
    // mirroring the backend's forgiving parser), otherwise default enabled.
    for (const section of sections.value) {
      const setting = byName.get(SECTION_PREFIX + section.key);
      section.enabled = setting ? setting.value.trim().toLowerCase() !== 'false' : true;
      originalSectionValues.value.set(section.key, section.enabled);
    }

    if (!modeSetting) {
      console.warn("The 'export.mode' setting was not found for this user. Saving will be blocked.");
    }
  } catch (err: unknown) {
    console.error('Error loading export settings:', err);
    error.value = err instanceof ApiError ? err : {message: (err as Error).message || 'Unexpected error.'};
  } finally {
    await minDelay;
    isLoading.value = false;
    await nextTick(); // ensure DOM updates for immediate interactivity
  }
});

/**
 * Saves only the settings whose value changed since load. Sends uuid+value
 * pairs to the existing bulk update endpoint; unrelated UserSetting values
 * are never touched.
 */
const handleSaveSettings = async () => {
  if (!isDirty.value) return;
  isSaving.value = true;

  const modeSetting = serverSettings.value.get(MODE_SETTING);
  if (!modeSetting?.uuid) {
    errorMessage.value = 'Cannot save settings. The export settings were not found for your account. Please contact support.';
    showErrorModal.value = true;
    isSaving.value = false;
    return;
  }

  try {
    const payload: {uuid: string; value: string}[] = [];

    if (selectedMode.value !== originalMode.value) {
      payload.push({uuid: modeSetting.uuid, value: selectedMode.value});
    }
    if (publicMode.value !== originalPublicMode.value) {
      const setting = serverSettings.value.get(PUBLIC_MODE_SETTING);
      if (!setting?.uuid) {
        throw new Error("The visitor download version setting was not found for your account.");
      }
      payload.push({uuid: setting.uuid, value: publicMode.value});
    }
    // Phase 0.19: the cover letter mode rides exactly the same mechanism.
    if (coverLetterMode.value !== originalCoverLetterMode.value) {
      const setting = serverSettings.value.get(COVER_LETTER_SETTING);
      if (!setting?.uuid) {
        throw new Error("The cover letter setting was not found for your account.");
      }
      payload.push({uuid: setting.uuid, value: coverLetterMode.value});
    }
    // Phase 0.26: the public switch is independent of the owner's own mode.
    if (publicCoverLetterInPdf.value !== originalPublicCoverLetterInPdf.value) {
      const publicSetting = serverSettings.value.get(PUBLIC_COVER_LETTER_SETTING);
      if (!publicSetting?.uuid) {
        throw new Error("The public cover letter setting was not found for your account.");
      }
      payload.push({uuid: publicSetting.uuid, value: publicCoverLetterInPdf.value ? 'IN_PDF' : 'OFF'});
    }
    for (const section of sections.value) {
      if (section.enabled !== originalSectionValues.value.get(section.key)) {
        const setting = serverSettings.value.get(SECTION_PREFIX + section.key);
        if (!setting?.uuid) {
          throw new Error(`The export section setting '${section.key}' was not found for your account.`);
        }
        payload.push({uuid: setting.uuid, value: String(section.enabled)});
      }
    }

    if (payload.length === 0) {
      // Nothing actually changed (e.g. toggled on then off again).
      isDirty.value = false;
      showSuccessModal.value = true;
      return;
    }

    // The backend returns the FULL refreshed effective list.
    const updatedSettings = await settingsApi.update(payload) as AdminSetting[];
    settingsService.updateSettings(updatedSettings);

    // Re-sync local originals from the authoritative response.
    const refreshedByName = new Map(updatedSettings.map((s) => [s.name, s]));
    const refreshedMode = refreshedByName.get(MODE_SETTING);
    if (refreshedMode) {
      serverSettings.value.set(MODE_SETTING, refreshedMode);
      const serverMode = (refreshedMode.value ?? 'FULL').toUpperCase();
      selectedMode.value = serverMode === 'BRIEF' ? 'BRIEF' : 'FULL';
      originalMode.value = selectedMode.value;
    }
    const refreshedPublicMode = refreshedByName.get(PUBLIC_MODE_SETTING);
    if (refreshedPublicMode) {
      serverSettings.value.set(PUBLIC_MODE_SETTING, refreshedPublicMode);
      const serverPublicMode = (refreshedPublicMode.value ?? 'FULL').trim().toUpperCase();
      publicMode.value = serverPublicMode === 'BRIEF' ? 'BRIEF' : 'FULL';
      originalPublicMode.value = publicMode.value;
    }
    for (const section of sections.value) {
      const refreshed = refreshedByName.get(SECTION_PREFIX + section.key);
      if (refreshed) {
        serverSettings.value.set(SECTION_PREFIX + section.key, refreshed);
        section.enabled = refreshed.value.trim().toLowerCase() !== 'false';
        originalSectionValues.value.set(section.key, section.enabled);
      }
    }
    const refreshedCoverLetter = refreshedByName.get(COVER_LETTER_SETTING);
    if (refreshedCoverLetter) {
      serverSettings.value.set(COVER_LETTER_SETTING, refreshedCoverLetter);
      const serverCoverLetterMode = (refreshedCoverLetter.value ?? 'OFF').trim().toUpperCase();
      coverLetterMode.value = (VALID_COVER_LETTER_MODES as readonly string[]).includes(serverCoverLetterMode)
          ? serverCoverLetterMode : 'OFF';
      originalCoverLetterMode.value = coverLetterMode.value;
    }
    const refreshedPublicCoverLetter = refreshedByName.get(PUBLIC_COVER_LETTER_SETTING);
    if (refreshedPublicCoverLetter) {
      serverSettings.value.set(PUBLIC_COVER_LETTER_SETTING, refreshedPublicCoverLetter);
      publicCoverLetterInPdf.value =
          (refreshedPublicCoverLetter.value ?? 'OFF').trim().toUpperCase() === 'IN_PDF';
      originalPublicCoverLetterInPdf.value = publicCoverLetterInPdf.value;
    }

    isDirty.value = false;
    showSuccessModal.value = true;
  } catch (err: unknown) {
    console.error('Save failed:', err);
    errorMessage.value = (err as Error).message || 'Failed to save your settings. Please try again.';
    showErrorModal.value = true;
  } finally {
    isSaving.value = false;
  }
};

/** Resets the form back to the values as loaded from the server. */
const resetChanges = () => {
  selectedMode.value = originalMode.value;
  publicMode.value = originalPublicMode.value;
  coverLetterMode.value = originalCoverLetterMode.value;
  publicCoverLetterInPdf.value = originalPublicCoverLetterInPdf.value;
  for (const section of sections.value) {
    section.enabled = originalSectionValues.value.get(section.key) ?? true;
  }
  isDirty.value = false;
};
</script>

<style scoped>
.user-export-settings-page h1 {
  font-weight: 300;
}

.form-text {
  font-size: 0.9rem;
}

/* Display Settings page parity: glass list rows + large switches */
.list-group-item {
  background-color: transparent;
  border: none;
  border-bottom: 1px solid var(--glass-border);
  padding-top: 1rem;
  padding-bottom: 1rem;
  color: var(--glass-text);
}

.list-group-item:last-child {
  border-bottom: none;
}

.list-group-item .text-muted {
  color: var(--glass-text-secondary) !important;
}

/* Phase 0.28 (A4): switch dimensions belong to CHECKBOX switches only.
   Applying the 2.2em x 1.2em capsule to `type="radio"` inputs stretched
   Bootstrap's circular radios into pill shapes (the "oddly-shaped radio
   buttons" defect). Radios keep Bootstrap's own 1em circle. */
.form-check-input[type="checkbox"] {
  width: 2.2em;
  height: 1.2em;
  cursor: pointer;
}

.form-check-input[type="radio"] {
  cursor: pointer;
}

.card-header {
  background-color: rgba(var(--bs-body-color-rgb), 0.05);
  border-bottom: 1px solid var(--glass-border-hover);
}
</style>
