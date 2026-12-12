<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ROUTE_NAMES } from '@/constants/routes'
import { useAuthStore } from '@/models/auth'
import { useProjectsStore } from '@/models/projects'
import type { ProjectTemplate } from '@/typings/workbench'

const router = useRouter()
const auth = useAuthStore()
const projects = useProjectsStore()

const createOpen = ref(false)
const title = ref('')
const authorName = ref('')
const template = ref<ProjectTemplate>('fantasy_default')

const displayName = computed(() => auth.session?.displayName ?? '作者')

onMounted(() => {
  void projects.load()
})

function openCreate() {
  title.value = ''
  authorName.value = displayName.value
  template.value = 'fantasy_default'
  createOpen.value = true
}

async function createProject() {
  if (!title.value.trim()) return
  const project = await projects.create({
    title: title.value.trim(),
    authorName: authorName.value.trim(),
    template: template.value,
  })
  createOpen.value = false
  await router.push({ name: ROUTE_NAMES.workspace, params: { projectId: project.id, section: 'master' } })
}

async function signOut() {
  await auth.logout()
  await router.replace({ name: ROUTE_NAMES.login })
}

function formatDate(value: string) {
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}
</script>

<template>
  <div class="projects-page">
    <header class="topbar">
      <div class="brand">
        <span class="seal serif">玄</span>
        <div>
          <strong class="serif">知玄创作工作台</strong>
          <small>设定与结构中枢 · 为作家助手服务</small>
        </div>
      </div>

      <nav class="main-nav" aria-label="工作台导航">
        <RouterLink :to="{ name: ROUTE_NAMES.projects }">工作台</RouterLink>
        <RouterLink :to="{ name: ROUTE_NAMES.devices }">设备</RouterLink>
      </nav>

      <span class="spacer" />
      <span class="user-chip">
        <span class="avatar serif">{{ displayName.slice(0, 1) }}</span>
        {{ displayName }}
      </span>
      <button class="btn text-button" type="button" @click="signOut">退出</button>
    </header>

    <main class="content">
      <section class="hero">
        <div>
          <p class="eyebrow">我的作品</p>
          <h1 class="serif">今天继续搭建哪一个世界？</h1>
          <p class="lead">
            这里不写正文。把境界、势力、大纲和伏笔整理清楚，再带着开章包去作家助手。
          </p>
        </div>
        <button class="btn primary create-button" type="button" @click="openCreate">
          + 新建作品
        </button>
      </section>

      <p v-if="projects.error" class="alert">{{ projects.error }}</p>

      <div v-if="projects.loading" class="loading-grid">
        <div v-for="index in 3" :key="index" class="skeleton-card" />
      </div>

      <section v-else-if="projects.activeProjects.length" class="project-grid" aria-label="作品列表">
        <RouterLink
          v-for="project in projects.activeProjects"
          :key="project.id"
          class="project-card"
          :to="{ name: ROUTE_NAMES.workspace, params: { projectId: project.id, section: 'master' } }"
        >
          <div class="card-top">
            <span class="project-glyph serif">卷</span>
            <span class="revision">修订 {{ project.revision }}</span>
          </div>
          <h2 class="serif">{{ project.title }}</h2>
          <p class="author">{{ project.authorName || '未填写作者' }}</p>
          <div class="card-foot">
            <span>最后保存 {{ formatDate(project.updatedAt) }}</span>
            <strong>进入 →</strong>
          </div>
        </RouterLink>
      </section>

      <section v-else class="empty-state">
        <span class="empty-glyph serif">玄</span>
        <h2 class="serif">还没有作品</h2>
        <p>新建第一部作品，先写下总纲和故事核心。</p>
        <button class="btn primary" type="button" @click="openCreate">新建作品</button>
      </section>
    </main>

      <div v-if="createOpen" class="modal-overlay" role="presentation">
        <section class="create-modal" role="dialog" aria-modal="true" aria-labelledby="create-title">
          <div class="modal-head">
            <div>
              <p class="eyebrow">新建作品</p>
              <h2 id="create-title" class="serif">先给世界一个名字</h2>
            </div>
            <button class="close-button" type="button" aria-label="关闭" @click="createOpen = false">
              ×
            </button>
          </div>
          <form class="create-form" @submit.prevent="createProject">
            <label class="field">
              <span>书名</span>
              <input v-model="title" autofocus maxlength="200" placeholder="例如：霜刃问天录" />
            </label>
            <label class="field">
              <span>作者名</span>
              <input v-model="authorName" maxlength="128" placeholder="作者" />
            </label>
            <label class="field">
              <span>初始模板</span>
              <select v-model="template">
                <option value="fantasy_default">玄幻默认模板</option>
                <option value="blank">空白项目</option>
              </select>
            </label>
            <p class="modal-note">可选择玄幻默认模板或空白项目，后续仍可继续补全设定与结构。</p>
            <div class="modal-actions">
              <button class="btn text-button" type="button" @click="createOpen = false">取消</button>
              <button class="btn primary" type="submit" :disabled="projects.creating || !title.trim()">
                {{ projects.creating ? '创建中…' : '创建并进入工作台' }}
              </button>
            </div>
          </form>
        </section>
      </div>
  </div>
</template>

<style scoped>
.projects-page {
  --v2-paper: #f4f0e8;
  --v2-paper-2: #fbf8f2;
  --v2-paper-3: #ece5da;
  --v2-paper-4: #e2d8c8;
  --v2-ink: #211c17;
  --v2-ink-2: #51483e;
  --v2-ink-3: #8b8072;
  --v2-line: #ddd3c5;
  --v2-line-strong: #cbbfae;
  --v2-cinnabar: #a63b2e;
  --v2-jade: #3f6b5c;
  min-height: 100%;
  overflow: auto;
  background:
    radial-gradient(1100px 540px at 6% 0%, rgba(255, 255, 255, 0.8), transparent 70%),
    var(--v2-paper);
  color: var(--v2-ink);
}
.topbar {
  position: sticky;
  z-index: 20;
  top: 0;
  height: 58px;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 0 clamp(16px, 4vw, 48px);
  border-bottom: 1px solid var(--v2-line-strong);
  background: color-mix(in srgb, var(--v2-paper-2) 92%, transparent);
  backdrop-filter: blur(12px);
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
}
.seal {
  width: 32px;
  height: 32px;
  border-radius: 4px;
  background: var(--v2-cinnabar);
  color: #fff;
  font-size: 18px;
  line-height: 32px;
  text-align: center;
}
.brand div {
  display: grid;
  gap: 1px;
}
.brand strong {
  font-size: 16px;
}
.brand small {
  color: var(--v2-ink-3);
  font-size: 10.5px;
}
.main-nav {
  display: flex;
  align-items: center;
  gap: 3px;
  margin-left: 12px;
}
.main-nav a {
  padding: 6px 9px;
  border-radius: 4px;
  color: var(--v2-ink-2);
  font-size: 12px;
  text-decoration: none;
}
.main-nav a:hover,
.main-nav a.router-link-active {
  background: var(--v2-paper-3);
  color: var(--v2-ink);
}
.spacer {
  flex: 1;
}
.user-chip {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  color: var(--v2-ink-2);
  font-size: 12px;
}
.avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--v2-ink);
  color: #fff;
  font-size: 13px;
  line-height: 28px;
  text-align: center;
}
.btn {
  min-height: 34px;
  padding: 0 13px;
  border-radius: 4px;
  font-size: 12px;
}
.btn.primary {
  border: 1px solid var(--v2-cinnabar);
  background: var(--v2-cinnabar);
  color: #fff;
}
.btn.primary:hover {
  background: color-mix(in srgb, var(--v2-cinnabar) 88%, #000);
}
.btn.text-button {
  border: 1px solid var(--v2-line);
  background: var(--v2-paper-2);
  color: var(--v2-ink-2);
}
.content {
  width: min(1160px, calc(100% - 32px));
  margin: 0 auto;
  padding: 42px 0 80px;
}
.hero {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  margin-bottom: 26px;
}
.eyebrow {
  margin: 0 0 6px;
  color: var(--v2-cinnabar);
  font-size: 10.5px;
  letter-spacing: 1.2px;
}
h1 {
  margin: 0;
  color: var(--v2-ink);
  font-size: clamp(28px, 4vw, 42px);
  line-height: 1.25;
  letter-spacing: 0.5px;
}
.lead {
  max-width: 660px;
  margin: 10px 0 0;
  color: var(--v2-ink-2);
  font-size: 13px;
  line-height: 1.75;
}
.create-button {
  flex: none;
  min-height: 40px;
  padding-inline: 18px;
}
.project-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(270px, 1fr));
  gap: 13px;
}
.project-card {
  min-height: 190px;
  display: flex;
  flex-direction: column;
  padding: 17px;
  border: 1px solid var(--v2-line);
  border-radius: 7px;
  background: color-mix(in srgb, var(--v2-paper-2) 94%, #fff);
  color: inherit;
  text-decoration: none;
  transition:
    transform 160ms ease,
    border-color 160ms ease,
    box-shadow 160ms ease;
}
.project-card:hover {
  transform: translateY(-2px);
  border-color: var(--v2-line-strong);
  box-shadow: 0 12px 32px rgba(31, 27, 22, 0.08);
}
.card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.project-glyph {
  width: 34px;
  height: 34px;
  border-radius: 4px;
  background: var(--v2-paper-3);
  color: var(--v2-ink-2);
  font-size: 18px;
  line-height: 34px;
  text-align: center;
}
.revision {
  color: var(--v2-ink-3);
  font-size: 10.5px;
}
h2 {
  margin: 17px 0 3px;
  color: var(--v2-ink);
  font-size: 21px;
}
.author {
  margin: 0;
  color: var(--v2-ink-3);
  font-size: 12px;
}
.card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: auto;
  padding-top: 18px;
  border-top: 1px solid var(--v2-line);
  color: var(--v2-ink-3);
  font-size: 10.5px;
}
.card-foot strong {
  color: var(--v2-cinnabar);
  font-weight: 600;
}
.empty-state {
  display: grid;
  place-items: center;
  gap: 9px;
  padding: 68px 20px;
  border: 1px dashed var(--v2-line-strong);
  border-radius: 8px;
  background: color-mix(in srgb, var(--v2-paper-2) 72%, transparent);
  text-align: center;
}
.empty-glyph {
  width: 48px;
  height: 48px;
  border-radius: 5px;
  background: var(--v2-ink);
  color: #fff;
  font-size: 24px;
  line-height: 48px;
}
.empty-state h2 {
  margin: 3px 0 0;
  font-size: 23px;
}
.empty-state p {
  margin: 0 0 8px;
  color: var(--v2-ink-3);
  font-size: 12px;
}
.alert {
  padding: 10px 12px;
  border: 1px solid #e0bdb6;
  border-radius: 5px;
  background: #fbefec;
  color: var(--v2-cinnabar);
  font-size: 12px;
}
.loading-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(270px, 1fr));
  gap: 13px;
}
.skeleton-card {
  min-height: 190px;
  border-radius: 7px;
  background:
    linear-gradient(90deg, transparent, rgba(255, 255, 255, 0.65), transparent),
    var(--v2-paper-3);
  background-size: 240% 100%;
  animation: shimmer 1.3s linear infinite;
}
@keyframes shimmer {
  to {
    background-position: -240% 0;
  }
}
.modal-overlay {
  position: fixed;
  z-index: 100;
  inset: 0;
  display: grid;
  place-items: center;
  padding: 22px;
  background: rgba(25, 21, 17, 0.42);
  backdrop-filter: blur(4px);
}
.create-modal {
  width: min(500px, 94vw);
  padding: 23px;
  border: 1px solid var(--v2-line-strong);
  border-radius: 8px;
  background: var(--v2-paper-2);
  box-shadow: 0 26px 80px rgba(31, 27, 22, 0.28);
}
.modal-head {
  display: flex;
  justify-content: space-between;
  gap: 14px;
}
.modal-head h2 {
  margin: 0;
  font-size: 25px;
}
.close-button {
  width: 30px;
  height: 30px;
  border: 1px solid var(--v2-line);
  border-radius: 4px;
  background: transparent;
  color: var(--v2-ink-3);
  font-size: 18px;
}
.create-form {
  display: grid;
  gap: 13px;
  margin-top: 20px;
}
.field {
  display: grid;
  gap: 6px;
}
.field span {
  color: var(--v2-ink-3);
  font-size: 11.5px;
}
.field input,
.field select {
  min-height: 38px;
  padding: 0 10px;
  border: 1px solid var(--v2-line-strong);
  border-radius: 4px;
  outline: none;
  background: #fff;
  color: var(--v2-ink);
  font: inherit;
}
.field input:focus,
.field select:focus {
  border-color: var(--v2-cinnabar);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--v2-cinnabar) 12%, transparent);
}
.modal-note {
  margin: -2px 0 0;
  color: var(--v2-ink-3);
  font-size: 10.5px;
}
.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 4px;
}
@media (max-width: 760px) {
  .brand small,
  .user-chip,
  .main-nav {
    display: none;
  }
  .hero {
    align-items: flex-start;
    flex-direction: column;
  }
  .create-button {
    width: 100%;
  }
  .content {
    padding-top: 28px;
  }
}
</style>
