<script setup>
import { ArrowRight, GraduationCap, ShieldCheck, Users } from 'lucide-vue-next'

import { useUi } from '../composables/useUi'
import { platform } from '../stores/platform'
import { computed } from 'vue'
const introduction = computed(() => platform.pages.find((p) => p.path === '/organization'))
const { go } = useUi()
</script>

<template>
  <section class="page-banner container">
    <div>
      <span class="kicker">SCHOOLS & COMMUNITY</span>
      <h1>{{ introduction?.title || '学校与机构' }}</h1>
      <p>{{ introduction?.summary || '连接学校、教师、学生与教育管理者。' }}</p>
    </div>
    <Users :size="124" :stroke-width="1" />
  </section>
  <section class="container page-body">
    <div v-if="introduction?.body" class="content-prose">{{ introduction.body }}</div>
    <div class="org-hero">
      <div>
        <span class="kicker light">GROW TOGETHER</span>
        <h2>让优质科技教育<br />走进更多课堂</h2>
        <p>以课程资源、班级协作和作品成长记录，支持学校开展丰富的科技教育实践。</p>
      </div>
      <div class="org-shapes">
        <GraduationCap :size="88" :stroke-width="1" />
      </div>
    </div>
    <div class="org-grid">
      <div
        v-for="item in [
          {
            icon: GraduationCap,
            title: '学校管理',
            text: '组织课程与班级，构建学校专属学习空间。',
          },
          { icon: Users, title: '班级协作', text: '连接教师与学生，关注每个人的学习进度。' },
          { icon: ShieldCheck, title: '角色权限', text: '按不同角色提供清晰的入口与管理边界。' },
        ]"
        :key="item.title"
      >
        <component :is="item.icon" :size="27" />
        <h3>{{ item.title }}</h3>
        <p>{{ item.text }}</p>
      </div>
    </div>
    <div class="info-callout">
      <div>
        <h3>加入智启未来教育社区</h3>
        <p>
          机构账号由管理员创建，校长按名额管理老师，老师管理自己的学生。合作方式请通过公开渠道咨询。
        </p>
      </div>
      <button class="btn btn-primary" @click="go('/contact')">
        联系我们
        <ArrowRight :size="16" />
      </button>
    </div>
    <section v-if="platform.organizations.length" class="published-organizations">
      <h2>学校与机构资料</h2>
      <article v-for="org in platform.organizations" :key="org.id">
        <img v-if="org.cover" :src="org.cover" :alt="org.title" />
        <h3>{{ org.title }}</h3>
        <p>{{ org.description }}</p>
        <p v-if="org.address">地址：{{ org.address }}</p>
        <p v-if="org.contact">联系方式：{{ org.contact }}</p>
      </article>
    </section>
  </section>
</template>
<style scoped>
.published-organizations {
  margin-top: 40px;
}
.published-organizations article {
  padding: 26px;
  border-top: 1px solid #e0e8ef;
  margin-top: 20px;
}
.published-organizations img {
  width: 180px;
  max-width: 100%;
  height: 120px;
  object-fit: cover;
  margin-bottom: 18px;
}
.published-organizations p {
  color: #7e91a5;
  line-height: 1.9;
  white-space: pre-wrap;
}
</style>
