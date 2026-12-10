import { defineConfig, presetWind3 } from 'unocss'

export default defineConfig({
  presets: [presetWind3()],
  theme: {
    colors: {
      brand: {
        DEFAULT: 'var(--primary)',
        hover: 'var(--primary-hover)',
        soft: 'var(--primary-bg)',
      },
      ink: 'var(--ink)',
      muted: 'var(--ink-3)',
      surface: 'var(--paper-2)',
      line: 'var(--rule)',
    },
  },
  shortcuts: {
    'skeleton-page': 'flex flex-col gap-4 p-6',
    'skeleton-title': 'm-0 text-[22px] font-semibold',
    'skeleton-panel':
      'flex flex-col items-start gap-2 rounded-[var(--radius)] border border-line bg-surface p-6 shadow-[var(--shadow)]',
  },
})
