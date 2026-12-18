<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, NetworkError } from '@/shared/api/errors'
import { ROUTE_NAMES } from '@/shared/constants/routes'
import { useAuthStore } from '../store'
import { getDefaultDeviceName } from '../device'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const username = ref('author')
const password = ref('')
const deviceName = ref(getDefaultDeviceName())
const submitting = ref(false)
const error = ref('')

async function submit() {
  error.value = ''
  submitting.value = true
  try {
    await auth.login({ username: username.value, password: password.value, deviceName: deviceName.value })
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : null
    await router.replace(redirect ?? { name: ROUTE_NAMES.books })
  } catch (caught) {
    if (caught instanceof ApiError) {
      error.value =
        caught.status === 429
          ? '尝试次数过多，请稍后再试。'
          : caught.status === 401
            ? '用户名或密码不正确。'
            : caught.message
    } else if (caught instanceof NetworkError) {
      error.value = '无法连接服务器，请检查后端是否已启动。'
    } else {
      error.value = '登录失败，请稍后重试。'
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login-shell">
    <div class="mobile-brand" aria-label="知玄创作工作台">
      <span class="mobile-mark serif">知玄</span>
      <span>
        <strong class="serif">创作工作台</strong>
        <small>单作者、私有部署的写作与设定中枢</small>
      </span>
    </div>
    <section class="login-aside">
      <div class="brand">
        <span class="brand-mark serif">知玄</span>
        <span class="brand-sub">创作工作台</span>
      </div>
      <p class="lede serif">落笔有时，知玄有序。<br />单作者、私有部署的写作与设定工作台。</p>
      <ul class="points">
        <li><span class="tag teal">仅本机</span> 默认只监听 127.0.0.1</li>
        <li><span class="tag amber">书籍隔离</span> 跨书访问一律 404</li>
        <li><span class="tag cinnabar">会话可控</span> 按设备查看与撤销</li>
      </ul>
      <p class="foot muted">账号仅一个；首次部署通过服务端 CLI 恢复口令。</p>
    </section>
    <section class="login-panel card">
      <h1>登录</h1>
      <p class="muted">使用部署时设置的作者账号登录。</p>
      <form @submit.prevent="submit">
        <div class="field">
          <label for="username">用户名</label>
          <input id="username" v-model="username" class="input" autocomplete="username" required />
        </div>
        <div class="field">
          <label for="password">密码</label>
          <input
            id="password"
            v-model="password"
            class="input"
            type="password"
            autocomplete="current-password"
            minlength="8"
            required
          />
        </div>
        <div class="field">
          <label for="device">设备名称</label>
          <input id="device" v-model="deviceName" class="input" maxlength="128" required />
        </div>
        <p v-if="error" class="alert" role="alert">{{ error }}</p>
        <button class="btn primary block" type="submit" :disabled="submitting">
          {{ submitting ? '正在登录…' : '登录' }}
        </button>
      </form>
    </section>
  </div>
</template>

<style scoped>
.login-shell {
  min-height: 100%;
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(340px, 0.9fr);
  align-items: center;
  gap: 48px;
  padding: 64px clamp(24px, 7vw, 120px);
  background: radial-gradient(1200px 600px at 10% 0%, var(--paper-2), transparent 70%), var(--paper);
}
.mobile-brand {
  display: none;
}
.mobile-mark {
  width: 40px;
  height: 40px;
  flex: none;
  border-radius: 8px;
  display: grid;
  place-items: center;
  background: var(--primary);
  color: var(--text-inverse);
  font-size: 15px;
  font-weight: 700;
}
.login-aside {
  max-width: 520px;
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.brand {
  display: flex;
  align-items: baseline;
  gap: var(--space-1);
}
.brand-mark {
  font-size: 28px;
  letter-spacing: 4px;
}
.brand-sub {
  color: var(--ink-3);
  font-size: 12px;
  letter-spacing: 2px;
}
.lede {
  font-size: 22px;
  line-height: 1.6;
  margin: 0;
  color: var(--ink-2);
}
.points {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  color: var(--ink-2);
}
.foot {
  font-size: 12.5px;
}
.login-panel {
  padding: var(--space-3);
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}
.login-panel h1 {
  margin: 0;
  font-family: var(--serif);
  font-size: 24px;
  font-weight: 600;
}
.login-panel form {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin-top: var(--space-1);
}
.block {
  width: 100%;
  height: 40px;
  justify-content: center;
}
@media (max-width: 860px) {
  .login-shell {
    grid-template-columns: 1fr;
    align-content: center;
    align-items: stretch;
    gap: var(--space-2);
    padding: 32px var(--space-2);
  }
  .login-aside {
    display: none;
  }
  .mobile-brand {
    width: min(420px, 100%);
    justify-self: center;
    display: flex;
    align-items: center;
    gap: 10px;
  }
  .mobile-brand > span:last-child {
    display: grid;
    gap: 1px;
  }
  .mobile-brand strong {
    font-size: 17px;
  }
  .mobile-brand small {
    color: var(--ink-3);
    font-size: 12px;
  }
}
</style>
