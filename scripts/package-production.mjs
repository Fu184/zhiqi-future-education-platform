import { copyFileSync, cpSync, existsSync, mkdirSync, readFileSync, readdirSync, rmSync, statSync, writeFileSync, realpathSync } from 'node:fs'
import { dirname, relative, resolve, sep } from 'node:path'
import { fileURLToPath } from 'node:url'
import { createHash } from 'node:crypto'

const root = realpathSync(fileURLToPath(new URL('..', import.meta.url)))
const release = resolve(root, 'production')
const marker = resolve(release, '.release-generated')
const jar = resolve(root, 'backend/target/education-platform-1.0.0.jar')
const frontend = resolve(root, 'frontend/dist')
if (!existsSync(jar) || !existsSync(resolve(frontend, 'index.html'))) throw new Error('Run backend mvn verify and frontend npm run build first')
if (existsSync(release) && !existsSync(marker)) throw new Error('Refusing to overwrite an unrecognized production directory')
function inside(path) {
  const target = resolve(path)
  if (!target.startsWith(release + sep) || release !== resolve(root, 'production')) throw new Error(`Unsafe output path: ${target}`)
  if (existsSync(target) && !realpathSync(target).startsWith(release + sep)) throw new Error(`Unsafe linked output path: ${target}`)
  return target
}
mkdirSync(resolve(release, 'backend'), { recursive: true })
writeFileSync(marker, 'Managed runtime files; preserve backend/.env and backend/data.\n')
const staticOutput = inside(resolve(release, 'frontend'))
if (existsSync(staticOutput)) rmSync(staticOutput, { recursive: true, force: true })
cpSync(frontend, staticOutput, { recursive: true })
copyFileSync(jar, inside(resolve(release, 'backend/platform.jar')))
for (const [source, target] of [['production.env.example', 'backend/.env.example'], ['README.md', 'README.md'], ['nginx.conf', 'nginx.conf'], ['start.ps1', 'start.ps1'], ['start.sh', 'start.sh']]) {
  const dest = inside(resolve(release, target)); mkdirSync(dirname(dest), { recursive: true }); copyFileSync(resolve(root, 'deploy', source), dest)
}
cpSync(resolve(root, 'deploy/licenses'), inside(resolve(release, 'licenses')), { recursive: true })
const licenses = [['vue', 'LICENSE'], ['vue-router', 'LICENSE'], ['lucide-vue-next', 'LICENSE'], ['three', 'LICENSE']]
for (const [pkg, file] of licenses) copyFileSync(resolve(root, 'frontend/node_modules', pkg, file), inside(resolve(release, 'licenses', `${pkg}-LICENSE`)))
const manifest = []
function scan(path) {
  for (const entry of readdirSync(path, { withFileTypes: true })) {
    const full = resolve(path, entry.name), name = relative(release, full).split(sep).join('/')
    if (entry.isSymbolicLink()) throw new Error(`Unexpected symlink: ${name}`)
    if (name === 'backend/data' || name === 'backend/.env' || name === 'SHA256SUMS' || name === '.release-generated') continue
    if (entry.isDirectory()) scan(full)
    else { if (/\.(map|log|original)$/.test(name) || /(^|\/)(node_modules|src|test|tests|target)(\/|$)/.test(name)) throw new Error(`Non-runtime file: ${name}`); manifest.push(`${createHash('sha256').update(readFileSync(full)).digest('hex')}  ${name}`) }
  }
}
scan(release)
writeFileSync(resolve(release, 'SHA256SUMS'), manifest.sort().join('\n') + '\n')
const bytes = manifest.reduce((sum, line) => sum + statSync(resolve(release, line.slice(66))).size, 0)
console.log(`Production package: ${release}; ${manifest.length} runtime files; ${(bytes / 1024 / 1024).toFixed(1)} MiB. No live data or credentials copied.`)
