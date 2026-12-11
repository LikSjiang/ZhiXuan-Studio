import { http } from '@/shared/api/http'
import type { CreateOutlineInput, OutlineNode, OutlineTree, UpdateOutlineInput } from './types'

function basePath(bookId: string): string {
  return `/books/${bookId}/outline/nodes`
}

export const outlineApi = {
  tree: (bookId: string) => http.get<OutlineTree>(basePath(bookId)),
  create: (bookId: string, input: CreateOutlineInput) => http.post<OutlineNode>(basePath(bookId), input),
  update: (bookId: string, nodeId: string, input: UpdateOutlineInput) =>
    http.patch<OutlineNode>(`${basePath(bookId)}/${nodeId}`, input),
  remove: (bookId: string, nodeId: string, baseVersion: number) =>
    http.delete<void>(`${basePath(bookId)}/${nodeId}?baseVersion=${baseVersion}`),
}
