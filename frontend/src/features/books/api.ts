import { http } from '@/shared/api/http'
import type { BookDetail, BookSummary, CreateBookInput, UpdateBookInput } from './types'

export const booksApi = {
  list: (includeArchived = false) =>
    http.get<{ items: BookSummary[]; nextCursor: string | null }>(
      `/books?includeArchived=${includeArchived ? 'true' : 'false'}`,
    ),
  get: (bookId: string) => http.get<BookDetail>('/books/' + bookId),
  create: (input: CreateBookInput) => http.post<BookDetail>('/books', input),
  update: (bookId: string, input: UpdateBookInput) => http.patch<BookDetail>('/books/' + bookId, input),
}
