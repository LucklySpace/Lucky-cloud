import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'
import vueDevTools from 'vite-plugin-vue-devtools'

/** main.ts 已全量引入 element-plus 样式，关闭按需样式避免重复 chunk 与 504 Outdated Optimize Dep */
const elementPlusResolver = ElementPlusResolver({ importStyle: false })

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')

  return {
    base: env.VITE_APP_ROUTE_BASE || '/',
    plugins: [
      vue(),
      ...(mode === 'development' ? [vueDevTools()] : []),
      // ElementPlus(),
      AutoImport({
        imports: ['vue', 'vue-router', 'pinia', 'vue-i18n'],
        resolvers: [elementPlusResolver],
        dts: 'src/auto-imports.d.ts',
        vueTemplate: true
      }),
      Components({
        dirs: ['src/components'],
        resolvers: [elementPlusResolver],
        dts: 'src/components.d.ts'
      })
    ],
    resolve: {
      //设置别名
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
        'vue-i18n': 'vue-i18n/dist/vue-i18n.cjs.js'
      },
      extensions: [".mjs", ".js", ".ts", ".jsx", ".tsx", ".json", ".vue", ".xml"]
    },
    optimizeDeps: {
      // 启动时预构建页面级懒加载依赖，避免首次导航时 dep 版本漂移引发 504 与动态 import 失败
      include: [
        'vue',
        'vue-router',
        'pinia',
        'vue-i18n',
        'element-plus',
        '@element-plus/icons-vue',
        'axios',
        'dayjs'
      ]
    },
    server: {
      host: '0.0.0.0',
      allowedHosts: true,
      port: 5173,
      open: false,
      warmup: {
        clientFiles: [
          './src/main.ts',
          './src/router/index.ts',
          './src/router/view-modules.ts',
          './src/layouts/AdminLayout.vue'
        ]
      },
      proxy: {
        '/api': {
          target: env.VITE_API_PROXY_TARGET || env.VITE_API_BASE_URL || 'http://localhost:8080',
          changeOrigin: true
        },
        '/auth': {
          target: env.VITE_API_PROXY_TARGET || env.VITE_API_BASE_URL || 'http://localhost:8080',
          changeOrigin: true
        }
      }
    },
    preview: {
      host: '0.0.0.0',
      port: 4173
    },
    css: {
      preprocessorOptions: {}
    },
    build: {
      target: 'es2020',
      sourcemap: mode !== 'production',
      cssCodeSplit: true,
      reportCompressedSize: true,
      chunkSizeWarningLimit: 600,
      modulePreload: {
        resolveDependencies(_filename, deps) {
          return deps.filter((dep) => !/\/en-US-/.test(dep))
        }
      },
      rollupOptions: {
        input: {
          main: fileURLToPath(new URL('./index.html', import.meta.url))
        },
        output: {
          manualChunks(id) {
            if (!id.includes('node_modules')) {
              return
            }
            if (id.includes('vue-router') || id.includes('pinia') || id.includes('vue-i18n') || /\/vue\//.test(id)) {
              return 'vue-vendor'
            }
          }
        }
      }
    }
  }
})
