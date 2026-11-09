<script setup>
import { ref, onMounted } from 'vue'
import { RouterLink } from 'vue-router'
import { api } from '../../services/api'
import { useUi } from '../../composables/useUi'
const { notify } = useUi()
const data = ref(null),
  error = ref(''),
  busy = ref(false)
async function load() {
  try {
    data.value = await api('/admin/dashboard')
    error.value = ''
  } catch (e) {
    error.value = e.message
  }
}
async function importDrafts() {
  busy.value = true
  try {
    const result = await api('/admin/content/import', { method: 'POST', body: {} })
    notify(`已导入 ${result.created} 条草稿，请核实后发布`)
    await load()
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>
<template>
  <header class="admin-page-heading">
    <div>
      <p class="admin-eyebrow">网站运营</p>
      <h1>工作台</h1>
      <p>查看网站运行情况，处理内容与购买申请。</p>
    </div>
    <RouterLink class="admin-primary" to="/admin/content/news/new">发布新资讯</RouterLink>
  </header>
  <p v-if="error" class="admin-error" role="alert">
    {{ error }} <button @click="load">重试</button>
  </p>
  <template v-if="data">
    <div class="admin-metrics">
      <div>
        <span>平台用户</span><strong>{{ data.totalUsers }}</strong
        ><small>{{ data.activeUsers }} 个启用账号</small>
      </div>
      <div>
        <span>学校与机构</span><strong>{{ data.schools }}</strong
        ><small>以校长账号统计</small>
      </div>
      <div>
        <span>已发布课程</span><strong>{{ data.courses }}</strong
        ><small>{{ data.publishedContents }} 条已发布内容</small>
      </div>
      <div>
        <span>订单确认金额</span><strong>¥{{ (data.confirmedAmountFen / 100).toFixed(2) }}</strong
        ><small>人工确认，已扣除标记退款订单</small>
      </div>
    </div>
    <div class="admin-overview-grid">
      <section class="admin-panel">
        <h2>待办事项</h2>
        <RouterLink class="admin-pending-link" to="/admin/works"
          ><span>待审核作品</span><strong>{{ data.pendingWorks }}</strong></RouterLink
        ><RouterLink class="admin-pending-link" to="/admin/orders"
          ><span>待核实购买</span><strong>{{ data.pendingOrders }}</strong></RouterLink
        ><RouterLink class="admin-pending-link" to="/admin/content/news"
          ><span>未发布或有修改的内容</span><strong>{{ data.draftContents }}</strong></RouterLink
        ><RouterLink class="admin-pending-link" to="/admin/teaching"
          ><span>待批阅作业</span><strong>{{ data.submissions }}</strong></RouterLink
        >
      </section>
      <section class="admin-panel">
        <h2>开始维护网站</h2>
        <p>
          可将现有栏目、介绍和演示课程导入为草稿。导入会保留已有内容，所有草稿都需要核实后单独发布。
        </p>
        <button :disabled="busy" @click="importDrafts">
          {{ busy ? '正在导入…' : '导入现有内容为草稿' }}
        </button>
        <div class="admin-quicklinks">
          <RouterLink to="/admin/content/banner">更换首页轮播</RouterLink
          ><RouterLink to="/admin/content/page">维护专题页面</RouterLink
          ><RouterLink to="/admin/users">管理用户与名额</RouterLink
          ><RouterLink to="/admin/content/settings">填写网站信息</RouterLink>
        </div>
      </section>
    </div>
    <section class="admin-panel">
      <div class="admin-section-heading">
        <h2>最近操作</h2>
        <RouterLink to="/admin/events">全部日志 →</RouterLink>
      </div>
      <div v-for="event in data.recentEvents" :key="event.id" class="admin-event">
        <span>{{ event.actor_name }}</span
        ><span>{{ event.action }} · {{ event.detail || event.target_kind }}</span
        ><time>{{ event.created_at?.replace('T', ' ') }}</time>
      </div>
      <p v-if="!data.recentEvents.length" class="admin-empty">暂无操作记录，从维护网站信息开始。</p>
    </section>
    <section v-if="data.dailyOrders.length" class="admin-panel">
      <h2>最近订单统计</h2>
      <div class="admin-table-wrap">
        <table>
          <thead>
            <tr>
              <th>日期</th>
              <th>订单数量</th>
              <th>当前确认金额</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="day in data.dailyOrders" :key="day.stat_date">
              <td>{{ day.stat_date }}</td>
              <td>{{ day.total }}</td>
              <td>¥{{ (day.amount_fen / 100).toFixed(2) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </template>
  <div v-else-if="!error" class="admin-skeleton" aria-label="加载工作台"></div>
</template>
