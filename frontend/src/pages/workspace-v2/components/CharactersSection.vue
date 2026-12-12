<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useWorkbenchStore } from '@/models/workbench'
import type {
  Character,
  CharacterRelation,
  PowerTrackEntry,
  WorkbenchDocument,
} from '@/typings/workbench'
import { chaptersOf, entityId, joinList, splitList } from '../config/entity-utils'

const props = defineProps<{
  document: WorkbenchDocument
}>()

const workbench = useWorkbenchStore()
const selectedId = ref<string | null>(null)
const search = ref('')
const roleFilter = ref('全部')
const roles = ['主角', '重要配角', '配角', '反派', '龙套']
const statuses = ['存活', '失踪', '死亡', '封印']

const characters = computed(() => props.document.characters)
const selected = computed(() => characters.value.find((item) => item.id === selectedId.value) ?? null)
const chapters = computed(() => chaptersOf(props.document))
const levels = computed(() =>
  [...props.document.powerSystem.mainLine.levels].sort((left, right) => left.order - right.order),
)
const filtered = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  return characters.value.filter((character) => {
    const roleMatches = roleFilter.value === '全部' || character.role === roleFilter.value
    const keywordMatches =
      !keyword ||
      `${character.name} ${joinList(character.aliases)} ${character.goal} ${character.tags?.join(' ')}`
        .toLowerCase()
        .includes(keyword)
    return roleMatches && keywordMatches
  })
})

watch(
  () => characters.value.map((character) => character.id),
  (ids) => {
    if (!selectedId.value || !ids.includes(selectedId.value)) selectedId.value = ids[0] ?? null
  },
  { immediate: true },
)

function entityName(list: Array<Record<string, unknown>>, id: string | null | undefined) {
  if (!id) return '—'
  const item = list.find((entry) => entry.id === id)
  return typeof item?.name === 'string' ? item.name : typeof item?.title === 'string' ? item.title : '—'
}

function createCharacter() {
  const character: Character = {
    id: entityId('character'),
    name: '未命名人物',
    aliases: [],
    role: '配角',
    factionId: null,
    originPlaceId: null,
    appearance: '',
    personality: '',
    goal: '',
    secret: '',
    powerTrack: [],
    relations: [],
    firstChapterId: null,
    status: '存活',
    tags: [],
    notes: '',
  }
  workbench.mutateDocument((document) => {
    document.characters.unshift(character)
  })
  selectedId.value = character.id
}

function updateCharacter(patch: Partial<Character>) {
  if (!selected.value) return
  workbench.mutateDocument(() => {
    Object.assign(selected.value as Character, patch)
  })
}

function updateListField(field: 'aliases' | 'tags', value: string) {
  updateCharacter({ [field]: splitList(value) } as Partial<Character>)
}

function removeCharacter() {
  if (!selected.value) return
  if (!window.confirm(`删除人物「${selected.value.name}」？`)) return
  const id = selected.value.id
  workbench.mutateDocument((document) => {
    document.characters = document.characters.filter((character) => character.id !== id)
    document.characters.forEach((character) => {
      character.relations = (character.relations ?? []).filter((relation) => relation.targetId !== id)
    })
    document.factions.forEach((faction) => {
      if (faction.leaderId === id) faction.leaderId = null
    })
    document.outline.volumes.forEach((volume) => {
      if (volume.antagonistId === id) volume.antagonistId = null
      volume.arcs.forEach((arc) => {
        arc.chapters.forEach((chapter) => {
          chapter.characterIds = (chapter.characterIds ?? []).filter((characterId) => characterId !== id)
          if (chapter.povCharacterId === id) chapter.povCharacterId = null
        })
      })
    })
  })
}

function addPowerTrack() {
  if (!selected.value || !chapters.value.length || !levels.value.length) return
  updateCharacter({
    powerTrack: [
      ...(selected.value.powerTrack ?? []),
      {
        chapterId: chapters.value[0]!.id,
        levelId: levels.value[0]!.id,
        note: '',
      },
    ],
  })
}

function updatePowerTrack(index: number, patch: Partial<PowerTrackEntry>) {
  if (!selected.value) return
  const next = (selected.value.powerTrack ?? []).map((entry, current) =>
    current === index ? { ...entry, ...patch } : entry,
  )
  updateCharacter({ powerTrack: next })
}

function removePowerTrack(index: number) {
  if (!selected.value) return
  updateCharacter({
    powerTrack: (selected.value.powerTrack ?? []).filter((_, current) => current !== index),
  })
}

function addRelation() {
  if (!selected.value) return
  const target = characters.value.find((character) => character.id !== selected.value?.id)
  if (!target) return
  updateCharacter({
    relations: [
      ...(selected.value.relations ?? []),
      { targetId: target.id, type: '关联', intensity: 3, note: '' },
    ],
  })
}

function updateRelation(index: number, patch: Partial<CharacterRelation>) {
  if (!selected.value) return
  const next = (selected.value.relations ?? []).map((relation, current) =>
    current === index ? { ...relation, ...patch } : relation,
  )
  updateCharacter({ relations: next })
}

function removeRelation(index: number) {
  if (!selected.value) return
  updateCharacter({
    relations: (selected.value.relations ?? []).filter((_, current) => current !== index),
  })
}
</script>

<template>
  <div class="characters-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">设定 · 人物</p>
        <h1 class="serif">人物要能长大，也要留下轨迹</h1>
        <p>先记录定位、目标和秘密；境界与关系可以随着剧情逐步补全。</p>
      </div>
      <button class="btn primary" type="button" @click="createCharacter">+ 新建人物</button>
    </header>

    <div class="characters-layout">
      <section class="list-panel">
        <div class="list-tools">
          <input v-model="search" aria-label="搜索人物" placeholder="搜索姓名、别名或目标" />
          <select v-model="roleFilter" aria-label="筛选定位">
            <option>全部</option>
            <option v-for="role in roles" :key="role">{{ role }}</option>
          </select>
        </div>
        <p class="result-count">{{ filtered.length }} / {{ characters.length }} 人</p>

        <div v-if="filtered.length" class="character-list">
          <button
            v-for="character in filtered"
            :key="character.id"
            class="character-card"
            :class="{ active: selectedId === character.id }"
            type="button"
            @click="selectedId = character.id"
          >
            <span class="role-tag">{{ character.role || '未定位' }}</span>
            <strong class="serif">{{ character.name || '未命名人物' }}</strong>
            <span class="character-meta">
              {{ entityName(props.document.factions, character.factionId) }} ·
              {{ character.status || '状态未填' }}
            </span>
            <span class="character-goal">{{ character.goal || '还没有记录目标' }}</span>
          </button>
        </div>
        <div v-else class="empty-list">
          <strong class="serif">还没有人物</strong>
          <p>先新建一个只有名字的空壳，也可以。</p>
          <button class="btn" type="button" @click="createCharacter">新建第一个人物</button>
        </div>
      </section>

      <section v-if="selected" class="editor-panel">
        <div class="editor-head">
          <div>
            <p class="eyebrow">人物档案</p>
            <h2 class="serif">{{ selected.name || '未命名人物' }}</h2>
          </div>
          <button class="btn danger" type="button" @click="removeCharacter">删除</button>
        </div>

        <div class="form-grid">
          <label class="field">
            <span>姓名</span>
            <input
              :value="selected.name"
              @input="updateCharacter({ name: ($event.target as HTMLInputElement).value })"
            />
          </label>
          <label class="field">
            <span>定位</span>
            <select
              :value="selected.role"
              @change="updateCharacter({ role: ($event.target as HTMLSelectElement).value })"
            >
              <option v-for="role in roles" :key="role">{{ role }}</option>
            </select>
          </label>
          <label class="field">
            <span>别名</span>
            <input
              :value="joinList(selected.aliases)"
              placeholder="用逗号分隔"
              @input="updateListField('aliases', ($event.target as HTMLInputElement).value)"
            />
          </label>
          <label class="field">
            <span>状态</span>
            <select
              :value="selected.status"
              @change="updateCharacter({ status: ($event.target as HTMLSelectElement).value })"
            >
              <option v-for="status in statuses" :key="status">{{ status }}</option>
            </select>
          </label>
          <label class="field">
            <span>所属势力</span>
            <select
              :value="selected.factionId ?? ''"
              @change="updateCharacter({ factionId: ($event.target as HTMLSelectElement).value || null })"
            >
              <option value="">无</option>
              <option v-for="faction in props.document.factions" :key="String(faction.id)" :value="faction.id">
                {{ faction.name }}
              </option>
            </select>
          </label>
          <label class="field">
            <span>出身地</span>
            <select
              :value="selected.originPlaceId ?? ''"
              @change="updateCharacter({ originPlaceId: ($event.target as HTMLSelectElement).value || null })"
            >
              <option value="">未填写</option>
              <option
                v-for="location in props.document.locations"
                :key="String(location.id)"
                :value="location.id"
              >
                {{ location.name }}
              </option>
            </select>
          </label>
          <label class="field">
            <span>首次出场</span>
            <select
              :value="selected.firstChapterId ?? ''"
              @change="updateCharacter({ firstChapterId: ($event.target as HTMLSelectElement).value || null })"
            >
              <option value="">未填写</option>
              <option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">
                {{ chapter.label }}
              </option>
            </select>
          </label>
          <label class="field">
            <span>标签</span>
            <input
              :value="joinList(selected.tags)"
              @input="updateListField('tags', ($event.target as HTMLInputElement).value)"
            />
          </label>
          <label class="field span-2">
            <span>外貌</span>
            <textarea
              rows="3"
              :value="selected.appearance"
              @input="updateCharacter({ appearance: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>
          <label class="field span-2">
            <span>性格</span>
            <textarea
              rows="3"
              :value="selected.personality"
              @input="updateCharacter({ personality: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>
          <label class="field span-2">
            <span>目标</span>
            <textarea
              rows="3"
              :value="selected.goal"
              @input="updateCharacter({ goal: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>
          <label class="field span-2 secret-field">
            <span>秘密（写作时注意勿轻易暴露）</span>
            <textarea
              rows="4"
              :value="selected.secret"
              @input="updateCharacter({ secret: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>          <label class="field span-2">
            <span>备注</span>
            <textarea
              rows="3"
              :value="selected.notes"
              @input="updateCharacter({ notes: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>
        </div>

        <section class="subsection">
          <div class="subsection-head">
            <div>
              <h3 class="serif">境界轨迹</h3>
              <p>按章节记录突破，最新一条代表当前境界。</p>
            </div>
            <button class="btn" type="button" :disabled="!chapters.length || !levels.length" @click="addPowerTrack">
              + 记录突破
            </button>
          </div>
          <div v-if="selected.powerTrack?.length" class="track-list">
            <div v-for="(track, index) in selected.powerTrack" :key="index" class="track-row">
              <select
                :value="track.chapterId"
                aria-label="突破章节"
                @change="updatePowerTrack(index, { chapterId: ($event.target as HTMLSelectElement).value })"
              >
                <option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">
                  {{ chapter.label }}
                </option>
              </select>
              <select
                :value="track.levelId"
                aria-label="突破境界"
                @change="updatePowerTrack(index, { levelId: ($event.target as HTMLSelectElement).value })"
              >
                <option v-for="level in levels" :key="level.id" :value="level.id">{{ level.name }}</option>
              </select>
              <input
                :value="track.note"
                placeholder="备注"
                @input="updatePowerTrack(index, { note: ($event.target as HTMLInputElement).value })"
              />
              <button class="remove-button" type="button" @click="removePowerTrack(index)">×</button>
            </div>
          </div>
          <p v-else class="muted-note">
            {{ chapters.length && levels.length ? '还没有境界轨迹。' : '先建立章纲和境界体系，才能记录突破。' }}
          </p>
        </section>

        <section class="subsection">
          <div class="subsection-head">
            <div>
              <h3 class="serif">人物关系</h3>
              <p>记录关系类型和强度，后续会接入关系图。</p>
            </div>
            <button class="btn" type="button" :disabled="characters.length < 2" @click="addRelation">
              + 添加关系
            </button>
          </div>
          <div v-if="selected.relations?.length" class="relation-list">
            <div v-for="(relation, index) in selected.relations" :key="index" class="relation-row">
              <select
                :value="relation.targetId"
                aria-label="关联人物"
                @change="updateRelation(index, { targetId: ($event.target as HTMLSelectElement).value })"
              >
                <option
                  v-for="character in characters.filter((item) => item.id !== selected?.id)"
                  :key="character.id"
                  :value="character.id"
                >
                  {{ character.name }}
                </option>
              </select>
              <input
                :value="relation.type"
                placeholder="关系类型"
                @input="updateRelation(index, { type: ($event.target as HTMLInputElement).value })"
              />
              <select
                :value="relation.intensity"
                aria-label="关系强度"
                @change="updateRelation(index, { intensity: Number(($event.target as HTMLSelectElement).value) })"
              >
                <option v-for="value in [1, 2, 3, 4, 5]" :key="value" :value="value">强度 {{ value }}</option>
              </select>
              <button class="remove-button" type="button" @click="removeRelation(index)">×</button>
            </div>
          </div>
          <p v-else class="muted-note">
            {{ characters.length < 2 ? '至少再建一个人物，才能添加关系。' : '还没有人物关系。' }}
          </p>
        </section>
      </section>

      <section v-else class="editor-panel blank-editor">
        <span class="blank-glyph serif">人</span>
        <h2 class="serif">选择一个人物开始编辑</h2>
        <p>也可以直接新建只有名字的人物空壳。</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.characters-page {
  display: grid;
  gap: 15px;
}
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
}
.eyebrow {
  margin: 0 0 5px;
  color: var(--v2-cinnabar);
  font-size: 10.5px;
  letter-spacing: 1.2px;
}
h1 {
  margin: 0;
  color: var(--v2-ink);
  font-size: clamp(24px, 3vw, 32px);
}
.page-head p {
  max-width: 720px;
  margin: 7px 0 0;
  color: var(--v2-ink-3);
  font-size: 12px;
  line-height: 1.7;
}
.btn {
  min-height: 33px;
  padding: 0 11px;
  border: 1px solid var(--v2-line-strong);
  border-radius: 4px;
  background: var(--v2-paper-2);
  color: var(--v2-ink-2);
  font-size: 11px;
}
.btn.primary {
  border-color: var(--v2-cinnabar);
  background: var(--v2-cinnabar);
  color: #fff;
}
.btn.danger {
  border-color: #e0bdb6;
  color: var(--v2-cinnabar);
}
.btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.characters-layout {
  min-height: 600px;
  display: grid;
  grid-template-columns: minmax(250px, 0.78fr) minmax(0, 1.5fr);
  gap: 12px;
}
.list-panel,
.editor-panel {
  min-width: 0;
  padding: 13px;
  border: 1px solid var(--v2-line);
  border-radius: 7px;
  background: var(--v2-paper-2);
}
.list-panel {
  align-self: start;
}
.list-tools {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 105px;
  gap: 7px;
}
input,
select,
textarea {
  width: 100%;
  border: 1px solid var(--v2-line-strong);
  border-radius: 4px;
  outline: none;
  background: #fff;
  color: var(--v2-ink);
  font: 12px/1.6 var(--sans);
}
input,
select {
  min-height: 33px;
  padding: 0 8px;
}
textarea {
  resize: vertical;
  padding: 8px 9px;
}
input:focus,
select:focus,
textarea:focus {
  border-color: var(--v2-cinnabar);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--v2-cinnabar) 12%, transparent);
}
.result-count {
  margin: 8px 1px;
  color: var(--v2-ink-3);
  font-size: 10.5px;
}
.character-list {
  display: grid;
  gap: 5px;
}
.character-card {
  display: grid;
  gap: 3px;
  padding: 10px;
  border: 1px solid transparent;
  border-radius: 4px;
  background: transparent;
  text-align: left;
}
.character-card:hover {
  background: var(--v2-paper-3);
}
.character-card.active {
  border-color: var(--v2-line-strong);
  background: var(--v2-paper-3);
}
.role-tag {
  color: var(--v2-cinnabar);
  font-size: 10px;
}
.character-card strong {
  font-size: 15px;
}
.character-meta,
.character-goal {
  overflow: hidden;
  color: var(--v2-ink-3);
  font-size: 10.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.character-goal {
  color: var(--v2-ink-2);
}
.empty-list,
.blank-editor {
  min-height: 220px;
  display: grid;
  place-items: center;
  align-content: center;
  gap: 8px;
  padding: 22px;
  color: var(--v2-ink-3);
  text-align: center;
}
.empty-list p,
.blank-editor p {
  margin: 0;
  font-size: 12px;
}
.blank-glyph {
  width: 48px;
  height: 48px;
  border-radius: 5px;
  background: var(--v2-paper-3);
  color: var(--v2-ink-2);
  font-size: 23px;
  line-height: 48px;
}
.editor-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--v2-line);
}
.editor-head h2 {
  margin: 0;
  font-size: 21px;
}
.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-top: 13px;
}
.field {
  display: grid;
  gap: 4px;
}
.field > span {
  color: var(--v2-ink-3);
  font-size: 10.5px;
}
.span-2 {
  grid-column: span 2;
}
.secret-field textarea {
  background: #fbf6e9;
}
.subsection {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid var(--v2-line);
}
.subsection-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.subsection-head h3 {
  margin: 0;
  font-size: 16px;
}
.subsection-head p {
  margin: 4px 0 0;
  color: var(--v2-ink-3);
  font-size: 10.5px;
}
.track-list,
.relation-list {
  display: grid;
  gap: 6px;
  margin-top: 10px;
}
.track-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 150px minmax(110px, 0.7fr) 30px;
  gap: 5px;
}
.relation-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(100px, 0.7fr) 100px 30px;
  gap: 5px;
}
.remove-button {
  border: 1px solid var(--v2-line);
  border-radius: 4px;
  background: var(--v2-paper-2);
  color: var(--v2-cinnabar);
}
.muted-note {
  margin: 10px 0 0;
  color: var(--v2-ink-3);
  font-size: 11px;
}
@media (max-width: 1040px) {
  .characters-layout {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 680px) {
  .page-head {
    align-items: flex-start;
    flex-direction: column;
  }
  .form-grid {
    grid-template-columns: 1fr;
  }
  .span-2 {
    grid-column: span 1;
  }
  .track-row,
  .relation-row {
    grid-template-columns: 1fr;
  }
  .remove-button {
    min-height: 30px;
  }
}
</style>
