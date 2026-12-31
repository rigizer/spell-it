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
    // Vite 기본값(Chrome 111, Safari 16.4 이상)보다 오래된 브라우저에서는 문법 오류로 흰 화면이 된다.
    // three.js 에 필요한 WebGL2 를 쓸 수 있는 Safari 15 와 비슷한 시기의 버전까지 낮춘다
    target: ['chrome94', 'edge94', 'firefox93', 'safari15', 'ios15'],
  },
});
