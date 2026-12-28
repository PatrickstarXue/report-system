import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// P6(E-3)：前端自身响应安全头。生产部署（nginx/ingress）需配置同等响应头。
const securityHeaders = {
  'X-Content-Type-Options': 'nosniff',
  'X-Frame-Options': 'DENY',
  'Referrer-Policy': 'no-referrer',
  'Permissions-Policy': 'geolocation=(), microphone=(), camera=(), payment=()',
  // 主题初始化脚本已外置到 /theme-boot.js，脚本无需 unsafe-inline；样式由组件运行时注入故保留 style unsafe-inline
  'Content-Security-Policy': [
    "default-src 'self'",
    "script-src 'self'",
    "style-src 'self' 'unsafe-inline'",
    "img-src 'self' data: blob:",
    "font-src 'self' data:",
    "connect-src 'self' ws: wss:",
    "object-src 'none'",
    "base-uri 'self'",
    "frame-ancestors 'none'",
    "form-action 'self'"
  ].join('; ')
}

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 8080,
    headers: securityHeaders,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8890',
        changeOrigin: true
      }
    }
  },
  preview: {
    headers: securityHeaders
  }
})
