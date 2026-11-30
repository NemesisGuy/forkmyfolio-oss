import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import PresentationFormatPanel from './PresentationFormatPanel.vue';
import SectionOrderEditor from './SectionOrderEditor.vue';
import ItemVisibilityMatrix from './ItemVisibilityMatrix.vue';
import { SECTION_KEYS, type PresentationItemVisibility, type PresentationSection } from '@/services/api/presentation.types';

/**
 * Phase 1 format-panel pins: each tab uses the same reusable panel, forwards
 * the child editors' changed-only payloads unchanged, and renders the
 * format-specific copy/metadata.
 */
const sections = (): PresentationSection[] =>
  SECTION_KEYS.map((sectionKey, index) => ({ sectionKey, included: true, sortOrder: index + 1 }));

const items = (): PresentationItemVisibility[] => [{
  itemType: 'EXPERIENCE', itemUuid: 'uuid-1', label: 'Developer',
  website: 'INHERIT', brief: 'EXCLUDE', full: 'INCLUDE',
}];

const mountPanel = (format: 'WEBSITE' | 'BRIEF' | 'FULL' = 'BRIEF') =>
  mount(PresentationFormatPanel, {
    props: { format, sections: sections(), items: items(), mode: 'BRIEF', pdfTemplate: 'Modern' },
  });

describe('PresentationFormatPanel.vue (Phase 1)', () => {
  it('renders the section editor and tri-state matrix for the active format', () => {
    const wrapper = mountPanel('BRIEF');
    expect(wrapper.findComponent(SectionOrderEditor).exists()).toBe(true);
    expect(wrapper.findComponent(ItemVisibilityMatrix).props('format')).toBe('BRIEF');
    expect(wrapper.text()).toContain('Brief CV');
    expect(wrapper.text()).toContain('Modern');
  });

  it('forwards section edits unchanged', async () => {
    const wrapper = mountPanel();
    const next = sections().map((s) => ({ ...s, included: s.sectionKey !== 'contact' }));
    wrapper.findComponent(SectionOrderEditor).vm.$emit('update:sections', next);
    await wrapper.vm.$nextTick();
    expect(wrapper.emitted('update:sections')?.[0]?.[0]).toEqual(next);
  });

  it('forwards item visibility edits unchanged', async () => {
    const wrapper = mountPanel();
    const next = [{ ...items()[0], brief: 'INHERIT' as const }];
    wrapper.findComponent(ItemVisibilityMatrix).vm.$emit('update:items', next);
    await wrapper.vm.$nextTick();
    expect(wrapper.emitted('update:items')?.[0]?.[0]).toEqual(next);
  });

  it('does not leak another format into the panel copy', () => {
    const website = mountPanel('WEBSITE');
    expect(website.text()).toContain('Online Portfolio');
    expect(website.text()).not.toContain('Brief CV. Include only');
  });
});
