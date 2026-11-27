<script setup>
import { ArrowRight, BookOpen, Search, Star } from 'lucide-vue-next'

import { useCourses } from '../composables/useCourses'
import { iconMap } from '../config/portal'
import { courseCategories } from '../data/homeSections'
const { keyword, courseCategory, filteredCourses, openCourse } = useCourses()
function resetFilters() {
  keyword.value = ''
  courseCategory.value = '全部课程'
}
</script>

<template>
  <section class="page-banner container">
    <div>
      <span class="kicker">LEARNING CENTER</span>
      <h1>教学中心</h1>
      <p>打开一门课程，开启一段充满好奇的旅程。</p>
    </div>
    <BookOpen :size="124" :stroke-width="1" />
  </section>
  <section class="container page-body">
    <div class="toolbar">
      <div class="tabs">
        <button
          v-for="cat in ['全部课程', ...courseCategories]"
          :key="cat"
          :class="{ selected: courseCategory === cat }"
          @click="courseCategory = cat"
        >
          {{ cat }}
        </button>
      </div>
      <label class="search-field">
        <Search :size="17" /><input
          v-model="keyword"
          aria-label="搜索课程"
          placeholder="搜索课程"
        />
      </label>
    </div>
    <div class="course-grid all-courses">
      <article
        v-for="course in filteredCourses"
        :key="course.id"
        class="course-card"
        role="button"
        tabindex="0"
        :aria-label="`查看课程：${course.title}`"
        @click="openCourse(course.id)"
        @keydown.enter.prevent="openCourse(course.id)"
        @keydown.space.prevent="openCourse(course.id)"
      >
        <div :class="['course-art', course.color]">
          <img v-if="course.cover" :src="course.cover" :alt="course.title" class="course-cover" />
          <span class="course-art-grid"></span>
          <component :is="iconMap[course.icon]" :size="63" :stroke-width="1.15" /><span
            class="course-type"
            >{{ course.type }}</span
          >
        </div>
        <div class="course-body">
          <div class="course-meta">
            <span>{{ course.level }}</span
            ><span> <Star :size="13" fill="currentColor" /> 精品课程 </span>
          </div>
          <h3>{{ course.title }}</h3>
          <p>{{ course.summary }}</p>
          <div class="course-foot">
            <span> <BookOpen :size="15" /> {{ course.lessons }} 课时 </span
            ><span
              >查看课程
              <ArrowRight :size="16" />
            </span>
          </div>
        </div>
      </article>
    </div>
    <div v-if="!filteredCourses.length" class="empty-state" role="status">
      <template v-if="keyword || courseCategory !== '全部课程'">
        <p>没有找到符合条件的课程，试试其他关键词或分类。</p>
        <button class="btn btn-outline" @click="resetFilters">重置筛选</button>
      </template>
      <template v-else>暂无已发布课程。</template>
    </div>
  </section>
</template>
<style scoped>
.course-cover {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.course-art:has(.course-cover) > svg {
  visibility: hidden;
}
</style>
