import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    react(),
    tailwindcss(),
  ],
  server: {
    port: 5173,
    open: true, // Automatically opens browser when server starts
    proxy: {
      // Proxy API requests to Spring Cloud API Gateway during development
      '/api': {
        target: 'http://localhost:6063',
        changeOrigin: true,
        secure: false,
      },
      '/auth': {
        target: 'http://localhost:6063',
        changeOrigin: true,
        secure: false,
      },
      '/ws': {
        target: 'http://localhost:6063',
        changeOrigin: true,
        ws: true,
      },
    }
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (!id.includes('node_modules')) return;
          if (id.includes('react-router-dom') || id.includes('/react-dom/') || id.includes('/react/')) {
            return 'vendor';
          }
          if (id.includes('framer-motion') || id.includes('react-icons')) {
            return 'ui';
          }
          if (id.includes('axios')) {
            return 'http';
          }
        },
      },
    },
  },
  optimizeDeps: {
    include: ['react', 'react-dom', 'react-router-dom', 'axios', 'framer-motion', 'react-icons'],
  },
})