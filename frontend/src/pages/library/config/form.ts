export interface CreateBookFormConfig {
  placeholder: string
  maxLength: number
  submitLabel: string
  busyLabel: string
}

export const CREATE_BOOK_FORM_CONFIG: CreateBookFormConfig = {
  placeholder: '新书书名',
  maxLength: 200,
  submitLabel: '新建',
  busyLabel: '创建中…',
}
