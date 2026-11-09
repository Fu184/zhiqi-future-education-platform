import { resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { existsSync } from 'node:fs'
import { staticFrontend } from '../frontend/scripts/static-server.mjs'

const directory = fileURLToPath(new URL('../production/frontend', import.meta.url))
if (!existsSync(resolve(directory, 'index.html'))) throw new Error('Generate the production package first')
const server = staticFrontend(directory, 3001).httpServer
server.listen(5173, '127.0.0.1', () => console.log('Local preview: http://localhost:5173/#/admin'))
server.on('error', error => { console.error(error.message); process.exitCode = 1 })
