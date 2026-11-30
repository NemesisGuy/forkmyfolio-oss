import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createMemoryHistory, createRouter } from 'vue-router';
import UserPresentationPage from './UserPresentationPage.vue';
import { SECTION_KEYS, type PresentationConfigDto } from '@/services/api/presentation.types';

/**
 * Phase 1 page pins: three tabs share one configuration (unsaved edits
 * survive tab switches), the unsaved banner gates Save, and Preview receives
 * the active format plus the draft flag.
 */
vi.mock('@/services/api/presentation.api', () => ({
  getConfig: vi.fn(),
  saveSections: vi.fn(),
  saveItems: vi.fn(),
  preview: vi.fn(),
}));

vi.mock('@/services/authService', () => ({
  authService: { user: { value: null } },
}));

import { getConfig, saveItems, saveSections } from '@/services/api/presentation.api';

const mockedGet = vi.mocked(getConfig);
const mockedSaveSections = vi.mocked(saveSections);
const mockedSaveItems = vi.mocked(saveItems);

const config = (): PresentationConfigDto => {
  const formats = {} as PresentationConfigDto['formats'];
  for (const format of ['WEBSITE', 'BRIEF', 'FULL']) {
    formats[format] = {
      sections: SECTION_KEYS.map((sectionKey, index) => ({ sectionKey, included: true, sortOrder: index + 1 })),
      mode: format === 'FULL' ? 'FULL' : 'BRIEF',
      pdfTemplate: null,
    };
  }
  return {
    formats,
    items: [{
      itemType: 'EXPERIENCE', itemUuid: 'uuid-1', label: 'Developer',
      website: 'INHERIT', brief: 'INHERIT', full: 'INHERIT',
    }],
  };
};

beforeEach(() => {
  vi.clearAllMocks();
  mockedGet.mockResolvedValue(config());
  mockedSaveSections.mockResolvedValue(config());
  mockedSaveItems.mockImplementation(async (changes) => {
    const next = config();
    next.items[0].brief = changes[0]?.brief ?? 'INHERIT';
    return next;
  });
});

const mountPage = async () => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{
      path: '/:slug/manage/presentation',
      name: 'my-presentation',
      component: { render: () => null },
      children: [
        { path: 'website', name: 'presentation-website', component: { render: () => null } },
        { path: 'brief', name: 'presentation-brief', component: { render: () => null } },
        { path: 'full', name: 'presentation-full', component: { render: () => null } },
      ],
    }],
  });
  await router.push('/alice/manage/presentation/website');
  await router.isReady();

  const wrapper = mount(UserPresentationPage, {
    props: { slug: 'alice' },
    global: {
      plugins: [router],
      stubs: {
        LoadingModal: true,
        SuccessModal: true,
        ErrorModal: true,
        PreviewDialog: true,
      },
    },
  });
  await flushPromises();
  return wrapper;
};

const tabButton = (wrapper: ReturnType<typeof mount>, label: string) =>
  wrapper.findAll('button[role="tab"]').find((button) => button.text() === label)!;

const briefSelect = (wrapper: ReturnType<typeof mount>) =>
  wrapper.find('.presentation-format-panel[data-format="BRIEF"] [data-item-uuid="uuid-1"] select[data-format="brief"]');

describe('UserPresentationPage.vue (Phase 1)', () => {
  it('loads the config into three tabs with a disabled Save button', async () => {
    const wrapper = await mountPage();
    expect(mockedGet).toHaveBeenCalledTimes(1);
    expect(wrapper.findAll('button[role="tab"]').map((b) => b.text()))
      .toEqual(['Online Portfolio', 'Brief CV', 'Full CV']);
    expect(wrapper.find('[data-testid="unsaved-banner"]').exists()).toBe(false);
    expect(wrapper.findAll('button').find((b) => b.text() === 'Save')?.attributes('disabled'))
      .toBeDefined();
  });

  it('shows the unsaved banner and passes the draft flag to Preview', async () => {
    const wrapper = await mountPage();
    await briefSelect(wrapper).setValue('EXCLUDE');
    expect(wrapper.find('[data-testid="unsaved-banner"]').exists()).toBe(true);
    expect(wrapper.find('preview-dialog-stub').attributes('draft')).toBe('true');

    await wrapper.findAll('button').find((b) => b.text() === 'Preview')!.trigger('click');
    expect(wrapper.find('preview-dialog-stub').attributes('visible')).toBe('true');
    expect(wrapper.find('preview-dialog-stub').attributes('slug')).toBe('alice');
  });

  it('preserves unsaved edits when switching tabs', async () => {
    const wrapper = await mountPage();
    await briefSelect(wrapper).setValue('EXCLUDE');

    await tabButton(wrapper, 'Full CV').trigger('click');
    await flushPromises();
    expect(wrapper.find('.presentation-format-panel[data-format="FULL"]').isVisible()).toBe(true);
    await tabButton(wrapper, 'Brief CV').trigger('click');
    await flushPromises();

    expect((briefSelect(wrapper).element as HTMLSelectElement).value).toBe('EXCLUDE');
    expect(wrapper.find('[data-testid="unsaved-banner"]').exists()).toBe(true);
  });

  it('saves only the changed item and re-syncs from the authoritative response', async () => {
    const wrapper = await mountPage();
    await briefSelect(wrapper).setValue('EXCLUDE');
    await wrapper.findAll('button').find((b) => b.text() === 'Save')!.trigger('click');
    await flushPromises();

    expect(mockedSaveSections).not.toHaveBeenCalled();
    expect(mockedSaveItems).toHaveBeenCalledWith([{
      itemType: 'EXPERIENCE', itemUuid: 'uuid-1',
      website: 'INHERIT', brief: 'EXCLUDE', full: 'INHERIT',
    }]);
    expect(wrapper.find('[data-testid="unsaved-banner"]').exists()).toBe(false);
    expect(wrapper.find('success-modal-stub').exists()).toBe(true);
  });
});
