import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
// 顺序：基础层 → 主题层，主题文件只覆盖 token
import './assets/styles/tokens.css'
import './assets/styles/themes/classic.css'
import './assets/styles/themes/linear.css'
import './assets/styles/themes/glass.css'
import './assets/styles/themes/jade.css'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'
import App from './App.vue'
import router from './router'
import { applyTheme, readTheme } from './utils/theme'
import { installGlassPointer } from './utils/glassPointer'

applyTheme(readTheme())
installGlassPointer()

const app = createApp(App)
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}
app.use(ElementPlus, { locale: zhCn })
app.use(router)
app.mount('#app')
