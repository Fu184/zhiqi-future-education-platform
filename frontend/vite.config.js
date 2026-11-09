import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { pythonRuntime } from './scripts/python-runtime.mjs'

export default defineConfig({
  base: process.env.GITHUB_PAGES === 'true' ? '/zhiqi-future-education-platform/' : '/',
  plugins: [vue(), pythonRuntime()],
  optimizeDeps: {
    include: [
      'three',
      'three/addons/controls/OrbitControls.js',
      'three/addons/exporters/STLExporter.js',
    ],
  },
  server: { host: '0.0.0.0', proxy: { '/api': 'http://127.0.0.1:3001' } },
})
