<script setup lang="ts">
import { useRoute } from 'vue-router'
import PagePlaceholder from '@/components/common/PagePlaceholder.vue'
import { OFFLINE_PAGE_CONFIG } from './config'

const route = useRoute()
</script>

<template>
  <PagePlaceholder :config="OFFLINE_PAGE_CONFIG" :route-path="route.fullPath" />
</template>
