<script setup>
import { computed, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { site } from '../config/site'
import { ChevronDown, Search, UserRound } from 'lucide-vue-next'
import { authStore as store } from '../stores/auth'
import { nav } from '../config/portal'
import { homeSections } from '../data/homeSections'
import { platform } from '../stores/platform'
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
const { route, page, go, notify, isNavActive } = useUi()
const openMenu = ref(null)
const copyrightYear = new Date().getFullYear()
watch(
  () => route.fullPath,
  () => {
    openMenu.value = null
  },
)
function navigate(path) {
  openMenu.value = null
  return go(path)
}
function closeMenu(event) {
  openMenu.value = null
  event.currentTarget.querySelector('.portal-nav-toggle')?.focus()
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
  <div :class="['site-shell', { 'home-layout': page === '/' }]">
    <a class="skip-link" href="#portal-main">跳转到主要内容</a>
    <header v-if="store.user?.role !== 'government'" class="site-header portal-header">
      <div class="header-inner container">
        <button class="brand" @click="navigate('/')" aria-label="返回首页">
          <img v-if="site.logo" :src="site.logo" :alt="site.name" class="portal-custom-logo" />
          <span v-else class="brand-mark"
            ><span></span><span></span><span></span><span></span
          ></span>
          <span class="brand-copy"
            ><strong>{{ site.name || '智启未来' }}</strong
            ><small>科技教育云平台</small></span
          >
        </button>
        <p class="header-motto">{{ site.motto || '让每一个奇思妙想都有发生的可能' }}</p>
        <div class="header-actions">
          <button class="icon-button header-search" title="搜索课程" @click="navigate('/courses')">
            <Search :size="19" />
          </button>
          <button
            class="login-action"
            @click="navigate(store.user ? landingPage(store.user) : '/login')"
          >
            <UserRound :size="17" /><span>{{ store.user?.name || '登录 / 注册' }}</span>
          </button>
          <button v-if="store.user" class="login-action" @click="navigate('/account')">账户</button>
          <button v-if="store.user?.canLearn" class="login-action" @click="navigate('/learning')">
            学习
          </button>
          <button
            v-if="store.user && ['ordinary', 'learner'].includes(store.user.role)"
            class="login-action"
            @click="navigate('/orders')"
          >
            订单
          </button>
          <button v-if="store.user" class="login-action" @click="signOut">退出</button>
        </div>
      </div>
      <nav class="portal-navigation" aria-label="主导航">
        <div class="container portal-nav-list">
          <div
            v-for="(item, index) in visibleNav"
            :key="item.label"
            class="portal-nav-item"
            @pointerenter="
              $event.pointerType === 'mouse' && (openMenu = item.children ? item.path : null)
            "
            @pointerleave="$event.pointerType === 'mouse' && (openMenu = null)"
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
      <p v-if="store.sessionError" class="container form-error" role="alert">
        {{ store.sessionError }}
      </p>
      <slot />
    </main>

    <footer v-if="page !== '/login' && store.user?.role !== 'government'" class="footer">
      <div class="container footer-main">
        <div>
          <div class="footer-brand">
            <span class="brand-mark"><span></span><span></span><span></span><span></span></span
            ><strong>智启未来</strong>
          </div>
          <p>科技赋能教育，创意点亮未来。<br />和每一位探索者一起，拥抱无限可能。</p>
        </div>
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

<style scoped>
.portal-custom-logo {
  width: 44px;
  height: 44px;
  object-fit: contain;
  flex: none;
}
.footer-information {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 24px;
  padding-bottom: 22px;
  color: #6d7c8d;
  font-size: 12px;
  line-height: 1.8;
}
.footer-notices {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px 20px;
}
.footer-notices a:hover,
.footer-information a:hover {
  color: #214f7d;
  text-decoration: underline;
  text-underline-offset: 3px;
}

.footer-brand {
  color: #243c5c;
}
.portal-header {
  position: relative;
  background: #fff;
  box-shadow: none;
}
.header-inner {
  height: auto;
  min-height: 92px;
  padding-block: 20px;
  gap: 24px;
}
.header-motto {
  margin: 0 auto 0 24px;
  color: #778397;
  font-size: 14px;
  letter-spacing: 2px;
}
.header-actions {
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 10px;
}
.login-action {
  color: #2367b5;
  border-color: #dce7f4;
  border-radius: 2px;
}
.login-action:hover {
  background: #edf5ff;
}
.portal-navigation {
  background: var(--brand-primary);
  color: #fff;
  border-top: 1px solid var(--brand-primary);
  border-bottom: 1px solid var(--brand-deep);
}
.portal-nav-list {
  width: min(1232px, calc(100% - 32px));
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px;
  padding-block: 3px;
}
.portal-nav-link {
  border: 0;
  background: transparent;
  color: #fff;
  font-size: clamp(13px, 0.98vw, 15px);
  font-weight: 600;
  line-height: 1.5;
  white-space: nowrap;
  padding: 10px 8px;
  border-radius: 0;
  transition:
    color 0.2s,
    background 0.2s;
}
.portal-nav-heading.active,
.portal-nav-heading:hover {
  color: #fff;
  background: var(--brand-deep);
}
.portal-nav-item {
  position: relative;
  flex: 1 0 auto;
}
.portal-nav-heading {
  display: flex;
  justify-content: center;
  align-items: center;
  border-radius: 0;
}
.portal-nav-heading.active .portal-nav-link,
.portal-nav-heading:hover .portal-nav-link {
  color: inherit;
}
.portal-nav-toggle {
  display: flex;
  align-items: center;
  align-self: stretch;
  padding: 6px;
  border: 0;
  background: transparent;
  color: inherit;
}
.portal-nav-toggle[aria-expanded='true'] svg {
  transform: rotate(180deg);
}
.portal-subnav {
  position: absolute;
  top: 100%;
  left: 0;
  z-index: 35;
  min-width: max(100%, 150px);
  padding: 8px;
  border: 1px solid #dce8f5;
  border-radius: 0;
  background: #fff;
  box-shadow: 0 10px 24px #243c5c1a;
}
.portal-subnav button {
  display: block;
  width: 100%;
  padding: 10px 12px;
  border: 0;
  border-radius: 0;
  background: transparent;
  color: #243c5c;
  text-align: left;
  white-space: nowrap;
  font-size: 14px;
}
.portal-subnav button:hover,
.portal-subnav button:focus-visible,
.portal-subnav button.active {
  color: #176cc3;
  background: #edf5ff;
}
.skip-link {
  position: absolute;
  top: -60px;
  left: 20px;
  z-index: 40;
  padding: 10px;
  background: #fff;
  color: #176cc3;
}
.skip-link:focus {
  top: 8px;
}
@media (max-width: 1000px) {
  .header-motto {
    display: none;
  }
}
@media (max-width: 600px) {
  .header-inner {
    min-height: 80px;
    padding-block: 16px;
    gap: 12px;
    flex-wrap: wrap;
  }
  .brand-copy strong {
    font-size: 19px;
  }
  .header-actions {
    gap: 6px;
    margin-left: auto;
  }
  .login-action span {
    display: inline;
  }
  .header-search {
    display: none;
  }
  .login-action {
    padding: 8px 10px;
    font-size: 12px;
  }
  .portal-nav-list {
    gap: 4px;
    padding-block: 10px;
  }
  .portal-nav-link {
    font-size: 13px;
    padding: 8px 10px;
  }
}
@media (prefers-reduced-motion: reduce) {
  .portal-nav-link {
    transition: none;
  }
}
</style>
