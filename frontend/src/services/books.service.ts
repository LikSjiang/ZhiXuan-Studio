import { http } from './http'
import type { BookSummary } from '@/typings/books'

export const booksService = {
  list: () => http.get<{ items: BookSummary[] }>('/books'),
  get: (bookId: string) => http.get<BookSummary>('/books/' + bookId),
  create: (title: string) => http.post<BookSummary>('/books', { title }),
}
