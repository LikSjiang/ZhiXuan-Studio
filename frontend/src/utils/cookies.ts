export function readCookie(name: string): string | null {
  if (typeof document === 'undefined') return null
  const prefix = name + '='
  for (const part of document.cookie.split(';')) {
    const value = part.trim()
    if (value.startsWith(prefix)) return decodeURIComponent(value.slice(prefix.length))
  }
  return null
}
