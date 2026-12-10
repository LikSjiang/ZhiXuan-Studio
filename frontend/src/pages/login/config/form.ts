export interface LoginFormConfig {
  defaultUsername: string
  passwordMinLength: number
  deviceNameMaxLength: number
}

export const LOGIN_FORM_CONFIG: LoginFormConfig = {
  defaultUsername: 'author',
  passwordMinLength: 8,
  deviceNameMaxLength: 128,
}
