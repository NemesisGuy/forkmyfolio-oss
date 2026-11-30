import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import SectionOrderEditor from './SectionOrderEditor.vue';
import { SECTION_KEYS, type PresentationSection } from '@/services/api/presentation.types';

/**
 * Phase 1 section editor pins (spec §4.2): all seven canonical sections are
 * present, up/down and drag reordering re-number `sortOrder` 1..n, and the
 * inclusion switch emits a changed-only row without disturbing order.
 */
const sections = (): PresentationSection[] =>
  SECTION_KEYS.map((sectionKey, index) => ({ sectionKey, included: true, sortOrder: index + 1 }));

const mountEditor = (list = sections()) => mount(SectionOrderEditor, { props: { sections: list } });

const emittedSections = (wrapper: ReturnType<typeof mountEditor>): PresentationSection[] =>
  wrapper.emitted('update:sections')?.at(-1)?.[0] as PresentationSection[];

describe('SectionOrderEditor.vue (Phase 1)', () => {
  it('renders the seven canonical sections in sortOrder', () => {
    const wrapper = mountEditor();
    expect(wrapper.findAll('.section-row')).toHaveLength(7);
    expect(wrapper.findAll('[data-section-key]').map((row) => row.attributes('data-section-key')))
      .toEqual([...SECTION_KEYS]);
  });

  it('moves a section down and renumbers every sortOrder', async () => {
    const wrapper = mountEditor();
    await wrapper.find('button[aria-label="Move Summary / About down"]').trigger('click');

    const next = emittedSections(wrapper);
    expect(next.map((s) => s.sectionKey)).toEqual([
      'experience', 'summary', 'projects', 'skills', 'qualifications', 'testimonials', 'contact',
    ]);
    expect(next.map((s) => s.sortOrder)).toEqual([1, 2, 3, 4, 5, 6, 7]);
    expect(next[1].included).toBe(true);
  });

  it('disables the up button on the first row and the down button on the last row', () => {
    const wrapper = mountEditor();
    expect(wrapper.find('[data-section-key="summary"] button:first-child').attributes('disabled'))
      .toBeDefined();
    expect(wrapper.find('[data-section-key="contact"] button:last-child').attributes('disabled'))
      .toBeDefined();
  });

  it('supports drag-and-drop reordering', async () => {
    const wrapper = mountEditor();
    await wrapper.find('[data-section-key="summary"]')
      .trigger('dragstart', { dataTransfer: { effectAllowed: 'none' } });
    await wrapper.find('[data-section-key="projects"]').trigger('drop');

    const next = emittedSections(wrapper);
    expect(next.map((s) => s.sectionKey).slice(0, 3))
      .toEqual(['experience', 'projects', 'summary']);
    expect(next.map((s) => s.sortOrder)).toEqual([1, 2, 3, 4, 5, 6, 7]);
  });

  it('emits an updated inclusion flag without changing any other section', async () => {
    const wrapper = mountEditor();
    await wrapper.find('[data-section-key="skills"] input[type="checkbox"]').setValue(false);

    const next = emittedSections(wrapper);
    expect(next.find((s) => s.sectionKey === 'skills')?.included).toBe(false);
    expect(next.filter((s) => s.included)).toHaveLength(6);
    expect(next.map((s) => s.sectionKey)).toEqual([...SECTION_KEYS]);
  });
});
