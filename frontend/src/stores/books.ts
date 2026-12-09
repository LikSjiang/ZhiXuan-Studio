import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { booksApi } from '@/api/books'
import type { BookSummary } from '@/api/types'

const LAST_BOOK_KEY = 'zhixuan:last-book'

export const useBooksStore = defineStore('books', () => {
  const items = ref<BookSummary[]>([])
  const currentBookId = ref<string | null>(localStorage.getItem(LAST_BOOK_KEY))
  const loading = ref(false)
  const currentBook = computed(() => items.value.find((book) => book.id === currentBookId.value) ?? items.value[0] ?? null)

  async function load() {
    loading.value = true
    try {
      items.value = (await booksApi.list()).items
      if (!items.value.some((book) => book.id === currentBookId.value)) {
        select(items.value[0]?.id ?? null)
      }
    } finally {
      loading.value = false
    }
    return items.value
  }

  function select(bookId: string | null) {
    currentBookId.value = bookId
    if (bookId) localStorage.setItem(LAST_BOOK_KEY, bookId)
    else localStorage.removeItem(LAST_BOOK_KEY)
  }

  async function create(title: string) {
    const book = await booksApi.create(title)
    items.value = [book, ...items.value]
    select(book.id)
    return book
  }

  return { items, currentBookId, currentBook, loading, load, select, create }
})
