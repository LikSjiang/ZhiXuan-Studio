import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { booksService } from '@/services/books.service'
import { LAST_BOOK_STORAGE_KEY } from '@/constants/storage'
import type { BookSummary } from '@/typings/books'

export const useBooksStore = defineStore('books', () => {
  const items = ref<BookSummary[]>([])
  const currentBookId = ref<string | null>(localStorage.getItem(LAST_BOOK_STORAGE_KEY))
  const loading = ref(false)
  const currentBook = computed(
    () => items.value.find((book) => book.id === currentBookId.value) ?? items.value[0] ?? null,
  )

  async function load() {
    loading.value = true
    try {
      items.value = (await booksService.list()).items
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
    if (bookId) localStorage.setItem(LAST_BOOK_STORAGE_KEY, bookId)
    else localStorage.removeItem(LAST_BOOK_STORAGE_KEY)
  }

  async function create(title: string) {
    const book = await booksService.create(title)
    items.value = [book, ...items.value]
    select(book.id)
    return book
  }

  return { items, currentBookId, currentBook, loading, load, select, create }
})
