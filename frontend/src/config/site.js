// 只填写已经确认、允许公开的信息。未配置的字段不向访问者展示。
import { computed, reactive, watch } from 'vue'
import { platform } from '../stores/platform'
const value = (input) => (input || '').trim()
const defaults = {
  name: '智启未来科技教育平台',
  operator: value(import.meta.env.VITE_SITE_OPERATOR),
  email: value(import.meta.env.VITE_SITE_EMAIL),
  phone: value(import.meta.env.VITE_SITE_PHONE),
  address: value(import.meta.env.VITE_SITE_ADDRESS),
  icp: value(import.meta.env.VITE_SITE_ICP),
  policeRecord: value(import.meta.env.VITE_SITE_POLICE_RECORD),
  logo: '',
  motto: '',
}
export const site = reactive({ ...defaults })
watch(
  () => platform.settings,
  (settings) => {
    Object.assign(site, defaults, settings || {})
  },
  { immediate: true },
)
export const hasPublicContact = computed(() => Boolean(site.email || site.phone || site.address))
