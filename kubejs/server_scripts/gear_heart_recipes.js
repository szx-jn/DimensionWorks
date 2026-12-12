const repairFragmentIds = [
  'kubejs:gear_heart_repair_fragment_1',
  'kubejs:gear_heart_repair_fragment_2',
  'kubejs:gear_heart_repair_fragment_3',
  'kubejs:gear_heart_repair_fragment_4',
  'kubejs:gear_heart_repair_fragment_5',
  'kubejs:gear_heart_repair_fragment_6',
  'kubejs:gear_heart_repair_fragment_7'
]

ServerEvents.recipes(event => {
  const register = (json, id) => {
    event.custom(json).id(id)
  }

  const incompleteFragment = { item: 'kubejs:incomplete_gear_heart_repair_fragment_1' }
  const metalCrystals = ['iron', 'copper', 'zinc', 'gold', 'tin', 'osmium']
  const sequence = []
  metalCrystals.forEach(metal => {
    sequence.push({
      type: 'create:deploying',
      ingredients: [
        incompleteFragment,
        {
          type: 'neoforge:components',
          items: 'dimensionworks_pressure_crystals:low_pressure_crystal',
          components: {
            'minecraft:custom_data': {
              DimensionWorks: { Metal: metal }
            }
          }
        }
      ],
      results: [{ id: 'kubejs:incomplete_gear_heart_repair_fragment_1' }]
    })
  })
  sequence.push({
    type: 'create:pressing',
    ingredients: [incompleteFragment],
    results: [{ id: 'kubejs:incomplete_gear_heart_repair_fragment_1' }]
  })

  register({
    type: 'create:sequenced_assembly',
    ingredient: { item: 'create:andesite_alloy' },
    transitional_item: { id: 'kubejs:incomplete_gear_heart_repair_fragment_1' },
    loops: 1,
    sequence: sequence,
    results: [{ id: repairFragmentIds[0] }]
  }, repairFragmentIds[0])

  register({
    type: 'create:compacting',
    ingredients: [
      { item: 'create:iron_sheet' },
      { item: 'create:brass_sheet' },
      { item: 'create:precision_mechanism' },
      { item: 'mekanism:basic_control_circuit' },
      { item: 'dimensionworks_pressure_crystals:medium_pressure_crystal' }
    ],
    results: [{ id: repairFragmentIds[1] }]
  }, repairFragmentIds[1])

  register({
    type: 'mekanism:enriching',
    input: { item: 'dimensionworks_cave_factory:polarity_matrix', count: 1 },
    output: { id: repairFragmentIds[2] }
  }, repairFragmentIds[2])

  register({
    type: 'create:mechanical_crafting',
    accept_mirrored: false,
    pattern: ['LML', 'CPC', 'EDE'],
    key: {
      L: { item: 'ae2:logic_processor' },
      C: { item: 'mekanism:basic_control_circuit' },
      E: { item: 'create:electron_tube' },
      P: { item: 'create:precision_mechanism' },
      M: { item: 'dimensionworks_cave_factory:genesis_matrix' },
      D: { item: 'dimensionworks_cave_factory:decay_matrix' }
    },
    result: { id: repairFragmentIds[3] }
  }, repairFragmentIds[3])

  register({
    type: 'create:mechanical_crafting',
    accept_mirrored: false,
    pattern: ['TUB', 'PDP', 'TUM'],
    key: {
      T: { item: 'dimensionworks_cave_factory:pressure_matrix' },
      U: { item: 'dimensionworks_cave_factory:umbral_matrix' },
      B: { item: 'kubejs:bounce_tape' },
      M: { item: 'dimensionworks_mek_stress:cross_dimension_transmitter_tier1' },
      P: { item: 'create:precision_mechanism' },
      D: { item: 'dimensionworks_mek_stress:memory_drive_ddr1' }
    },
    result: { id: repairFragmentIds[4] }
  }, repairFragmentIds[4])

  register({
    type: 'create:mechanical_crafting',
    accept_mirrored: false,
    pattern: ['CUG', 'EAE', 'CUG'],
    key: {
      C: { item: 'mekanism:basic_universal_cable' },
      U: { item: 'ae2:fluix_crystal' },
      E: { item: 'create:electron_tube' },
      A: { item: 'appliedcreate:me_gearbox' },
      G: { item: 'dimensionworks_cave_factory:crystal_matrix' }
    },
    result: { id: repairFragmentIds[5] }
  }, repairFragmentIds[5])

  event.recipes.create.mixing('kubejs:end_phase_lattice', [
    '4x minecraft:end_stone',
    '2x ae2:ender_dust',
    'dimensionworks_pressure_crystals:high_pressure_crystal'
  ]).heated().id('dimensionworks:gear_heart/end_phase_lattice')

  register({
    type: 'create:mechanical_crafting',
    accept_mirrored: false,
    pattern: ['ABCDE', 'FGHIJ', 'KLMNO', 'PQRAB', 'CDGHI'],
    key: {
      A: { item: 'dimensionworks_cave_factory:polarity_matrix' },
      B: { item: 'dimensionworks_cave_factory:genesis_matrix' },
      C: { item: 'dimensionworks_cave_factory:decay_matrix' },
      D: { item: 'dimensionworks_cave_factory:pressure_matrix' },
      E: { item: 'dimensionworks_cave_factory:umbral_matrix' },
      F: { item: 'dimensionworks_cave_factory:crystal_matrix' },
      G: { item: 'ae2:engineering_processor' },
      H: { item: 'ae2:logic_processor' },
      I: { item: 'mekanism:alloy_atomic' },
      J: { item: 'dimensionworks_mek_stress:memory_card_ddr3_balanced' },
      K: { item: 'create:precision_mechanism' },
      L: { item: 'draconicevolution:reactor_core' },
      M: { item: 'draconicevolution:reactor_stabilizer' },
      N: { item: 'draconicevolution:reactor_injector' },
      O: { item: 'appliedcreate:me_gearbox' },
      P: { item: 'dimensionworks_mek_stress:memory_drive_ddr3' },
      Q: { item: 'kubejs:mixed_metal' },
      R: { item: 'kubejs:end_phase_lattice' }
    },
    result: { id: repairFragmentIds[6] }
  }, repairFragmentIds[6])
})
