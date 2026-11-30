import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';

/**
 * Phase 1 preview pins (D6): Website is a real public SSR iframe with a
 * PREVIEW banner; Brief/Full are inline PDFs rendered from the Blob returned
 * by the real preview endpoint (via a revoked object URL). Unsaved draft
 * config is POSTed to the backend so the PDF reflects the draft state.
 */
vi.mock('@/services/api/presentation.api', () => ({
  presentationApi: {
    getConfig: vi.fn(),
    saveSections: vi.fn(),
    saveItems: vi.fn(),
    preview: vi.fn(),
  },
}));

import { presentationApi } from '@/services/api/presentation.api';
import PreviewDialog from './PreviewDialog.vue';

const mockedPreview = vi.mocked(presentationApi.preview);

const pdfBlob = () => new Blob(
  ['%PDF-1.4\n1 0 obj\n/Type /Page\n2 0 obj\n/Type /Page\n%%EOF'],
  { type: 'application/pdf' },
);

beforeEach(() => {
  vi.clearAllMocks();
  mockedPreview.mockResolvedValue(pdfBlob());
  Object.defineProperty(URL, 'createObjectURL', {
    configurable: true,
    value: vi.fn(() => 'blob:preview-url'),
  });
  Object.defineProperty(URL, 'revokeObjectURL', {
    configurable: true,
    value: vi.fn(),
  });
});

afterEach(() => {
  vi.restoreAllMocks();
});

const mountDialog = async (props: Record<string, unknown> = {}) => {
  const wrapper = mount(PreviewDialog, {
    props: { visible: true, format: 'BRIEF', slug: 'alice', ...props },
  });
  await flushPromises();
  return wrapper;
};

const tab = (wrapper: ReturnType<typeof mount>, label: string) =>
  wrapper.findAll('button[role="tab"]').find((button) => button.text() === label);

describe('PreviewDialog.vue (Phase 1)', () => {
  it('renders the Brief PDF from a blob URL and shows a page count', async () => {
    const wrapper = await mountDialog();
    expect(mockedPreview).toHaveBeenCalledWith('BRIEF', null);
    expect(URL.createObjectURL).toHaveBeenCalledWith(expect.any(Blob));
    expect(wrapper.find('iframe.pdf-frame').attributes('src')).toBe('blob:preview-url');
    expect(wrapper.text()).toContain('Showing the saved configuration');
    await vi.waitFor(() => expect(wrapper.text()).toContain('2 pages'));
  });

  it('POSTs the unsaved draft config to the PDF preview endpoint', async () => {
    const draftConfig = {
      formats: { BRIEF: { sections: [], mode: 'BRIEF', pdfTemplate: null } },
      items: [],
    };
    const wrapper = await mountDialog({ draft: true, draftConfig });
    expect(mockedPreview).toHaveBeenCalledWith('BRIEF', draftConfig);
    expect(wrapper.text()).toContain('Showing your DRAFT configuration');
  });

  it('switches to the real public SSR website iframe with a PREVIEW banner', async () => {
    const wrapper = await mountDialog({ draft: true });
    await tab(wrapper, 'Website')!.trigger('click');
    await flushPromises();

    const iframe = wrapper.find('iframe.website-frame');
    expect(iframe.attributes('src')).toContain('/alice');
    expect(iframe.attributes('src')).not.toContain('/manage/');
    expect(wrapper.find('.preview-banner').text()).toContain('PREVIEW — public view');
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview-url');
  });

  it('fetches the Full PDF when the Full tab is selected', async () => {
    const wrapper = await mountDialog();
    await tab(wrapper, 'Full CV')!.trigger('click');
    await flushPromises();
    expect(mockedPreview).toHaveBeenCalledWith('FULL', null);
    expect(wrapper.find('iframe.pdf-frame').attributes('src')).toBe('blob:preview-url');
  });

  it('shows an error instead of a broken iframe when preview generation fails', async () => {
    mockedPreview.mockRejectedValueOnce(new Error('PDF pipeline unavailable'));
    const wrapper = await mountDialog();
    expect(wrapper.find('[role="alert"]').text()).toContain('PDF pipeline unavailable');
    expect(wrapper.find('iframe.pdf-frame').exists()).toBe(false);
  });

  it('revokes the blob URL and emits close', async () => {
    const wrapper = await mountDialog();
    await wrapper.find('button.btn-close').trigger('click');
    expect(wrapper.emitted('close')).toBeTruthy();
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview-url');
  });
});
