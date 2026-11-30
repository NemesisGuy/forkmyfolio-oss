import { beforeEach, describe, expect, it, vi } from 'vitest';

/**
 * Phase 1 changed-only + authoritative-refresh contract (mirrors
 * `UserExportSettings.vue` and audit §D.6).
 *
 * - only rows whose value differs from the last server snapshot are sent;
 * - toggling back to the original value produces NO call;
 * - a refreshed DTO from the backend replaces local state and clears dirty;
 * - a partial failure re-reads GET so optimistic values never stick.
 */
vi.mock('@/services/api/presentation.api', () => ({
  getConfig: vi.fn(),
  saveSections: vi.fn(),
  saveItems: vi.fn(),
  preview: vi.fn(),
}));

import { getConfig, saveItems, saveSections } from '@/services/api/presentation.api';
import {
  normalizePresentationConfig,
  usePresentationConfig,
} from './usePresentationConfig';
import { SECTION_KEYS, type ItemVisibilityValue, type PresentationConfigDto } from '@/services/api/presentation.types';

const mockedGet = vi.mocked(getConfig);
const mockedSaveSections = vi.mocked(saveSections);
const mockedSaveItems = vi.mocked(saveItems);

const makeConfig = (options: {
  briefProjectsIncluded?: boolean;
  itemBrief?: ItemVisibilityValue;
} = {}): PresentationConfigDto => {
  const formats = {} as PresentationConfigDto['formats'];
  for (const format of ['WEBSITE', 'BRIEF', 'FULL']) {
    formats[format] = {
      sections: SECTION_KEYS.map((sectionKey, index) => ({
        sectionKey,
        included: format === 'BRIEF' && sectionKey === 'projects'
          ? (options.briefProjectsIncluded ?? true)
          : true,
        sortOrder: index + 1,
      })),
      mode: format === 'FULL' ? 'FULL' : 'BRIEF',
      pdfTemplate: null,
    };
  }
  return {
    formats,
    items: [{
      itemType: 'EXPERIENCE',
      itemUuid: 'uuid-1',
      label: 'Developer',
      website: 'INHERIT',
      brief: options.itemBrief ?? 'INHERIT',
      full: 'INHERIT',
    }],
  };
};

/** Fake server state so successive PUT responses stay internally consistent. */
let serverProjectsIncluded = true;
let serverItemBrief: ItemVisibilityValue = 'INHERIT';
const serverConfig = () => makeConfig({
  briefProjectsIncluded: serverProjectsIncluded,
  itemBrief: serverItemBrief,
});

beforeEach(() => {
  vi.clearAllMocks();
  serverProjectsIncluded = true;
  serverItemBrief = 'INHERIT';
  mockedGet.mockImplementation(async () => serverConfig());
  mockedSaveSections.mockImplementation(async (changes) => {
    if (changes[0]) serverProjectsIncluded = changes[0].included;
    return serverConfig();
  });
  mockedSaveItems.mockImplementation(async (changes) => {
    if (changes[0]) serverItemBrief = changes[0].brief;
    return serverConfig();
  });
});

describe('usePresentationConfig.ts (Phase 1)', () => {
  it('loads the server config and starts clean', async () => {
    const store = usePresentationConfig();
    await store.load();

    expect(mockedGet).toHaveBeenCalledTimes(1);
    expect(store.isDirty.value).toBe(false);
    expect(store.changedSections.value).toEqual([]);
    expect(store.changedItems.value).toEqual([]);
    expect(store.formats.value.BRIEF.sections.map((s) => s.sectionKey)).toEqual([...SECTION_KEYS]);
    expect(store.items.value[0].brief).toBe('INHERIT');
  });

  it('sends ONLY the changed section and changed item, then re-syncs from the response', async () => {
    const store = usePresentationConfig();
    await store.load();

    const brief = store.formats.value.BRIEF.sections;
    store.setSections('BRIEF', brief.map((s) =>
      s.sectionKey === 'projects' ? { ...s, included: false } : s));
    store.setItems([{ ...store.items.value[0], brief: 'EXCLUDE' }]);

    expect(store.isDirty.value).toBe(true);
    expect(store.changedSections.value).toEqual([
      { format: 'BRIEF', sectionKey: 'projects', included: false, sortOrder: 3 },
    ]);
    expect(store.changedItems.value).toEqual([{
      itemType: 'EXPERIENCE', itemUuid: 'uuid-1',
      website: 'INHERIT', brief: 'EXCLUDE', full: 'INHERIT',
    }]);

    const saved = await store.save();
    expect(saved).toBe(true);
    expect(mockedSaveSections).toHaveBeenCalledTimes(1);
    expect(mockedSaveItems).toHaveBeenCalledTimes(1);
    expect(mockedSaveSections).toHaveBeenCalledWith([
      { format: 'BRIEF', sectionKey: 'projects', included: false, sortOrder: 3 },
    ]);
    expect(mockedSaveItems).toHaveBeenCalledWith([{
      itemType: 'EXPERIENCE', itemUuid: 'uuid-1',
      website: 'INHERIT', brief: 'EXCLUDE', full: 'INHERIT',
    }]);
    expect(store.isDirty.value).toBe(false);
    expect(store.items.value[0].brief).toBe('EXCLUDE');
    expect(store.formats.value.BRIEF.sections[2].included).toBe(false);
  });

  it('makes no save call when an edit is toggled back to the original value', async () => {
    const store = usePresentationConfig();
    await store.load();

    const original = store.formats.value.FULL.sections;
    store.setSections('FULL', original.map((s) =>
      s.sectionKey === 'skills' ? { ...s, included: false } : s));
    expect(store.isDirty.value).toBe(true);
    store.setSections('FULL', original);

    expect(store.isDirty.value).toBe(false);
    expect(await store.save()).toBe(true);
    expect(mockedSaveSections).not.toHaveBeenCalled();
    expect(mockedSaveItems).not.toHaveBeenCalled();
  });

  it('treats the PUT response as authoritative even when the server differs', async () => {
    mockedSaveSections.mockResolvedValueOnce(makeConfig({ briefProjectsIncluded: true }));
    const store = usePresentationConfig();
    await store.load();

    store.setSections('BRIEF', store.formats.value.BRIEF.sections.map((s) =>
      s.sectionKey === 'projects' ? { ...s, included: false } : s));
    expect(await store.save()).toBe(true);

    expect(store.formats.value.BRIEF.sections[2].included).toBe(true);
    expect(store.isDirty.value).toBe(false);
    // The refreshed baseline must be used for the NEXT diff too.
    expect(store.changedSections.value).toEqual([]);
  });

  it('re-reads GET after a partial failure and reports the error', async () => {
    mockedSaveItems.mockRejectedValueOnce(new Error('items rejected'));
    const store = usePresentationConfig();
    await store.load();

    store.setItems([{ ...store.items.value[0], brief: 'EXCLUDE' }]);
    expect(await store.save()).toBe(false);
    expect(store.error.value?.message).toBe('items rejected');
    // Initial load + authoritative re-read after the failed items PUT.
    expect(mockedGet).toHaveBeenCalledTimes(2);
    expect(store.items.value[0].brief).toBe('INHERIT');
    expect(store.isDirty.value).toBe(false);
  });

  it('reset() discards unsaved edits without contacting the API', async () => {
    const store = usePresentationConfig();
    await store.load();
    store.setItems([{ ...store.items.value[0], full: 'EXCLUDE' }]);
    expect(store.isDirty.value).toBe(true);

    store.reset();
    expect(store.isDirty.value).toBe(false);
    expect(store.items.value[0].full).toBe('INHERIT');
    expect(mockedSaveItems).not.toHaveBeenCalled();
  });

  it('normalises missing fields to fail-open defaults', () => {
    const normalized = normalizePresentationConfig({
      formats: { WEBSITE: { sections: [{ sectionKey: 'summary', included: true, sortOrder: 7 }] } },
      items: [{ itemType: 'SKILL', itemUuid: 'uuid-2', website: undefined, brief: 'BOGUS', full: 'EXCLUDE' }],
    } as unknown as PresentationConfigDto);
    expect(normalized.formats.WEBSITE.sections).toHaveLength(1);
    expect(normalized.formats.BRIEF.sections).toHaveLength(7);
    expect(normalized.items[0].website).toBe('INHERIT');
    expect(normalized.items[0].brief).toBe('INHERIT');
    expect(normalized.items[0].full).toBe('EXCLUDE');
  });
});
