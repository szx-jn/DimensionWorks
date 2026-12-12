ServerEvents.recipes(event => {
  event.remove({ id: 'alex_caves_dimensions:prismatic_depths_key_horizontal' })
  event.remove({ id: 'alex_caves_dimensions:prismatic_depths_key_vertical' })

  event.custom({
    type: 'create:mechanical_crafting',
    accept_mirrored: false,
    pattern: ['ABC', 'DED', 'FGH'],
    key: {
      A: { item: 'alex_caves_dimensions:abyssal_chasm_key' },
      B: { item: 'alex_caves_dimensions:candy_cavity_key' },
      C: { item: 'alex_caves_dimensions:forlorn_hollows_key' },
      D: { item: 'dimensionworks_pressure_crystals:high_pressure_crystal' },
      E: { item: 'minecraft:magma_cream' },
      F: { item: 'alex_caves_dimensions:magnetic_caves_key' },
      G: { item: 'alex_caves_dimensions:primordial_caves_key' },
      H: { item: 'alex_caves_dimensions:toxic_caves_key' }
    },
    result: { id: 'alex_caves_dimensions:prismatic_depths_key' }
  }).id('dimensionworks:prismatic_depths_key/industrial_assembly')
})
