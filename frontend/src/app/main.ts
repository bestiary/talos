import { createApp } from 'vue'
import { createPinia } from 'pinia'
import '@/shared/styles/main.css'
import App from './App.vue'
import { router } from './router'
import { configureApiClient } from './apiClient'
import { useAuthStore } from '@/modules/iam/store/authStore'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)

const authStore = useAuthStore(pinia)
configureApiClient(
  () => authStore.token,
  () => {
    authStore.clearSessionLocal()
    if (router.currentRoute.value.name !== 'login') {
      void router.push({ name: 'login' })
    }
  },
)

app.mount('#app')
