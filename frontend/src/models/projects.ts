import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { workbenchService } from '@/services/workbench.service'
import type { CreateProjectPayload, ProjectSummary } from '@/typings/workbench'

export const useProjectsStore = defineStore('projects', () => {
  const items = ref<ProjectSummary[]>([])
  const loading = ref(false)
  const creating = ref(false)
  const error = ref('')

  const activeProjects = computed(() => items.value.filter((project) => project.status === 'active'))

  async function load() {
    loading.value = true
    error.value = ''
    try {
      items.value = (await workbenchService.listProjects(false)).items
      return items.value
    } catch (caught) {
      error.value = caught instanceof Error ? caught.message : '作品列表加载失败'
      throw caught
    } finally {
      loading.value = false
    }
  }

  async function create(payload: CreateProjectPayload) {
    creating.value = true
    error.value = ''
    try {
      const project = await workbenchService.createProject(payload)
      items.value = [project, ...items.value]
      return project
    } catch (caught) {
      error.value = caught instanceof Error ? caught.message : '作品创建失败'
      throw caught
    } finally {
      creating.value = false
    }
  }

  async function refreshProject(projectId: string) {
    const project = await workbenchService.getProject(projectId)
    const index = items.value.findIndex((item) => item.id === projectId)
    if (index >= 0) items.value[index] = project
    else items.value.unshift(project)
    return project
  }

  return { items, activeProjects, loading, creating, error, load, create, refreshProject }
})
