// Read-only UI fixtures: no database changes or real SMS requests.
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
const root = fileURLToPath(new URL("../frontend/", import.meta.url));
const artifacts = fileURLToPath(
  new URL("../artifacts/portal-layout/", import.meta.url),
);
mkdirSync(artifacts, { recursive: true });
const seeds = JSON.parse(
  readFileSync(
    new URL(
      "../backend/src/main/resources/content-seeds.json",
      import.meta.url,
    ),
    "utf8",
  ),
);
const topics = [
  ...readFileSync(
    new URL("../frontend/src/data/homeSections.js", import.meta.url),
    "utf8",
  ).matchAll(/path: '([^']+)'/g),
].map((match) => match[1]);
const paths = [
  ...new Set([
    "/news",
    "/courses",
    "/works",
    "/shop",
    "/organization",
    "/about",
    "/contact",
    "/faculty",
    "/course-intro",
    "/join",
    "/assistant",
    "/privacy",
    "/site-notice",
    "/training",
    "/competitions/coaching",
    ...topics,
  ]),
];
const server = await createServer({
  root,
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
    viewport: { width: 1440, height: 1000 },
    reducedMotion: "reduce",
  });
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  let registrationAvailable = true,
    optionsFailure = false,
    loginCalls = 0,
    smsCalls = 0;
  await page.route("**/api/**", async (route) => {
    const url = new URL(route.request().url());
    if (url.pathname === "/api/auth/me")
      return route.fulfill({ status: 401, json: { message: "请先登录" } });
    if (url.pathname === "/api/auth/options")
      return route.fulfill(
        optionsFailure
          ? { status: 503, json: { message: "暂不可用" } }
          : {
              json: {
                registrationAvailable,
                roles: [
                  {
                    role: "learner",
                    label: "学生",
                    scope: "自己的学习与作品记录",
                  },
                ],
              },
            },
      );
    if (url.pathname === "/api/auth/login") {
      loginCalls++;
      return route.fulfill({
        status: 400,
        json: { message: "手机号或密码错误，请重试" },
      });
    }
    if (url.pathname === "/api/auth/sms") {
      smsCalls++;
      return route.fulfill({ json: { retryAfter: 60 } });
    }
    if (url.pathname === "/api/public/works")
      return route.fulfill({ json: { items: [], total: 0 } });
    if (url.pathname === "/api/public/ai-status")
      return route.fulfill({
        json: { configured: false, message: "尚未配置" },
      });
    if (url.pathname === "/api/public/content") {
      const kind = url.searchParams.get("kind");
      const items = ["news", "course"].includes(kind)
        ? seeds
            .filter((item) => item.kind === kind)
            .map((item) => ({ ...item.data, id: item.slug }))
        : [];
      return route.fulfill({ json: items });
    }
    return route.fulfill({ json: [] });
  });
  async function visit(path) {
    const destination = `${origin}/#${path}`;
    if (page.url() === destination) await page.reload();
    else await page.goto(destination);
    await page.locator("#portal-main").waitFor();
    await page
      .locator(path === "/login" ? ".auth-form" : "main h1")
      .first()
      .waitFor();
  }
  async function checkBounds(label) {
    const violations = await page.evaluate(() => {
      const selectors =
        ".header-inner, .portal-nav-link, .portal-subnav, .page-banner, .toolbar, .auth-card, .auth-form, .auth-form input, .topic-list-item, .footer-main, .site-information-page, .published-page";
      return [...document.querySelectorAll(selectors)]
        .filter((node) => node.checkVisibility())
        .flatMap((node) => {
          const rect = node.getBoundingClientRect();
          return rect.left < -1 || rect.right > innerWidth + 1
            ? [
                `${node.className}: ${Math.round(rect.left)}..${Math.round(rect.right)}`,
              ]
            : [];
        });
    });
    assert.deepEqual(violations, [], label);
  }
  for (const width of [1440, 1024, 768, 390, 320]) {
    await page.setViewportSize({ width, height: 1000 });
    for (const path of paths) {
      await visit(path);
      assert.equal(
        await page.locator('nav[aria-label="当前位置"]').count(),
        1,
        `one breadcrumb: ${path}`,
      );
      await checkBounds(`${width}px ${path}`);
      if (
        width === 1440 &&
        ["/news", "/courses", "/teacher-growth", "/privacy"].includes(path)
      )
        await page.screenshot({
          path: `${artifacts}/${path.slice(1)}-desktop.png`,
          fullPage: true,
        });
    }
    await visit("/login");
    await page.getByRole("button", { name: "注册账号", exact: true }).waitFor();
    await checkBounds(`${width}px login`);
    if ([1440, 390].includes(width))
      await page.screenshot({
        path: `${artifacts}/login-${width}.png`,
        fullPage: true,
      });
    await page.getByRole("button", { name: "注册账号", exact: true }).click();
    await page.getByLabel("确认密码", { exact: true }).waitFor();
    await checkBounds(`${width}px registration`);
    await page.getByText("了解用户身份与权限", { exact: true }).click();
    await checkBounds(`${width}px expanded help`);
    if ([1440, 390].includes(width))
      await page.screenshot({
        path: `${artifacts}/register-${width}.png`,
        fullPage: true,
      });
  }
  // Mobile navigation, submenu touch operation, Escape and focus restoration.
  await visit("/news");
  const menu = page.getByRole("button", { name: "展开导航", exact: true });
  await menu.click();
  await page.getByRole("button", { name: "新闻资讯下拉菜单" }).click();
  await checkBounds("mobile submenu");
  await page
    .locator(".portal-subnav")
    .filter({ visible: true })
    .getByRole("button", { name: "通知公告" })
    .click();
  await page.waitForURL("**/#/news?section=announcements");
  assert.equal(await page.locator("#portal-navigation").isVisible(), false);
  await menu.click();
  await page.getByRole("button", { name: "新闻资讯下拉菜单" }).focus();
  await page.keyboard.press("Escape");
  await page.keyboard.press("Escape");
  assert.equal(await page.locator("#portal-navigation").isVisible(), false);
  assert.equal(
    await page
      .locator(".portal-menu-button")
      .evaluate((el) => el === document.activeElement),
    true,
  );
  // The form preserves validation, failed-login feedback, password visibility and SMS cooldown.
  await visit("/login");
  await page.getByLabel("手机号", { exact: true }).fill("13800138000");
  await page.getByLabel("密码", { exact: true }).fill("Test-password-123");
  await page.getByRole("button", { name: "显示密码", exact: true }).click();
  assert.equal(
    await page.getByLabel("密码", { exact: true }).getAttribute("type"),
    "text",
  );
  await page.getByRole("button", { name: "登录平台", exact: true }).click();
  await page
    .getByRole("alert")
    .filter({ hasText: "手机号或密码错误" })
    .waitFor();
  assert.equal(loginCalls, 1);
  await page.getByRole("button", { name: "注册账号", exact: true }).click();
  assert.equal(
    await page.getByLabel("密码", { exact: true }).getAttribute("type"),
    "password",
  );
  await page.getByLabel("姓名 / 昵称", { exact: true }).fill("布局验收");
  await page.getByLabel("确认密码", { exact: true }).fill("Different-password");
  await page.getByRole("button", { name: "获取验证码", exact: true }).click();
  await page.getByRole("button", { name: /秒后重发/ }).waitFor();
  assert.equal(smsCalls, 1);
  await page.getByLabel("短信验证码", { exact: true }).fill("123456");
  await page.getByRole("button", { name: "验证并注册", exact: true }).click();
  await page
    .getByRole("alert")
    .filter({ hasText: "两次输入的密码不一致" })
    .waitFor();
  registrationAvailable = false;
  await visit("/login");
  await page.getByText("公开注册暂未开放，请联系管理员获取账号。").waitFor();
  assert.equal(
    await page.getByRole("button", { name: "注册账号", exact: true }).count(),
    0,
  );
  optionsFailure = true;
  await visit("/login");
  await page
    .getByRole("alert")
    .filter({ hasText: "无法加载注册状态" })
    .waitFor();
  optionsFailure = false;
  registrationAvailable = true;
  await page.getByRole("button", { name: "重试", exact: true }).click();
  await page.getByRole("button", { name: "注册账号", exact: true }).waitFor();
  assert.deepEqual(errors, []);
  console.log(
    `PASS: ${paths.length} public pages at 5 widths; consistent breadcrumbs; login/registration/help bounds; mobile navigation and keyboard focus; login errors; password visibility; SMS cooldown; registration availability and retry. No real SMS sent.`,
  );
} finally {
  await browser?.close();
  await server.close();
}
