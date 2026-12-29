import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// El proxy evita problemas de CORS: /api y /ws van al backend Spring Boot.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    host: true, // permite abrirlo desde el celular en la misma red (Sprint 2)
    proxy: {
      // Sprint 5: cada ruta va a su servicio (gana la primera que coincide).
      // En el Sprint 7 este reparto lo hará Nginx.
      '/api/camiones/posiciones': 'http://localhost:8080',
      '/api/camiones/metricas': 'http://localhost:8080',
      '/api/camiones': 'http://localhost:8081',
      '/api/rutas': 'http://localhost:8081',
      '/api/despachos': 'http://localhost:8081',
      '/api/notificaciones': 'http://localhost:8082',
      '/api': 'http://localhost:8080',
      '/ws': { target: 'ws://localhost:8080', ws: true },
    },
  },
})
