import { test, expect } from '@playwright/test';

// §27i regression (owner staging, v1.4.8.12): ticking architecture-style
// checkboxes and saving appeared to work — no error, modal closed — but
// nothing persisted and no success message showed. Root cause was a
// TypeError in the modal's save handler: the API returns null for unset
// attribute fields, the edit watcher copied those nulls into form state,
// and textOrUndefined() called .trim() on null, crashing before the
// payload was emitted (no PUT ever fired). This spec drives the exact
// owner flow through the real modal: create -> tick styles -> save ->
// success message -> API shows styles persisted -> reopen shows ticks.
test.use({ storageState: { cookies: [], origins: [] } });

test.describe('Project architecture styles persistence (§27i)', () => {
  test('styles ticked in the modal survive save and reopen', async ({ page }) => {
    const timestamp = Date.now();
    const uniqueTitle = `Arch Styles E2E ${timestamp}`;
    let createdUuid: string | undefined;

    // 1. Login (own session — see Cluster A note in modals.spec.ts).
    await page.goto('/login');
    await page.fill('#email', 'admin@forkmyfolio.com');
    await page.fill('#password', process.env.E2E_ADMIN_PASSWORD ?? '');
    await page.click('button[type="submit"]');
    await page.waitForURL(url => url.pathname.includes('/manage/dashboard'), { timeout: 15000 });
    const slug = page.url().split('/')[3];

    try {
      // 2. Projects management -> Add Project.
      await page.goto(`/${slug}/manage/projects`);
      await expect(page.locator('.user-projects-page')).toBeVisible();
      await page.click('button:has-text("Add Project")');
      await expect(page.locator('input[id="projectTitle"]')).toBeVisible({ timeout: 10000 });

      // 3. Minimal valid project (description @NotBlank @Size(min=10)).
      await page.fill('input[id="projectTitle"]', uniqueTitle);
      await page.fill('textarea[id="projectDescription"]',
        `Architecture styles e2e fixture ${timestamp} for persistence checks.`);

      // 4. Tick two styles, then save.
      await expect(page.locator('#project-arch-MODULAR_MONOLITH')).toBeVisible();
      await page.locator('#project-arch-MODULAR_MONOLITH').check();
      await page.locator('#project-arch-KUBERNETES').check();
      // Create-mode footer button reads "Add Project", not "Save Changes".
      await page.locator('.modal.show button', { hasText: 'Add Project' }).click();

      // 5. The save must complete AND say so (pre-fix: crash, no PUT, no message).
      await expect(page.locator('text=Project created successfully!')).toBeVisible({ timeout: 15000 });

      // The success message renders as a modal over the page — dismiss it
      // before interacting with the freshly-refreshed project list.
      const greatBtn = page.locator('.modal.show button', { hasText: 'Great' }).first();
      if (await greatBtn.count() > 0) {
        await greatBtn.click();
        await expect(page.locator('.modal.show')).toBeHidden({ timeout: 10000 });
      }

      // 6. Persisted server-side, not just echoed in the UI.
      const styles = await page.evaluate(async (title) => {
        const token = localStorage.getItem('accessToken');
        const res = await fetch('/api/v1/me/projects', {
          headers: { Authorization: `Bearer ${token}` },
        });
        const list = (await res.json())?.data ?? [];
        const mine = list.find((p: { title?: string }) => p.title === title);
        return { uuid: mine?.uuid, architectureStyles: mine?.architectureStyles };
      }, uniqueTitle);
      createdUuid = styles.uuid;
      expect(styles.architectureStyles).toEqual(
        expect.arrayContaining(['MODULAR_MONOLITH', 'KUBERNETES']));

      // 7. Reopen the edit modal — the ticks must still be there.
      const card = page.locator('.card', { hasText: uniqueTitle }).first();
      await card.locator('button[title="Edit Project"]').click();
      await expect(page.locator('#project-arch-MODULAR_MONOLITH')).toBeChecked({ timeout: 10000 });
      await expect(page.locator('#project-arch-KUBERNETES')).toBeChecked();
    } finally {
      // Best-effort cleanup of the throwaway fixture project.
      if (createdUuid) {
        await page.evaluate(async (uuid) => {
          const token = localStorage.getItem('accessToken');
          await fetch(`/api/v1/me/projects/${uuid}`, {
            method: 'DELETE',
            headers: { Authorization: `Bearer ${token}` },
          });
        }, createdUuid).catch(() => {});
      }
    }
  });
});
