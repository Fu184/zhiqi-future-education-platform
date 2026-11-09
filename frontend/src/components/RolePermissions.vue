<script setup>
defineProps({ roles: { type: Array, default: () => [] }, current: String })
const labels = {
  account: '账户设置',
  learn: '课程学习',
  create: '创作与作品',
  orders: '个人订单',
  users: '分级账号管理',
  teaching: '任务与批阅',
  content: '网站内容发布',
  moderation: '作品审核',
  operations: '订单与运营',
  statistics: '汇总统计',
}
</script>
<template>
  <div class="table-scroll role-permissions">
    <table class="users-table">
      <caption>
        六类用户的权限与管理范围
      </caption>
      <thead>
        <tr>
          <th>用户身份</th>
          <th>功能权限</th>
          <th>数据范围</th>
        </tr>
      </thead>
      <tbody>
        <tr
          v-for="role in roles"
          :key="role.role"
          :class="{ 'current-role': current === role.role }"
        >
          <th>{{ role.label }}<small v-if="current === role.role">当前身份</small></th>
          <td>{{ role.capabilities.map((key) => labels[key]).join('、') }}</td>
          <td>{{ role.scope }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
