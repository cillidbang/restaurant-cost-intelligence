import { expect, test } from '@playwright/test';
import path from 'node:path';

const corpus = path.resolve(__dirname, '../../testdata/invoices');

/** Hauptweg: Beleg hochladen, Befund für Befund lösen (Supplier, neue Zutaten), mit Tastatur freigeben. */
test('ZUGFeRD-Rechnung Befund für Befund bis zur Freigabe', async ({ page }) => {
  await page.goto('/eingang');
  await page.setInputFiles('input[type=file]', path.join(corpus, '08-getraenke-zugferd-en16931.pdf'));
  await expect(page.getByText('in Prüfung').first()).toBeVisible({ timeout: 40_000 });
  await page.getByRole('link', { name: '08-getraenke-zugferd-en16931.pdf' }).first().click();

  await page.getByRole('button', { name: 'Befund für Befund' }).click();
  await expect(page.locator('.bigcard h2')).toHaveText('Supplier fehlt.');
  await page.keyboard.press('1');
  await expect(page.locator('.bigcard h2')).toContainText('Bitte eine Zutat zuordnen');

  for (let i = 0; i < 3; i++) {
    await page.locator('.inline-edit select').first().selectOption('__new__');
    await page.getByRole('button', { name: 'Anlegen und zuordnen' }).click();
    await expect(page.locator('form.inline')).toHaveCount(0);
  }
  await expect(page.locator('.bigcard h2')).toHaveText('Freigabebereit');
  await expect(page.locator('.rest summary')).toContainText('7 von 7 Positionen ohne Befund');

  await page.keyboard.press('f');
  await expect(page).toHaveURL(/\/eingang$/);
  await page.goto('/belege');
  await expect(page.locator('table .status', { hasText: 'freigegeben' }).first()).toBeVisible();
});

/** Rechenfehler mit Taste 1 als „gedruckter Betrag gilt“ bestätigen; „Später“ stellt zurück; Ansicht umschalten. */
test('Rechenfehler per Tastatur bestätigen und Ansicht wechseln', async ({ page }) => {
  await page.goto('/eingang');
  await page.setInputFiles('input[type=file]', path.join(corpus, '15-gemuese-rechenfehler.pdf'));
  await page.getByRole('link', { name: '15-gemuese-rechenfehler.pdf' }).first().click();
  await expect(page.getByRole('button', { name: 'Befund für Befund' })).toBeVisible({ timeout: 40_000 });

  // Ohne Sprachmodell: Kopf und eine Position von Hand in der Tabellenansicht erfassen
  await page.getByRole('button', { name: 'Alle Positionen' }).click();
  const details = page.locator('details', { has: page.locator('fieldset.header') });
  if ((await details.getAttribute('open')) === null) {
    await page.locator('summary', { hasText: 'Kopfdaten' }).click();
  }
  const header = page.locator('fieldset.header');
  await header.getByLabel('Supplier (gedruckt)').fill('Gemüse Huber e.K.');
  await header.getByLabel('Belegnummer').fill('4802/26');
  await header.getByLabel('Belegdatum').fill('2026-10-26');
  await page.getByRole('button', { name: 'Kopfdaten speichern' }).click();
  await page.getByRole('button', { name: '+ Position' }).click();
  const row = page.locator('.lines tbody tr').first();
  await row.locator('td.qty input').first().fill('3');
  await row.locator('td.qty input').first().blur();
  await expect(row.locator('td.qty input').first()).toHaveValue('3');
  await row.locator('td').nth(6).locator('input').fill('6,90');
  await row.locator('td').nth(6).locator('input').blur();
  await row.locator('td').nth(7).locator('input').fill('21,70');
  await row.locator('td').nth(7).locator('input').blur();

  await page.getByRole('button', { name: 'Befund für Befund' }).click();
  const card = page.locator('.bigcard h2');
  // Reihenfolge: Kopfbefund (Supplier fehlt) zuerst; „Später“ stellt ihn zurück, dann kommt der Rechenfehler
  await expect(card).toHaveText('Supplier fehlt.');
  await page.keyboard.press('s');
  await expect(card).toContainText('3 × 6,90 = 20,70, gedruckt 21,70');
  await page.keyboard.press('1');
  await expect(page.locator('.bigcard h2')).not.toContainText('gedruckt 21,70');
});
