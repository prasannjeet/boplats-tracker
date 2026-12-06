import { test, expect, type Page } from '@playwright/test';

// Layout regression check: no page may scroll sideways at any viewport in
// playwright.config.ts. The API is stubbed with fixtures carrying deliberately
// long, unbreakable strings, so any track or box that sizes itself to its
// content shows up as horizontal overflow instead of passing by luck.

const LONG_WORD = 'Fastighetsförvaltningsorganisationsbeskrivningen';
const isoDays = (d: number) => new Date(Date.now() + d * 86_400_000).toISOString();

function house(internalId: number, overrides: Record<string, unknown> = {}) {
  return {
    internalId,
    id: `10${internalId}-0123-4567-LONGEXTERNALIDENTIFIER-${internalId}`,
    localId: null,
    type: 'residential',
    displayName: `${LONG_WORD}vägen ${internalId}`,
    number: `1234-5678-${internalId}`,
    address: `${LONG_WORD}vägen ${internalId}`,
    description: `Svensk beskrivning. ${LONG_WORD} ${LONG_WORD}.\n\nhttps://example.org/${'a'.repeat(80)}`,
    descriptionEn: `English description. ${LONG_WORD} ${LONG_WORD}.\n\nhttps://example.org/${'b'.repeat(80)}`,
    rent: 8450 + internalId,
    area: 61.5,
    rooms: 2,
    availableFrom: isoDays(30),
    applicationDeadline: isoDays(5 + internalId),
    endDate: null,
    imageUrl: null,
    queuePoints: 1200,
    queueType: 'Bostadskö',
    rentalObjectType: null,
    nrApplications: 314,
    includedJson: [{ displayName: 'Värme' }, { displayName: 'Vatten' }, { displayName: `Bredband ${LONG_WORD}` }],
    lastDetailFetchedAt: isoDays(-1),
    floorDisplayName: '3',
    areaName: `Centrum ${LONG_WORD}`,
    street: `${LONG_WORD}vägen`,
    streetNumber: `${internalId}`,
    postcode: '352 30',
    city: 'Växjö',
    country: 'Sverige',
    completeAddress: `${LONG_WORD}vägen ${internalId}, 352 30 Växjö`,
    latitude: 56.877 + internalId * 0.002,
    longitude: 14.809 + internalId * 0.002,
    areaPathJson: null,
    images: Array.from({ length: 8 }, (_, i) => ({
      displayName: `Bild ${i + 1}`,
      mimeType: 'image/png',
      address: `/fixture-img/${internalId}-${i}.png`,
    })),
    floorplans: [{ displayName: 'Planritning', mimeType: 'application/pdf', address: '/fixture-img/plan.pdf' }],
    ...overrides,
  };
}

const criteriaList = [
  ['balcony', 'Balcony', 'apartment'],
  ['patio_garden', 'Patio or garden', 'apartment'],
  ['glazed_balcony', 'Glazed balcony', 'apartment'],
  ['dishwasher', 'Dishwasher', 'apartment'],
  ['washing_machine', 'Own washing machine', 'apartment'],
  ['accessible', 'Lift or step-free', 'apartment'],
  ['furnished', 'Furnished', 'apartment'],
  ['internet_included', 'Internet included', 'apartment'],
  ['electricity_included', 'Electricity included', 'apartment'],
  ['parking', 'Parking available', 'apartment'],
  ['new_build', 'New build, 2010 or later', 'building'],
  ['renovated', 'Renovated', 'building'],
  ['open_plan', 'Open plan', 'building'],
  ['smoke_free', 'Smoke-free', 'building'],
  ['courtyard', 'Shared courtyard or garden', 'building'],
  ['common_room', 'Common or guest room', 'building'],
  ['nature', 'Close to nature', 'area'],
  ['lake', 'Near a lake or beach', 'area'],
  ['child_friendly', 'Child-friendly', 'area'],
  ['central', 'Central, shops nearby', 'area'],
  ['public_transport', 'Good public transport', 'area'],
  ['near_campus', 'Near the university', 'area'],
  ['sports', 'Sports and trails nearby', 'area'],
  ['view', 'Great view', 'area'],
].map(([key, label, group]) => ({ key, label, group }));

// Tagged, untagged (null), absent and empty criteria all occur in real data.
const houseCriteria: Array<string[] | null | undefined> = [
  ['balcony', 'dishwasher', 'courtyard', 'lake', 'central', 'public_transport', 'near_campus'],
  ['balcony', 'washing_machine', 'new_build', 'nature'],
  null,
  [],
  undefined,
  ['balcony', 'glazed_balcony', 'electricity_included', 'internet_included', 'smoke_free', 'child_friendly', 'sports', 'view'],
];
const houses = houseCriteria.map((criteria, i) =>
  house(i + 1, criteria === undefined ? {} : { criteria }),
);
const endedHouse = house(99, { endDate: isoDays(-3), applicationDeadline: isoDays(-4) });
const objectTypes = [
  {
    typeId: 'residential',
    displayName: 'Residential',
    description: `Apartments. ${LONG_WORD}`,
    minPrice: 5000,
    maxPrice: 14000,
    minRooms: 1,
    maxRooms: 5,
    minSize: 20,
    maxSize: 120,
    numberOfMarketObjects: 0,
    lastSyncedAt: isoDays(-1),
  },
  {
    typeId: 'parking',
    displayName: `Parking ${LONG_WORD}`,
    description: null,
    minPrice: 300,
    maxPrice: 900,
    minRooms: null,
    maxRooms: null,
    minSize: null,
    maxSize: null,
    numberOfMarketObjects: 0,
    lastSyncedAt: null,
  },
];

// 1x1 grey PNG for every listing image.
const PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mN8+P/vfwAJ4gPsw3mTrQAAAABJRU5ErkJggg==',
  'base64',
);

async function stubApi(page: Page, baseURL: string) {
  // Offline map: tiles and every other cross-origin request are answered
  // locally so the check never depends on the network.
  const appHost = new URL(baseURL).host;
  await page.route(
    (url) => url.host !== appHost,
    (route) => route.fulfill({ status: 200, contentType: 'image/png', body: PNG }),
  );
  await page.route('**/fixture-img/**', (route) => route.fulfill({ contentType: 'image/png', body: PNG }));
  await page.route('**/api/**', (route) => {
    const path = new URL(route.request().url()).pathname;
    const json = (body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
    if (path === '/api/houses') return json(houses);
    const one = path.match(/^\/api\/houses\/(\d+)$/);
    if (one) {
      const found = [...houses, endedHouse].find((h) => h.internalId === Number(one[1]));
      return found ? json(found) : json({}, 404);
    }
    if (path === '/api/object-types') return json(objectTypes);
    const ot = path.match(/^\/api\/object-types\/(.+)$/);
    if (ot) {
      const found = objectTypes.find((t) => t.typeId === decodeURIComponent(ot[1]));
      return found ? json(found) : json({}, 404);
    }
    if (path === '/api/criteria') return json(criteriaList);
    if (path === '/api/config') return json({ mapTileUrl: 'https://tiles.invalid/{z}/{x}/{y}.png' });
    return json({}, 404);
  });
}

// Overflow at the document level, plus the elements sticking out past the
// right edge (reported so a failure names its culprit).
async function horizontalOverflow(page: Page) {
  return page.evaluate(() => {
    const vw = document.documentElement.clientWidth;
    const scroll = document.documentElement.scrollWidth;
    const culprits: string[] = [];
    if (scroll > vw) {
      for (const el of Array.from(document.body.querySelectorAll<HTMLElement>('*'))) {
        const r = el.getBoundingClientRect();
        if (r.width === 0 || r.right <= vw + 1) continue;
        // Skip descendants of a box that clips or scrolls its own overflow.
        let clipped = false;
        for (let p = el.parentElement; p && p !== document.body; p = p.parentElement) {
          const ox = getComputedStyle(p).overflowX;
          if (ox !== 'visible') {
            clipped = true;
            break;
          }
        }
        if (!clipped) culprits.push(`${el.tagName.toLowerCase()}.${[...el.classList].join('.')} right=${Math.round(r.right)}`);
      }
    }
    return { vw, scroll, culprits: culprits.slice(0, 8) };
  });
}

const pages: Array<[string, string]> = [
  ['home', '/'],
  ['listings gallery (default, medium)', '/listings'],
  ['listings gallery small', '/listings?size=s'],
  ['listings gallery large', '/listings?size=l'],
  ['listings gallery, criteria filter', '/listings?crit=balcony,lake'],
  ['listings split', '/listings?view=split'],
  ['listings list', '/listings?view=list'],
  ['listings grid', '/listings?view=grid'],
  ['detail', '/listings/1'],
  ['detail (ended, fetched singly)', '/listings/99'],
  ['saved', '/saved'],
  ['type detail', '/types/residential'],
];

test.beforeEach(async ({ page, baseURL }) => {
  await stubApi(page, baseURL!);
});

for (const [name, path] of pages) {
  test(`renders without errors or horizontal overflow: ${name}`, async ({ page }) => {
    // An uncaught error in a component hook (e.g. the map) stalls Vue's
    // update queue, so the page looks fine but stops reacting.
    const errors: string[] = [];
    page.on('pageerror', (e) => errors.push(e.message));
    await page.goto(path);
    await page.waitForLoadState('networkidle');
    expect(errors, 'uncaught page errors').toEqual([]);
    const result = await horizontalOverflow(page);
    expect(result.scroll, `scrollWidth ${result.scroll} > ${result.vw}: ${result.culprits.join(', ')}`).toBeLessThanOrEqual(result.vw);
  });
}

test('detail shows the English translation and toggles to the original', async ({ page }) => {
  await page.goto('/listings/1');
  const copy = page.locator('p.copy[lang]');
  await expect(copy).toHaveAttribute('lang', 'en');
  await expect(copy).toContainText('English description');
  await page.getByRole('button', { name: 'Show original' }).click();
  await expect(copy).toHaveAttribute('lang', 'sv');
  await expect(copy).toContainText('Svensk beskrivning');
});

test('ended listing deep link renders instead of not-found', async ({ page }) => {
  await page.goto('/listings/99');
  await expect(page.getByText(/This listing ended on/)).toBeVisible();
});

// A soft keyboard shrinks the visual viewport while an input has focus.
// Chromium has no on-screen keyboard to open, so emulate it: focus the
// search field, shrink the viewport height, then restore it, and check the
// layout neither overflows sideways nor stays stuck at the shrunken height.
test('search field survives a soft keyboard opening and closing', async ({ page }, testInfo) => {
  const vp = page.viewportSize()!;
  test.skip(vp.width > 900, 'soft keyboard applies to phone and tablet widths');
  await page.goto('/listings?view=list');
  await page.waitForLoadState('networkidle');
  const search = page.getByRole('searchbox').or(page.locator('input[type="search"], input[type="text"]')).first();
  await search.focus();
  await page.setViewportSize({ width: vp.width, height: Math.round(vp.height * 0.55) });
  await search.fill('Växjö');
  expect((await horizontalOverflow(page)).scroll).toBeLessThanOrEqual(vp.width);
  await search.blur();
  await page.setViewportSize(vp);
  const after = await page.evaluate(() => ({
    scroll: document.documentElement.scrollWidth,
    shell: (document.querySelector('#app > *') as HTMLElement | null)?.getBoundingClientRect().height ?? 0,
  }));
  expect(after.scroll).toBeLessThanOrEqual(vp.width);
  expect(after.shell, `${testInfo.project.name}: shell height after keyboard close`).toBeGreaterThanOrEqual(vp.height - 1);
});

test('criteria filter: chips in the sheet narrow the list and show as removable chips', async ({ page }) => {
  await page.goto('/listings');
  await page.waitForLoadState('networkidle');
  await expect(page.getByText('6 listings match')).toBeVisible();
  await page.getByRole('button', { name: 'Open filters' }).click();
  const sheet = page.getByRole('dialog');
  await expect(sheet.getByRole('heading', { name: 'Features and surroundings' })).toBeVisible();
  // Counts are among the listings of the selected types; untagged ones count for nothing.
  await expect(sheet.getByRole('button', { name: 'Balcony, 3 listings' })).toBeVisible();
  await expect(sheet.getByRole('button', { name: /^Furnished,/ })).toHaveCount(0);
  await sheet.getByRole('button', { name: 'Balcony, 3 listings' }).click();
  await sheet.getByRole('button', { name: 'Near a lake or beach, 1 listing' }).click();
  await expect(page).toHaveURL(/crit=balcony%2Clake|crit=balcony,lake/);
  await sheet.getByRole('button', { name: 'Close filters' }).click();
  await expect(page.getByText('1 listing matches')).toBeVisible();
  await page.getByRole('button', { name: 'Remove filter: Near a lake or beach' }).click();
  await expect(page.getByText('3 listings match')).toBeVisible();
});

test('detail shows grouped highlights, and none for an untagged listing', async ({ page }) => {
  await page.goto('/listings/1');
  const panel = page.locator('section.panel', { has: page.getByRole('heading', { name: 'Highlights' }) });
  await expect(panel.getByRole('heading', { name: 'The area' })).toBeVisible();
  await expect(panel.getByText('Near the university')).toBeVisible();
  await page.goto('/listings/3');
  await expect(page.getByRole('heading', { name: 'Key facts' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Highlights' })).toHaveCount(0);
});

test('without /api/criteria (older backend) the criteria UI hides and nothing breaks', async ({ page }) => {
  await page.route('**/api/criteria', (route) => route.fulfill({ status: 404, contentType: 'application/json', body: '{}' }));
  const errors: string[] = [];
  page.on('pageerror', (e) => errors.push(e.message));
  await page.goto('/listings/1');
  await expect(page.getByRole('heading', { name: 'Key facts' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Highlights' })).toHaveCount(0);
  await page.goto('/listings');
  await page.getByRole('button', { name: 'Open filters' }).click();
  await expect(page.getByRole('heading', { name: 'Refine search' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Features and surroundings' })).toHaveCount(0);
  expect(errors).toEqual([]);
});

test('gallery is the default view and its size control is kept in the URL', async ({ page }) => {
  await page.goto('/listings');
  await expect(page.getByRole('tab', { name: 'Gallery' })).toHaveAttribute('aria-selected', 'true');
  const large = page.getByRole('button', { name: 'Large thumbnails' });
  await large.click();
  await expect(page).toHaveURL(/size=l/);
  await expect(large).toHaveAttribute('aria-pressed', 'true');
  await page.getByRole('tab', { name: 'List' }).click();
  await expect(page.getByRole('group', { name: 'Thumbnail size' })).toHaveCount(0);
});
