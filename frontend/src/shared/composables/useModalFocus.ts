import { nextTick, onBeforeUnmount, watch, type Ref } from 'vue'

const FOCUSABLE_SELECTOR = [
  'a[href]',
  'button:not([disabled])',
  'input:not([disabled])',
  'select:not([disabled])',
  'textarea:not([disabled])',
  '[tabindex]:not([tabindex="-1"])',
].join(',')

interface ModalFocusOptions {
  initialFocus?: () => HTMLElement | null
  onClose?: () => void
}

export function useModalFocus(
  isOpen: () => boolean,
  container: Ref<HTMLElement | null>,
  options: ModalFocusOptions = {},
) {
  let previousFocus: HTMLElement | null = null
  let previousBodyOverflow = ''

  function focusableElements() {
    if (!container.value) return []
    return [...container.value.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)].filter(
      (element) => element.getClientRects().length > 0,
    )
  }

  function focusInitialElement() {
    const target = options.initialFocus?.() ?? focusableElements()[0] ?? container.value
    target?.focus()
  }

  function handleKeydown(event: KeyboardEvent) {
    if (event.key === 'Escape') {
      if (!options.onClose) return
      event.preventDefault()
      event.stopPropagation()
      options.onClose()
      return
    }
    if (event.key !== 'Tab') return

    const focusable = focusableElements()
    if (!focusable.length) {
      event.preventDefault()
      container.value?.focus()
      return
    }

    const first = focusable[0]!
    const last = focusable[focusable.length - 1]!
    const active = document.activeElement instanceof HTMLElement ? document.activeElement : null

    if (!active || !container.value?.contains(active)) {
      event.preventDefault()
      ;(event.shiftKey ? last : first).focus()
      return
    }
    if (event.shiftKey && active === first) {
      event.preventDefault()
      last.focus()
    } else if (!event.shiftKey && active === last) {
      event.preventDefault()
      first.focus()
    }
  }

  watch(
    isOpen,
    async (open) => {
      if (open) {
        previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null
        previousBodyOverflow = document.body.style.overflow
        document.body.style.overflow = 'hidden'
        await nextTick()
        focusInitialElement()
        return
      }
      document.body.style.overflow = previousBodyOverflow
      if (previousFocus?.isConnected) previousFocus.focus()
      previousFocus = null
    },
    { flush: 'post' },
  )

  onBeforeUnmount(() => {
    if (isOpen()) document.body.style.overflow = previousBodyOverflow
  })

  return { handleKeydown }
}
