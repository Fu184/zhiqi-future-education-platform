export const statusLabel = (value) =>
  ({
    pending: '待审核',
    published: '已公开',
    rejected: '已驳回',
    offline: '已下架',
    assigned: '待提交',
    submitted: '待处理',
    reviewed: '已批阅',
    returned: '已退回',
    confirmed: '已确认',
    cancelled: '已取消',
    refunded: '已记录退款',
    success: '成功',
    failed: '失败',
  })[value] || value
export function downloadCsv(rows, filename) {
  if (!rows.length) return
  const keys = Object.keys(rows[0])
  const cell = (value) =>
    `"${String(typeof value === 'object' && value !== null ? JSON.stringify(value) : (value ?? ''))
      .replace(/^[=+@-]/, "'$&")
      .replaceAll('"', '""')}"`
  const csv =
    '\uFEFF' +
    [keys, ...rows.map((row) => keys.map((key) => row[key]))]
      .map((row) => row.map(cell).join(','))
      .join('\r\n')
  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
}
