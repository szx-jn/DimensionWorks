// 常备件按批生产。每种都能分流到常规扩建和补货工序，芯片仅占一个出口。
ServerEvents.recipes(event => {
  const create = event.recipes.create
  const press = (name, output, inputs) => create.compacting(output, inputs).id('dimensionworks:parts/' + name)
  const heat = (name, output, inputs) => create.mixing(output, inputs).heated().id('dimensionworks:parts/' + name)

  // 压制、搅拌每一项只计一件，重复投料要拆开写。
  press('binder', '4x kubejs:ore_binder', ['minecraft:clay_ball', 'minecraft:sand', 'minecraft:bone_meal'])
  press('grit', '3x kubejs:basalt_grit', ['minecraft:basalt', 'minecraft:flint', 'minecraft:gravel'])
  heat('salt', '4x kubejs:growth_salt', ['minecraft:sugar', 'minecraft:quartz', 'minecraft:bone_meal', Fluid.of('minecraft:water', 250)])

  press('gears', '2x kubejs:calibrated_gears', ['create:andesite_alloy', 'kubejs:iron_concentrate', 'create:cogwheel', 'create:shaft'])
  press('busbar', '3x kubejs:laminated_busbar', ['create:brass_sheet', 'create:iron_sheet', 'minecraft:redstone',
    'dimensionworks_pressure_crystals:medium_pressure_crystal'])
  press('mesh', '8x kubejs:magnetic_mesh', ['dimensionworks_cave_factory:polarity_matrix', 'kubejs:iron_concentrate',
    'kubejs:basalt_grit', 'create:iron_sheet'])
  heat('board', '8x kubejs:etched_board', ['dimensionworks_cave_factory:genesis_matrix', 'dimensionworks_cave_factory:decay_matrix',
    'alexscaves:pewen_sap', 'create:copper_sheet', 'create:copper_sheet', Fluid.of('alexscaves:acid', 250)])
  press('seal', '8x kubejs:pressure_seal', ['dimensionworks_cave_factory:pressure_matrix', 'dimensionworks_cave_factory:umbral_matrix',
    'alexscaves:abyssmarine', 'alexscaves:shadow_silk', 'minecraft:dried_kelp'])
  press('oscillator', '6x kubejs:crystal_oscillator', ['dimensionworks_cave_factory:crystal_matrix', 'ae2:fluix_crystal',
    'create:electron_tube', 'minecraft:amethyst_shard'])

  press('gearbox', '2x create:gearbox', ['kubejs:calibrated_gears', 'create:andesite_casing', 'create:andesite_casing'])
  press('clutch', '2x create:clutch', ['kubejs:calibrated_gears', 'create:andesite_casing', 'minecraft:redstone', 'create:shaft'])
  press('cables', '16x mekanism:basic_universal_cable', ['kubejs:laminated_busbar', 'mekanism:ingot_steel', 'mekanism:ingot_steel'])
  press('precision', '2x create:precision_mechanism', ['kubejs:calibrated_gears', 'kubejs:laminated_busbar',
    'create:golden_sheet', 'create:large_cogwheel', 'create:electron_tube'])
  press('circuits', '4x mekanism:basic_control_circuit', ['kubejs:etched_board', 'mekanism:ingot_osmium', 'minecraft:redstone'])
  press('tubes', '4x create:electron_tube', ['kubejs:etched_board', 'create:iron_sheet', 'create:polished_rose_quartz'])
  press('tanks', '4x create:fluid_tank', ['kubejs:pressure_seal', 'minecraft:barrel', 'create:copper_sheet', 'create:copper_sheet'])
  press('pumps', '3x create:mechanical_pump', ['kubejs:pressure_seal', 'create:fluid_pipe', 'kubejs:calibrated_gears'])
  press('accelerators', '4x ae2:speed_card', ['kubejs:crystal_oscillator', 'ae2:advanced_card', 'ae2:fluix_crystal'])
  press('processors', '4x ae2:logic_processor', ['kubejs:crystal_oscillator', 'ae2:printed_logic_processor', 'ae2:printed_silicon', 'minecraft:redstone'])
  heat('fluix', '12x ae2:fluix_crystal', ['kubejs:end_phase_lattice', 'ae2:charged_certus_quartz_crystal',
    'minecraft:quartz', 'minecraft:redstone', Fluid.of('minecraft:water', 500)])
})
