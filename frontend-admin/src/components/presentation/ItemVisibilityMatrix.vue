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
        <template v-for="group in groupedItems" :key="group.type">
          <tr class="item-group-row" :data-category="group.type">
            <td colspan="4">
              <span class="item-group-label">{{ group.label }}</span>
              <span class="item-group-count">({{ group.items.length }})</span>
            </td>
          </tr>
          <tr
            v-for="item in group.items"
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
        </template>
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

/** §27o: items grouped by category (Experience, Projects, Skills…) in a
 * stable display order, unknown types last under their raw type name. */
const CATEGORY_ORDER = ['EXPERIENCE', 'PROJECT', 'USERSKILL', 'SKILL', 'QUALIFICATION', 'TESTIMONIAL'];

const groupedItems = computed(() => {
  const byType = new Map<string, PresentationItemVisibility[]>();
  for (const item of props.items) {
    const type = item.itemType.toUpperCase();
    const list = byType.get(type) ?? [];
    list.push(item);
    byType.set(type, list);
  }
  const orderedTypes = [
    ...CATEGORY_ORDER.filter((type) => byType.has(type)),
    ...[...byType.keys()].filter((type) => !CATEGORY_ORDER.includes(type)),
  ];
  return orderedTypes.map((type) => ({
    type,
    label: ITEM_TYPE_LABELS[type] ?? type,
    items: byType.get(type) ?? [],
  }));
});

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

.item-group-row > td {
  background-color: rgba(var(--bs-primary-rgb), 0.14);
  border-bottom: 1px solid rgba(var(--bs-primary-rgb), 0.25);
  padding-top: 0.6rem;
  padding-bottom: 0.4rem;
}

.item-group-label {
  font-weight: 600;
  text-transform: uppercase;
  font-size: 0.78rem;
  letter-spacing: 0.04em;
}

.item-group-count {
  color: var(--glass-text-muted, inherit);
  font-size: 0.8rem;
  margin-left: 0.35rem;
}
</style>
