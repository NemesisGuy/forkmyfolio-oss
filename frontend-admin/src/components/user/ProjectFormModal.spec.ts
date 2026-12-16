import { describe, it, expect, vi, beforeEach } from 'vitest';
import { mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import ProjectFormModal from './ProjectFormModal.vue';
import type { Project } from '@/types';

/**
 * Phase 7.4 §6 — key-features editor regression tests (add / edit / remove /
 * reorder / blank-dropping / 12-limit) for the project form modal.
 * The modal is the only management surface where the structured key-features
 * list is edited; the backend rejects blank items with 400, so the modal must
 * never emit them.
 */

vi.mock('bootstrap', () => ({
  Modal: class {
    show = vi.fn();
    hide = vi.fn();
  },
}));

const baseProject: Project = {
  uuid: 'proj-1',
  title: 'My Project',
  description: 'A project',
  skills: [{ skillId: 1, name: 'Vue', category: 'Frontend' } as never],
  keyFeatures: ['Fast', 'Reliable'],
  visible: true,
  displayOrder: 1,
};

type ModalWrapper = ReturnType<typeof mountModal>;

const mountModal = () => mount(ProjectFormModal, {
  props: {
    project: null,
    userSkills: ['Vue', 'Java'],
  },
});

const openForEdit = async (wrapper: ModalWrapper, project: Project | null) => {
  // The props.project watcher only fires on change, so mount with null first.
  await wrapper.setProps({ project });
};

const featureRows = (wrapper: ModalWrapper) =>
  wrapper.findAll('.d-flex.align-items-center.gap-1');

const featureInputs = (wrapper: ModalWrapper) =>
  featureRows(wrapper).map((row) => row.find('input').element as HTMLInputElement);

const inputValues = (wrapper: ModalWrapper) =>
  featureInputs(wrapper).map((input) => input.value);

const saveButton = (wrapper: ModalWrapper) =>
  wrapper.findAll('.modal-footer button').find((b) => b.text().includes('Save Changes'));

describe('ProjectFormModal key features (Phase 7.4 §6)', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('seeds the ordered key-features list and shows rows in order when editing', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, baseProject);
    expect(inputValues(wrapper)).toEqual(['Fast', 'Reliable']);
  });

  // §27f: blogPostUrl field exists and round-trips through the save payload.
  it('blogPostUrl input is populated on edit and saved in the payload', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, { ...baseProject, blogPostUrl: 'https://blog.example.com/writeup' });

    expect((wrapper.find('#projectBlogPostUrl').element as HTMLInputElement).value)
      .toBe('https://blog.example.com/writeup');

    await saveButton(wrapper)!.trigger('click');
    expect(wrapper.emitted('save')![0][0].blogPostUrl).toBe('https://blog.example.com/writeup');
  });

  // §27g follow-up: unset selects/dates must be OMITTED (undefined), never
  // "" — Jackson rejects "" for enum/date fields with 400 (owner staging).
  it('omits empty attribute fields from the save payload', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, baseProject);
    await saveButton(wrapper)!.trigger('click');

    const payload = wrapper.emitted('save')![0][0] as Record<string, unknown>;
    expect(payload.status).toBeUndefined();
    expect(payload.licenseType).toBeUndefined();
    expect(payload.ownershipType).toBeUndefined();
    expect(payload.startedAt).toBeUndefined();
    expect(payload.testCount).toBeUndefined();
    expect(payload.coveragePercent).toBeUndefined();
  });

  // §27h: architecture style checkboxes round-trip into the save payload.
  it('architecture style checkboxes are saved in the payload', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, baseProject);
    await wrapper.find('#project-arch-MICROSERVICES').setValue(true);
    await wrapper.find('#project-arch-KUBERNETES').setValue(true);
    await saveButton(wrapper)!.trigger('click');

    const payload = wrapper.emitted('save')![0][0] as Record<string, unknown>;
    expect(payload.architectureStyles).toEqual(expect.arrayContaining(['MICROSERVICES', 'KUBERNETES']));
  });

  // §27i: the API returns null for unset attribute fields and the edit
  // watcher copies nulls into formState. Save must not throw — previously
  // textOrUndefined(null) crashed with TypeError before emit, so no PUT
  // fired and every edit was silently lost (owner staging, v1.4.8.12).
  // Also pins architectureStyles population on open (reopen shows ticks).
  it('save with null attribute fields emits clean payload (no trim crash)', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, {
      ...baseProject,
      status: null, licenseType: null, ownershipType: null,
      licenseUrl: null, activeUsers: null, performanceNote: null,
      architectureNote: null, startedAt: null, endedAt: null,
      blogPostUrl: null, architectureStyles: ['MICROSERVICES'],
    } as unknown as Project);

    expect((wrapper.find('#project-arch-MICROSERVICES').element as HTMLInputElement).checked).toBe(true);

    await wrapper.find('#project-arch-KUBERNETES').setValue(true);
    await saveButton(wrapper)!.trigger('click');

    const payload = wrapper.emitted('save')![0][0] as Record<string, unknown>;
    expect(payload.status).toBeUndefined();
    expect(payload.licenseType).toBeUndefined();
    expect(payload.blogPostUrl).toBeUndefined();
    expect(payload.architectureStyles).toEqual(expect.arrayContaining(['MICROSERVICES', 'KUBERNETES']));
  });

  // §27l: the image URLs textarea populates from images[] (one per line)
  // and saves back as the ordered images payload + joined legacy shadow.
  it('image URLs textarea round-trips into ordered images payload', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, {
      ...baseProject,
      images: ['https://cdn.example.com/one.png', 'https://cdn.example.com/two.png'],
    });

    expect((wrapper.find('#projectImageUrl').element as HTMLTextAreaElement).value)
      .toBe('https://cdn.example.com/one.png\nhttps://cdn.example.com/two.png');

    await wrapper.find('#projectImageUrl').setValue(
      'https://cdn.example.com/one.png\nhttps://cdn.example.com/two.png, https://cdn.example.com/three.png');
    await saveButton(wrapper)!.trigger('click');

    const payload = wrapper.emitted('save')![0][0] as Record<string, unknown>;
    expect(payload.images).toEqual([
      'https://cdn.example.com/one.png',
      'https://cdn.example.com/two.png',
      'https://cdn.example.com/three.png',
    ]);
    expect(payload.imageUrl).toBe(
      'https://cdn.example.com/one.png,https://cdn.example.com/two.png,https://cdn.example.com/three.png');
  });

  it('shows the empty-state hint for projects without key features', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, { ...baseProject, keyFeatures: [] });
    expect(wrapper.text()).toContain('No key features yet');
  });

  it('reorders via the move buttons and emits the reordered list on save', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, baseProject);
    const moveUp = featureRows(wrapper)[1].findAll('button')
        .find((b) => b.attributes('title') === 'Move up');
    await moveUp!.trigger('click');
    await nextTick();
    expect(inputValues(wrapper), 'after move-up click').toEqual(['Reliable', 'Fast']);

    // After the swap the moved feature is first -> its Move-up button is disabled
    const moveUpAfter = featureRows(wrapper)[0].findAll('button')
        .find((b) => b.attributes('title') === 'Move up');
    expect((moveUpAfter!.element as HTMLButtonElement).disabled).toBe(true);

    await saveButton(wrapper)!.trigger('click');
    expect(wrapper.emitted('save')![0][0].keyFeatures).toEqual(['Reliable', 'Fast']);
  });

  it('removes a feature and emits the remaining list on save', async () => {    const wrapper = mountModal();
    await openForEdit(wrapper, baseProject);
    const removeFirst = featureRows(wrapper)[0].findAll('button')
        .find((b) => b.attributes('title') === 'Remove');
    await removeFirst!.trigger('click');
    expect(inputValues(wrapper)).toEqual(['Reliable']);

    await saveButton(wrapper)!.trigger('click');
    expect(wrapper.emitted('save')![0][0].keyFeatures).toEqual(['Reliable']);
  });

  it('trims values and drops blank entries on save (API rejects blanks with 400)', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, baseProject);
    const rows = featureRows(wrapper);
    await rows[0].find('input').setValue('  Fast  ');
    await rows[1].find('input').setValue('   ');
    await saveButton(wrapper)!.trigger('click');
    expect(wrapper.emitted('save')![0][0].keyFeatures).toEqual(['Fast']);
  });

  it('caps the list at 12 items by disabling the add button', async () => {
    const wrapper = mountModal();
    const twelve = Array.from({ length: 12 }, (_, i) => `F${i + 1}`);
    await openForEdit(wrapper, { ...baseProject, keyFeatures: twelve });
    const addButton = wrapper.findAll('button').find((b) => b.text().includes('Add Key Feature'));
    expect((addButton!.element as HTMLButtonElement).disabled).toBe(true);
  });

  it('adds a new feature via the add button and sends it on save', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, { ...baseProject, keyFeatures: [] });
    const addButton = wrapper.findAll('button').find((b) => b.text().includes('Add Key Feature'));
    await addButton!.trigger('click');
    expect(featureInputs(wrapper)).toHaveLength(1);
    await featureRows(wrapper)[0].find('input').setValue('New feature');
    await saveButton(wrapper)!.trigger('click');
    expect(wrapper.emitted('save')![0][0].keyFeatures).toEqual(['New feature']);
  });

  it('force-closes the modal when Bootstrap.hide() no-ops during the show transition', async () => {
    const wrapper = mountModal();
    await openForEdit(wrapper, baseProject);
    const el = wrapper.find('.modal').element as HTMLElement;
    el.classList.add('show');
    document.body.classList.add('modal-open');

    (wrapper.vm as unknown as { hide: () => void }).hide();
    await nextTick();

    expect(el.classList.contains('show')).toBe(false);
    expect(el.style.display).toBe('none');
    expect(document.body.classList.contains('modal-open')).toBe(false);
  });
});
