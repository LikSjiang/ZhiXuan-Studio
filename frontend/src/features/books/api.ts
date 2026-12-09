import { http } from '@/shared/api/http'
import type { BookSummary } from './types'

export const booksApi = {
  list: () => http.get<{ items: BookSummary[] }>('/books'),
  get: (bookId: string) => http.get<BookSummary>('/books/' + bookId),
  create: (title: string) => http.post<BookSummary>('/books', { title }),
}
