import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import * as cesiumModule from 'vite-plugin-cesium'
// import babel from '@rolldown/plugin-babel'

const cesium = (cesiumModule as any).default ?? cesiumModule

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    react(),
    cesium()
    // babel({ presets: [reactCompilerPreset()] }),
  ],
})
