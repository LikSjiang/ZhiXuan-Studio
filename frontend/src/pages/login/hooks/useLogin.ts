import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '@/services/api-error'
import { useAuthStore } from '@/models/auth'
import { ROUTE_NAMES } from '@/constants/routes'
import { LOGIN_FORM_CONFIG, getDefaultDeviceName } from '../config'

export function useLogin() {
  const auth = useAuthStore()
  const route = useRoute()
  const router = useRouter()
  const username = ref(LOGIN_FORM_CONFIG.defaultUsername)
  const password = ref('')
  const deviceName = ref(getDefaultDeviceName())
  const submitting = ref(false)
  const error = ref('')

  async function submit() {
    error.value = ''
    submitting.value = true
    try {
      await auth.login({
        username: username.value,
        password: password.value,
        deviceName: deviceName.value,
      })
      const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : null
      await router.replace(redirect ?? { name: ROUTE_NAMES.projects })
    } catch (caught) {
      if (caught instanceof ApiError) {
        error.value =
          caught.status === 429
            ? '尝试次数过多，请稍后再试。'
            : caught.status === 401
              ? '用户名或密码不正确。'
              : caught.message
      } else {
        error.value = '无法连接服务器，请检查后端是否已启动。'
      }
    } finally {
      submitting.value = false
    }
  }

  return { username, password, deviceName, submitting, error, submit }
}
