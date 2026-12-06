import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/modules/iam/store/authStore'
import LoginView from '@/modules/iam/views/LoginView.vue'
import DesktopShellView from '@/modules/desktop-os/views/DesktopShellView.vue'
import StandaloneWindowView from '@/modules/desktop-os/views/StandaloneWindowView.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: LoginView,
      meta: { public: true },
    },
    {
      path: '/',
      name: 'desktop',
      component: DesktopShellView,
    },
    {
      path: '/window/:serviceId',
      name: 'standalone-window',
      component: StandaloneWindowView,
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/',
    },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (!auth.initialized) {
    await auth.bootstrap()
  }

  if (to.meta.public) {
    if (auth.isAuthenticated && to.name === 'login') {
      return { name: 'desktop' }
    }
    return true
  }

  if (!auth.isAuthenticated) {
    return { name: 'login' }
  }
  return true
})
