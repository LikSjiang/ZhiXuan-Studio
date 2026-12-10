<script setup lang="ts">
import { LOGIN_FORM_CONFIG } from '../config'
import { useLogin } from '../hooks/useLogin'

const { username, password, deviceName, submitting, error, submit } = useLogin()
</script>

<template>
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
          required
          :minlength="LOGIN_FORM_CONFIG.passwordMinLength"
        />
      </div>
      <div class="field">
        <label for="device">设备名称</label>
        <input
          id="device"
          v-model="deviceName"
          class="input"
          required
          :maxlength="LOGIN_FORM_CONFIG.deviceNameMaxLength"
        />
      </div>
      <p v-if="error" class="alert" role="alert">{{ error }}</p>
      <button class="btn primary block" type="submit" :disabled="submitting">
        {{ submitting ? '正在登录…' : '登录' }}
      </button>
    </form>
  </section>
</template>

<style scoped>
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
</style>
