<script setup>
import { ref, onMounted, watch } from 'vue'
import { api } from '../services/api'
import { statusLabel } from '../services/status'
import AdminPager from '../components/admin/AdminPager.vue'
import ConfirmButton from '../components/admin/ConfirmButton.vue'
import { useUi } from '../composables/useUi'
const { notify } = useUi()
const items = ref([]),
  page = ref(1),
  total = ref(0),
  selected = ref(null),
  reference = ref(''),
  busy = ref(false),
  error = ref('')
const label = (s) =>
  s === 'pending' ? '待提交凭证' : s === 'submitted' ? '待管理员核实' : statusLabel(s)
async function load() {
  try {
    const data = await api(`/orders?page=${page.value}`)
    items.value = data.items
    total.value = data.total
    error.value = ''
  } catch (e) {
    error.value = e.message
  }
}
async function act(row, action) {
  busy.value = true
  try {
    await api(`/orders/${row.id}/${action}`, {
      method: 'POST',
      body: { reference: reference.value },
    })
    selected.value = null
    await load()
    notify(action === 'submit' ? '凭证已提交，请等待核实' : '订单已取消')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
watch(page, load)
onMounted(load)
</script>
<template>
  <section class="page-banner container">
    <div>
      <span class="kicker">购买记录</span>
      <h1>我的订单</h1>
      <p>提交实际购买凭证，管理员核实后开通学习权益。</p>
    </div>
  </section>
  <section class="container page-body">
    <div class="notice-bar">
      当前采用人工购买确认。请通过网站公布的联系方式咨询购买方式，勿在凭证中填写密码、验证码等信息。
    </div>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <article v-for="row in items" :key="row.id" class="order-card">
      <div>
        <small>订单 #{{ row.id }} · {{ row.created_at?.replace('T', ' ') }}</small>
        <h2>{{ row.product_title }}</h2>
        <p>¥{{ (row.amount_fen / 100).toFixed(2) }} · {{ label(row.status) }}</p>
        <p v-if="row.note">处理说明：{{ row.note }}</p>
      </div>
      <div v-if="['pending', 'submitted'].includes(row.status)" class="order-actions">
        <button
          class="btn btn-primary"
          :disabled="busy"
          @click="
            ($event) => {
              selected = row
              reference = row.reference_no || ''
            }
          "
        >
          {{ row.status === 'submitted' ? '更新凭证' : '提交购买凭证' }}</button
        ><ConfirmButton
          label="取消订单"
          message="确定取消？"
          :disabled="busy"
          @confirm="act(row, 'cancel')"
        />
      </div>
    </article>
    <p v-if="!items.length" class="empty-state">暂无订单，可以先到商品与课程页面了解学习资源。</p>
    <AdminPager v-model:page="page" :total="total" :disabled="busy" />
    <form v-if="selected" class="order-card order-form" @submit.prevent="act(selected, 'submit')">
      <h2>订单 #{{ selected.id }} · 提交凭证</h2>
      <label class="form-field"
        >实际交易或购买凭证编号<input v-model="reference" required minlength="3" maxlength="100"
      /></label>
      <div class="order-actions">
        <button class="btn btn-primary" :disabled="busy">提交核实</button
        ><button type="button" class="btn btn-outline" @click="selected = null">取消填写</button>
      </div>
    </form>
  </section>
</template>
<style scoped>
.order-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  padding: 26px;
  border: 1px solid #e1e8ef;
  margin-bottom: 18px;
  border-radius: 6px;
  background: white;
}
.order-card h2 {
  font-size: 18px;
  margin: 12px 0;
}
.order-card p,
.order-card small {
  font-size: 13px;
  color: #8595a6;
  line-height: 1.9;
}
.order-actions {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
}
.order-form {
  display: block;
  margin-top: 24px;
}
.order-form .form-field {
  max-width: 600px;
}
@media (max-width: 700px) {
  .order-card {
    align-items: start;
    flex-direction: column;
  }
}
</style>
