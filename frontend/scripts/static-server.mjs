// Test-only server for the built production files, mirroring the Nginx routes.
import { createServer, request } from 'node:http'
import { createReadStream, existsSync, statSync } from 'node:fs'
import { extname, resolve, sep } from 'node:path'
export function staticFrontend(directory, backendPort) {
  const root = resolve(directory)
  const mime = {
    '.html': 'text/html',
    '.js': 'text/javascript',
    '.mjs': 'text/javascript',
    '.css': 'text/css',
    '.wasm': 'application/wasm',
    '.json': 'application/json',
    '.zip': 'application/zip',
    '.webp': 'image/webp',
    '.png': 'image/png',
    '.jpg': 'image/jpeg',
    '.svg': 'image/svg+xml',
  }
  const server = createServer((req, res) => {
    if (req.url.startsWith('/api/')) {
      const proxy = request(
        {
          hostname: '127.0.0.1',
          port: backendPort,
          path: req.url,
          method: req.method,
          headers: req.headers,
        },
        (upstream) => {
          res.writeHead(upstream.statusCode, upstream.headers)
          upstream.pipe(res)
        },
      )
      proxy.on('error', () => {
        res.writeHead(502)
        res.end()
      })
      req.pipe(proxy)
      return
    }
    let path
    try {
      path = resolve(root, '.' + decodeURIComponent(new URL(req.url, 'http://test').pathname))
    } catch {
      res.writeHead(400)
      res.end()
      return
    }
    if (path === root) path = resolve(root, 'index.html')
    if (!path.startsWith(root + sep) || !existsSync(path) || !statSync(path).isFile()) {
      res.writeHead(404)
      res.end()
      return
    }
    res.setHeader('Content-Type', mime[extname(path)] || 'application/octet-stream')
    if (req.url.startsWith('/python-runtime/')) res.setHeader('Access-Control-Allow-Origin', '*')
    createReadStream(path).pipe(res)
  })
  return {
    httpServer: server,
    listen: () => new Promise((done) => server.listen(0, '127.0.0.1', done)),
    close: () => new Promise((done) => server.close(done)),
  }
}
