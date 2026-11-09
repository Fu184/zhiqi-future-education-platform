import { readFileSync, createReadStream } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { createRequire } from 'node:module'
const require = createRequire(import.meta.url)
const runtime = dirname(require.resolve('pyodide/package.json'))
const files = [
  'pyodide.mjs',
  'pyodide.asm.mjs',
  'pyodide.asm.wasm',
  'python_stdlib.zip',
  'pyodide-lock.json',
]
export function pythonRuntime() {
  return {
    name: 'local-python-runtime',
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const name = req.url?.split('?')[0].split('/python-runtime/')[1]
        if (!req.url?.includes('/python-runtime/') || !files.includes(name)) return next()
        res.setHeader('Access-Control-Allow-Origin', '*')
        res.setHeader(
          'Content-Type',
          name.endsWith('.wasm')
            ? 'application/wasm'
            : name.endsWith('.js') || name.endsWith('.mjs')
              ? 'text/javascript'
              : name.endsWith('.json')
                ? 'application/json'
                : 'application/zip',
        )
        createReadStream(resolve(runtime, name)).pipe(res)
      })
    },
    generateBundle() {
      for (const name of files)
        this.emitFile({
          type: 'asset',
          fileName: `python-runtime/${name}`,
          source: readFileSync(resolve(runtime, name)),
        })
    },
  }
}
