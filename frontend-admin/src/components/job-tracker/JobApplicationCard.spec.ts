import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import JobApplicationCard from './JobApplicationCard.vue';
import type { JobApplication } from '@/types';

/**
 * Regression pin (owner screenshot): the salary range and currency ran
 * together ("R25 000Zar") because template whitespace between elements is
 * condensed away. The line is now joined in code with single spaces.
 */
const base: JobApplication = {
  uuid: 'app-1',
  jobTitle: 'Junior Software Developer',
  companyName: 'Intergro Technologies',
  status: 'APPLIED',
  appliedAt: '2026-12-04T09:00:00',
  createdAt: '2026-12-04T09:00:00',
};

describe('JobApplicationCard salary line', () => {
  it('separates range, currency and period with single spaces', () => {
    const wrapper = mount(JobApplicationCard, {
      props: {
        application: {
          ...base,
          salaryRange: 'R20 000 - R25 000',
          salaryCurrency: 'Zar',
          salaryPeriod: 'monthly',
        },
      },
    });
    expect(wrapper.text()).toContain('R20 000 - R25 000 Zar / monthly');
    expect(wrapper.text()).not.toContain('000Zar');
  });

  it('omits the salary line without a range', () => {
    const wrapper = mount(JobApplicationCard, { props: { application: base } });
    expect(wrapper.text()).not.toContain('💰');
  });
});
