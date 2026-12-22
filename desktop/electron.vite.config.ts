import { resolve } from 'node:path'
import { defineConfig, externalizeDepsPlugin } from 'electron-vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig({
  main: {
    plugins: [externalizeDepsPlugin()],
    // Maintainer/self-hoster values are injected at build time only and never
    // committed. Open-source defaults: panel.example.com and no identity.
    define: {
      'process.env.VAHID_PANEL_BASE': JSON.stringify(process.env.VAHID_PANEL_BASE || ''),
      'process.env.VAHID_MOBILE_IDENTITY': JSON.stringify(process.env.VAHID_MOBILE_IDENTITY || '')
    }
  },
  preload: { plugins: [externalizeDepsPlugin()] },
  renderer: {
    plugins: [react(), tailwindcss()],
    resolve: { alias: { '@': resolve(__dirname, 'src/renderer/src') } }
  }
})
