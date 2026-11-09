<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../../services/api'
import { statusLabel, downloadCsv } from '../../services/status'
import { loadPublic } from '../../stores/platform'
import { useUi } from '../../composables/useUi'
import AdminPager from '../../components/admin/AdminPager.vue'
const route = useRoute(),
  { notify } = useUi()
const mode = computed(() => route.meta.recordMode)
const title = computed(
  () =>
    ({
      works: '作品审核',
      orders: '购买订单',
      progress: '学习记录',
      events: '操作日志',
      ai: 'AI 服务',
    })[mode.value],
)
const items = ref([]),
  total = ref(0),
  page = ref(1),
  filter = ref(''),
  search = ref(''),
  busy = ref(false),
  error = ref(''),
  data = ref(null),
  selected = ref(null),
  action = ref(''),
  note = ref(''),
  reference = ref(''),
  recommended = ref(false),
  verified = ref(false)
const filters = computed(() =>
  mode.value === 'works'
    ? ['pending', 'published', 'rejected', 'offline']
    : mode.value === 'orders'
      ? ['pending', 'submitted', 'confirmed', 'cancelled', 'rejected', 'refunded']
      : [],
)
const orderLabel = (s) =>
  s === 'pending' ? '待提交凭证' : s === 'submitted' ? '待核实' : statusLabel(s)
async function load() {
  busy.value = true
  error.value = ''
  try {
    const path = {
      works: '/admin/works',
      orders: '/admin/orders',
      progress: '/teaching/records',
      events: '/admin/events',
      ai: '/admin/ai',
    }[mode.value]
    const result = await api(
      `${path}?page=${page.value}&status=${filter.value}&search=${encodeURIComponent(search.value)}`,
    )
    if (mode.value === 'ai') {
      data.value = result
      items.value = result.recent
      total.value = items.value.length
    } else {
      items.value = result.items
      total.value = result.total
    }
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
function open(row) {
  selected.value = row
  note.value = mode.value === 'works' ? row.reviewNote || '' : ''
  reference.value = row.reference_no || ''
  recommended.value = !!row.recommended
  action.value =
    mode.value === 'works' ? 'published' : row.status === 'confirmed' ? 'refund' : 'confirm'
  verified.value = false
}
async function submit() {
  busy.value = true
  error.value = ''
  try {
    if (mode.value === 'works')
      await api(`/admin/works/${selected.value.id}/review`, {
        method: 'POST',
        body: {
          status: action.value,
          note: note.value,
          recommended: recommended.value,
          version: selected.value.version,
        },
      })
    else
      await api(`/orders/${selected.value.id}/${action.value}`, {
        method: 'POST',
        body: { reference: reference.value, note: note.value },
      })
    selected.value = null
    notify('处理结果已保存')
    await load()
    if (mode.value === 'works') await loadPublic()
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
watch(page, load)
watch(mode, () => {
  page.value = 1
  filter.value = ''
  search.value = ''
  selected.value = null
  data.value = null
  load()
})
onMounted(load)
</script>
<template>
  <header class="admin-page-heading">
    <div>
      <p class="admin-eyebrow">管理中心</p>
      <h1>{{ title }}</h1>
      <p>
        {{
          {
            works: '学生提交作品后，由管理员审核是否公开展示。',
            orders: '核实实际到账凭证后开通学习权益，保留完整的确认记录。',
            progress: '查看管理范围内的学习记录，完成章节由学生主动记录。',
            events: '追踪账号、内容发布和业务操作。',
            ai: '查看服务端配置状态及调用记录。密钥不会发送到浏览器。',
          }[mode]
        }}
      </p>
    </div>
    <button
      v-if="mode !== 'ai'"
      :disabled="!items.length"
      @click="downloadCsv(items, `${mode}-page-${page}.csv`)"
    >
      导出当前页 CSV
    </button>
  </header>
  <p v-if="error" class="admin-error" role="alert">
    {{ error }} <button @click="load">重试</button>
  </p>
  <section v-if="mode === 'ai' && data" class="admin-panel">
    <h2>{{ data.configured ? '服务已配置' : '服务尚未配置' }}</h2>
    <dl class="admin-definition">
      <dt>网关主机</dt>
      <dd>{{ data.gatewayHost || '未配置' }}</dd>
      <dt>调用凭据</dt>
      <dd>{{ data.credential }}</dd>
      <dt>模型</dt>
      <dd>{{ data.model }}</dd>
      <dt>每人 24 小时限额</dt>
      <dd>{{ data.dailyLimit }} 次</dd>
      <dt>累计请求</dt>
      <dd>{{ data.requests }} 次</dd>
      <dt>累计用量</dt>
      <dd>{{ data.tokens }} tokens</dd>
    </dl>
    <p>
      由部署环境设置
      AI_WEBHOOK_URL、AI_WEBHOOK_TOKEN、AI_MODEL、AI_DAILY_LIMIT，重启后生效。网关使用 HTTPS，接收
      prompt / model / userId，返回 answer / tokens。失败请求也计入频率限制。
    </p>
    <button @click="load">刷新状态</button>
  </section>
  <section class="admin-panel">
    <form
      v-if="mode !== 'ai'"
      class="admin-toolbar"
      @submit.prevent="
        ($event) => {
          page = 1
          load()
        }
      "
    >
      <label v-if="filters.length"
        >状态<select v-model="filter">
          <option value="">全部状态</option>
          <option v-for="value in filters" :key="value" :value="value">
            {{ mode === 'orders' ? orderLabel(value) : statusLabel(value) }}
          </option>
        </select></label
      ><input
        v-if="mode === 'events'"
        v-model="search"
        placeholder="搜索操作、内容或操作人"
        maxlength="100"
      /><button :disabled="busy">查询</button>
    </form>
    <div class="admin-table-wrap">
      <table v-if="mode === 'works'">
        <thead>
          <tr>
            <th>作品</th>
            <th>作者</th>
            <th>类型</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id">
            <td class="admin-table-title">
              {{ row.title }}<small v-if="row.recommended">首页推荐</small>
            </td>
            <td>{{ row.author }}</td>
            <td>{{ row.type }}</td>
            <td>{{ statusLabel(row.status) }}</td>
            <td><button @click="open(row)">查看与审核</button></td>
          </tr>
        </tbody>
      </table>
      <table v-else-if="mode === 'orders'">
        <thead>
          <tr>
            <th>订单 / 商品</th>
            <th>购买者</th>
            <th>金额</th>
            <th>状态</th>
            <th>凭证</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id">
            <td>
              #{{ row.id }}<small>{{ row.product_title }}</small>
            </td>
            <td>
              {{ row.user_name }}<small>{{ row.user_phone }}</small>
            </td>
            <td>¥{{ (row.amount_fen / 100).toFixed(2) }}</td>
            <td>{{ orderLabel(row.status) }}</td>
            <td>{{ row.reference_no || '尚未提交' }}</td>
            <td><button @click="open(row)">查看与处理</button></td>
          </tr>
        </tbody>
      </table>
      <table v-else-if="mode === 'progress'">
        <thead>
          <tr>
            <th>学生</th>
            <th>课程</th>
            <th>完成章节序号</th>
            <th>最近学习</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id">
            <td>{{ row.student_name }}</td>
            <td>{{ row.course_title }}<small v-if="!row.course_live">课程已下架</small></td>
            <td>{{ row.completed.map((i) => i + 1).join('、') || '尚未完成章节' }}</td>
            <td>{{ row.updated_at?.replace('T', ' ') }}</td>
          </tr>
        </tbody>
      </table>
      <table v-else-if="mode === 'events'">
        <thead>
          <tr>
            <th>操作人</th>
            <th>操作</th>
            <th>对象</th>
            <th>内容</th>
            <th>时间</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(row, index) in items" :key="index">
            <td>{{ row.actor_name || '系统' }}</td>
            <td>{{ row.action }}</td>
            <td>{{ row.target_kind }} #{{ row.target_id }}</td>
            <td>{{ row.detail }}</td>
            <td>{{ row.created_at?.replace('T', ' ') }}</td>
          </tr>
        </tbody>
      </table>
      <table v-else>
        <thead>
          <tr>
            <th>用户</th>
            <th>模型</th>
            <th>结果</th>
            <th>用量</th>
            <th>时间</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id">
            <td>{{ row.user_name }}</td>
            <td>{{ row.model_name }}</td>
            <td>{{ statusLabel(row.status) }}</td>
            <td>{{ row.tokens_used }}</td>
            <td>{{ row.created_at?.replace('T', ' ') }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="!items.length && !busy" class="admin-empty">
      暂无记录。这里仅展示实际产生的业务数据。
    </p>
    <p v-if="busy" class="admin-loading" role="status">正在加载…</p>
    <AdminPager v-if="mode !== 'ai'" v-model:page="page" :total="total" :disabled="busy" />
  </section>
  <form v-if="selected" class="admin-panel" @submit.prevent="submit">
    <div class="admin-section-heading">
      <h2>{{ mode === 'works' ? selected.title : `订单 #${selected.id}` }}</h2>
      <button type="button" @click="selected = null">收起</button>
    </div>
    <template v-if="mode === 'works'"
      ><p>{{ selected.description }}</p>
      <pre v-if="selected.source" class="admin-source">{{ selected.source }}</pre>
      <div v-if="selected.blocks?.length" class="content-prose">
        {{ selected.blocks.join('\n') }}
      </div>
      <label
        >审核结果<select v-model="action">
          <option value="published">通过并公开展示</option>
          <option value="rejected">驳回修改</option>
          <option value="offline">下架</option>
        </select></label
      ><label v-if="action === 'published'" class="admin-checkbox"
        ><input v-model="recommended" type="checkbox" />推荐展示</label
      ></template
    >
    <template v-else
      ><p>
        {{ selected.product_title }} · ¥{{ (selected.amount_fen / 100).toFixed(2) }} ·
        {{ selected.user_name }}
      </p>
      <p>当前状态：{{ orderLabel(selected.status) }}</p>
      <p v-if="selected.note">处理备注：{{ selected.note }}</p>
      <template v-if="['submitted', 'confirmed'].includes(selected.status)"
        ><label
          >处理方式<select v-model="action">
            <template v-if="selected.status === 'submitted'"
              ><option value="confirm">核实到账并开通学习</option>
              <option value="reject">凭证不符，驳回申请</option></template
            >
            <option v-else value="refund">记录已人工完成的退款</option>
          </select></label
        ><label v-if="action === 'confirm'"
          >核实的真实购买凭证<input v-model="reference" required minlength="3" maxlength="100"
        /></label>
        <p v-if="action === 'refund'" class="admin-callout">
          此操作只登记已经人工完成的退款，不会向支付渠道发起转账。账号可能存在其他授权来源，学习角色需另行核实调整。
        </p></template
      ></template
    >
    <template v-if="mode === 'works' || ['submitted', 'confirmed'].includes(selected.status)"
      ><label
        >处理说明<textarea
          v-model="note"
          :required="!['published', 'confirm'].includes(action)"
          maxlength="2000"
        ></textarea></label
      ><label class="admin-checkbox"
        ><input v-model="verified" type="checkbox" required />我已核对内容和处理结果</label
      ><button class="admin-primary" :disabled="busy || !verified">保存处理结果</button></template
    >
  </form>
</template>
