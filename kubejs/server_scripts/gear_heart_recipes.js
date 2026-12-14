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
    ingredient: { item: 'kubejs:calibrated_gears' },
    transitional_item: { id: 'kubejs:incomplete_gear_heart_repair_fragment_1' },
    loops: 1,
    sequence: sequence,
    results: [{ id: repairFragmentIds[0] }]
  }, repairFragmentIds[0])

  register({
    type: 'create:compacting',
    ingredients: [
      { item: 'kubejs:laminated_busbar' },
      { item: 'kubejs:calibrated_gears' },
      { item: 'create:precision_mechanism' },
      { item: 'mekanism:basic_control_circuit' },
      { item: 'dimensionworks_pressure_crystals:medium_pressure_crystal' }
    ],
    results: [{ id: repairFragmentIds[1] }]
  }, repairFragmentIds[1])

  register({
    type: 'create:compacting',
    ingredients: [
      { item: 'kubejs:magnetic_mesh' },
      { item: 'alexscaves:scarlet_neodymium_ingot' },
      { item: 'alexscaves:azure_neodymium_ingot' },
      { item: 'create:crushed_raw_iron' },
      { item: 'kubejs:laminated_busbar' }
    ],
    results: [{ id: repairFragmentIds[2] }]
  }, repairFragmentIds[2])

  register({
    type: 'create:mechanical_crafting',
    accept_mirrored: false,
    pattern: ['LBL', 'CPC', 'EBE'],
    key: {
      L: { item: 'ae2:logic_processor' },
      C: { item: 'mekanism:basic_control_circuit' },
      E: { item: 'create:electron_tube' },
      P: { item: 'create:precision_mechanism' },
      B: { item: 'kubejs:etched_board' }
    },
    result: { id: repairFragmentIds[3] }
  }, repairFragmentIds[3])

  register({
    type: 'create:mechanical_crafting',
    accept_mirrored: false,
    pattern: ['SUB', 'PDP', 'SUM'],
    key: {
      S: { item: 'kubejs:pressure_seal' },
      U: { item: 'create:fluid_pipe' },
      B: { item: 'kubejs:bounce_tape' },
      M: { item: 'kubejs:laminated_busbar' },
      P: { item: 'create:precision_mechanism' },
      D: { item: 'ae2:engineering_processor' }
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
      A: { item: 'ae2:speed_card' },
      G: { item: 'kubejs:crystal_oscillator' }
    },
    result: { id: repairFragmentIds[5] }
  }, repairFragmentIds[5])

  event.recipes.create.mixing('kubejs:end_phase_lattice', [
    'minecraft:end_stone', 'minecraft:end_stone', 'minecraft:end_stone', 'minecraft:end_stone',
    'ae2:ender_dust', 'ae2:ender_dust',
    'dimensionworks_pressure_crystals:high_pressure_crystal'
  ]).heated().id('dimensionworks:gear_heart/end_phase_lattice')

  register({
    type: 'create:mechanical_crafting',
    accept_mirrored: false,
    pattern: ['ABCDE', 'FGHIJ', 'KLMNO', 'PQRAB', 'CDGHI'],
    key: {
      A: { item: 'kubejs:magnetic_mesh' },
      B: { item: 'kubejs:etched_board' },
      C: { item: 'kubejs:pressure_seal' },
      D: { item: 'kubejs:crystal_oscillator' },
      E: { item: 'kubejs:calibrated_gears' },
      F: { item: 'kubejs:laminated_busbar' },
      G: { item: 'ae2:engineering_processor' },
      H: { item: 'ae2:logic_processor' },
      I: { item: 'mekanism:alloy_atomic' },
      J: { item: 'dimensionworks_mek_stress:memory_card_ddr3_balanced' },
      K: { item: 'create:precision_mechanism' },
      L: { item: 'mekanism:ultimate_control_circuit' },
      M: { item: 'draconicevolution:awakened_draconium_ingot' },
      N: { item: 'ae2:cell_component_16k' },
      O: { item: 'ae2:speed_card' },
      P: { item: 'kubejs:bounce_tape' },
      Q: { item: 'kubejs:mixed_metal' },
      R: { item: 'kubejs:end_phase_lattice' }
    },
    result: { id: repairFragmentIds[6] }
  }, repairFragmentIds[6])
})
