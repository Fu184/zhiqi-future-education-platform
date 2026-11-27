<script setup>
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ArrowRight } from 'lucide-vue-next'
import HomeHero from '../components/home/HomeHero.vue'
import { demoStore as store } from '../stores/demo'
import { homeCourseModules, homeSections } from '../data/homeSections'
import { platform } from '../stores/platform'
import { homeNewsSections, matchesNewsCategory, newsSections } from '../config/portal'
import {
  hotTopics,
  courseArtwork,
  productResources,
  competitionArtwork,
  teacherArtwork,
  studyArtwork,
} from '../data/homeAssets'

const visibleSections = computed(() =>
  homeSections
    .map((section, index) => {
      const config = platform.sections.find((item) => item.key === section.id)
      const configuredIndex = platform.sections.findIndex((item) => item.key === section.id)
      return {
        ...section,
        title: config?.title || section.title,
        description:
          config?.description ??
          (section.id === 'courses'
            ? '共享优质课程资源，让学习和探索随时发生'
            : '连接课程与实践，了解科技教育产品和配套资源'),
        visible: config?.visible !== false,
        order: configuredIndex < 0 ? index + 100 : configuredIndex,
        items: section.items.map((item) => {
          const page = platform.pages.find((p) => p.path === item.path)
          return {
            ...item,
            title: page?.title || item.title,
            description: page?.summary ?? item.description,
            cover: page?.cover,
            customTitle: page?.title,
            customDescription: page?.summary,
          }
        }),
      }
    })
    .filter((section) => section.visible)
    .sort((a, b) => a.order - b.order),
)
const bannerSlides = computed(() =>
  platform.banners.map((item) => ({
    src: item.image,
    alt: item.description || item.title,
    label: item.title,
    to: item.to || undefined,
    position: '50% 50%',
  })),
)
const activeNewsSection = ref('center')
const newsItems = computed(() =>
  store.news
    .filter((item) => matchesNewsCategory(item, newsSections[activeNewsSection.value]))
    .slice(0, 3),
)
const newsSlides = computed(() =>
  store.news.slice(0, 3).map((item) => ({
    src: item.cover || hotTopics,
    alt: item.cover ? item.title : '热点资讯 · 共同关注 · 聚焦时事',
    label: item.title,
    position: '50% 50%',
    to: { path: '/news', query: { article: item.id } },
  })),
)
const activeProductTab = ref('resources')
const productTabs = [
  { key: 'courses', label: '课程服务中心' },
  { key: 'resources', label: '课程配套资源' },
]
const productCards = computed(() =>
  activeProductTab.value === 'resources'
    ? productResources
    : homeCourseModules
        .slice(0, 4)
        .map((item, index) => ({ ...item, image: productResources[index].image })),
)
function switchProductTab(event) {
  activeProductTab.value = activeProductTab.value === 'resources' ? 'courses' : 'resources'
  event.currentTarget.parentElement.querySelector(`#product-${activeProductTab.value}-tab`).focus()
}
const recommendedWorks = computed(() =>
  platform.works.filter((work) => work.recommended).slice(0, 6),
)
const teacherCopy = {
  '/teacher-growth/policies': { description: '每月更新 · 政策导向与实践案例', tone: 'policy' },
  '/teacher-growth/teaching': { description: '教学设计与课程支持', tone: 'teaching' },
  '/teacher-growth/research': { description: '跨校交流', tone: 'research' },
  '/teacher-growth/certificates': {
    title: '教师资格认证',
    description: '申报流程与常见问题',
    tone: 'certification',
  },
}
function competitionItems(section) {
  const order = ['services', 'talents', 'planning', 'exams']
  return [
    {
      path: section.path,
      title: '赛事与成长支持',
      description: '按需查找赛事服务、成长规划、科技特长及考试信息',
    },
    ...[...section.items].sort(
      (a, b) => order.indexOf(a.path.split('/').at(-1)) - order.indexOf(b.path.split('/').at(-1)),
    ),
  ]
}
</script>

<template>
  <div class="education-home">
    <div class="container home-intro">
      <div class="home-banner"><HomeHero :slides="bannerSlides" /></div>
      <section class="home-news" aria-labelledby="home-news-title">
        <div class="home-section-heading">
          <div>
            <h2 id="home-news-title">资讯中心</h2>
            <p>关注科技教育，了解平台最新动态</p>
          </div>
          <RouterLink
            class="home-more"
            :to="{ path: '/news', query: { section: activeNewsSection } }"
            aria-label="更多资讯"
            >更多 <ArrowRight
          /></RouterLink>
        </div>
        <div class="home-news-grid">
          <HomeHero :slides="newsSlides" variant="news" />
          <div class="home-news-panel">
            <div class="home-news-categories" role="group" aria-label="资讯分类">
              <button
                v-for="section in homeNewsSections"
                :key="section.key"
                :aria-pressed="activeNewsSection === section.key"
                :class="{ active: activeNewsSection === section.key }"
                @click="activeNewsSection = section.key"
              >
                {{ section.label }}
              </button>
            </div>
            <div class="home-news-links" aria-live="polite">
              <RouterLink
                v-for="(item, index) in newsItems"
                :key="item.id"
                :to="{ path: '/news', query: { article: item.id } }"
                :class="['home-news-link', { 'home-news-lead': index === 0 }]"
              >
                <span class="news-link-category">{{ item.category }}</span
                ><strong>{{ item.title }}</strong>
                <p v-if="index === 0" class="news-link-excerpt">{{ item.excerpt }}</p>
                <time :datetime="item.date">{{ item.date?.replaceAll('-', '.') }}</time
                ><ArrowRight />
              </RouterLink>
              <p v-if="!newsItems.length" class="home-empty">
                {{ platform.loading ? '资讯加载中…' : '该栏目暂无资讯，后续内容将在这里发布。' }}
              </p>
            </div>
          </div>
        </div>
      </section>
    </div>
    <div class="container home-content">
      <section
        v-for="section in visibleSections"
        :key="section.id"
        :class="['home-center', `home-center-${section.id}`]"
        :aria-labelledby="`${section.id}-title`"
      >
        <div class="home-section-heading">
          <div>
            <h2 :id="`${section.id}-title`">{{ section.title }}</h2>
            <p>{{ section.description }}</p>
          </div>
          <RouterLink class="home-more" :to="section.path" :aria-label="`更多${section.title}内容`"
            >更多 <ArrowRight
          /></RouterLink>
        </div>
        <div v-if="section.id === 'courses'" class="home-course-modules">
          <RouterLink
            v-for="(item, index) in homeCourseModules"
            :key="item.title"
            :to="item.to"
            class="home-course-module"
          >
            <img :src="courseArtwork[index]" :alt="`${item.title}课程插画`" loading="lazy" />
            <div class="course-module-copy">
              <h3>{{ item.title }}</h3>
              <p>认识AI，探索机器学习<br />与智能应用</p>
            </div>
          </RouterLink>
        </div>
        <template v-else-if="section.id === 'products'">
          <div class="home-product-tabs" role="tablist" aria-label="产品服务分类">
            <button
              v-for="tab in productTabs"
              :key="tab.key"
              :id="`product-${tab.key}-tab`"
              role="tab"
              :aria-selected="activeProductTab === tab.key"
              aria-controls="home-product-panel"
              :tabindex="activeProductTab === tab.key ? 0 : -1"
              :class="{ active: activeProductTab === tab.key }"
              @click="activeProductTab = tab.key"
              @keydown.right.prevent="switchProductTab"
              @keydown.left.prevent="switchProductTab"
            >
              {{ tab.label }}
            </button>
          </div>
          <div
            id="home-product-panel"
            class="home-product-grid"
            role="tabpanel"
            :aria-labelledby="`product-${activeProductTab}-tab`"
          >
            <RouterLink
              v-for="item in productCards"
              :key="item.title"
              :to="item.to"
              class="home-product-card"
            >
              <div class="product-card-art">
                <img :src="item.image" alt="" loading="lazy" />
                <h3>{{ item.title }}</h3>
              </div>
              <p>{{ item.description }}</p>
            </RouterLink>
          </div>
        </template>
        <div v-else-if="section.id === 'competitions'" class="home-competition-grid">
          <RouterLink
            v-for="item in competitionItems(section)"
            :key="item.path"
            :to="item.path"
            class="home-competition-card"
          >
            <img :src="item.cover || competitionArtwork[item.path]" alt="" loading="lazy" />
            <div class="competition-card-copy">
              <h3>{{ item.title }}</h3>
              <p>{{ item.description }}</p>
            </div>
            <span class="competition-card-action">去看看 <ArrowRight /></span>
          </RouterLink>
        </div>
        <div v-else-if="section.id === 'teachers'" class="home-teacher-grid">
          <RouterLink
            v-for="item in section.items"
            :key="item.path"
            :to="item.path"
            :class="['home-teacher-card', `teacher-${teacherCopy[item.path].tone}`]"
          >
            <span class="teacher-card-icon"
              ><img :src="item.cover || teacherArtwork[item.path]" alt="" loading="lazy"
            /></span>
            <div class="teacher-card-copy">
              <h3>{{ item.customTitle || teacherCopy[item.path].title || item.title }}</h3>
              <p>{{ item.customDescription ?? teacherCopy[item.path].description }}</p>
            </div>
            <img
              class="teacher-card-decoration"
              :src="teacherArtwork[item.path]"
              alt=""
              loading="lazy"
            />
          </RouterLink>
        </div>
        <div v-else-if="section.id === 'study-tours'" class="home-study-grid">
          <RouterLink
            v-for="item in section.items"
            :key="item.path"
            :to="item.path"
            class="home-study-card"
          >
            <img
              :src="item.cover || studyArtwork[item.path]"
              :alt="`${item.title}研学场景`"
              loading="lazy"
              width="1000"
              height="667"
            />
            <h3>{{ item.title }}</h3>
            <p>{{ item.description }}</p>
          </RouterLink>
        </div>
      </section>
      <section v-if="recommendedWorks.length" class="home-recommended">
        <div class="home-section-heading">
          <div>
            <h2>创意作品推荐</h2>
            <p>查看经过审核的学生创作</p>
          </div>
          <RouterLink class="home-more" to="/works">全部作品 <ArrowRight /></RouterLink>
        </div>
        <div class="home-product-grid">
          <RouterLink
            v-for="work in recommendedWorks"
            :key="work.id"
            :to="`/works?work=${work.id}`"
            class="recommended-work"
            ><h3>{{ work.title }}</h3>
            <p>{{ work.description }}</p>
            <small>{{ work.author }} · {{ work.type }}</small></RouterLink
          >
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped src="../styles/home-page.css"></style>
