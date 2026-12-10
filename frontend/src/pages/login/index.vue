<script setup lang="ts">
import LoginAside from './components/LoginAside.vue'
import LoginForm from './components/LoginForm.vue'
</script>

<template>
  <div class="login-shell">
    <LoginAside />
    <LoginForm />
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
@media (max-width: 860px) {
  .login-shell {
    grid-template-columns: 1fr;
    gap: var(--space-3);
    padding: 40px var(--space-3);
  }
  .login-shell :deep(.login-aside) {
    display: none;
  }
}
</style>
