<script setup>
import { computed, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import {
  LayoutDashboard,
  PanelsTopLeft,
  FileText,
  Newspaper,
  BookOpen,
  ClipboardList,
  Image,
  Users,
  Settings,
  ShoppingBag,
  Receipt,
  ScrollText,
  Bot,
  GraduationCap,
  Menu,
  LogOut,
  ArrowUpRight,
  Sparkles,
} from 'lucide-vue-next'
import { authStore } from '../stores/auth'
import { logout } from '../services/auth'
import { useUi } from '../composables/useUi'
import { site } from '../config/site'
import huichuangLogo from '../../img/brand/huichuang-logo.webp'
const route = useRoute()
const { go, notify } = useUi()
const expanded = ref(false)
const isAdmin = computed(() => authStore.user?.role === 'admin')
const groups = computed(() =>
  [
    {
      title: '概览',
      items: [{ label: '工作台', path: '/admin', icon: LayoutDashboard, admin: true }],
    },
    {
      title: '网站运营',
      items: [
        { label: '首页轮播', path: '/admin/content/banner', icon: PanelsTopLeft, admin: true },
        { label: '首页栏目', path: '/admin/content/section', icon: PanelsTopLeft, admin: true },
        { label: '页面与专题', path: '/admin/content/page', icon: FileText, admin: true },
        { label: '新闻资讯', path: '/admin/content/news', icon: Newspaper, admin: true },
      ],
    },
    {
      title: '教学与资源',
      items: [
        { label: '课程资源', path: '/admin/content/course', icon: BookOpen, admin: true },
        { label: '任务与批阅', path: '/admin/teaching', icon: ClipboardList },
        { label: '学习记录', path: '/admin/progress', icon: GraduationCap },
        { label: '作品审核', path: '/admin/works', icon: Sparkles, admin: true },
        { label: '用户与机构', path: '/admin/users', icon: Users },
        {
          label: '学校资料',
          path: '/admin/content/organization',
          icon: GraduationCap,
          admin: true,
        },
      ],
    },
    {
      title: '商品与购买',
      items: [
        { label: '商品管理', path: '/admin/content/product', icon: ShoppingBag, admin: true },
        { label: '购买订单', path: '/admin/orders', icon: Receipt, admin: true },
      ],
    },
    {
      title: '平台设置',
      items: [
        { label: '素材库', path: '/admin/media', icon: Image, admin: true },
        { label: '网站设置', path: '/admin/content/settings', icon: Settings, admin: true },
        { label: 'AI 服务', path: '/admin/ai', icon: Bot, admin: true },
        { label: '操作日志', path: '/admin/events', icon: ScrollText, admin: true },
      ],
    },
  ]
    .map((g) => ({ ...g, items: g.items.filter((i) => !i.admin || isAdmin.value) }))
    .filter((g) => g.items.length),
)
function active(path) {
  return path === '/admin'
    ? route.path === path
    : route.path === path || route.path.startsWith(path + '/')
}
async function signOut() {
  try {
    await logout()
    go('/login')
  } catch (e) {
    notify(e.message)
  }
}
</script>
<template>
  <div class="admin-shell">
    <a class="skip-link" href="#admin-main">跳转到管理内容</a>
    <aside :class="['admin-sidebar', { expanded }]">
      <RouterLink class="admin-brand" :to="isAdmin ? '/admin' : '/admin/teaching'">
        <img class="admin-brand-logo" :src="site.logo || huichuangLogo" :alt="site.name" />
        <small>{{ isAdmin ? '网站运营后台' : '教学工作台' }}</small>
      </RouterLink>
      <nav aria-label="管理导航">
        <section v-for="group in groups" :key="group.title">
          <p>{{ group.title }}</p>
          <RouterLink
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            :class="{ active: active(item.path) }"
            :aria-current="active(item.path) ? 'page' : undefined"
            @click="expanded = false"
          >
            <component :is="item.icon" :size="17" :stroke-width="1.6" />{{ item.label }}
          </RouterLink>
        </section>
      </nav>
      <RouterLink class="admin-return" to="/">查看网站 <ArrowUpRight :size="16" /></RouterLink>
    </aside>
    <div class="admin-workspace">
      <header class="admin-topbar">
        <button
          class="admin-menu-toggle"
          @click="expanded = !expanded"
          :aria-expanded="expanded"
          aria-label="管理导航"
        >
          <Menu :size="21" />
        </button>
        <span>管理中心 <span class="admin-divider">/</span> {{ route.name }}</span>
        <div class="admin-account">
          <RouterLink to="/account">{{ authStore.user?.name }}</RouterLink
          ><button @click="signOut"><LogOut :size="15" />退出</button>
        </div>
      </header>
      <main id="admin-main" class="admin-content" tabindex="-1">
        <p class="admin-scope-note">
          {{ authStore.user?.roleLabel }} · {{ authStore.user?.scopeLabel }}
        </p>
        <p v-if="authStore.sessionError" class="admin-error" role="alert">
          {{ authStore.sessionError }}
        </p>
        <slot />
      </main>
    </div>
  </div>
</template>
