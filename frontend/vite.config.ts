import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import path from 'node:path'

// The dev server proxies the API so the browser sees a single origin, exactly like production
// (where Spring Boot serves the built app). Same-origin keeps cookie-based auth simple and safe.
export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': path.resolve(__dirname, 'src') },
  },
  server: {
    port: 5178,
    strictPort: true,
    proxy: {
      '/api': 'http://localhost:8088',
      '/actuator': 'http://localhost:8088',
    },
  },
  preview: { port: 5179, strictPort: true },
  build: {
    outDir: 'dist',
    sourcemap: false,
    rolldownOptions: {
      output: {
        // Framework code changes rarely; a separate chunk stays cached across app deploys.
        codeSplitting: {
          groups: [
            { name: 'react', test: /node_modules[\\/](react|react-dom|react-router|scheduler)[\\/]/, priority: 20 },
          ],
        },
      },
    },
  },
})
