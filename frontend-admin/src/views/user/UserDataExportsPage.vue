<template>
  <div class="data-exports-page py-5 flex-grow-1">
    <div class="container">
      <!-- Header -->
      <div class="text-center mb-5 animate-fade-in-up">
        <h2 class="display-5 glass-text">Data & Exports</h2>
        <p class="lead glass-subtitle" style="animation-delay: 0.1s;">
          Download your portfolio in various formats.
        </p>
      </div>

      <!-- Full screen loading modal -->
      <LoadingModal :visible="isLoading"/>

      <!-- Modal for error feedback -->
      <ErrorModal :message="errorModalMessage" :visible="!!errorModalMessage" title="Download Failed" @close="errorModalMessage = ''"/>

      <div class="row g-4 justify-content-center">
        <!-- PDF Card -->
        <div class="col-md-6 col-lg-4 animate-fade-in-up" style="animation-delay: 0.2s;">
          <div class="card h-100 glass-card interactive-card-lift interactive-card-shadow-primary">
            <div class="card-body d-flex flex-column text-center p-4">
              <div class="mb-3"><FileText class="display-4 text-danger" />
              </div>
              <h5 class="card-title glass-title">PDF Portfolio</h5>
              <p class="card-text glass-subtitle small flex-grow-1">A professional, print-ready PDF
                version of your portfolio. Pick the short Brief CV (featured projects +
                see-more) or the complete Full CV — your saved Presentation formats.</p>
              <div class="d-grid gap-2 mt-auto">
                <button :disabled="isLoading" class="btn btn-danger interactive-lift"
                        @click="handleDownloadPdf">
                  Download PDF
                </button>
                <button :disabled="isLoading" class="btn btn-outline-danger interactive-lift"
                        data-testid="download-brief-pdf" @click="handleDownloadBriefPdf">
                  Brief CV PDF
                </button>
                <button :disabled="isLoading" class="btn btn-outline-danger interactive-lift"
                        data-testid="download-full-pdf" @click="handleDownloadFullPdf">
                  Full CV PDF
                </button>
              </div>
            </div>
          </div>
        </div>

        <!-- Markdown Card -->
        <div class="col-md-6 col-lg-4 animate-fade-in-up" style="animation-delay: 0.3s;">
          <div class="card h-100 glass-card interactive-card-lift interactive-card-shadow-primary">
            <div class="card-body d-flex flex-column text-center p-4">
              <div class="mb-3"><FileCode class="display-4 text-info" /></div>
              <h5 class="card-title glass-title">Markdown File</h5>
              <p class="card-text glass-subtitle small flex-grow-1">A plain-text Markdown file,
                perfect for version control or static site generators. Brief and Full
                versions use your saved Presentation formats.</p>
              <div class="d-grid gap-2 mt-auto">
                <button :disabled="isLoading" class="btn btn-info interactive-lift"
                        @click="handleDownloadMd">
                  Download .md
                </button>
                <button :disabled="isLoading" class="btn btn-outline-info interactive-lift"
                        data-testid="download-brief-md" @click="handleDownloadBriefMd">
                  Brief CV .md
                </button>
                <button :disabled="isLoading" class="btn btn-outline-info interactive-lift"
                        data-testid="download-full-md" @click="handleDownloadFullMd">
                  Full CV .md
                </button>
              </div>
            </div>
          </div>
        </div>

        <!-- vCard Card -->
        <div class="col-md-6 col-lg-4 animate-fade-in-up" style="animation-delay: 0.4s;">
          <div class="card h-100 glass-card interactive-card-lift interactive-card-shadow-primary">
            <div class="card-body d-flex flex-column text-center p-4">
              <div class="mb-3"><UserCircle class="display-4 text-success" /></div>
              <h5 class="card-title glass-title">vCard Contact</h5>
              <p class="card-text glass-subtitle small flex-grow-1">A standard vCard (.vcf) file
                that can be easily imported into contact applications.</p>
              <button :disabled="isLoading" class="btn btn-success mt-auto interactive-lift"
                      @click="handleDownloadVcf">
                Download .vcf
              </button>
            </div>
          </div>
        </div>

        <!-- Multi-format presentation (Phase 1): entry point to the real
             Website / Brief CV / Full CV previews and their configuration. -->
        <div class="col-md-6 col-lg-4 animate-fade-in-up" style="animation-delay: 0.45s;">
          <div class="card h-100 glass-card interactive-card-lift interactive-card-shadow-primary">
            <div class="card-body d-flex flex-column text-center p-4">
              <div class="mb-3"><LayoutTemplate class="display-4 text-primary" /></div>
              <h5 class="card-title glass-title">Preview presentations</h5>
              <p class="card-text glass-subtitle small flex-grow-1">Configure and preview your
                Website, Brief CV and Full CV — each format keeps its own content and order.</p>
              <router-link :to="{ name: 'my-presentation', params: { slug: currentSlug } }"
                           class="btn btn-primary mt-auto interactive-lift">
                Manage Presentations
              </router-link>
            </div>
          </div>
        </div>

        <!-- Cover Letter Card (Phase 0.19): shown only when the owner's
             export.coverletter.mode setting is SEPARATE (PRV-1: the file is
             owner-only, so the tile must never appear otherwise).
             Phase 0.28 (A1): a SEPARATE mode with no letter text used to offer
             a dead button that 404'd — the tile now says so and links straight
             to the editor instead of failing on click. -->
        <div v-if="coverLetterEnabled"
             class="col-md-6 col-lg-4 animate-fade-in-up" style="animation-delay: 0.5s;">
          <div class="card h-100 glass-card interactive-card-lift interactive-card-shadow-primary">
            <div class="card-body d-flex flex-column text-center p-4">
              <div class="mb-3"><FileSignature class="display-4 text-warning" /></div>
              <h5 class="card-title glass-title">Cover Letter</h5>
              <template v-if="hasCoverLetterText">
                <p class="card-text glass-subtitle small flex-grow-1">Your cover letter as its own
                  print-ready PDF, written in Edit Public Profile → Cover Letter.</p>
                <button :disabled="isLoading" class="btn btn-warning mt-auto interactive-lift"
                        @click="handleDownloadCoverLetter">
                  Download PDF
                </button>
              </template>
              <template v-else>
                <p class="card-text glass-subtitle small flex-grow-1">
                  Your cover letter is switched on for a separate download, but you have not
                  written one yet — so there is nothing to export.
                </p>
                <router-link :to="{ name: 'edit-public-profile', params: { slug: currentSlug } }"
                             class="btn btn-outline-warning mt-auto interactive-lift">
                  Write my cover letter
                </router-link>
              </template>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import {computed, onMounted, ref} from 'vue';
import { FileText, FileCode, UserCircle, FileSignature, LayoutTemplate } from 'lucide-vue-next';
import {authService} from '@/services/authService';
import {
  downloadCoverLetterBySlug,
  downloadMarkdownBySlug,
  downloadPresentationMarkdownBySlug,
  downloadPresentationPdfBySlug,
  downloadPublicPortfolioBySlug,
  downloadVCardBySlug,
  getMyPublicProfile,
  settingsApi
} from '@/services/api';
import type { PresentationDownloadFormat } from '@/services/api/public.api';
import {getFilenameFromResponse, triggerDownload} from '@/utils/downloadUtils';
import ErrorModal from '@/components/common/modals/ErrorModal.vue';
import LoadingModal from '@/components/common/modals/LoadingModal.vue';
import {notificationService} from '@/services/notificationService';
import type { AdminSetting, User } from '@/types';

const currentSlug = computed(() => (authService.user.value as User | null)?.slug);

// State for feedback
const errorModalMessage = ref(''); // Use a string to control visibility

// A single loading state for the full-screen modal
const isLoading = ref(false);

/**
 * Phase 0.19: the Cover Letter tile only exists while the owner's export
 * preference says SEPARATE. Read straight from GET /me/settings (the same
 * source the Export Settings page persists to) — a download attempt would
 * 404 in any other mode, so the tile is hidden instead of useless.
 */
const coverLetterEnabled = ref(false);

/**
 * Phase 0.28 (A1): SEPARATE mode with no letter text = a download that can
 * only ever 404. Read the owner's own profile so the tile can say so up
 * front (and link to the editor) instead of failing on click.
 */
const hasCoverLetterText = ref(true);

onMounted(async () => {
  try {
    const userSettings = await settingsApi.getAll() as AdminSetting[];
    const modeSetting = userSettings.find((s) => s.name === 'export.coverletter.mode');
    coverLetterEnabled.value = (modeSetting?.value ?? '').trim().toUpperCase() === 'SEPARATE';
  } catch (err: unknown) {
    // Settings unreadable → fail safe: hide the optional tile. The other
    // three tiles are unaffected (the core download endpoints are public).
    console.warn('Could not read export settings; cover letter tile hidden.', err);
    coverLetterEnabled.value = false;
  }

  if (coverLetterEnabled.value) {
    try {
      const profile = await getMyPublicProfile();
      hasCoverLetterText.value = !!profile?.coverLetterTemplate?.trim();
    } catch (err: unknown) {
      // Profile unreadable → keep the button (the endpoint's own 404 message
      // still explains the failure if there really is no letter).
      console.warn('Could not read profile; assuming a cover letter exists.', err);
      hasCoverLetterText.value = true;
    }
  }
});

const createDownloadHandler = (downloadFunc: (slug: string) => Promise<Response>, fileType: string, extension: string) => async () => {
  if (!currentSlug.value) return;

  isLoading.value = true;

  try {
    const response = await downloadFunc(currentSlug.value);
    const blob = await response.blob();
    const filename = getFilenameFromResponse(response, `${currentSlug.value}-portfolio.${extension}`);
    triggerDownload(blob, filename);
    // Use a non-blocking toast for success, just like the backup page
    notificationService.add({
      message: `${fileType.toUpperCase()} download has started.`,
      type: 'success'
    });
  } catch (err: unknown) {
    const error = err as Error;
    console.error(`${fileType} download failed:`, error);
    errorModalMessage.value = error.message || `An unexpected error occurred while downloading the ${fileType.toUpperCase()} file.`;
  } finally {
    isLoading.value = false;
  }
};

const handleDownloadPdf = createDownloadHandler(downloadPublicPortfolioBySlug, 'pdf', 'pdf');
const handleDownloadMd = createDownloadHandler(downloadMarkdownBySlug, 'md', 'md');
// §27q: owner-only saved-presentation versions (Brief CV / Full CV),
// downloadable any time from here regardless of Export Settings mode.
const presentationPdf = (format: PresentationDownloadFormat) =>
  createDownloadHandler((slug: string) => downloadPresentationPdfBySlug(slug, format), 'pdf', 'pdf');
const presentationMd = (format: PresentationDownloadFormat) =>
  createDownloadHandler((slug: string) => downloadPresentationMarkdownBySlug(slug, format), 'md', 'md');
const handleDownloadBriefPdf = presentationPdf('BRIEF');
const handleDownloadFullPdf = presentationPdf('FULL');
const handleDownloadBriefMd = presentationMd('BRIEF');
const handleDownloadFullMd = presentationMd('FULL');
const handleDownloadVcf = createDownloadHandler(downloadVCardBySlug, 'vcf', 'vcf');
const handleDownloadCoverLetter = createDownloadHandler(
    (slug: string) => downloadCoverLetterBySlug(slug), 'cover letter', 'pdf');
</script>

<style scoped>
.data-exports-page .display-5 {
  font-weight: 300;
}

.card-title i {
  vertical-align: -0.125em;
}
</style>
