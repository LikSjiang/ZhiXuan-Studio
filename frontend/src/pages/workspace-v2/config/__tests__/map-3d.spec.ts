import { describe, expect, it } from 'vitest'
import { resolveMap3DShape } from '../map-3d'

describe('resolveMap3DShape', () => {
  it('derives the default shape from map unit', () => {
    expect(resolveMap3DShape('li', 'auto')).toBe('globe')
    expect(resolveMap3DShape('light_year', 'auto')).toBe('star_disk')
    expect(resolveMap3DShape('ten_thousand_light_years', 'auto')).toBe('star_sea')
  })

  it('honors explicit presentation overrides', () => {
    expect(resolveMap3DShape('li', 'star_sea')).toBe('star_sea')
    expect(resolveMap3DShape('light_year', 'globe')).toBe('globe')
  })
})
