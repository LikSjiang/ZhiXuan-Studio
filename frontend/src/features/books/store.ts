import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { LAST_BOOK_STORAGE_KEY } from '@/shared/constants/storage'
import { booksApi } from './api'
import type { BookDetail, BookSummary, CreateBookInput, UpdateBookInput } from './types'

export const useBooksStore = defineStore('books', () => {
  const items = ref<BookSummary[]>([])
  const currentBookId = ref<string | null>(localStorage.getItem(LAST_BOOK_STORAGE_KEY))
  const includeArchived = ref(false)
  const loading = ref(false)
  const currentBook = computed(
    () => items.value.find((book) => book.id === currentBookId.value) ?? items.value[0] ?? null,
  )

  async function load() {
    loading.value = true
    try {
      items.value = (await booksApi.list(includeArchived.value)).items
      if (!items.value.some((book) => book.id === currentBookId.value)) {
        select(items.value[0]?.id ?? null)
      }
    } finally {
      loading.value = false
    }
    return items.value
  }

  async function get(bookId: string): Promise<BookDetail> {
    return booksApi.get(bookId)
  }

  function select(bookId: string | null) {
    currentBookId.value = bookId
    if (bookId) localStorage.setItem(LAST_BOOK_STORAGE_KEY, bookId)
    else localStorage.removeItem(LAST_BOOK_STORAGE_KEY)
  }

  async function create(input: CreateBookInput) {
    const book = await booksApi.create(input)
    items.value = [book, ...items.value]
    select(book.id)
    return book
  }

  async function update(bookId: string, input: UpdateBookInput) {
    const book = await booksApi.update(bookId, input)
    const index = items.value.findIndex((item) => item.id === bookId)
    if (index >= 0) items.value[index] = book
    if (!includeArchived.value && book.status === 'archived') {
      items.value = items.value.filter((item) => item.id !== bookId)
      if (currentBookId.value === bookId) select(items.value[0]?.id ?? null)
    }
    return book
  }

  async function reload() {
    return load()
  }

  return {
    items,
    currentBookId,
    includeArchived,
    currentBook,
    loading,
    load,
    reload,
    get,
    select,
    create,
    update,
  }
})
