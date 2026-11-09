<script setup>
defineProps({ data: Object, kind: String })
</script>
<template>
  <article class="content-preview">
    <img
      v-if="data.cover || data.image || data.logo"
      :src="data.cover || data.image || data.logo"
      :alt="data.title"
    />
    <small
      >{{ data.category || data.key || '内容预览'
      }}<template v-if="data.date"> · {{ data.date }}</template></small
    >
    <h1>{{ data.name || data.title }}</h1>
    <p class="content-preview-summary">{{ data.summary || data.excerpt || data.description }}</p>
    <div class="content-prose">{{ data.body || data.overview }}</div>
    <section v-for="(chapter, i) in data.chapters || []" :key="i">
      <h2>{{ i + 1 }}. {{ chapter.title }}</h2>
      <div class="content-prose">{{ chapter.body }}</div>
      <video v-if="chapter.video" :src="chapter.video" controls preload="metadata"></video
      ><a v-if="chapter.attachment" :href="chapter.attachment" target="_blank" rel="noopener"
        >下载章节资料</a
      >
    </section>
    <p v-if="kind === 'product'">价格：¥{{ (data.priceFen / 100).toFixed(2) }}</p>
    <dl v-if="kind === 'settings'">
      <template
        v-for="key in ['operator', 'phone', 'email', 'address', 'icp', 'policeRecord']"
        :key="key"
        ><dd v-if="data[key]">{{ data[key] }}</dd></template
      >
    </dl>
  </article>
</template>
