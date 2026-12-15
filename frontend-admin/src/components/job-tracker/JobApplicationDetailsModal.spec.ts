import { describe, it, expect, vi, beforeEach } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import JobApplicationDetailsModal from './JobApplicationDetailsModal.vue';
import type { JobApplication } from '@/types';

/**
 * §27d: details timeline + structured company feedback.
 * - Key dates show every recorded milestone incl. "Rejected since …"
 *   (statusUpdatedAt), aligned in a fixed two-column grid.
 * - Categorized notes (FEEDBACK/INTERVIEW/REJECTION) render in the Company
 *   Feedback section; GENERAL notes stay in Notes. Legacy notes without a
 *   category count as GENERAL.
 * - Submitting feedback sends the chosen category.
 */
vi.mock('@/services/jobApplicationService', () => ({
  jobApplicationService: {
    getByUuid: vi.fn(),
    addNote: vi.fn(),
    deleteNote: vi.fn(),
  },
}));

import { jobApplicationService } from '@/services/jobApplicationService';

const fixture = (): JobApplication => ({
  uuid: 'app-1',
  jobTitle: 'AI Engineer',
  companyName: 'Sensia Ventures',
  status: 'REJECTED',
  discoveredAt: '2026-12-10',
  appliedAt: '2026-12-10T00:00:00',
  interviewAt: '2026-12-12T10:00:00',
  statusUpdatedAt: '2026-12-13T21:11:00',
  createdAt: '2026-12-10T08:00:00',
  updatedAt: '2026-12-13T21:11:00',
  notes: [
    { uuid: 'n1', content: 'Panel went well', createdAt: '2026-12-12T12:00:00', category: 'INTERVIEW' },
    { uuid: 'n2', content: 'Went with an internal candidate', createdAt: '2026-12-13T21:11:00', category: 'REJECTION' },
    { uuid: 'n3', content: 'Ask about visa sponsorship', createdAt: '2026-12-11T09:00:00', category: 'GENERAL' },
    { uuid: 'n4', content: 'Legacy uncategorized note', createdAt: '2026-12-11T10:00:00' },
  ],
} as unknown as JobApplication);

const mountModal = async (app: JobApplication = fixture()) => {
  vi.mocked(jobApplicationService.getByUuid).mockResolvedValue(app);
  const wrapper = mount(JobApplicationDetailsModal, {
    props: { modelValue: true, applicationUuid: 'app-1' },
  });
  await flushPromises();
  return wrapper;
};

describe('JobApplicationDetailsModal.vue (§27d)', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('shows the aligned timeline incl. interview date and status-since', async () => {
    const wrapper = await mountModal();
    const dates = wrapper.find('[data-testid="key-dates"]');
    expect(dates.exists()).toBe(true);
    const text = dates.text();
    expect(text).toContain('Discovered:');
    expect(text).toContain('Applied:');
    expect(text).toContain('Interview:');
    expect(text).toContain('Rejected since:');
  });

  it('renders interview/rejection feedback in Company Feedback, general notes separate', async () => {
    const wrapper = await mountModal();
    const feedback = wrapper.find('[data-testid="feedback-list"]');
    expect(feedback.text()).toContain('Panel went well');
    expect(feedback.text()).toContain('Went with an internal candidate');
    expect(feedback.text()).toContain('Interview feedback');
    expect(feedback.text()).toContain('Rejection reason');
    // General + legacy notes are NOT in the feedback section
    expect(feedback.text()).not.toContain('Ask about visa sponsorship');
    expect(feedback.text()).not.toContain('Legacy uncategorized note');
    // …but they are in Notes
    expect(wrapper.text()).toContain('Ask about visa sponsorship');
    expect(wrapper.text()).toContain('Legacy uncategorized note');
  });

  it('submits feedback with the chosen category', async () => {
    vi.mocked(jobApplicationService.addNote).mockResolvedValue({
      uuid: 'n5', content: 'Strong system design, weak closing', createdAt: '2026-12-13T22:00:00', category: 'INTERVIEW',
    } as never);
    const wrapper = await mountModal();

    await wrapper.find('#feedbackCategory').setValue('INTERVIEW');
    await wrapper.find('#newFeedback').setValue('Strong system design, weak closing');
    await wrapper.find('[data-testid="feedback-submit"]').trigger('click');
    await flushPromises();

    expect(jobApplicationService.addNote).toHaveBeenCalledWith(
      'app-1', 'Strong system design, weak closing', 'INTERVIEW');
  });
});
