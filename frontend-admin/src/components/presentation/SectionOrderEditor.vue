<template>
  <div class="section-order-editor">
    <p class="small text-muted mb-3">
      Include or exclude a section and change the order in which it appears. The
      same seven sections exist in every format; each format is independent.
    </p>
    <ul class="list-group">
      <li
        v-for="(section, index) in sections"
        :key="section.sectionKey"
        :class="['list-group-item', 'section-row', {'section-excluded': !section.included}]"
        :data-section-key="section.sectionKey"
        :draggable="!disabled"
        @dragstart="onDragStart(index, $event)"
        @dragover.prevent
        @drop.prevent="onDrop(index)"
      >
        <span aria-hidden="true" class="drag-handle me-2" title="Drag to reorder">&#8942;&#8942;</span>

        <div class="form-check form-switch">
          <input
            :id="`section-${section.sectionKey}`"
            :checked="section.included"
            :aria-label="`Include ${labelFor(section.sectionKey)}`"
            :disabled="disabled"
            class="form-check-input"
            role="switch"
            type="checkbox"
            @change="toggleIncluded(index)"
          >
          <label :for="`section-${section.sectionKey}`" class="form-check-label">
            {{ labelFor(section.sectionKey) }}
          </label>
        </div>

        <div class="btn-group btn-group-sm ms-auto" role="group">
          <button
            :aria-label="`Move ${labelFor(section.sectionKey)} up`"
            :disabled="disabled || index === 0"
            class="btn btn-outline-secondary"
            type="button"
            @click="move(index, -1)"
          >
            &uarr;
          </button>
          <button
            :aria-label="`Move ${labelFor(section.sectionKey)} down`"
            :disabled="disabled || index === sections.length - 1"
            class="btn btn-outline-secondary"
            type="button"
            @click="move(index, 1)"
          >
            &darr;
          </button>
        </div>
      </li>
    </ul>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue';
import { SECTION_LABELS, type PresentationSection } from '@/services/api/presentation.types';

const props = defineProps<{
  sections: PresentationSection[];
  disabled?: boolean;
}>();

const emit = defineEmits<{
  (e: 'update:sections', value: PresentationSection[]): void;
}>();

const dragIndex = ref<number | null>(null);

const labelFor = (key: string): string => SECTION_LABELS[key] ?? key;

/** Order is authoritative: re-number every row 1..n after any move. */
const reindex = (list: PresentationSection[]): PresentationSection[] =>
  list.map((section, index) => ({ ...section, sortOrder: index + 1 }));

const commit = (list: PresentationSection[]) => emit('update:sections', reindex(list));

const move = (index: number, delta: number) => {
  const target = index + delta;
  if (target < 0 || target >= props.sections.length) return;
  const next = [...props.sections];
  const [moved] = next.splice(index, 1);
  next.splice(target, 0, moved);
  commit(next);
};

const toggleIncluded = (index: number) => {
  commit(props.sections.map((section, i) =>
    i === index ? { ...section, included: !section.included } : section));
};

const onDragStart = (index: number, event: DragEvent) => {
  dragIndex.value = index;
  if (event.dataTransfer) event.dataTransfer.effectAllowed = 'move';
};

const onDrop = (index: number) => {
  const from = dragIndex.value;
  dragIndex.value = null;
  if (from === null || from === index) return;
  const next = [...props.sections];
  const [moved] = next.splice(from, 1);
  next.splice(index, 0, moved);
  commit(next);
};
</script>

<style scoped>
.section-row {
  background-color: transparent;
  color: var(--glass-text);
  border-bottom: 1px solid var(--glass-border);
}

.section-excluded .form-check-label {
  opacity: 0.6;
  text-decoration: line-through;
}

.drag-handle {
  cursor: grab;
  color: var(--glass-text-secondary);
}
</style>
