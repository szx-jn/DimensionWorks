const ALEX_CAVES_DIMENSION_KEYS = [
  'alex_caves_dimensions:abyssal_chasm_key',
  'alex_caves_dimensions:candy_cavity_key',
  'alex_caves_dimensions:forlorn_hollows_key',
  'alex_caves_dimensions:magnetic_caves_key',
  'alex_caves_dimensions:primordial_caves_key',
  'alex_caves_dimensions:toxic_caves_key',
  'alex_caves_dimensions:prismatic_depths_key'
]

// 六把钥匙保留原生配方，供棱彩汇流装配。旅行统一走发运终端。
ItemEvents.rightClicked(event => {
  if (ALEX_CAVES_DIMENSION_KEYS.includes(event.item.id)) {
    event.cancel()
  }
})
