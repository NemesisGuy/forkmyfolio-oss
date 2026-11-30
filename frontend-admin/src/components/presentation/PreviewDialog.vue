<template>
  <div
    v-if="visible"
    aria-label="Presentation preview"
    aria-modal="true"
    class="presentation-preview-modal modal d-block"
    role="dialog"
    tabindex="-1"
    @click.self="close"
  >
    <div class="modal-dialog modal-xl modal-dialog-centered">
      <div class="modal-content">
        <div class="modal-header">
          <h5 class="modal-title">
            Presentation Preview
            <span class="badge text-bg-warning ms-2">PREVIEW</span>
          </h5>
          <button aria-label="Close preview" class="btn-close" type="button" @click="close"></button>
        </div>

        <div class="modal-body">
          <ul aria-label="Preview format" class="nav nav-tabs" role="tablist">
            <li v-for="tab in TABS" :key="tab.value" class="nav-item" role="presentation">
              <button
                :aria-selected="activeFormat === tab.value"
                :class="['nav-link', {active: activeFormat === tab.value}]"
                type="button"
                role="tab"
                @click="selectTab(tab.value)"
              >
                {{ tab.label }}
              </button>
            </li>
          </ul>

          <template v-if="activeFormat === 'WEBSITE'">
            <div class="alert alert-warning preview-banner mt-3 mb-2" role="status">
              <strong>PREVIEW — public view.</strong>
              This is the real public page at <code>{{ websiteUrl }}</code>.
              Unsaved changes are <em>not</em> reflected here until you save; the
              PDF previews below do show your draft when you have unsaved edits.
            </div>
            <iframe
              :src="websiteUrl"
              class="preview-frame website-frame"
              title="Public website preview"
            ></iframe>
          </template>

          <template v-else>
            <div class="d-flex flex-wrap justify-content-between align-items-center mt-3 mb-2">
              <p class="small text-muted mb-0">
                {{ draft
                  ? 'Showing your DRAFT configuration — save to make it permanent.'
                  : 'Showing the saved configuration.' }}
              </p>
              <span v-if="pageCount !== null" class="badge text-bg-light">
                {{ pageCount }} page{{ pageCount === 1 ? '' : 's' }}
              </span>
            </div>
            <div v-if="previewLoading" class="preview-frame d-flex align-items-center justify-content-center">
              <span aria-hidden="true" class="spinner-border text-primary" role="status"></span>
              <span class="visually-hidden">Generating preview…</span>
            </div>
            <div v-else-if="previewError" class="alert alert-danger" role="alert">
              {{ previewError }}
            </div>
            <iframe
              v-else
              :src="pdfUrl"
              class="preview-frame pdf-frame"
              title="PDF preview"
              type="application/pdf"
            ></iframe>
          </template>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch, computed } from 'vue';
import { presentationApi } from '@/services/api/presentation.api';
import {
  PRESENTATION_FORMATS,
  type PdfPresentationFormat,
  type PresentationConfigDto,
  type PresentationFormat,
} from '@/services/api/presentation.types';

const props = defineProps<{
  visible: boolean;
  format: PresentationFormat;
  slug: string;
  /** True when the page has unsaved edits (preview is labelled as draft). */
  draft?: boolean;
  /** Unsaved config, sent to the backend so the PDF reflects draft state. */
  draftConfig?: PresentationConfigDto | null;
}>();

const emit = defineEmits<{
  (e: 'close'): void;
  (e: 'update:format', value: PresentationFormat): void;
}>();

const TABS = [
  { value: 'WEBSITE', label: 'Website' },
  { value: 'BRIEF', label: 'Brief CV' },
  { value: 'FULL', label: 'Full CV' },
] as const;

const activeFormat = ref<PresentationFormat>(props.format);
const pdfUrl = ref('');
const pageCount = ref<number | null>(null);
const previewError = ref('');
const previewLoading = ref(false);
let objectUrl: string | null = null;

/** The real public SSR page — no preview token, no second rendering path (D6). */
const websiteUrl = computed(() => {
  const origin = window.location?.origin || 'http://localhost:8189';
  return `${origin}/${encodeURIComponent(props.slug || '')}`;
});

/** Best-effort page count for PDFs that expose the standard /Type /Page object. */
const estimatePdfPages = async (blob: Blob): Promise<number> => {
  try {
    // FileReader works in every supported browser (and in jsdom), unlike
    // Blob.text() which is not universally implemented.
    const content = await new Promise<string>((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(String(reader.result ?? ''));
      reader.onerror = () => reject(reader.error ?? new Error('Could not read the preview.'));
      reader.readAsText(blob);
    });
    return (content.match(/\/Type\s*\/Page\b/g) ?? []).length;
  } catch {
    return 0;
  }
};

const releaseUrl = () => {
  if (objectUrl && typeof URL.revokeObjectURL === 'function') URL.revokeObjectURL(objectUrl);
  objectUrl = null;
  pdfUrl.value = '';
};

const loadPdf = async (format: PresentationFormat) => {
  releaseUrl();
  pageCount.value = null;
  previewError.value = '';
  if (format === 'WEBSITE' || !PRESENTATION_FORMATS.includes(format)) return;

  previewLoading.value = true;
  try {
    const blob = await presentationApi.preview(
      format as PdfPresentationFormat,
      props.draftConfig ?? null,
    );
    if (typeof URL.createObjectURL !== 'function') {
      throw new Error('This browser cannot display an inline PDF preview.');
    }
    objectUrl = URL.createObjectURL(blob);
    pdfUrl.value = objectUrl;
    // Show the document immediately; the (best-effort) page count arrives later.
    void estimatePdfPages(blob).then((count) => { pageCount.value = count; });
  } catch (err: unknown) {
    previewError.value = (err as Error)?.message || 'Could not generate the preview.';
  } finally {
    previewLoading.value = false;
  }
};

const selectTab = (format: PresentationFormat) => {
  if (format === activeFormat.value) return;
  activeFormat.value = format;
  emit('update:format', format);
  void loadPdf(format);
};

const close = () => {
  releaseUrl();
  emit('close');
};

watch(() => props.format, (format) => {
  if (format !== activeFormat.value) {
    activeFormat.value = format;
    void loadPdf(format);
  }
});

watch(() => props.visible, (visible) => {
  if (visible) void loadPdf(activeFormat.value);
  else releaseUrl();
});

onMounted(() => {
  if (props.visible) void loadPdf(activeFormat.value);
});

onBeforeUnmount(releaseUrl);
</script>

<style scoped>
.presentation-preview-modal {
  background-color: rgba(0, 0, 0, 0.55);
}

.preview-frame {
  width: 100%;
  height: 65vh;
  border: 1px solid var(--glass-border);
  border-radius: 0.5rem;
  background: #fff;
}
</style>
