import { spawn } from 'node:child_process'
import { resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
const root = fileURLToPath(new URL('../..', import.meta.url))
const origin = 'https://production.example.test'
const child = spawn(
  'java',
  [
    '-jar',
    resolve(root, 'backend/target/education-platform-1.0.0.jar'),
    '--spring.config.import=',
    '--spring.profiles.active=prod',
    '--server.address=127.0.0.1',
    '--server.port=0',
    '--spring.datasource.url=jdbc:h2:mem:production-smoke;DB_CLOSE_DELAY=-1',
    '--spring.datasource.username=sa',
    '--spring.datasource.password=',
    '--spring.sql.init.schema-locations=classpath:schema.sql',
    '--app.public-origin=' + origin,
    '--app.sms.mode=disabled',
    '--app.bootstrap.enabled=true',
    '--app.bootstrap.phone=13800000000',
    '--app.bootstrap.password=Production-test-only-123!',
    '--app.bootstrap.name=Production smoke',
    '--AI_WEBHOOK_URL=',
    '--AI_WEBHOOK_TOKEN=',
    '--MEDIA_DIRECTORY=' + resolve(root, 'artifacts/production-media'),
  ],
  { cwd: root, windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] },
)
let log = '',
  port,
  timer
try {
  await new Promise((done, reject) => {
    timer = setTimeout(() => reject(new Error('Production startup timed out')), 60000)
    const output = (chunk) => {
      log = (log + chunk).slice(-14000)
      port = log.match(/Tomcat started on port (\d+)/)?.[1]
      if (port && log.includes('Platform API ready')) done()
    }
    child.stdout.on('data', output)
    child.stderr.on('data', output)
    child.once('error', reject)
    child.once('exit', () => reject(new Error(log)))
  })
  clearTimeout(timer)
  async function request(path, method = 'GET', cookie, body, requestOrigin = origin) {
    return fetch(`http://127.0.0.1:${port}/api${path}`, {
      method,
      headers: {
        Origin: requestOrigin,
        ...(cookie ? { Cookie: cookie } : {}),
        ...(body ? { 'Content-Type': 'application/json' } : {}),
      },
      ...(body ? { body: JSON.stringify(body) } : {}),
    })
  }
  const options = await (await request('/auth/options')).json()
  assert.equal(options.registrationAvailable, false)
  assert.equal((await request('/auth/sms', 'POST', null, { phone: '13900000000' })).status, 503)
  assert.equal(
    (
      await request('/auth/register', 'POST', null, {
        phone: '13900000000',
        name: 'No registration',
        password: 'Strong-test-password',
        code: '123456',
      })
    ).status,
    503,
  )
  const login = await request('/auth/login', 'POST', null, {
    phone: '13800000000',
    password: 'Production-test-only-123!',
  })
  assert.equal(login.status, 200)
  assert.match(login.headers.get('set-cookie'), /Secure/)
  assert.match(login.headers.get('set-cookie'), /HttpOnly/)
  let cookie = login.headers.get('set-cookie').split(';')[0]
  assert.equal((await request('/admin/dashboard', 'GET', cookie)).status, 403)
  const changed = await request('/auth/password', 'POST', cookie, {
    oldPassword: 'Production-test-only-123!',
    newPassword: 'Personal-production-test-456!',
  })
  assert.equal(changed.status, 200)
  cookie = changed.headers.get('set-cookie').split(';')[0]
  assert.equal((await request('/admin/dashboard', 'GET', cookie)).status, 200)
  assert.equal(
    (
      await request(
        '/auth/profile',
        'PATCH',
        cookie,
        { name: 'blocked' },
        'https://attacker.example',
      )
    ).status,
    403,
  )
  console.log(
    'Production smoke passed: prod profile, disabled registration, secure cookies, initial password change, dashboard and origin checks.',
  )
} finally {
  clearTimeout(timer)
  if (process.platform === 'win32')
    await new Promise((done) => {
      const stop = spawn('taskkill', ['/PID', String(child.pid), '/T', '/F'], {
        windowsHide: true,
        stdio: 'ignore',
      })
      stop.once('exit', done)
      stop.once('error', done)
    })
  child.kill()
}
