export async function uploadFile(file, visibility = 'private') {
  if (!file || file.size > 30 * 1024 * 1024 || file.size === 0)
    throw new Error('文件必须在 30MB 以内且不能为空')
  const body = new FormData()
  body.append('file', file)
  body.append('visibility', visibility)
  const response = await fetch('/api/media', { method: 'POST', credentials: 'same-origin', body })
  const data = await response.json().catch(() => ({ message: '上传失败' }))
  if (!response.ok) {
    if (response.status === 401 || data.code === 'PASSWORD_CHANGE_REQUIRED')
      window.dispatchEvent(
        new CustomEvent('platform:auth-required', { detail: { code: data.code } }),
      )
    const error = new Error(data.message || '上传失败')
    error.status = response.status
    throw error
  }
  return data
}
