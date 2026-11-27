// Real browser regression on an isolated H2 database; never touches backend/.env data.
import { createRequire } from 'node:module'
import { fileURLToPath } from 'node:url'
import { resolve } from 'node:path'
import { mkdirSync, existsSync } from 'node:fs'
import { spawn } from 'node:child_process'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'
import { pythonRuntime } from './python-runtime.mjs'
import { staticFrontend } from './static-server.mjs'
const require = createRequire(import.meta.url)
const root = fileURLToPath(new URL('..', import.meta.url))
let playwright
try {
  playwright = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
} catch {
  playwright = require(resolve(root, '../artifacts/browser-tools/node_modules/playwright'))
}
const previewDir = resolve(root, '../artifacts/browser')
mkdirSync(previewDir, { recursive: true })
const password = 'Browser-test-password-123'
const java = spawn(
  process.env.JAVA_EXECUTABLE || 'java',
  [
    '-jar',
    resolve(root, '../backend/target/education-platform-1.0.0.jar'),
    '--server.port=0',
    '--server.address=127.0.0.1',
    '--spring.profiles.active=dev',
    '--spring.datasource.url=jdbc:h2:mem:admin-browser;DB_CLOSE_DELAY=-1',
    '--spring.datasource.username=sa',
    '--spring.datasource.password=',
    '--spring.sql.init.schema-locations=classpath:schema.sql',
    '--app.production=false',
    '--app.public-origin=',
    '--app.bootstrap.enabled=true',
    '--app.bootstrap.phone=13800000000',
    '--app.bootstrap.name=验收管理员',
    `--app.bootstrap.password=${password}`,
    '--app.sms.mode=console',
    '--app.sms.secret=browser-only-secret',
    `--MEDIA_DIRECTORY=${resolve(previewDir, 'media')}`,
  ],
  { cwd: resolve(root, '../backend'), windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] },
)
let javaLog = '',
  javaPort,
  springPid,
  vite,
  browser,
  page
async function stopJava() {
  if (process.platform === 'win32' && (springPid || java.pid))
    await new Promise((done) => {
      const p = spawn('taskkill', ['/PID', String(springPid || java.pid), '/T', '/F'], {
        windowsHide: true,
        stdio: 'ignore',
      })
      p.once('exit', done)
      p.once('error', done)
    })
  java.kill()
}
try {
  await new Promise((done, reject) => {
    const timeout = setTimeout(
      () => reject(new Error(`Backend startup timeout: ${javaLog}`)),
      60000,
    )
    function capture(chunk) {
      javaLog = (javaLog + chunk.toString()).slice(-14000)
      const port = javaLog.match(/Tomcat started on port (\d+)/)
      if (port) javaPort = Number(port[1])
      const pid = javaLog.match(/Starting PlatformApplication .*? with PID (\d+)/)
      if (pid) springPid = Number(pid[1])
      if (javaPort && javaLog.includes('Platform API ready')) {
        clearTimeout(timeout)
        done()
      }
    }
    java.stdout.on('data', capture)
    java.stderr.on('data', capture)
    java.once('error', reject)
    java.once('exit', (code) => {
      clearTimeout(timeout)
      reject(new Error(`Backend exited ${code}: ${javaLog}`))
    })
  })
  vite = process.env.SMOKE_STATIC_DIRECTORY
    ? staticFrontend(resolve(root, process.env.SMOKE_STATIC_DIRECTORY), javaPort)
    : await createServer({
        configFile: false,
        root,
        plugins: [vue(), pythonRuntime()],
        optimizeDeps: {
          include: [
            'three',
            'three/addons/controls/OrbitControls.js',
            'three/addons/exporters/STLExporter.js',
          ],
        },
        server: {
          host: '127.0.0.1',
          port: 0,
          proxy: { '/api': { target: `http://127.0.0.1:${javaPort}`, changeOrigin: false } },
        },
      })
  await vite.listen()
  const origin = `http://127.0.0.1:${vite.httpServer.address().port}`
  const edge = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
  browser = await playwright.chromium.launch({
    headless: true,
    ...(process.env.BROWSER_EXECUTABLE
      ? { executablePath: process.env.BROWSER_EXECUTABLE }
      : existsSync(edge)
        ? { executablePath: edge }
        : {}),
  })
  const context = await browser.newContext({ viewport: { width: 1440, height: 1000 } })
  page = await context.newPage()
  page.setDefaultTimeout(15000)
  const errors = []
  page.on('pageerror', (e) => errors.push(e.message))
  page.on('console', (msg) => {
    if (msg.type() === 'error') console.error('Browser:', msg.text())
    if (msg.type() === 'warning' && msg.text().includes('[Vue warn]')) errors.push(msg.text())
  })
  const api = async (path, method = 'GET', data) => {
    const r = await context.request.fetch(origin + '/api' + path, {
      method,
      ...(data === undefined ? {} : { data }),
    })
    assert.ok(r.ok(), `${path}: ${await r.text()}`)
    return r.json()
  }
  const personalPasswords = new Map()
  async function login(phone) {
    await page.goto(origin + '/#/login')
    await page.getByLabel('手机号', { exact: true }).fill(phone)
    await page.getByLabel('密码', { exact: true }).fill(personalPasswords.get(phone) || password)
    const response = page.waitForResponse(
      (r) => r.url().endsWith('/api/auth/login') && r.request().method() === 'POST',
    )
    await page.getByRole('button', { name: '登录平台', exact: true }).click()
    const loginResponse = await response
    assert.ok(loginResponse.ok(), `Login: ${await loginResponse.text()}`)
    await page.waitForURL((url) => !url.hash.startsWith('#/login'))
    const user = (await loginResponse.json()).user
    if (user.passwordChangeRequired) {
      await heading('账户设置')
      const replacement = 'Personal-browser-password-456'
      await page
        .getByLabel('原密码', { exact: true })
        .fill(personalPasswords.get(phone) || password)
      await page.getByLabel('新密码', { exact: true }).fill(replacement)
      await page.getByLabel('确认新密码', { exact: true }).fill(replacement)
      await page.getByRole('button', { name: '保存密码', exact: true }).click()
      await page.getByText('密码已修改，其他会话已失效', { exact: true }).waitFor()
      personalPasswords.set(phone, replacement)
      if (user.home !== '/account')
        await page.getByRole('button', { name: '进入我的工作台' }).click()
      await page.waitForURL((url) => url.hash === '#' + user.home)
    }
  }
  async function logout() {
    const exit = page.getByRole('button', { name: /^退出(登录)?$/ }).first()
    if (!(await exit.isVisible())) await page.locator('.portal-account > button').click()
    await page
      .getByRole('button', { name: /^退出(登录)?$/ })
      .first()
      .click()
    await heading('登录你的账号')
  }
  async function heading(title) {
    await page.getByRole('heading', { name: title, exact: true }).first().waitFor()
  }
  async function publish(item) {
    return api(`/admin/content/${item.id}/publish`, 'POST', { version: item.version })
  }
  await login('13800000000')
  await heading('工作台')
  await page.getByRole('button', { name: '导入现有内容为草稿' }).click()
  await page.getByText(/已导入 43 条草稿/).waitFor()
  await page.goto(origin + '/#/admin/content/news/new')
  await heading('新增新闻资讯')
  await page.getByLabel('标题', { exact: true }).fill('浏览器验收新闻')
  await page.getByLabel('内容标识', { exact: true }).fill('browser-news')
  await page.getByLabel('正文', { exact: true }).fill('这是一条通过后台编辑并发布的验收新闻。')
  await page.getByRole('button', { name: '保存草稿', exact: true }).click()
  await heading('编辑新闻资讯')
  await page.getByRole('button', { name: '预览内容' }).click()
  await heading('浏览器验收新闻')
  await page.getByRole('button', { name: '继续编辑' }).click()
  await page.getByRole('button', { name: '发布到网站' }).click()
  await page.getByRole('button', { name: '确定', exact: true }).click()
  await page.getByText('已发布到网站', { exact: true }).waitFor()
  await page.goto(origin + '/#/news')
  await page.getByRole('heading', { name: '浏览器验收新闻', exact: true }).click()
  await page.getByText('这是一条通过后台编辑并发布的验收新闻。').waitFor()
  await page.getByRole('button', { name: '关闭', exact: true }).click()
  await page.goto(origin + '/#/admin/content/banner/new')
  await heading('新增首页轮播')
  await page.getByLabel('标题', { exact: true }).fill('验收轮播')
  await page.getByLabel('内容标识', { exact: true }).fill('browser-banner')
  await page.locator('.admin-asset-field input[type=file]').setInputFiles({
    name: 'browser-banner.png',
    mimeType: 'image/png',
    buffer: Buffer.from(
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aBv0AAAAASUVORK5CYII=',
      'base64',
    ),
  })
  await page.waitForFunction(() =>
    document.querySelector('.admin-asset-field input[readonly]')?.value.startsWith('/api/media/'),
  )
  await page.getByRole('button', { name: '保存草稿', exact: true }).click()
  await heading('编辑首页轮播')
  await page.screenshot({ path: resolve(previewDir, 'admin-editor-desktop.png'), fullPage: true })
  await page.getByRole('button', { name: '发布到网站' }).click()
  await page.getByRole('button', { name: '确定', exact: true }).click()
  await page.getByText('已发布到网站', { exact: true }).waitFor()
  const courseList = await api('/admin/content?kind=course')
  const courseDetail = await api(`/admin/content/${courseList.items[0].id}`)
  const course = await api(`/admin/content/${courseDetail.id}`, 'PUT', {
    kind: 'course',
    slug: courseDetail.slug,
    sortOrder: 0,
    version: courseDetail.version,
    data: {
      ...courseDetail.draft,
      chapters: [{ title: '验收章节', body: '真实保存的章节正文', video: '', attachment: '' }],
    },
  })
  await publish(course)
  const product = await api('/admin/content', 'POST', {
    kind: 'product',
    slug: 'browser-product',
    sortOrder: 0,
    data: { title: '浏览器学习权益', description: '人工确认后开通全站学习', priceFen: 6800 },
  })
  await publish(product)
  const createUser = async (phone, name, role, extra = {}) =>
    (await api('/users', 'POST', { phone, name, password, role, ...extra })).user
  const principal = await createUser('13900000100', '验收校长', 'principal', {
    teacherQuota: 2,
    studentQuota: 4,
  })
  const teacher = await createUser('13900000101', '验收老师', 'teacher', {
    parentId: principal.id,
    studentQuota: 2,
  })
  const student = await createUser('13900000102', '验收学生', 'learner', { parentId: teacher.id })
  await createUser('13900000103', '验收购买用户', 'ordinary')
  await createUser('13900000104', '验收政府账号', 'government')
  for (const path of [
    '/admin',
    '/admin/content/banner',
    '/admin/content/section',
    '/admin/content/page',
    '/admin/content/news',
    '/admin/content/course',
    '/admin/content/product',
    '/admin/content/settings',
    '/admin/content/organization',
    '/admin/media',
    '/admin/teaching',
    '/admin/progress',
    '/admin/works',
    '/admin/orders',
    '/admin/events',
    '/admin/ai',
    '/admin/users',
  ]) {
    await page.goto(origin + '/#' + path)
    await page.locator('main h1').first().waitFor()
    assert.equal(await page.locator('.admin-error').count(), 0, path)
  }
  await page.goto(origin + '/#/admin')
  await heading('工作台')
  assert.ok(
    await page
      .locator('.admin-workspace')
      .evaluate((el) => el.getBoundingClientRect().width > 1100),
    'Desktop workspace unexpectedly narrow',
  )
  await page.screenshot({
    path: resolve(previewDir, 'admin-dashboard-desktop.png'),
    fullPage: true,
  })
  await page.setViewportSize({ width: 390, height: 844 })
  await page.screenshot({ path: resolve(previewDir, 'admin-dashboard-mobile.png'), fullPage: true })
  assert.ok(
    await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    'Admin mobile overflow',
  )
  await page.getByRole('button', { name: '管理导航', exact: true }).click()
  await page.getByRole('link', { name: '素材库', exact: true }).click()
  await heading('素材库')
  await page.setViewportSize({ width: 1440, height: 1000 })
  await logout()
  await login('13900000100')
  await heading('任务与批阅')
  assert.equal(await page.getByRole('link', { name: '首页轮播', exact: true }).count(), 0)
  await page.goto(origin + '/#/admin/users')
  await heading('用户管理')
  await page.locator('.users-table tbody tr').first().waitFor()
  assert.equal(await page.locator('.users-table tbody tr').count(), 2)
  await logout()
  await login('13900000101')
  await page.goto(origin + '/#/admin/teaching')
  await heading('任务与批阅')
  await page.getByRole('button', { name: '布置任务', exact: true }).click()
  await page.getByLabel('任务名称', { exact: true }).fill('浏览器验收作业')
  await page.getByLabel('任务要求', { exact: true }).fill('请提交你的学习记录')
  await page
    .locator('.admin-student-options label')
    .filter({ hasText: '验收学生' })
    .locator('input')
    .check()
  await page.getByRole('button', { name: '发布任务', exact: true }).click()
  await page.getByText('任务已分配给学生', { exact: true }).waitFor()
  const tasks = await api('/teaching/tasks')
  assert.equal(tasks.total, 1)
  await logout()
  await login('13900000102')
  await page.goto(origin + '/#/tasks')
  await heading('学习任务与作业')
  await page.getByRole('button', { name: '填写与提交' }).click()
  await page.getByLabel('作业内容', { exact: true }).fill('已经完成验收作业')
  await page.getByRole('button', { name: '提交给老师', exact: true }).click()
  await page.getByText('作业已提交，等待老师批阅', { exact: true }).waitFor()
  await page.goto(origin + '/#/learn/' + course.id)
  await heading(course.draft.title)
  await page.getByText('真实保存的章节正文', { exact: true }).waitFor()
  await page.getByRole('button', { name: '标记本章已完成' }).click()
  await page.getByRole('button', { name: '取消完成标记' }).waitFor()
  await page.goto(origin + '/#/create')
  await page.getByLabel('积木 3', { exact: true }).fill('移动 30 步')
  await page.getByRole('button', { name: '运行预览', exact: true }).click()
  await page.getByText('积木运行完成', { exact: true }).waitFor()
  assert.match(await page.getByTestId('block-position').textContent(), /X 270/)
  await page.getByRole('button', { name: 'Python 编程 Python', exact: true }).click()
  await page
    .getByLabel('Python 代码编辑器')
    .fill('import math\nname = input()\nprint(name, math.isqrt(81))')
  await page.getByLabel('Python 程序输入').fill('Zhiqi')
  await page.getByRole('button', { name: '运行 Python', exact: true }).click()
  await page.waitForFunction(
    () =>
      [...document.querySelectorAll('button')].some(
        (b) => b.textContent === '运行 Python' && !b.disabled,
      ),
    undefined,
    { timeout: 60000 },
  )
  assert.match(await page.getByTestId('python-output').textContent(), /Zhiqi 9/)
  const isolatedCode = `from js import fetch, Object\nfrom pyodide.ffi import to_js\ntry:\n    response = await fetch(${JSON.stringify(origin + '/api/auth/me')}, to_js({'credentials': 'include'}, dict_converter=Object.fromEntries))\n    print('UNEXPECTED_SESSION_ACCESS')\nexcept Exception:\n    print('SESSION_ACCESS_BLOCKED')`
  await page.getByLabel('Python 代码编辑器').fill(isolatedCode)
  await page.getByRole('button', { name: '运行 Python', exact: true }).click()
  await page
    .getByTestId('python-output')
    .filter({ hasText: 'SESSION_ACCESS_BLOCKED' })
    .waitFor({ timeout: 60000 })
  assert.doesNotMatch(
    await page.getByTestId('python-output').textContent(),
    /UNEXPECTED_SESSION_ACCESS/,
  )
  await page.getByLabel('Python 代码编辑器').fill('while True:\n    pass')
  await page.getByRole('button', { name: '运行 Python', exact: true }).click()
  await page.getByRole('button', { name: '停止运行', exact: true }).click()
  await page.getByTestId('python-output').filter({ hasText: '运行已停止' }).waitFor()
  await page.getByRole('button', { name: '运行 Python', exact: true }).waitFor({ state: 'visible' })
  await page.getByRole('button', { name: '三维设计 CAD', exact: true }).click()
  await page.getByRole('button', { name: '添加长方体', exact: true }).click()
  await page.getByLabel('X 位置', { exact: true }).fill('15')
  const download = page.waitForEvent('download')
  await page.getByRole('button', { name: '导出 STL', exact: true }).click()
  assert.equal((await download).suggestedFilename(), 'design.stl')
  await page.screenshot({ path: resolve(previewDir, 'creator-cad.png'), fullPage: true })
  await page.getByLabel('作品名称').fill('浏览器验收作品')
  await page.getByRole('button', { name: '保存并提交审核' }).click()
  await heading('我的作品')
  await page.getByRole('heading', { name: '浏览器验收作品' }).waitFor()
  await page.getByRole('button', { name: '编辑并重新提交' }).click()
  await page.getByRole('img', { name: '三维设计预览' }).waitFor()
  await page.getByLabel('X 位置', { exact: true }).waitFor()
  assert.equal(await page.getByLabel('X 位置', { exact: true }).inputValue(), '15')
  await logout()
  await login('13900000101')
  await page.goto(origin + '/#/admin/teaching')
  await heading('任务与批阅')
  await page.getByRole('button', { name: '查看作业' }).click()
  await page.getByRole('button', { name: '查看与批阅' }).click()
  await page.getByLabel('分数', { exact: true }).fill('95')
  await page.getByLabel('老师反馈', { exact: true }).fill('完成得很好')
  await page.getByRole('button', { name: '保存批阅结果' }).click()
  await page.getByText('批阅结果已保存', { exact: true }).waitFor()
  await logout()
  await login('13900000103')
  await page.goto(origin + '/#/shop')
  await page.getByRole('button', { name: '创建购买订单 →' }).click()
  await heading('我的订单')
  await page.getByRole('button', { name: '提交购买凭证', exact: true }).click()
  await page.getByLabel('实际交易或购买凭证编号').fill('BROWSER-MANUAL-001')
  await page.getByRole('button', { name: '提交核实', exact: true }).click()
  await page.getByText('凭证已提交，请等待核实', { exact: true }).waitFor()
  await logout()
  await login('13800000000')
  await page.goto(origin + '/#/admin/orders')
  await page.getByRole('button', { name: '查看与处理' }).click()
  await page.getByLabel('我已核对内容和处理结果').check()
  await page.getByRole('button', { name: '保存处理结果' }).click()
  await page.getByText('处理结果已保存', { exact: true }).waitFor()
  await page.goto(origin + '/#/admin/works')
  await page.getByRole('button', { name: '查看与审核' }).click()
  await page.getByLabel('推荐展示').check()
  await page.getByLabel('我已核对内容和处理结果').check()
  await page.getByRole('button', { name: '保存处理结果' }).click()
  await page.getByText('处理结果已保存', { exact: true }).waitFor()
  await page.screenshot({ path: resolve(previewDir, 'admin-works-desktop.png'), fullPage: true })
  await logout()
  await login('13900000104')
  await heading('科技教育 · 数据概览')
  await page.goto(origin + '/#/admin')
  await heading('科技教育 · 数据概览')
  await logout()
  await page.goto(origin + '/#/news')
  await page.getByRole('heading', { name: '浏览器验收新闻' }).waitFor()
  await page.goto(origin + '/#/works')
  await page.getByRole('heading', { name: '浏览器验收作品' }).waitFor()
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto(origin + '/#/login')
  await page.getByText('了解用户身份与权限', { exact: true }).click()
  assert.ok(
    await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    'Login mobile overflow',
  )
  await page.getByLabel('手机号', { exact: true }).fill('13900000102')
  await page.getByLabel('密码', { exact: true }).fill('Incorrect-password')
  await page.getByRole('button', { name: '登录平台', exact: true }).click()
  await page.getByRole('alert').filter({ hasText: '手机号、密码错误或账号已停用' }).waitFor()
  await login('13900000102')
  await heading('学习中心')
  await page.goto(origin + '/#/account')
  await page.getByRole('heading', { name: '账户设置', exact: true }).waitFor()
  await page.getByLabel('姓名 / 昵称', { exact: true }).fill('验收学生新姓名')
  await page.getByRole('button', { name: '保存个人资料' }).click()
  await page.getByText('个人资料已更新', { exact: true }).waitFor()
  await page.screenshot({ path: resolve(previewDir, 'account-mobile.png'), fullPage: true })
  assert.ok(
    await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    'Account mobile overflow',
  )
  const otherTab = await context.newPage()
  await otherTab.goto(origin + '/#/account')
  await otherTab.getByRole('heading', { name: '账户设置', exact: true }).waitFor()
  await otherTab
    .getByRole('button', { name: /^退出(登录)?$/ })
    .first()
    .click()
  await page.waitForURL((url) => url.hash.startsWith('#/login'))
  await otherTab.close()
  assert.deepEqual(errors, [])
  console.log(
    'Admin browser smoke passed: content, role onboarding, teaching, learning, Python execution, block execution, CAD export, works, manual orders, government isolation, desktop and mobile.',
  )
} catch (error) {
  if (page)
    await page
      .screenshot({ path: resolve(previewDir, 'admin-failure.png'), fullPage: true })
      .catch(() => {})
  throw error
} finally {
  await browser?.close()
  await vite?.close()
  await stopJava()
}
