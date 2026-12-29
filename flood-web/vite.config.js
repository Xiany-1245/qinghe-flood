import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const backend = 'http://127.0.0.1:8080'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    strictPort: true,
    // 工作台样本来自一期模型的输入和检验结果。
    fs: {
      allow: ['.', '../results/event4_validation.csv', '../flood-engine/src/test/resources/events/event4.csv'],
    },
    proxy: {
      '/api': backend,
      '/health': backend,
      '/ws': { target: backend, ws: true },
    },
  },
})
