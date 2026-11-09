<script setup>
import { ref } from 'vue'
import { RouterLink } from 'vue-router'
import { platform } from '../stores/platform'
import { authStore } from '../stores/auth'
import { api } from '../services/api'
import { useUi } from '../composables/useUi'
const { go } = useUi()
const error = ref(''),
  busy = ref(false)
async function buy(product) {
  if (!authStore.user) return go('/login')
  busy.value = true
  error.value = ''
  try {
    await api('/orders', { method: 'POST', body: { productId: product.id } })
    go('/orders')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <section class="page-banner container">
    <div>
      <span class="kicker">商品与课程</span>
      <h1>学习资源与服务</h1>
      <p>了解学习权益，查看已发布商品和购买说明。</p>
    </div>
    <RouterLink class="btn btn-outline" to="/orders">我的订单 →</RouterLink>
  </section>
  <section class="container page-body">
    <div class="notice-bar">
      当前采用人工购买确认。创建订单后，请通过公布的联系渠道咨询，提交实际购买凭证，管理员核实后开通全站学习权益。
    </div>
    <p v-if="error" class="form-error" role="alert">
      {{ error }} <RouterLink to="/orders">查看我的订单</RouterLink>
    </p>
    <div class="shop-grid">
      <article v-for="product in platform.products" :key="product.id" class="shop-card">
        <img v-if="product.cover" :src="product.cover" :alt="product.title" class="product-cover" />
        <h3>{{ product.title }}</h3>
        <p>{{ product.description }}</p>
        <div>
          <strong>¥{{ (product.priceFen / 100).toFixed(2) }}</strong
          ><button :disabled="busy" @click="buy(product)">创建购买订单 →</button>
        </div>
      </article>
    </div>
    <p v-if="!platform.products.length" class="empty-state">
      暂无已发布商品，学习账号和机构合作可通过网站公布的联系方式咨询。
    </p>
  </section>
</template>
<style scoped>
.product-cover {
  width: 100%;
  height: 180px;
  object-fit: cover;
  margin-bottom: 20px;
  border-radius: 4px;
}
.shop-card p {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
