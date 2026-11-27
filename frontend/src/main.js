import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import './style.css'
import './styles/account.css'
import './styles/admin.css'
import './styles/portal.css'

createApp(App).use(router).mount('#app')
