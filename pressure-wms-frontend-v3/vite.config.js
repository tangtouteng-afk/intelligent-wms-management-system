import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'
import path from 'path'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const apiTarget = env.VITE_API_TARGET || 'http://127.0.0.1:8080'

  return {
    plugins: [
      vue(),
      AutoImport({
        dts: false,
        resolvers: [ElementPlusResolver()]
      }),
      Components({
        dts: false,
        resolvers: [ElementPlusResolver()]
      })
    ],
    css: {
      preprocessorOptions: {
        scss: {
          api: 'modern-compiler'
        }
      }
    },
    resolve: {
      alias: {
        '@': path.resolve(__dirname, 'src')
      }
    },
    server: {
      port: 9532,
      proxy: {
        '/api': {
          target: apiTarget,
          changeOrigin: true
        }
      }
    },
    build: {
      outDir: 'dist',
      rollupOptions: {
        output: {
          manualChunks(id) {
            if (!id.includes('node_modules')) return
            if (id.includes('@vue/') || /node_modules\/(vue|vue-router|pinia)\//.test(id)) return 'vendor-vue'
            if (id.includes('zrender/')) return 'chart-renderer'
            if (id.includes('echarts/')) return 'chart-core'
            // Let Rollup retain per-component lazy chunks for UI and chart modules.
          }
        }
      }
    }
  }
})
