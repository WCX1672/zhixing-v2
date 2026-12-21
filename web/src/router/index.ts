import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/chat' },
    { path: '/login', name: 'login', component: () => import('@/pages/Login.vue') },
    { path: '/chat', name: 'chat', component: () => import('@/pages/Chat.vue') },
    { path: '/learning', name: 'learning', component: () => import('@/pages/Learning.vue') },
    { path: '/orders', name: 'orders', component: () => import('@/pages/Orders.vue') },
    { path: '/coupons', name: 'coupons', component: () => import('@/pages/Coupons.vue') },
    { path: '/points', name: 'points', component: () => import('@/pages/Points.vue') },
    {
      path: '/admin',
      name: 'admin',
      component: () => import('@/pages/Admin.vue'),
      meta: { admin: true }
    }
  ]
})

const ADMIN_ROLES = ['TEACHER', 'ADMIN']

router.beforeEach((to) => {
  const token = localStorage.getItem('token')
  if (!token && to.name !== 'login') {
    return { name: 'login' }
  }
  if (token && to.name === 'login') {
    return { name: 'chat' }
  }
  // 管理端由路由守卫拦一层，真正的权限校验在服务端（BFF + 各域 AdminGuard）
  if (to.meta.admin && !ADMIN_ROLES.includes(localStorage.getItem('role') ?? '')) {
    return { name: 'chat' }
  }
  return true
})

export default router