<script setup lang="ts">
import { CREATE_BOOK_FORM_CONFIG } from '../config'

export interface CreateBookFormProps {
  modelValue: string
  creating: boolean
}

export interface CreateBookFormEmits {
  'update:modelValue': [value: string]
  submit: []
}

const props = defineProps<CreateBookFormProps>()
const emit = defineEmits<CreateBookFormEmits>()

function handleInput(event: Event) {
  emit('update:modelValue', (event.target as HTMLInputElement).value)
}
</script>

<template>
  <form class="create" @submit.prevent="emit('submit')">
    <input
      :value="props.modelValue"
      class="input"
      :maxlength="CREATE_BOOK_FORM_CONFIG.maxLength"
      :placeholder="CREATE_BOOK_FORM_CONFIG.placeholder"
      @input="handleInput"
    />
    <button class="btn primary" :disabled="props.creating || !props.modelValue.trim()">
      {{ props.creating ? CREATE_BOOK_FORM_CONFIG.busyLabel : CREATE_BOOK_FORM_CONFIG.submitLabel }}
    </button>
  </form>
</template>

<style scoped>
.create {
  display: flex;
  gap: var(--space-1);
}
</style>
