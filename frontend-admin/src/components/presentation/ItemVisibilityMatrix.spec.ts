import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import ItemVisibilityMatrix from './ItemVisibilityMatrix.vue';
import {
  VISIBILITY_OPTIONS,
  type PresentationItemVisibility,
} from '@/services/api/presentation.types';

/**
 * Phase 1 tri-state pins (D1/D2): every item has an independent select for
 * Website, Brief and Full, each with exactly INCLUDE / EXCLUDE / INHERIT.
 * Changing one cell never touches another cell or another item.
 */
const items = (): PresentationItemVisibility[] => [
  {
    itemType: 'EXPERIENCE', itemUuid: 'uuid-1', label: 'Developer',
    website: 'INHERIT', brief: 'INHERIT', full: 'INHERIT',
  },
  {
    itemType: 'PROJECT', itemUuid: 'uuid-2', label: 'App',
    website: 'EXCLUDE', brief: 'INCLUDE', full: 'INHERIT',
  },
];

const mountMatrix = (format: 'WEBSITE' | 'BRIEF' | 'FULL' = 'BRIEF') =>
  mount(ItemVisibilityMatrix, { props: { items: items(), format } });

const emittedItems = (wrapper: ReturnType<typeof mountMatrix>): PresentationItemVisibility[] =>
  wrapper.emitted('update:items')?.at(-1)?.[0] as PresentationItemVisibility[];

describe('ItemVisibilityMatrix.vue (Phase 1)', () => {
  it('renders three independent tri-state selects per item', () => {
    const wrapper = mountMatrix();
    const selects = wrapper.findAll('select.visibility-select');
    expect(selects).toHaveLength(6);
    for (const select of selects) {
      expect(select.findAll('option').map((option) => option.attributes('value')))
        .toEqual([...VISIBILITY_OPTIONS]);
    }
  });

  it('changes only the selected format of the selected item', async () => {
    const wrapper = mountMatrix();
    await wrapper.find('[data-item-uuid="uuid-1"] select[data-format="brief"]')
      .setValue('EXCLUDE');

    const next = emittedItems(wrapper);
    expect(next[0]).toEqual({
      ...items()[0], brief: 'EXCLUDE',
    });
    expect(next[1]).toEqual(items()[1]);
    expect(next[0].website).toBe('INHERIT');
    expect(next[0].full).toBe('INHERIT');
  });

  it('can return a cell to INHERIT (the back-compatible default)', async () => {
    const wrapper = mountMatrix();
    await wrapper.find('[data-item-uuid="uuid-2"] select[data-format="brief"]')
      .setValue('INHERIT');
    expect(emittedItems(wrapper)[1].brief).toBe('INHERIT');
  });

  it('emits a website change independently of the document formats', async () => {
    const wrapper = mountMatrix();
    await wrapper.find('[data-item-uuid="uuid-1"] select[data-format="website"]')
      .setValue('INCLUDE');
    const next = emittedItems(wrapper);
    expect(next[0].website).toBe('INCLUDE');
    expect(next[0].brief).toBe('INHERIT');
  });

  it('shows a friendly type label when the backend supplies no display metadata', () => {
    const wrapper = mount(ItemVisibilityMatrix, {
      props: {
        format: 'FULL',
        items: [{
          itemType: 'EXPERIENCE', itemUuid: 'abcdef12-3456-7890',
          website: 'INHERIT', brief: 'INHERIT', full: 'INHERIT',
        }],
      },
    });
    expect(wrapper.text()).toContain('Experience entry (abcdef12)');
    expect(wrapper.text()).not.toContain('abcdef12-3456');
  });

  // §27o: items are grouped by category (Experience, Projects, Skills…)
  // with a heading row per group, regardless of input order.
  it('groups items by category with heading rows', () => {
    const wrapper = mount(ItemVisibilityMatrix, {
      props: {
        format: 'BRIEF',
        items: [
          { itemType: 'PROJECT', itemUuid: 'uuid-p1', label: 'Proj One', website: 'INHERIT', brief: 'INHERIT', full: 'INHERIT' },
          { itemType: 'EXPERIENCE', itemUuid: 'uuid-e1', label: 'Role One', website: 'INHERIT', brief: 'INHERIT', full: 'INHERIT' },
          { itemType: 'PROJECT', itemUuid: 'uuid-p2', label: 'Proj Two', website: 'INHERIT', brief: 'INHERIT', full: 'INHERIT' },
          { itemType: 'QUALIFICATION', itemUuid: 'uuid-q1', label: 'Degree', website: 'INHERIT', brief: 'INHERIT', full: 'INHERIT' },
        ],
      },
    });

    const groups = wrapper.findAll('.item-group-row');
    expect(groups).toHaveLength(3);
    expect(groups.map((g) => g.attributes('data-category'))).toEqual(['EXPERIENCE', 'PROJECT', 'QUALIFICATION']);
    expect(groups[0].text()).toContain('Experience entry');
    expect(groups[1].text()).toContain('(2)');

    // Rows still render under their group in input-relative order.
    const rows = wrapper.findAll('tr[data-item-uuid]');
    expect(rows.map((r) => r.attributes('data-item-uuid')))
      .toEqual(['uuid-e1', 'uuid-p1', 'uuid-p2', 'uuid-q1']);
    expect(wrapper.findAll('select.visibility-select')).toHaveLength(12);
  });

  it('emphasises the column of the active format tab', () => {
    const wrapper = mountMatrix('FULL');
    const activeCells = wrapper.findAll('td.table-active');
    expect(activeCells).toHaveLength(2);
    expect(activeCells.every((cell) => cell.find('select[data-format="full"]').exists())).toBe(true);
  });
});
