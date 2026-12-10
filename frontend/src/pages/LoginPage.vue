<script setup lang="ts">
import { useLogin } from '@/hooks/useLogin'

const { username, password, deviceName, submitting, error, submit } = useLogin()
</script>

<template>
  <div class="login-shell">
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
            required
            minlength="8"
          />
        </div>
        <div class="field">
          <label for="device">设备名称</label>
          <input id="device" v-model="deviceName" class="input" required maxlength="128" />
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
  background:
    radial-gradient(1200px 600px at 10% 0%, var(--paper-2), transparent 70%), var(--paper);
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
    gap: var(--space-3);
    padding: 40px var(--space-3);
  }
  .login-aside {
    display: none;
  }
}
</style>
