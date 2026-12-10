<script setup lang="ts">
import { LOGIN_PAGE_COPY } from '../config'

const copy = LOGIN_PAGE_COPY
</script>

<template>
  <section class="login-aside">
    <div class="brand">
      <span class="brand-mark serif">{{ copy.brandTitle }}</span>
      <span class="brand-sub">{{ copy.brandSubtitle }}</span>
    </div>
    <p class="lede serif">{{ copy.headline }}<br />{{ copy.summary }}</p>
    <ul class="points">
      <li v-for="point in copy.featurePoints" :key="point.label">
        <span class="tag" :class="point.tone">{{ point.label }}</span> {{ point.text }}
      </li>
    </ul>
    <p class="foot muted">{{ copy.footer }}</p>
  </section>
</template>

<style scoped>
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
</style>
