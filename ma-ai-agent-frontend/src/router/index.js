import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  {
    path: '/',
    name: 'Home',
    component: () => import('../views/Home.vue'),
    meta: {
      title: '首页 - 麻先森电力 AI 平台',
      description: '麻先森电力 AI 平台提供电力行业知识库问答与电力交易决策 Agent 两大能力'
    }
  },
  {
    path: '/power/kb',
    name: 'PowerKb',
    component: () => import('../views/PowerKb.vue'),
    meta: {
      title: '电力行业知识库 - 麻先森电力 AI 平台',
      description: '电力行业知识库问答：电价政策、市场规则、绿电绿证、需求响应与并网接入'
    }
  },
  {
    path: '/power/trade',
    name: 'PowerTrade',
    component: () => import('../views/PowerTrade.vue'),
    meta: {
      title: '电力交易决策助手 - 麻先森电力 AI 平台',
      description: '电力交易决策 Agent：取数、校验、测算、结论四步推演，辅助交易申报决策'
    }
  },
  // 兼容旧链接，避免书签失效
  { path: '/love-master', redirect: '/power/kb' },
  { path: '/super-agent', redirect: '/power/trade' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 全局导航守卫，设置文档标题
router.beforeEach((to, from, next) => {
  // 设置页面标题
  if (to.meta.title) {
    document.title = to.meta.title
  }
  next()
})

export default router
