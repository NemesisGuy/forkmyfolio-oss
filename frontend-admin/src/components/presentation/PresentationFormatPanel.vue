<template>
  <div :data-format="format" class="presentation-format-panel">
    <div class="card glass-card shadow-sm mb-4">
      <div class="card-header d-flex flex-wrap justify-content-between align-items-center">
        <h5 class="mb-0">{{ title }}</h5>
        <span class="badge text-bg-secondary">{{ format }}</span>
      </div>
      <div class="card-body p-4">
        <p class="text-muted small">{{ description }}</p>
        <p class="text-muted small mb-4">
          Effective export mode: <strong>{{ mode || '—' }}</strong>.
          PDF template: <strong>{{ pdfTemplate || 'global default' }}</strong>.
          Change these in PDF / Export Settings — they are deliberately kept
          separate from content selection.
        </p>

        <h6 class="fw-semibold">Sections &amp; order</h6>
        <SectionOrderEditor
          :disabled="disabled"
          :sections="sections"
          @update:sections="$emit('update:sections', $event)"
        />

        <h6 class="fw-semibold mt-4">Item visibility</h6>
        <ItemVisibilityMatrix
          :disabled="disabled"
          :format="format"
          :items="items"
          @update:items="$emit('update:items', $event)"
        />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import SectionOrderEditor from './SectionOrderEditor.vue';
import ItemVisibilityMatrix from './ItemVisibilityMatrix.vue';
import type {
  PresentationFormat,
  PresentationItemVisibility,
  PresentationSection,
} from '@/services/api/presentation.types';

const props = defineProps<{
  format: PresentationFormat;
  sections: PresentationSection[];
  items: PresentationItemVisibility[];
  mode?: string;
  pdfTemplate?: string | null;
  disabled?: boolean;
}>();

defineEmits<{
  (e: 'update:sections', value: PresentationSection[]): void;
  (e: 'update:items', value: PresentationItemVisibility[]): void;
}>();

const COPY: Record<PresentationFormat, { title: string; description: string }> = {
  WEBSITE: {
    title: 'Online Portfolio',
    description: 'The public website visitors see. The real SSR page is shown in the preview; your master visibility switch still decides what can ever be public.',
  },
  BRIEF: {
    title: 'Brief CV',
    description: 'A concise CV. Include only the sections and items that belong in a short resume — Brief and Full store independent settings.',
  },
  FULL: {
    title: 'Full CV',
    description: 'The comprehensive CV. Changes here never alter the Brief CV or the website.',
  },
};

const title = COPY[props.format].title;
const description = COPY[props.format].description;
</script>
