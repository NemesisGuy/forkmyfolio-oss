/**
 * @file src/composables/usePresentationConfig.ts
 * @description State + changed-only persistence for the presentation page.
 *
 * Mirrors the authoritative-refresh pattern of `UserExportSettings.vue`:
 * keep a deep snapshot of the last server response, diff the editable state
 * against it, send ONLY the deltas, then replace local state with the refreshed
 * DTO returned by the backend. Toggling a value back to its original value
 * therefore produces no API call at all.
 */
import { computed, ref } from 'vue';
import {
  getConfig,
  saveItems,
  saveSections,
} from '@/services/api/presentation.api';
import {
  PRESENTATION_FORMATS,
  SECTION_KEYS,
  VISIBILITY_FIELDS,
  VISIBILITY_OPTIONS,
  type ItemVisibilityValue,
  type PresentationConfigDto,
  type PresentationFormat,
  type PresentationFormatConfig,
  type PresentationItemVisibility,
  type PresentationSection,
  type UpdateItemVisibilityRequest,
  type UpdateSectionConfigRequest,
} from '@/services/api/presentation.types';

const clone = <T>(value: T): T => JSON.parse(JSON.stringify(value)) as T;

const emptyFormats = (): Record<PresentationFormat, PresentationFormatConfig> => {
  const result = {} as Record<PresentationFormat, PresentationFormatConfig>;
  for (const format of PRESENTATION_FORMATS) {
    result[format] = {
      sections: SECTION_KEYS.map((sectionKey, index) => ({
        sectionKey,
        included: true,
        sortOrder: index + 1,
      })),
      mode: format === 'FULL' ? 'FULL' : 'BRIEF',
      pdfTemplate: null,
    };
  }
  return result;
};

const emptyState = () => ({ formats: emptyFormats(), items: [] as PresentationItemVisibility[] });

/**
 * Normalise a server DTO into the shape the UI edits. Missing/malformed
 * entries fall back to the safe defaults (all sections INCLUDE, all items
 * INHERIT) — the same fail-open philosophy as `ExportPreferences`.
 * Accepts a `formats` map (plan contract) but also tolerates a bare map keyed
 * by format name, which keeps the composable robust while the backend seam
 * is being introduced.
 */
export const normalizePresentationConfig = (dto: PresentationConfigDto) => {
  const raw = (dto ?? {}) as Partial<PresentationConfigDto>;
  const source = ((raw.formats ?? raw) ?? {}) as Record<string, Partial<PresentationFormatConfig>>;
  const formats = {} as Record<PresentationFormat, PresentationFormatConfig>;

  for (const format of PRESENTATION_FORMATS) {
    const configured = source[format] ?? source[format.toLowerCase()];
    formats[format] = {
      sections: (configured?.sections ?? emptyFormats()[format].sections).map((section, index) => ({
        sectionKey: section.sectionKey,
        // Fail open: only an explicit false disables a section.
        included: section.included !== false,
        sortOrder: Number.isFinite(section.sortOrder) ? section.sortOrder : index + 1,
      })),
      mode: configured?.mode ?? (format === 'FULL' ? 'FULL' : 'BRIEF'),
      pdfTemplate: configured?.pdfTemplate ?? null,
    };
  }

  const items = (raw.items ?? []).map((item) => {
    const visibility = (value: ItemVisibilityValue | undefined): ItemVisibilityValue =>
      VISIBILITY_OPTIONS.includes(value as ItemVisibilityValue) ? (value as ItemVisibilityValue) : 'INHERIT';
    return {
      ...item,
      website: visibility(item.website),
      brief: visibility(item.brief),
      full: visibility(item.full),
    };
  });

  return { formats, items };
};

const sectionKeyOf = (format: PresentationFormat, key: string) => `${format}|${key}`;
const itemKeyOf = (item: PresentationItemVisibility) => `${item.itemType}|${item.itemUuid}`;

export function usePresentationConfig() {
  const state = ref(emptyState());
  /** Last authoritative server state; never mutated by the UI. */
  const baseline = ref(emptyState());

  const isLoading = ref(false);
  const isSaving = ref(false);
  const error = ref<Error | null>(null);

  const formats = computed(() => state.value.formats);
  const items = computed(() => state.value.items);

  const applyConfig = (dto: PresentationConfigDto) => {
    const normalized = clone(normalizePresentationConfig(dto));
    state.value = normalized;
    baseline.value = clone(normalized);
  };

  /** Refresh from GET without clearing a save error — used after partial failure. */
  const refreshAuthoritative = async (): Promise<void> => {
    applyConfig(await getConfig());
  };

  const load = async (): Promise<void> => {
    isLoading.value = true;
    error.value = null;
    try {
      await refreshAuthoritative();
    } catch (err: unknown) {
      error.value = err instanceof Error ? err : new Error('Failed to load presentation settings.');
    } finally {
      isLoading.value = false;
    }
  };

  const changedSections = computed<UpdateSectionConfigRequest[]>(() => {
    const originals = new Map<string, PresentationSection>();
    for (const format of PRESENTATION_FORMATS) {
      for (const section of baseline.value.formats[format].sections) {
        originals.set(sectionKeyOf(format, section.sectionKey), section);
      }
    }

    const changes: UpdateSectionConfigRequest[] = [];
    for (const format of PRESENTATION_FORMATS) {
      for (const section of state.value.formats[format].sections) {
        const original = originals.get(sectionKeyOf(format, section.sectionKey));
        if (!original || original.included !== section.included || original.sortOrder !== section.sortOrder) {
          changes.push({
            format,
            sectionKey: section.sectionKey,
            included: section.included,
            sortOrder: section.sortOrder,
          });
        }
      }
    }
    return changes;
  });

  const changedItems = computed<UpdateItemVisibilityRequest[]>(() => {
    const originals = new Map(baseline.value.items.map((item) => [itemKeyOf(item), item]));
    const changes: UpdateItemVisibilityRequest[] = [];

    for (const item of state.value.items) {
      const original = originals.get(itemKeyOf(item));
      const differs = !original || VISIBILITY_FIELDS.some((field) => original[field] !== item[field]);
      if (differs) {
        changes.push({
          itemType: item.itemType,
          itemUuid: item.itemUuid,
          website: item.website,
          brief: item.brief,
          full: item.full,
        });
      }
    }
    return changes;
  });

  const isDirty = computed(() => changedSections.value.length > 0 || changedItems.value.length > 0);

  const setSections = (format: PresentationFormat, sections: PresentationSection[]) => {
    state.value.formats[format].sections = sections.map((section) => ({ ...section }));
  };

  const setItems = (nextItems: PresentationItemVisibility[]) => {
    state.value.items = nextItems.map((item) => ({ ...item }));
  };

  /**
   * Persist the deltas only. When both kinds changed, the items call (the
   * last one) returns the fully refreshed DTO — every save returns the full
   * config by contract. A partial failure re-reads GET so the UI can never
   * keep displaying optimistic values as if they were saved.
   */
  const save = async (): Promise<boolean> => {
    if (isSaving.value) return false;
    const sectionChanges = changedSections.value;
    const itemChanges = changedItems.value;
    if (sectionChanges.length === 0 && itemChanges.length === 0) return true;

    isSaving.value = true;
    error.value = null;
    try {
      let refreshed: PresentationConfigDto | undefined;
      if (sectionChanges.length > 0) refreshed = await saveSections(sectionChanges);
      if (itemChanges.length > 0) refreshed = await saveItems(itemChanges);
      if (refreshed) applyConfig(refreshed);
      else await refreshAuthoritative();
      return true;
    } catch (err: unknown) {
      error.value = err instanceof Error ? err : new Error('Failed to save presentation settings.');
      try {
        await refreshAuthoritative();
      } catch {
        // Keep the original save error; the next explicit load can retry.
      }
      return false;
    } finally {
      isSaving.value = false;
    }
  };

  /** Discard unsaved edits and return to the last authoritative snapshot. */
  const reset = () => {
    state.value = clone(baseline.value);
    error.value = null;
  };

  return {
    formats,
    items,
    isLoading,
    isSaving,
    error,
    isDirty,
    changedSections,
    changedItems,
    load,
    save,
    reset,
    setSections,
    setItems,
  };
}
