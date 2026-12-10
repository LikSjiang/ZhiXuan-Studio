import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/models/auth'
import { useBooksStore } from '@/models/books'
import { ROUTE_NAMES } from '@/constants/routes'

export function useWorkspace() {
  const auth = useAuthStore()
  const books = useBooksStore()
  const router = useRouter()
  const route = useRoute()

  const activeBookId = computed(() => {
    const routeBookId = route.params.bookId
    if (typeof routeBookId === 'string') return routeBookId
    return books.currentBookId ?? books.currentBook?.id ?? null
  })

  async function initialize() {
    if (books.items.length === 0) await books.load()
    if (!route.params.bookId && books.currentBook && route.name === ROUTE_NAMES.books) {
      await router.replace({
        name: ROUTE_NAMES.editor,
        params: { bookId: books.currentBook.id },
      })
    }
  }

  async function selectBook(bookId: string) {
    books.select(bookId)
    await router.push({ name: ROUTE_NAMES.editor, params: { bookId } })
  }

  async function signOut() {
    await auth.logout()
    await router.replace({ name: ROUTE_NAMES.login })
  }

  return { auth, books, activeBookId, initialize, selectBook, signOut }
}
