import { test, expect } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';

test.describe('Locksyra Complete End-to-End User Journey', () => {
  test('full register, upload, folder, move, search, preview, download, share, revoke, re-login, and isolation flow', async ({
    page,
    request,
  }) => {
    const consoleErrors: string[] = [];
    const failedResponses: string[] = [];
    page.on('console', (msg) => {
      if (msg.type() === 'error') {
        consoleErrors.push(msg.text());
      }
    });
    page.on('response', (res) => {
      if (res.status() >= 400) {
        failedResponses.push(`${res.status()} ${res.url()}`);
      }
    });

    const ts = Date.now();
    const aliceEmail = `alice_pw_${ts}@locksyra.app`;
    const bobEmail = `bob_pw_${ts}@locksyra.app`;
    const password = 'LocksyraPass123';

    // Create a real temporary PDF file to upload
    const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'locksyra-e2e-'));
    const sampleTxtPath = path.join(tmpDir, 'locksyra-contract.txt');
    const sampleContent = `Locksyra Confidential Contract ${ts}\nYour Documents. Your Control. Your Security.`;
    fs.writeFileSync(sampleTxtPath, sampleContent, 'utf8');

    try {
      // 1. Open Locksyra landing page
      await page.goto('/');
      await expect(page).toHaveTitle(/Locksyra/i);
      await expect(page.getByRole('heading', { name: /vaulted with Locksyra/i })).toBeVisible();

      // 2. Register Bob first (for later isolation & user-sharing tests)
      await page.getByRole('link', { name: /Create Vault/i }).click();
      await expect(page).toHaveURL(/\/register/);
      await page.getByLabel('Full Name').fill('Bob Reviewer');
      await page.getByLabel('Email Address').fill(bobEmail);
      await page.getByLabel(/^Password$/).fill(password);
      await page.getByLabel('Confirm Password').fill(password);
      await page.getByRole('button', { name: /Create Account/i }).click();
      await expect(page).toHaveURL(/\/dashboard/);
      await expect(page.getByText(/Welcome back, Bob/i)).toBeVisible();

      // Sign out Bob
      await page.getByRole('button', { name: /Sign out/i }).click();
      await expect(page).toHaveURL(/\/login/);

      // 3. Register Alice
      await page.goto('/register');
      await page.getByLabel('Full Name').fill('Alice Mercer');
      await page.getByLabel('Email Address').fill(aliceEmail);
      await page.getByLabel(/^Password$/).fill(password);
      await page.getByLabel('Confirm Password').fill(password);
      await page.getByRole('button', { name: /Create Account/i }).click();
      await expect(page).toHaveURL(/\/dashboard/);

      // 4. Verify Dashboard real metrics
      await expect(page.getByText(/Welcome back, Alice/i)).toBeVisible();
      await expect(page.getByText('Total Documents')).toBeVisible();

      // 5. Upload a document from Dashboard Quick Upload
      await page.getByRole('button', { name: /Upload Document/i }).first().click();
      const fileInput = page.locator('input[type="file"]');
      await fileInput.setInputFiles(sampleTxtPath);
      await page.getByPlaceholder(/Add context or notes/i).fill('Q4 Master Agreement');
      await page.getByRole('button', { name: /Upload Securely/i }).click();
      await expect(page.getByText('locksyra-contract.txt').first()).toBeVisible();

      // 6. Create a folder on /folders
      await page.getByRole('link', { name: 'Folders' }).click();
      await expect(page).toHaveURL(/\/folders/);
      await page.getByRole('button', { name: /New Folder/i }).click();
      await page.getByPlaceholder(/Legal Contracts/i).fill('Legal 2026');
      await page.getByRole('button', { name: /Create Folder/i }).click();
      await expect(page.getByText('Legal 2026')).toBeVisible();

      // 7. Navigate to My Documents, search, and move document into Legal 2026
      await page.getByRole('link', { name: 'My Documents' }).click();
      await expect(page).toHaveURL(/\/documents/);
      await page.getByPlaceholder(/Filter by filename or description/i).fill('locksyra-contract');
      await expect(page.locator('table').getByText('locksyra-contract.txt')).toBeVisible();

      await page.locator('table').getByTitle('Move to folder').click();
      await page.getByRole('dialog').locator('select').selectOption({ label: 'Legal 2026' });
      await page.getByRole('button', { name: /Move Document/i }).click();
      await expect(page.locator('table').getByText('Legal 2026')).toBeVisible();

      // 8. Preview document inline
      await page.locator('table').getByTitle('Preview').click();
      await expect(page.getByRole('dialog').getByText(sampleContent)).toBeVisible();
      await page.getByRole('dialog').getByRole('button', { name: 'Close', exact: true }).click();

      // 9. Download document and verify exact contents
      const downloadPromise = page.waitForEvent('download');
      await page.locator('table').getByTitle('Download').click();
      const download = await downloadPromise;
      expect(download.suggestedFilename()).toBe('locksyra-contract.txt');
      const dlPath = await download.path();
      expect(fs.readFileSync(dlPath!, 'utf8')).toBe(sampleContent);

      // 10. Create expiring share link and verify public share page
      await page.locator('table').getByTitle('Share').click();
      await page.getByRole('button', { name: /Create Expiring Link/i }).click();
      await page.getByRole('button', { name: /Generate Secure Link/i }).click();
      await expect(page.getByText(/Active Shares \(1\)/i)).toBeVisible();
      await page.getByRole('dialog').getByRole('button', { name: /Close modal/i }).click();

      // Grab token from Shared By Me page
      await page.getByRole('link', { name: 'Shared Documents' }).click();
      await page.getByRole('button', { name: /Shared By Me/i }).click();
      await expect(page.getByText('locksyra-contract.txt', { exact: true })).toBeVisible();

      // Capture Alice's token & document id via localStorage/API to verify public link + isolation
      const aliceAccessToken = await page.evaluate(() => localStorage.getItem('sv_access_token'));
      const sentSharesRes = await request.get('http://localhost:8080/api/shares/sent', {
        headers: { Authorization: `Bearer ${aliceAccessToken}` },
      });
      const sentShares = await sentSharesRes.json();
      const shareToken = sentShares[0].shareToken;
      const aliceDocId = sentShares[0].documentId;

      // Verify public share link loads cleanly
      await page.goto(`/share/${shareToken}`);
      await expect(page.getByText('locksyra-contract.txt')).toBeVisible();

      // 11. Return to /shared and revoke sharing (with confirmation modal)
      await page.goto('/shared');
      await page.getByRole('button', { name: /Shared By Me/i }).click();
      await page.getByRole('button', { name: /Revoke/i }).first().click();
      await page.getByRole('button', { name: /Revoke Access/i }).click();
      await expect(page.getByText('Revoked', { exact: true })).toBeVisible();

      // Confirm zero unexpected console/HTTP errors before intentional revoked-link check
      expect(consoleErrors).toEqual([]);
      expect(failedResponses).toEqual([]);
      expect(failedResponses).toEqual([]);

      // Confirm revoked link is now denied with 403
      await page.goto(`/share/${shareToken}`);
      await expect(page.getByText(/Access Unavailable/i)).toBeVisible();
      consoleErrors.length = 0;
      failedResponses.length = 0;

      // 12. Log out and log back in as Alice, confirm document persists
      await page.goto('/dashboard');
      await page.getByRole('button', { name: /Sign out/i }).click();
      await expect(page).toHaveURL(/\/login/);

      await page.getByLabel('Email Address').fill(aliceEmail);
      await page.getByLabel('Password').fill(password);
      await page.getByRole('button', { name: /^Sign In$/i }).click();
      await expect(page).toHaveURL(/\/dashboard/);
      await page.getByRole('link', { name: 'My Documents' }).click();
      await expect(page.locator('table').getByText('locksyra-contract.txt')).toBeVisible();
      await expect(page.locator('table').getByText('Legal 2026')).toBeVisible();

      // 13. Log out and log in as Bob, verify Bob CANNOT access Alice's private document
      await page.getByRole('button', { name: /Sign out/i }).click();
      await page.getByLabel('Email Address').fill(bobEmail);
      await page.getByLabel('Password').fill(password);
      await page.getByRole('button', { name: /^Sign In$/i }).click();
      await expect(page).toHaveURL(/\/dashboard/);

      const bobAccessToken = await page.evaluate(() => localStorage.getItem('sv_access_token'));
      const unauthGet = await request.get(`http://localhost:8080/api/documents/${aliceDocId}`, {
        headers: { Authorization: `Bearer ${bobAccessToken}` },
      });
      expect(unauthGet.status()).toBe(403);

      const unauthDl = await request.get(`http://localhost:8080/api/documents/${aliceDocId}/download`, {
        headers: { Authorization: `Bearer ${bobAccessToken}` },
      });
      expect(unauthDl.status()).toBe(403);

      // 14. Verify Activity, Profile, Security Settings, and 404 render cleanly
      await page.getByRole('link', { name: 'Recent Activity' }).click();
      await expect(page.getByRole('heading', { name: 'Recent Activity' })).toBeVisible();
      await page.getByRole('link', { name: 'Profile Settings' }).click();
      await expect(page.getByRole('heading', { name: 'Profile Settings' })).toBeVisible();
      await page.getByRole('link', { name: 'Security Settings' }).click();
      await expect(page.getByRole('heading', { name: /Active Sessions \([1-9]/i })).toBeVisible();
      await page.goto('/does-not-exist-xyz');
      await expect(page.getByText(/404 — Page Not Found/i)).toBeVisible();

      expect(consoleErrors).toEqual([]);
      expect(failedResponses).toEqual([]);
    } finally {
      fs.rmSync(tmpDir, { recursive: true, force: true });
    }
  });
});
