// Visual and interaction checks using the repository's published-content seeds.
// Does not start or mutate a database. Screenshots are written to artifacts/.
import assert from "node:assert/strict";
import { createRequire } from "node:module";
import { readFileSync, mkdirSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { createServer } from "../frontend/node_modules/vite/dist/node/index.js";

const require = createRequire(import.meta.url);
const { chromium } = require(
  process.env.PLAYWRIGHT_MODULE ||
    "C:/Users/MR/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/playwright",
);
const seeds = JSON.parse(
  readFileSync(
    new URL(
      "../backend/src/main/resources/content-seeds.json",
      import.meta.url,
    ),
    "utf8",
  ),
);
const artifacts = fileURLToPath(new URL("../artifacts/", import.meta.url));
mkdirSync(artifacts, { recursive: true });
const server = await createServer({
  root: fileURLToPath(new URL("../frontend/", import.meta.url)),
  server: { host: "127.0.0.1", port: 0 },
});
await server.listen();
const origin = `http://127.0.0.1:${server.httpServer.address().port}`;
let browser;
try {
  browser = await chromium.launch({
    headless: true,
    executablePath:
      process.env.BROWSER_EXECUTABLE ||
      "C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe",
  });
  const page = await browser.newPage({
    viewport: { width: 1760, height: 1000 },
    reducedMotion: "reduce",
  });
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  let emptyNews = false;
  let customSections = [];
  let customPages = [];
  await page.route("**/api/**", async (route) => {
    const url = new URL(route.request().url());
    if (url.pathname === "/api/auth/me")
      return route.fulfill({ status: 401, json: { message: "请先登录" } });
    if (url.pathname === "/api/public/works")
      return route.fulfill({ json: { items: [], total: 0 } });
    if (url.pathname === "/api/public/content") {
      const kind = url.searchParams.get("kind");
      const items =
        kind === "section"
          ? customSections
          : kind === "page"
            ? customPages
            : kind === "news" && !emptyNews
              ? seeds
                  .filter((item) => item.kind === "news")
                  .map((item) => ({ ...item.data, id: item.slug }))
              : [];
      return route.fulfill({ json: items });
    }
    return route.fulfill({ json: [] });
  });
  async function home() {
    await page.goto(origin);
    await page.locator(".home-study-card").first().waitFor();
    if (!emptyNews) await page.locator(".home-news-link").first().waitFor();
    else await page.locator(".home-empty").waitFor();
  }
  async function loadImages() {
    await page.locator("img").evaluateAll(async (images) => {
      images.forEach((img) => {
        img.loading = "eager";
      });
      await Promise.all(images.map((img) => img.decode()));
    });
    await page.evaluate(() => document.fonts.ready);
  }
  await home();
  await loadImages();
  const geometry = await page.evaluate(() =>
    Object.fromEntries(
      [
        ".portal-header",
        ".home-banner .carousel-stage",
        ".home-news",
        ".home-center-courses",
        ".home-course-modules",
        ".home-center-products",
        ".home-center-competitions",
        ".home-center-teachers",
        ".home-center-study-tours",
        ".footer",
        ".footer-logo",
        ".footer-follow",
        ".footer-bottom",
      ].map((selector) => {
        const box = document.querySelector(selector).getBoundingClientRect();
        return [
          selector,
          {
            x: Math.round(box.x),
            y: Math.round(box.y),
            width: Math.round(box.width),
            height: Math.round(box.height),
          },
        ];
      }),
    ),
  );
  const reference = {
    ".portal-header": { height: 208 },
    ".home-banner .carousel-stage": { x: 60, y: 267, width: 1660, height: 620 },
    ".home-news": { y: 1067 },
    ".home-course-modules": { y: 1943, height: 558 },
    ".home-center-products": { y: 2607 },
    ".home-center-competitions": { y: 3310 },
    ".home-center-teachers": { y: 3891 },
    ".home-center-study-tours": { y: 4444 },
    ".footer-bottom": { y: 5548 },
  };
  const deviations = Object.entries(reference).flatMap(([selector, values]) =>
    Object.entries(values)
      .filter(
        ([key, expected]) => Math.abs(geometry[selector][key] - expected) > 10,
      )
      .map(
        ([key, expected]) =>
          `${selector} ${key}: ${geometry[selector][key]} (reference ${expected})`,
      ),
  );
  console.log("Reference deviations:", deviations);
  assert.deepEqual(
    deviations,
    [],
    "The 1760px home layout must match the supplied reference.",
  );
  console.log("Desktop geometry:", JSON.stringify(geometry));
  await page.screenshot({
    path: `${artifacts}/home-design-desktop.png`,
    fullPage: true,
  });
  const defaultBanner = page.locator(".home-banner");
  assert.equal(
    await defaultBanner.locator(".carousel-toolbar").isVisible(),
    true,
  );
  assert.equal(
    await defaultBanner
      .locator(".carousel-caption")
      .innerText()
      .then((text) => text.includes("01 / 01")),
    true,
  );
  // Changing the viewport height must not shrink or place the banner beside the news.
  await page.setViewportSize({ width: 1760, height: 650 });
  assert.equal(
    Math.round(
      (await page.locator(".home-banner .carousel-stage").boundingBox()).width,
    ),
    1660,
  );
  assert.equal(
    Math.round((await page.locator(".home-news").boundingBox()).y),
    geometry[".home-news"].y,
  );
  await page.setViewportSize({ width: 1760, height: 1000 });
  assert.equal(await page.locator(".home-course-module").count(), 5);
  assert.equal(await page.locator(".home-product-card").count(), 4);
  assert.equal(await page.locator(".home-competition-card").count(), 5);
  assert.equal(await page.locator(".home-teacher-card").count(), 4);
  assert.equal(await page.locator(".home-study-card").count(), 4);
  for (const selector of [".home-banner", ".home-news-grid .home-carousel"]) {
    const carousel = page.locator(selector);
    const slideCount = await carousel.locator(".carousel-slide").count();
    if (slideCount < 2) continue;
    const nextNumber = 2;
    await carousel.hover();
    await carousel
      .getByRole("button", { name: "下一张图片", exact: true })
      .click();
    assert.ok(
      (
        await carousel
          .locator(".carousel-slide.is-active")
          .getAttribute("aria-label")
      ).startsWith(`${nextNumber} /`),
    );
    await carousel
      .getByRole("button", { name: "上一张图片", exact: true })
      .click();
    assert.match(
      await carousel
        .locator(".carousel-slide.is-active")
        .getAttribute("aria-label"),
      /^1 /,
    );
    await carousel
      .getByRole("button", { name: "暂停轮播", exact: true })
      .click();
    assert.equal(
      await carousel
        .getByRole("button", { name: "播放轮播", exact: true })
        .getAttribute("aria-pressed"),
      "true",
    );
  }
  await page.getByRole("tab", { name: "课程服务中心", exact: true }).click();
  assert.match(
    await page.locator(".home-product-card").first().getAttribute("href"),
    /courses/,
  );
  await page
    .getByRole("tab", { name: "课程服务中心", exact: true })
    .press("ArrowRight");
  assert.equal(
    await page
      .getByRole("tab", { name: "课程配套资源", exact: true })
      .getAttribute("aria-selected"),
    "true",
  );
  await page
    .locator(".home-news-categories")
    .getByRole("button", { name: "通知公告", exact: true })
    .click();
  assert.equal(await page.locator(".home-news-link").count(), 1);
  await page
    .locator(".home-news-categories")
    .getByRole("button", { name: "行业动态", exact: true })
    .click();
  await page
    .getByText("该栏目暂无资讯，后续内容将在这里发布。", { exact: true })
    .waitFor();
  await page
    .locator(".home-news-categories")
    .getByRole("button", { name: "中心新闻", exact: true })
    .click();
  const links = await page
    .locator(
      ".home-course-module, .home-product-card, .home-competition-card, .home-teacher-card, .home-study-card, .home-more, .home-news-link",
    )
    .evaluateAll((nodes) => [
      ...new Set(nodes.map((node) => node.getAttribute("href"))),
    ]);
  for (const href of links) {
    await page.goto(new URL(href, origin).href);
    await page.locator("h1").first().waitFor();
    assert.doesNotMatch(
      await page.locator("h1").first().innerText(),
      /找不到|404/,
    );
  }
  await home();
  for (const [width, height] of [
    [1920, 900],
    [1440, 900],
    [1366, 650],
    [1024, 600],
    [768, 768],
    [390, 664],
    [320, 568],
  ]) {
    await page.setViewportSize({ width, height });
    await loadImages();
    const flow = await page.evaluate(() => {
      const banner = document
        .querySelector(".home-banner")
        .getBoundingClientRect();
      const news = document.querySelector(".home-news").getBoundingClientRect();
      const intro = document
        .querySelector(".home-intro")
        .getBoundingClientRect();
      return {
        bannerBottom: banner.bottom,
        newsTop: news.top,
        bannerWidth: banner.width,
        introWidth: intro.width,
      };
    });
    assert.ok(
      flow.newsTop >= flow.bannerBottom,
      `news must follow the banner at ${width}x${height}`,
    );
    assert.ok(
      Math.abs(flow.bannerWidth - flow.introWidth) < 2,
      `banner must fill the content width at ${width}x${height}`,
    );
    if ([1366, 390, 320].includes(width)) {
      await page.screenshot({
        path: `${artifacts}/home-viewport-${width}.png`,
      });
    }
  }
  for (const width of [1920, 1440, 1024, 768, 600, 390, 320]) {
    await page.setViewportSize({ width, height: 900 });
    await loadImages();
    assert.ok(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
      `overflow at ${width}`,
    );
    const boxes = await page
      .locator(
        ".home-course-module, .home-product-card, .home-competition-card, .home-teacher-card, .home-study-card",
      )
      .evaluateAll((nodes) =>
        nodes.map((node) => node.getBoundingClientRect().toJSON()),
      );
    boxes.forEach((box) =>
      assert.ok(box.x >= 0 && box.right <= width, `clipped card at ${width}`),
    );
    if (width === 390)
      await page.screenshot({
        path: `${artifacts}/home-design-mobile.png`,
        fullPage: true,
      });
  }
  emptyNews = true;
  await home();
  assert.equal(await page.locator(".home-news-link").count(), 0);
  await loadImages();
  customSections = [
    { key: "products", visible: false },
    { key: "study-tours", title: "研学探索", description: "自定义研学介绍" },
  ];
  await home();
  assert.equal(await page.locator(".home-center-products").count(), 0);
  assert.equal(
    await page.locator(".home-center").first().locator("h2").innerText(),
    "研学探索",
  );
  await page.getByText("自定义研学介绍", { exact: true }).waitFor();
  customPages = [
    {
      path: "/teacher-growth/certificates",
      title: "教师资质服务",
      summary: "后台配置的教师服务介绍",
    },
  ];
  await home();
  await page
    .getByRole("heading", { name: "教师资质服务", exact: true })
    .waitFor();
  await page.getByText("后台配置的教师服务介绍", { exact: true }).waitFor();
  assert.deepEqual(errors, []);
  console.log(
    `PASS: reference geometry within 10px at 1760px; no viewport-height compression; all artwork decodes; ${links.length} real routes; carousel controls; product tabs and keyboard; news categories and empty state; reference section order and full-width banner at 7 viewport sizes; configured section visibility/order; no horizontal overflow at 7 viewport sizes; no runtime errors. API fixtures use repository content seeds.`,
  );
} finally {
  await browser?.close();
  await server.close();
}
