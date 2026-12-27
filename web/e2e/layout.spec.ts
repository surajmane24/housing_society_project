import { expect, fitsTheWidth, logInAsAdmin, SCREENSHOTS_F003, shot, test } from './support';
import { sql } from './db';

/**
 * F-003 T-7 (BUG-6, BUG-7): a person with a name of 100 characters without a space does not widen the people list, and the
 * masked number and the roles stay visible on a phone (390 px) as a second line. Invented person, added to the test database.
 */
const LONG_NAME = 'Subramaniam'.repeat(9) + 'X';

test.afterAll(() => {
  // the test people of the other specs must not meet this one in the list
  sql(
    `DELETE FROM action_attempt; DELETE FROM society_member WHERE id = '22222222-2222-4222-8222-222222222501'; DELETE FROM known_device; DELETE FROM person WHERE id = '11111111-1111-4111-8111-111111111501';`,
  );
});

test('S-5 at 390 px: a 100 character name wraps, number and roles stay visible', async ({ page, request }) => {
  sql(`
    INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, email, language)
    VALUES ('11111111-1111-4111-8111-111111111501', now(), 'e2e-seed', now(), 'e2e-seed', 0, '${LONG_NAME}', '+919000000501', 'u9000000501@example.in', 'en')
    ON CONFLICT DO NOTHING;
    INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles,
                                flat_label, status, invited_by, invited_at, invite_expires_at, activated_at)
    SELECT '22222222-2222-4222-8222-222222222501', s.id, now(), 'e2e-seed', now(), 'e2e-seed', 0,
           '11111111-1111-4111-8111-111111111501', ARRAY['OWNER','TENANT']::varchar[], 'C-501', 'ACTIVE', NULL, now(), now() + interval '30 days', now()
    FROM (SELECT id FROM society ORDER BY created_at LIMIT 1) AS s
    WHERE NOT EXISTS (SELECT 1 FROM society_member WHERE id = '22222222-2222-4222-8222-222222222501');
  `);
  await logInAsAdmin(page, request);
  await page.setViewportSize({ width: 390, height: 844 });
  await page
    .getByRole('navigation')
    .getByRole('link', { name: 'People' })
    .click()
    .catch(async () => {
      await page.goto('/people');
    });
  await expect(page.getByRole('heading', { name: 'People' })).toBeVisible();
  await page.getByLabel('Search by name or mobile number').fill('Subramaniam');
  const link = page.getByRole('link', { name: `Open ${LONG_NAME}` });
  await expect(link).toBeVisible();

  // BUG-6: the page does not scroll sideways, and the name stays inside the window
  expect(await fitsTheWidth(page)).toBe(true);
  const box = await link.boundingBox();
  expect(box!.x + box!.width).toBeLessThanOrEqual(390);

  // BUG-7: on the phone the masked number and the roles are shown under the name
  const row = page.getByRole('row').nth(1);
  await expect(row.locator('[data-stacked="mobile"]')).toBeVisible();
  await expect(row.locator('[data-stacked="mobile"]')).toHaveText('+91 ******0501');
  await expect(row.locator('[data-stacked="roles"]')).toBeVisible();
  await expect(row.locator('[data-stacked="roles"]')).toContainText('Owner');
  await shot(page, 'S-5-people-long-name', SCREENSHOTS_F003);
  await page.setViewportSize({ width: 1280, height: 800 });
  await expect(row.locator('[data-stacked="mobile"]')).toBeHidden(); // wide screens show the real columns
  expect(await fitsTheWidth(page)).toBe(true);
});
