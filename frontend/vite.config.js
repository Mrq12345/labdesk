import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  base: '/',
  build: {
    outDir: '../src/main/resources/static',
    emptyOutDir: true,
    assetsDir: 'assets',
  },
  server: {
    port: 5174,
    proxy: {
      '/api': 'http://127.0.0.1:18080',
    },
  },
})
