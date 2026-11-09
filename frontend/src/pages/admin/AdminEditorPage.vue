<script setup>
import { computed, ref, onMounted, watch } from 'vue'
import { useRoute, useRouter, RouterLink, onBeforeRouteLeave } from 'vue-router'
import { api } from '../../services/api'
import { loadPublic } from '../../stores/platform'
import { useUi } from '../../composables/useUi'
import AssetField from '../../components/admin/AssetField.vue'
import ContentPreview from '../../components/admin/ContentPreview.vue'
import ConfirmButton from '../../components/admin/ConfirmButton.vue'
import PrincipalField from '../../components/admin/PrincipalField.vue'
const route = useRoute(),
  router = useRouter(),
  { notify } = useUi()
const kind = computed(() => route.params.kind)
const labels = {
  news: '新闻资讯',
  page: '页面与专题',
  banner: '首页轮播',
  section: '首页栏目',
  course: '课程资源',
  product: '商品',
  settings: '网站设置',
  organization: '学校资料',
}
const form = ref({
  kind: kind.value,
  slug: '',
  sortOrder: 0,
  version: 0,
  data: {
    title: '',
    category: kind.value === 'course' ? '人工智能' : '中心新闻',
    date: new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Shanghai' }),
    summary: '',
    excerpt: '',
    body: '',
    description: '',
    path: '',
    key: 'courses',
    visible: true,
    image: '',
    cover: '',
    to: '',
    level: '',
    chapters: [],
    priceFen: 0,
    name: '',
    operator: '',
    email: '',
    phone: '',
    address: '',
    icp: '',
    policeRecord: '',
    logo: '',
    motto: '',
  },
})
const record = ref(null),
  revisions = ref([]),
  busy = ref(false),
  error = ref(''),
  preview = ref(false),
  original = ref('')
const dirty = computed(() => original.value !== JSON.stringify(form.value))
const priceYuan = computed({
  get: () => ((form.value.data.priceFen || 0) / 100).toFixed(2),
  set: (value) => {
    form.value.data.priceFen = Math.round(Number(value) * 100)
  },
})
const isNew = computed(() => route.params.id === 'new')
watch(
  () => form.value.data.path,
  (path) => {
    if (!record.value && kind.value === 'page') form.value.slug = path.replace(/^\//, '')
  },
)
watch(
  () => form.value.data.key,
  (key) => {
    if (!record.value && kind.value === 'section') form.value.slug = key
  },
)
function apply(data) {
  record.value = data
  form.value = {
    kind: data.kind,
    slug: data.slug,
    sortOrder: data.sort_order,
    version: data.version,
    data: data.draft,
  }
  original.value = JSON.stringify(form.value)
}
async function history() {
  if (record.value) revisions.value = await api(`/admin/content/${record.value.id}/revisions`)
}
async function load() {
  busy.value = true
  try {
    if (!isNew.value) {
      apply(await api(`/admin/content/${route.params.id}`))
      await history()
    } else {
      if (kind.value === 'settings') {
        form.value.slug = 'site'
        form.value.data.title = '网站设置'
        form.value.data.name = '智启未来科技教育平台'
      }
      if (kind.value === 'section') form.value.slug = form.value.data.key
      original.value = JSON.stringify(form.value)
    }
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
async function save() {
  busy.value = true
  error.value = ''
  try {
    const data = await api(record.value ? `/admin/content/${record.value.id}` : '/admin/content', {
      method: record.value ? 'PUT' : 'POST',
      body: form.value,
    })
    apply(data)
    notify('草稿已保存')
    await history()
    if (isNew.value) await router.replace(`/admin/content/${kind.value}/${data.id}`)
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
async function action(action, revision) {
  busy.value = true
  error.value = ''
  try {
    apply(
      await api(`/admin/content/${record.value.id}/${action}`, {
        method: 'POST',
        body: { version: record.value.version, ...(revision ? { revision } : {}) },
      }),
    )
    await history()
    await loadPublic()
    notify(
      action === 'publish'
        ? '已发布到网站'
        : action === 'restore'
          ? '历史版本已恢复为草稿，请预览后发布'
          : '内容已下架',
    )
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
function move(index, step) {
  const chapters = form.value.data.chapters
  const next = index + step
  if (next >= 0 && next < chapters.length)
    [chapters[index], chapters[next]] = [chapters[next], chapters[index]]
}
onBeforeRouteLeave(() => !dirty.value || window.confirm('有尚未保存的修改，确定离开吗？'))
onMounted(load)
</script>
<template>
  <header class="admin-page-heading">
    <div>
      <RouterLink :to="`/admin/content/${kind}`">← 返回{{ labels[kind] }}</RouterLink>
      <h1>{{ record ? '编辑' : '新增' }}{{ labels[kind] }}</h1>
      <p>
        {{
          record?.live
            ? '线上保留已发布版本，保存草稿后需再次发布。'
            : '内容保存为草稿，发布后才会显示在网站。'
        }}
      </p>
    </div>
    <button type="button" @click="preview = !preview">
      {{ preview ? '继续编辑' : '预览内容' }}
    </button>
  </header>
  <p v-if="error" class="admin-error" role="alert">{{ error }}</p>
  <ContentPreview v-if="preview" :data="form.data" :kind="kind" />
  <form v-else class="admin-editor" @submit.prevent="save">
    <section class="admin-panel admin-form-grid">
      <label class="admin-span-2"
        >标题<input v-model="form.data.title" required maxlength="200" /></label
      ><label
        >内容标识<input
          v-model="form.slug"
          aria-label="内容标识"
          :readonly="!!record"
          required
          pattern="[a-z0-9]([a-z0-9_]|/|-)*"
          maxlength="160"
          placeholder="例如 school-news"
        /><small>创建后固定，用于识别内容。</small></label
      ><label
        >排序<input
          v-model.number="form.sortOrder"
          required
          type="number"
          min="0"
          max="100000"
        /><small>数字越小越靠前。</small></label
      >
      <template v-if="kind === 'news'"
        ><label
          >资讯分类<select v-model="form.data.category">
            <option
              v-for="category in ['中心新闻', '行业动态', '相关政策', '通知公告']"
              :key="category"
            >
              {{ category }}
            </option>
          </select></label
        ><label>日期<input v-model="form.data.date" type="date" required /></label
        ><label class="admin-span-2"
          >摘要<textarea v-model="form.data.excerpt" maxlength="2000"></textarea></label
      ></template>
      <template v-if="kind === 'page'"
        ><label class="admin-span-2"
          >页面路径<input
            v-model="form.data.path"
            required
            pattern="/([a-z0-9]|/|-)+"
            placeholder="例如 /about；内容标识应填 about"
          /><small>可维护已有页面，也可新增路径。页面标识应与路径去掉开头 / 后一致。</small></label
        ></template
      >
      <template v-if="['page', 'course'].includes(kind)"
        ><label class="admin-span-2"
          >简短介绍<textarea v-model="form.data.summary" maxlength="2000"></textarea></label
      ></template>
      <template v-if="['page', 'news'].includes(kind)"
        ><label class="admin-span-2"
          >正文<textarea
            v-model="form.data.body"
            class="admin-body-editor"
            maxlength="100000"
            placeholder="按段落填写正文，换行会保留。"
          ></textarea></label
        ><AssetField v-model="form.data.cover" label="封面图片"
      /></template>
      <template v-if="kind === 'banner'"
        ><AssetField v-model="form.data.image" label="轮播图片" /><label
          >点击后前往<input v-model="form.data.to" placeholder="例如 /courses，可留空" /></label
        ><label class="admin-span-2"
          >图片说明<textarea v-model="form.data.description" maxlength="2000"></textarea></label
      ></template>
      <template v-if="kind === 'section'"
        ><label
          >首页栏目<select v-model="form.data.key">
            <option value="courses">课程服务中心</option>
            <option value="products">产品服务中心</option>
            <option value="competitions">赛事中心</option>
            <option value="teachers">教师培养中心</option>
            <option value="study-tours">研学中心</option>
          </select></label
        ><label class="admin-checkbox"
          ><input v-model="form.data.visible" type="checkbox" />显示该栏目及导航入口</label
        ><label class="admin-span-2"
          >栏目介绍<textarea v-model="form.data.description" maxlength="2000"></textarea></label
      ></template>
      <template v-if="kind === 'course'"
        ><label
          >课程分类<select v-model="form.data.category">
            <option
              v-for="category in ['人工智能', '编程创造', '机器人', '创意设计']"
              :key="category"
            >
              {{ category }}
            </option>
          </select></label
        ><label
          >适用阶段<input v-model="form.data.level" maxlength="80" placeholder="例如 初中" /></label
        ><AssetField v-model="form.data.cover" label="课程封面"
      /></template>
      <template v-if="kind === 'product'"
        ><label
          >售价（元）<input
            v-model="priceYuan"
            type="number"
            min="0"
            max="1000000"
            step="0.01"
            required /></label
        ><AssetField v-model="form.data.cover" label="商品图片" /><label class="admin-span-2"
          >商品介绍<textarea v-model="form.data.description" maxlength="2000" required></textarea
          ><small>当前购买确认后开通全站学习权限，请在介绍中说明权益。</small></label
        ></template
      >
      <template v-if="kind === 'organization'"
        ><PrincipalField v-model="form.data.principalId" /><AssetField
          v-model="form.data.cover"
          label="学校图片" /><label class="admin-span-2"
          >学校介绍<textarea
            v-model="form.data.description"
            required
            maxlength="2000"
          ></textarea></label
        ><label>公开地址<input v-model="form.data.address" maxlength="300" /></label
        ><label>公开联系方式<input v-model="form.data.contact" maxlength="300" /></label
      ></template>
      <template v-if="kind === 'settings'"
        ><label
          v-for="field in [
            ['name', '网站名称'],
            ['operator', '运营单位'],
            ['phone', '公开联系电话'],
            ['email', '公开邮箱'],
            ['address', '公开地址'],
            ['icp', 'ICP备案号'],
            ['policeRecord', '公安备案号'],
            ['motto', '网站标语'],
          ]"
          :key="field[0]"
          >{{ field[1]
          }}<input
            v-model="form.data[field[0]]"
            :type="field[0] === 'email' ? 'email' : 'text'"
            maxlength="300" /></label
        ><AssetField v-model="form.data.logo" label="网站 Logo"
      /></template>
    </section>
    <section v-if="kind === 'course'" class="admin-panel">
      <div class="admin-section-heading">
        <h2>课程章节</h2>
        <button
          type="button"
          :disabled="form.data.chapters.length >= 100"
          @click="form.data.chapters.push({ title: '', body: '', video: '', attachment: '' })"
        >
          添加章节
        </button>
      </div>
      <p>视频和附件使用“学习资源”素材，只有具备学习权限的账号能够访问。单文件上限 30MB。</p>
      <section v-for="(chapter, i) in form.data.chapters" :key="i" class="admin-chapter">
        <div class="admin-section-heading">
          <h3>第 {{ i + 1 }} 章</h3>
          <div class="admin-inline">
            <button type="button" :disabled="i === 0" @click="move(i, -1)">上移</button
            ><button
              type="button"
              :disabled="i === form.data.chapters.length - 1"
              @click="move(i, 1)"
            >
              下移</button
            ><ConfirmButton
              label="移除"
              message="移除章节？"
              @confirm="form.data.chapters.splice(i, 1)"
            />
          </div>
        </div>
        <label>章节名称<input v-model="chapter.title" required maxlength="200" /></label
        ><label>章节正文<textarea v-model="chapter.body" maxlength="50000"></textarea></label>
        <div class="admin-form-grid">
          <AssetField
            v-model="chapter.video"
            label="章节视频"
            visibility="learning"
            accept="video/mp4,video/webm"
          /><AssetField
            v-model="chapter.attachment"
            label="章节附件"
            visibility="learning"
            accept=".pdf,.txt,.zip,.docx,.pptx"
          />
        </div>
      </section>
      <p v-if="!form.data.chapters.length" class="admin-empty">尚未添加章节。</p>
    </section>
    <div class="admin-editor-actions">
      <span>{{
        dirty ? '有未保存的修改' : record ? `草稿版本 ${record.version}` : '尚未保存'
      }}</span
      ><button class="admin-primary" type="submit" :disabled="busy">
        {{ busy ? '处理中…' : '保存草稿' }}</button
      ><ConfirmButton
        v-if="record"
        label="发布到网站"
        message="确认发布当前已保存的草稿？"
        :disabled="busy || dirty"
        @confirm="action('publish')"
      /><ConfirmButton
        v-if="record?.live"
        label="下架"
        message="确定下架？"
        :disabled="busy || dirty"
        @confirm="action('unpublish')"
      />
    </div>
  </form>
  <section v-if="record && !preview" class="admin-panel">
    <h2>历史版本</h2>
    <p>恢复仅更新草稿，网站继续展示原发布版本。</p>
    <div v-for="revision in revisions" :key="revision.version" class="admin-event">
      <span>版本 {{ revision.version }}</span
      ><span>{{ revision.actor_name }} · {{ revision.created_at?.replace('T', ' ') }}</span
      ><ConfirmButton
        v-if="revision.version !== record.version"
        label="恢复为草稿"
        message="恢复此版本？"
        :disabled="busy || dirty"
        @confirm="action('restore', revision.version)"
      />
    </div>
  </section>
</template>
