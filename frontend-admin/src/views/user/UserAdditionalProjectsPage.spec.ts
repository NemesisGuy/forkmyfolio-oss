import { describe, it, expect, vi, beforeEach } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import UserAdditionalProjectsPage from './UserAdditionalProjectsPage.vue';
import type { AdditionalProject } from '@/services/api/additionalProjects.api';

/**
 * K2 — Additional Projects management page: renders the owner-scoped list,
 * submits the full form payload on create, and toggles visibility with an
 * optimistic update (reverting on failure), mirroring UserProjectsPage.
 */

vi.mock('@/services/api/additionalProjects.api', () => ({
  additionalProjectsApi: {
    getAll: vi.fn(),
    create: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
    delete: vi.fn(),
  },
}));

vi.mock('@/stores/publicPortfolioStore.js', () => ({
  usePublicPortfolioStore: () => ({
    fetchPortfolio: vi.fn().mockResolvedValue(undefined),
    clearPortfolio: vi.fn(),
  }),
}));

vi.mock('@/services/authService.js', () => ({
  authService: {
    user: { value: { slug: 'mike', firstName: 'Mike', roles: ['USER'] } },
  },
}));

import { additionalProjectsApi } from '@/services/api/additionalProjects.api';

const SAMPLE: AdditionalProject[] = [
  {
    uuid: 'uuid-1',
    name: 'Side Project',
    summary: 'A compact extra',
    techStack: 'Vue, TypeScript',
    liveUrl: 'https://example.com/live',
    repoUrl: 'https://github.com/example/side',
    blogPostUrl: 'https://blog.example.com/side-project',
    displayOrder: 1,
    visible: true,
  },
  {
    uuid: 'uuid-2',
    name: 'Hidden Gem',
    summary: undefined,
    techStack: undefined,
    liveUrl: undefined,
    repoUrl: undefined,
    displayOrder: 2,
    visible: false,
  },
];

const mountPage = async () => {
  const wrapper = mount(UserAdditionalProjectsPage, {
    global: { stubs: ['LoadingModal', 'ErrorModal', 'SuccessModal', 'ConfirmModal'] },
  });
  await flushPromises();
  return wrapper;
};

describe('UserAdditionalProjectsPage.vue (K2)', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(additionalProjectsApi.getAll).mockResolvedValue(SAMPLE as never);
    vi.mocked(additionalProjectsApi.create).mockResolvedValue({} as never);
    vi.mocked(additionalProjectsApi.update).mockResolvedValue({} as never);
    vi.mocked(additionalProjectsApi.remove).mockResolvedValue(undefined as never);
  });

  it('renders the fetched additional projects with tech stack, links and order', async () => {
    const wrapper = await mountPage();

    expect(wrapper.text()).toContain('Side Project');
    expect(wrapper.text()).toContain('A compact extra');
    expect(wrapper.text()).toContain('Vue, TypeScript');
    expect(wrapper.text()).toContain('Order 1');
    expect(wrapper.text()).toContain('Hidden Gem');

    const links = wrapper.findAll('a');
    expect(links.some((a) => a.attributes('href') === 'https://example.com/live')).toBe(true);
    expect(links.some((a) => a.attributes('href') === 'https://github.com/example/side')).toBe(true);

    wrapper.unmount();
  });

  it('submits the full form payload when creating a new additional project', async () => {
    const wrapper = await mountPage();

    await wrapper.find('#additional-project-name').setValue('New Extra');
    await wrapper.find('#additional-project-summary').setValue('Fresh and compact');
    await wrapper.find('#additional-project-tech-stack').setValue('Nuxt, Tailwind');
    await wrapper.find('#additional-project-live-url').setValue('https://example.com/new');
    await wrapper.find('#additional-project-repo-url').setValue('https://github.com/example/new');
    await wrapper.find('#additional-project-blog-url').setValue('https://blog.example.com/new');
    await wrapper.find('#additional-project-arch-EVENT_DRIVEN').setValue(true);
    await wrapper.find('#additional-project-display-order').setValue('5');
    // Visible switch defaults on for a new entry.
    expect((wrapper.find('#additional-project-visible').element as HTMLInputElement).checked).toBe(true);

    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(additionalProjectsApi.create).toHaveBeenCalledTimes(1);
    expect(additionalProjectsApi.create).toHaveBeenCalledWith({
      name: 'New Extra',
      summary: 'Fresh and compact',
      techStack: 'Nuxt, Tailwind',
      liveUrl: 'https://example.com/new',
      repoUrl: 'https://github.com/example/new',
      blogPostUrl: 'https://blog.example.com/new',
      architectureStyles: ['EVENT_DRIVEN'],
      displayOrder: 5,
      visible: true,
    });
    expect(additionalProjectsApi.update).not.toHaveBeenCalled();

    wrapper.unmount();
  });

  it('submits an update (not a create) when editing an existing entry', async () => {
    const wrapper = await mountPage();

    // Edit button for the first row, then change the name and save.
    await wrapper.findAll('button[title="Edit Additional Project"]')[0].trigger('click');
    await wrapper.find('#additional-project-name').setValue('Side Project Renamed');
    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(additionalProjectsApi.update).toHaveBeenCalledWith(
      'uuid-1',
      expect.objectContaining({ name: 'Side Project Renamed', visible: true }),
    );
    expect(additionalProjectsApi.create).not.toHaveBeenCalled();

    wrapper.unmount();
  });

  it('toggles visibility via update with the flipped value', async () => {
    const wrapper = await mountPage();

    const toggle = wrapper.find('input[id="visible-uuid-1"]');
    expect((toggle.element as HTMLInputElement).checked).toBe(true);
    await toggle.setValue(false);
    await flushPromises();

    expect(additionalProjectsApi.update).toHaveBeenCalledWith(
      'uuid-1',
      expect.objectContaining({ name: 'Side Project', visible: false }),
    );

    wrapper.unmount();
  });

  it('reverts visibility on a failed update', async () => {
    vi.mocked(additionalProjectsApi.update).mockRejectedValueOnce(new Error('500 boom'));
    const wrapper = await mountPage();

    await wrapper.find('input[id="visible-uuid-1"]').setValue(false);
    await flushPromises();

    expect((wrapper.find('input[id="visible-uuid-1"]').element as HTMLInputElement).checked).toBe(true);
    expect(wrapper.findComponent({ name: 'ErrorModal' }).props('visible')).toBe(true);

    wrapper.unmount();
  });
});
