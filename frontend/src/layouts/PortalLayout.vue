<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { site } from '../config/site'
import { ChevronDown, ChevronRight, Menu, Search, UserRound, X } from 'lucide-vue-next'
import { authStore as store } from '../stores/auth'
import { nav, navGroups } from '../config/portal'
import { homeSections } from '../data/homeSections'
import { platform } from '../stores/platform'
import huichuangLogo from '../../img/brand/huichuang-logo.webp'
import followQr from '../../img/brand/follow-qr.png'
import '../styles/home-frame.css'
const visibleNav = computed(() =>
  nav
    .filter((item) => {
      const section = homeSections.find(
        (s) => s.path === item.path || (s.id === 'courses' && item.path === '/courses'),
      )
      return !section || platform.sections.find((c) => c.key === section.id)?.visible !== false
    })
    .map((item) => {
      const section = homeSections.find((s) => s.path === item.path)
      const config = section && platform.sections.find((c) => c.key === section.id)
      return {
        ...item,
        label: config?.title || item.label,
        children: item.children?.map((child) => ({
          ...child,
          label: platform.pages.find((p) => p.path === child.path)?.title || child.label,
        })),
      }
    }),
)
import { useUi } from '../composables/useUi'
import { landingPage, logout } from '../services/auth'
const { route, page, go, notify, isNavActive, mobileOpen } = useUi()
const openMenu = ref(null)
const accountOpen = ref(false)
function closeAccount(event) {
  accountOpen.value = false
  event.currentTarget.querySelector('button')?.focus()
}
function closeMobileMenu() {
  mobileOpen.value = false
  document.querySelector('.portal-menu-button')?.focus()
}
function dismissMenus(event) {
  if (!event.target.closest('.portal-account')) accountOpen.value = false
  if (!event.target.closest('.portal-nav-item')) openMenu.value = null
}
function previewMenu(event, item) {
  if (event.pointerType === 'mouse' && window.matchMedia('(min-width: 761px)').matches)
    openMenu.value = item.children ? item.path : null
}
function dismissPreview(event) {
  if (event.pointerType === 'mouse' && window.matchMedia('(min-width: 761px)').matches)
    openMenu.value = null
}
onMounted(() => document.addEventListener('click', dismissMenus))
onUnmounted(() => document.removeEventListener('click', dismissMenus))
const pageTitle = computed(
  () =>
    platform.pages.find((item) => item.path === page.value)?.title ||
    String(route.name || '页面')
      .split('-')
      .at(-1),
)
const breadcrumbParent = computed(() => {
  const section = homeSections.find((item) => item.items.some((child) => child.path === page.value))
  if (section) return { path: section.path, label: section.title }
  if (page.value.startsWith('/learn/')) return { path: '/courses', label: '教学中心' }
  return visibleNav.value.find(
    (item) =>
      item.path !== '/' && item.path !== page.value && navGroups[item.path]?.includes(page.value),
  )
})
const copyrightYear = new Date().getFullYear()
watch(
  () => route.fullPath,
  () => {
    openMenu.value = null
    accountOpen.value = false
  },
)
function navigate(path) {
  openMenu.value = null
  return go(path)
}
function closeMenu(event) {
  if (openMenu.value) {
    openMenu.value = null
    event.currentTarget.querySelector('.portal-nav-toggle')?.focus()
  } else if (mobileOpen.value) closeMobileMenu()
}
function isLinkActive(path) {
  const [pathname, query] = path.split('?')
  if (route.path !== pathname) return false
  return query
    ? route.query.section === new URLSearchParams(query).get('section')
    : !route.query.section
}
async function signOut() {
  try {
    await logout()
    go('/login')
  } catch (error) {
    notify(error.message)
  }
}
</script>
<template>
  <div :class="['site-shell', { 'home-layout': page === '/', 'auth-layout': page === '/login' }]">
    <a class="skip-link" href="#portal-main">跳转到主要内容</a>
    <header v-if="store.user?.role !== 'government'" class="site-header portal-header">
      <div class="header-inner container">
        <button class="brand" @click="navigate('/')" aria-label="返回首页">
          <img
            :src="site.logo || huichuangLogo"
            :alt="site.logo ? site.name : '慧创教育 HUICHUANG EDUCATION'"
            class="portal-custom-logo"
          />
        </button>
        <p class="header-motto">{{ site.motto || '让每一个奇思妙想都成为可能' }}</p>
        <div class="header-actions">
          <button class="icon-button header-search" title="搜索课程" @click="navigate('/courses')">
            <Search :size="19" />
          </button>
          <div
            v-if="store.user"
            class="portal-account"
            @focusout="
              !$event.currentTarget.contains($event.relatedTarget) && (accountOpen = false)
            "
            @keydown.esc.stop.prevent="closeAccount"
          >
            <button
              class="login-action"
              :aria-expanded="accountOpen"
              aria-controls="portal-account-menu"
              @click="accountOpen = !accountOpen"
            >
              <UserRound :size="17" /><span>{{ store.user.name }}</span
              ><ChevronDown :size="14" />
            </button>
            <div
              v-if="accountOpen"
              id="portal-account-menu"
              class="portal-subnav portal-account-menu"
            >
              <button @click="navigate(landingPage(store.user))">个人中心</button>
              <button @click="navigate('/account')">账户设置</button>
              <button v-if="store.user.canLearn" @click="navigate('/learning')">我的学习</button>
              <button
                v-if="['ordinary', 'learner'].includes(store.user.role)"
                @click="navigate('/orders')"
              >
                我的订单
              </button>
              <button @click="signOut">退出登录</button>
            </div>
          </div>
          <button v-else-if="page !== '/login'" class="login-action" @click="navigate('/login')">
            <UserRound :size="17" /><span>登录 / 注册</span>
          </button>
          <RouterLink v-else class="auth-return" to="/"
            >返回首页 <ChevronRight :size="15"
          /></RouterLink>
          <button
            class="portal-menu-button"
            :aria-label="mobileOpen ? '收起导航' : '展开导航'"
            :aria-expanded="mobileOpen"
            aria-controls="portal-navigation"
            @click="mobileOpen = !mobileOpen"
          >
            <X v-if="mobileOpen" :size="22" /><Menu v-else :size="22" />
          </button>
        </div>
      </div>
      <nav
        id="portal-navigation"
        :class="['portal-navigation', { 'is-expanded': mobileOpen }]"
        aria-label="主导航"
        @keydown.esc="closeMobileMenu"
      >
        <div class="container portal-nav-list">
          <div
            v-for="(item, index) in visibleNav"
            :key="item.label"
            class="portal-nav-item"
            @pointerenter="previewMenu($event, item)"
            @pointerleave="dismissPreview"
            @focusout="!$event.currentTarget.contains($event.relatedTarget) && (openMenu = null)"
            @keydown.esc.stop.prevent="closeMenu"
          >
            <div :class="['portal-nav-heading', { active: isNavActive(item) }]">
              <button
                class="portal-nav-link"
                :aria-current="isLinkActive(item.path) ? 'page' : undefined"
                @click="navigate(item.path)"
              >
                {{ item.label }}
              </button>
              <button
                v-if="item.children"
                class="portal-nav-toggle"
                :aria-label="`${item.label}下拉菜单`"
                :aria-expanded="openMenu === item.path"
                :aria-controls="`portal-subnav-${index}`"
                @click="openMenu = openMenu === item.path ? null : item.path"
              >
                <ChevronDown :size="14" />
              </button>
            </div>
            <div
              v-if="item.children"
              v-show="openMenu === item.path"
              :id="`portal-subnav-${index}`"
              class="portal-subnav"
              :aria-label="`${item.label}下级栏目`"
            >
              <button
                v-for="child in item.children"
                :key="child.path"
                :class="{ active: isLinkActive(child.path) }"
                :aria-current="isLinkActive(child.path) ? 'page' : undefined"
                @click="navigate(child.path)"
              >
                {{ child.label }}
              </button>
            </div>
          </div>
        </div>
      </nav>
    </header>

    <main id="portal-main" tabindex="-1">
      <nav
        v-if="page !== '/' && page !== '/login' && store.user?.role !== 'government'"
        class="container portal-breadcrumb"
        aria-label="当前位置"
      >
        <RouterLink to="/">首页</RouterLink><ChevronRight :size="14" />
        <template v-if="breadcrumbParent"
          ><RouterLink :to="breadcrumbParent.path">{{ breadcrumbParent.label }}</RouterLink
          ><ChevronRight :size="14"
        /></template>
        <span aria-current="page">{{ pageTitle }}</span>
      </nav>
      <p v-if="store.sessionError" class="container form-error" role="alert">
        {{ store.sessionError }}
      </p>
      <slot />
    </main>

    <footer v-if="page !== '/login' && store.user?.role !== 'government'" class="footer">
      <div class="container footer-main">
        <div>
          <div class="footer-brand">
            <img
              :src="site.logo || huichuangLogo"
              :alt="site.logo ? site.name : '慧创教育'"
              class="footer-logo"
            />
          </div>
          <p>科技赋能教育，创意点亮未来。<br />和每一位探索者一起，拥抱无限可能。</p>
        </div>
        <figure class="footer-follow">
          <img :src="followQr" alt="扫码关注慧创教育" width="160" height="160" loading="lazy" />
          <figcaption>扫码关注我们</figcaption>
        </figure>
        <div class="footer-links">
          <div>
            <strong>探索平台</strong><button @click="navigate('/courses')">教学中心</button
            ><button @click="navigate('/create')">创作中心</button
            ><button @click="navigate('/works')">作品展示</button>
          </div>
          <div>
            <strong>关于我们</strong><button @click="navigate('/about')">平台介绍</button
            ><button @click="navigate('/news')">新闻资讯</button
            ><button @click="navigate('/contact')">联系我们</button>
          </div>
          <div>
            <strong>更多服务</strong><button @click="navigate('/organization')">学校与机构</button
            ><button @click="navigate('/shop')">商品与课程</button
            ><button v-if="store.user?.role === 'admin'" @click="navigate('/admin')">
              管理后台
            </button>
          </div>
        </div>
      </div>
      <div
        class="container footer-information"
        v-if="site.operator || site.phone || site.email || site.address"
      >
        <span v-if="site.operator">运营单位：{{ site.operator }}</span>
        <a v-if="site.phone" :href="`tel:${site.phone.replace(/[^+0-9-]/g, '')}`"
          >联系电话：{{ site.phone }}</a
        >
        <a v-if="site.email" :href="`mailto:${site.email}`">联系邮箱：{{ site.email }}</a>
        <span v-if="site.address">地址：{{ site.address }}</span>
      </div>
      <div class="container footer-bottom">
        <span>© {{ copyrightYear }} {{ site.name }}</span>
        <nav class="footer-notices" aria-label="网站说明">
          <RouterLink to="/privacy">隐私说明</RouterLink>
          <RouterLink to="/site-notice">网站使用说明</RouterLink>
          <a
            v-if="site.icp"
            href="https://beian.miit.gov.cn/"
            target="_blank"
            rel="noopener noreferrer"
            >{{ site.icp }}</a
          >
          <a
            v-if="site.policeRecord"
            href="https://www.beian.gov.cn/"
            target="_blank"
            rel="noopener noreferrer"
            >{{ site.policeRecord }}</a
          >
        </nav>
      </div>
    </footer>
  </div>
</template>
