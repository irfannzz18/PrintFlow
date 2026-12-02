import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { resolve } from 'node:path';

export default defineConfig({
  plugins: [react()],
  server: {
    host: '0.0.0.0',
    proxy: {
      '/api': 'http://localhost:8787',
      '/socket.io': { target: 'http://localhost:8787', ws: true }
    }
  },
  build: {
    rollupOptions: {
      input: {
        customer: resolve(__dirname, 'index.html'),
        connector: resolve(__dirname, 'connector.html')
      }
    }
  }
});