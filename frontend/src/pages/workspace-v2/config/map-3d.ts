export type Map3DShape = 'globe' | 'star_disk' | 'star_sea'
export type Map3DDisplayMode = 'auto' | Map3DShape | 'disabled'

export function resolveMap3DShape(
  unit: 'li' | 'light_year' | 'ten_thousand_light_years',
  mode: Map3DDisplayMode | undefined,
): Map3DShape {
  if (mode === 'globe' || mode === 'star_disk' || mode === 'star_sea') return mode
  if (mode === 'disabled') return 'globe'
  if (unit === 'light_year') return 'star_disk'
  if (unit === 'ten_thousand_light_years') return 'star_sea'
  return 'globe'
}
