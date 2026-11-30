<template>
  <div class="item-visibility-matrix table-responsive">
    <p class="small text-muted mb-3">
      Choose <strong>Include</strong>, <strong>Exclude</strong> or
      <strong>Inherit (existing)</strong> for every item. Inherit keeps today's
      behaviour: the existing public visibility switch on the website and
      inclusion in your downloads. A hidden item can never be forced public.
    </p>
    <table class="table table-sm align-middle">
      <thead>
        <tr>
          <th scope="col">Item</th>
          <th
            v-for="field in VISIBILITY_FIELDS"
            :key="field"
            :class="{'table-active': field === activeField}"
            scope="col"
          >
            {{ field === 'website' ? 'Website' : field === 'brief' ? 'Brief CV' : 'Full CV' }}
          </th>
        </tr>
      </thead>
      <tbody>
        <tr v-if="items.length === 0">
          <td class="text-muted" colspan="4">No profile items to configure yet.</td>
        </tr>
        <tr
          v-for="item in items"
          :key="`${item.itemType}:${item.itemUuid}`"
          :data-item-type="item.itemType"
          :data-item-uuid="item.itemUuid"
        >
          <td>
            <span class="item-label">{{ displayLabel(item) }}</span>
            <small v-if="item.description" class="d-block text-muted">{{ item.description }}</small>
          </td>
          <td
            v-for="field in VISIBILITY_FIELDS"
            :key="field"
            :class="{'table-active': field === activeField}"
          >
            <select
              :value="item[field]"
              :aria-label="`${displayLabel(item)} ${field} visibility`"
              :data-format="field"
              :disabled="disabled"
              class="form-select form-select-sm visibility-select"
              @change="updateVisibility(item, field, $event)"
            >
              <option
                v-for="option in VISIBILITY_OPTIONS"
                :key="option"
                :value="option"
              >
                {{ VISIBILITY_LABELS[option] }}
              </option>
            </select>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup lang="ts">
import {
  ITEM_TYPE_LABELS,
  VISIBILITY_FIELDS,
  VISIBILITY_LABELS,
  VISIBILITY_OPTIONS,
  type ItemVisibilityValue,
  type PresentationItemVisibility,
  type VisibilityField,
} from '@/services/api/presentation.types';
import { computed } from 'vue';

const props = defineProps<{
  items: PresentationItemVisibility[];
  /** The format whose column is emphasised in this tab. */
  format: 'WEBSITE' | 'BRIEF' | 'FULL';
  disabled?: boolean;
}>();

const emit = defineEmits<{
  (e: 'update:items', value: PresentationItemVisibility[]): void;
}>();

const activeField = computed<VisibilityField>(() => props.format.toLowerCase() as VisibilityField);

const displayLabel = (item: PresentationItemVisibility): string => {
  const supplied = item.label?.trim() || item.description?.trim();
  if (supplied) return supplied;
  const type = ITEM_TYPE_LABELS[item.itemType.toUpperCase()] ?? item.itemType;
  return `${type} (${item.itemUuid.slice(0, 8)})`;
};

const updateVisibility = (
  item: PresentationItemVisibility,
  field: VisibilityField,
  event: Event,
) => {
  const value = (event.target as HTMLSelectElement).value as ItemVisibilityValue;
  if (!VISIBILITY_OPTIONS.includes(value)) return;
  emit('update:items', props.items.map((candidate) =>
    candidate.itemType === item.itemType && candidate.itemUuid === item.itemUuid
      ? { ...candidate, [field]: value }
      : candidate));
};
</script>

<style scoped>
.item-visibility-matrix table {
  color: var(--glass-text);
}

.visibility-select {
  min-width: 9rem;
  cursor: pointer;
}

.table-active {
  background-color: rgba(var(--bs-primary-rgb), 0.08);
}
</style>
