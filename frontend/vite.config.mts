import { fileURLToPath } from 'node:url';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  // .env 의 REACT_APP_* 값만 번들에 포함한다
  envPrefix: 'REACT_APP_',
  server: {
    port: 3000,
    proxy: {
      '/api': { target: 'http://localhost:8080', ws: true },
      '/ai': { target: 'http://localhost:5000', rewrite: (path) => path.replace(/^\/ai/, '') },
    },
  },
  build: {
    // nginx 가 /static/ 을 장기 캐시하고, CI 는 build/ 를 이미지에 담는다
    outDir: 'build',
    assetsDir: 'static',
  },
});
