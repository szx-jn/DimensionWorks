// 供料站只使用已有工位。标有首样的工序把种料计入整批输出，分流时先补种。
ServerEvents.recipes(event => {
  const create = event.recipes.create
  const water = amount => Fluid.of('minecraft:water', amount)
  const lava = amount => Fluid.of('minecraft:lava', amount)
  const id = path => 'dimensionworks:supply/' + path
  const press = (path, output, inputs) => create.compacting(output, inputs).id(id(path))
  const mix = (path, output, inputs) => create.mixing(output, inputs).id(id(path))
  const heat = (path, output, inputs) => create.mixing(output, inputs).heated().id(id(path))
  const fire = (path, output, inputs) => create.mixing(output, inputs).superheated().id(id(path))

  // 地层重建。首桶岩浆来自世界或滴水石，石材与农产也能在尚未升温时补齐。
  press('strata/deepslate', '4x minecraft:deepslate', ['minecraft:cobblestone', 'minecraft:cobblestone', 'minecraft:charcoal'])
  press('strata/basalt', '4x minecraft:basalt', ['minecraft:gravel', 'minecraft:flint', lava(250)])
  press('strata/calcite', '4x minecraft:calcite', ['minecraft:bone_meal', 'minecraft:clay_ball', 'minecraft:quartz'])
  press('strata/blackstone', '4x minecraft:blackstone', ['minecraft:basalt', 'minecraft:charcoal', lava(100)])
  press('strata/tuff', '4x minecraft:tuff', ['minecraft:basalt', 'minecraft:gravel', water(250)])
  press('strata/obsidian', 'minecraft:obsidian', ['minecraft:flint', lava(1000), water(1000)])
  press('strata/soul_soil', '2x minecraft:soul_soil', ['minecraft:soul_sand', 'minecraft:rotten_flesh', 'minecraft:clay_ball'])
  press('strata/dripstone', '4x minecraft:pointed_dripstone', ['minecraft:calcite', 'minecraft:clay_ball', water(250)])
  press('strata/dirt', '4x minecraft:dirt', ['minecraft:gravel', 'minecraft:bone_meal', 'minecraft:wheat_seeds', water(250)])
  press('strata/ice', '4x minecraft:ice', ['minecraft:snowball', 'minecraft:quartz', water(1000)])
  press('strata/netherrack', '4x minecraft:netherrack', ['minecraft:cobblestone', 'minecraft:basalt', 'minecraft:rotten_flesh', lava(250)])
  press('strata/end_stone', '5x minecraft:end_stone', ['minecraft:end_stone', 'minecraft:calcite', 'minecraft:sand', 'ae2:ender_dust'])
  press('strata/sky_stone', '5x ae2:sky_stone_block', ['ae2:sky_stone_block', 'minecraft:deepslate', 'minecraft:basalt', 'ae2:certus_quartz_crystal'])

  // 作物、蜂场和刷怪塔的副产物。给不便大量加载生物的工厂留一条材料替代线。
  mix('farm/lichen', '4x minecraft:glow_lichen', ['minecraft:glow_lichen', 'minecraft:bone_meal', 'minecraft:cobblestone', water(250)])
  mix('farm/pickles', '4x minecraft:sea_pickle', ['minecraft:sea_pickle', 'minecraft:bone_meal', 'minecraft:dried_kelp', water(250)])
  mix('farm/berries', '5x minecraft:sweet_berries', ['minecraft:sweet_berries', 'minecraft:bone_meal', 'minecraft:sugar', water(250)])
  mix('farm/fruit', '3x minecraft:apple', ['minecraft:apple', 'minecraft:bone_meal', 'minecraft:wheat_seeds', water(250)])
  mix('farm/cocoa', '4x minecraft:cocoa_beans', ['minecraft:cocoa_beans', 'minecraft:bone_meal', 'minecraft:sugar'])
  mix('farm/ink', '3x minecraft:ink_sac', ['minecraft:charcoal', 'minecraft:dried_kelp', 'minecraft:clay_ball', water(250)])
  mix('farm/slime', '3x minecraft:slime_ball', ['minecraft:dried_kelp', 'minecraft:sugar', 'minecraft:clay_ball', water(250)])
  mix('farm/leather', '2x minecraft:leather', ['minecraft:rotten_flesh', 'minecraft:rotten_flesh', 'minecraft:flint', 'minecraft:charcoal'])
  press('farm/web', '2x minecraft:cobweb', ['minecraft:string', 'minecraft:string', 'minecraft:slime_ball'])
  press('farm/kelp_fibre', '3x minecraft:string', ['minecraft:dried_kelp', 'minecraft:dried_kelp', 'minecraft:flint'])
  press('farm/wax', '3x minecraft:honeycomb', ['minecraft:honeycomb', 'minecraft:sugar', 'minecraft:dried_kelp', Fluid.of('create:honey', 250)])
  mix('farm/chorus', '4x minecraft:chorus_fruit', ['minecraft:chorus_fruit', 'minecraft:end_stone', 'kubejs:growth_salt', water(250)])
  mix('farm/wart', '4x minecraft:nether_wart', ['minecraft:nether_wart', 'minecraft:soul_sand', 'kubejs:growth_salt'])

  // 冷启动不需要红石、煤或超级加热。八次电解的副产氢正好供八批煤。
  heat('chemistry/oil', Fluid.of('createdieselgenerators:crude_oil', 1000), [
    'minecraft:charcoal', 'minecraft:charcoal', 'minecraft:dried_kelp', 'minecraft:wheat_seeds', 'minecraft:clay_ball', water(500)
  ])
  event.custom({
    type: 'createcraftedbeginning:reactor_kettle',
    ingredients: [{ item: 'minecraft:charcoal' }, { item: 'minecraft:charcoal' }, { item: 'kubejs:ore_binder' }],
    gas_ingredients: [{ amount: 2000, ingredient: { gas: 'dimensionworks:hydrogen' } }],
    results: [{ id: 'minecraft:coal', count: 2 }],
    temperature: 'heated', temperature_matching: 'exact', processing_time: 120
  }).id(id('chemistry/coal'))
  heat('chemistry/veridium', '2x create:veridium', ['kubejs:ore_binder', 'minecraft:clay_ball', 'minecraft:prismarine_shard', 'minecraft:gravel'])
  heat('chemistry/dredging', '8x create:veridium', ['kubejs:magnetic_mesh', 'minecraft:clay_ball', 'minecraft:gravel', water(500)])
  heat('chemistry/acid', Fluid.of('alexscaves:acid', 1000), ['mekanism:dust_sulfur', 'kubejs:basalt_grit', water(1000)])
  heat('chemistry/uranium', '2x mekanism:raw_uranium', ['alexscaves:uranium_shard', 'alexscaves:uranium_shard',
    'alexscaves:uranium_shard', 'alexscaves:uranium_shard', 'kubejs:ore_binder', 'minecraft:deepslate'])
  heat('chemistry/glowstone', '4x minecraft:glowstone_dust', ['minecraft:glow_lichen', 'minecraft:quartz', 'minecraft:redstone'])
  heat('chemistry/blaze', '2x minecraft:blaze_rod', ['minecraft:blaze_rod', 'create:cinder_flour', 'kubejs:basalt_grit', lava(250)])
  heat('chemistry/pearl', '3x minecraft:ender_pearl', ['minecraft:ender_pearl', 'minecraft:amethyst_shard', 'minecraft:slime_ball', 'minecraft:glowstone_dust'])
  heat('chemistry/tear', '2x minecraft:ghast_tear', ['minecraft:ghast_tear', 'minecraft:quartz', 'minecraft:soul_sand', 'minecraft:glowstone_dust'])
  heat('chemistry/prismarine', '4x minecraft:prismarine_shard', ['minecraft:quartz', 'minecraft:dried_kelp', 'minecraft:flint', water(500)])
  heat('chemistry/sea_crystals', '4x minecraft:prismarine_crystals', ['minecraft:prismarine_shard', 'minecraft:glowstone_dust', 'kubejs:growth_salt', water(500)])
  heat('chemistry/certus', '4x ae2:certus_quartz_crystal', ['ae2:certus_quartz_crystal', 'minecraft:quartz', 'kubejs:growth_salt', water(500)])

  // 暮色需要首次采样。普通原木和活根交给原版粗铁木线，保留封带用的弹簧加工。
  mix('twilight/berries', '4x twilightforest:torchberries', ['twilightforest:torchberries', 'minecraft:sweet_berries', 'minecraft:glowstone_dust', 'kubejs:growth_salt'])
  mix('twilight/root', '4x twilightforest:liveroot', ['twilightforest:liveroot', '#minecraft:logs', 'twilightforest:torchberries', 'minecraft:bone_meal', water(500)])
  press('twilight/steeleaf', '3x twilightforest:steeleaf_ingot', ['twilightforest:steeleaf_ingot', 'twilightforest:liveroot', 'mekanism:ingot_steel', 'alexscaves:pewen_sap'])
  press('twilight/fur', '3x twilightforest:arctic_fur', ['twilightforest:arctic_fur', 'minecraft:white_wool', 'minecraft:leather', 'minecraft:snowball'])
  heat('twilight/knightmetal', '2x twilightforest:knightmetal_ingot', ['twilightforest:knightmetal_ingot', 'twilightforest:ironwood_ingot', 'mekanism:ingot_steel', 'kubejs:magnetic_mesh'])
  heat('twilight/carminite', '2x twilightforest:carminite', ['twilightforest:carminite', 'minecraft:redstone_block', 'minecraft:ghast_tear', 'kubejs:growth_salt'])
  fire('twilight/blood', '2x twilightforest:fiery_blood', ['twilightforest:fiery_blood', 'twilightforest:torchberries',
    'minecraft:magma_cream', 'alexscaves:pewen_sap', Fluid.of('create:honey', 250)])

  // 宝石与跨界材料按净一或净二核算。禁止把高阶产物作为自家唯一的上游耗材。
  const high = 'dimensionworks_pressure_crystals:high_pressure_crystal'
  fire('refinery/diamond', 'minecraft:diamond', ['minecraft:coal_block', 'minecraft:coal_block', 'kubejs:basalt_grit', 'minecraft:amethyst_shard', high])
  heat('refinery/emerald', '2x minecraft:emerald', ['minecraft:emerald', 'minecraft:lapis_lazuli', 'minecraft:amethyst_shard', 'kubejs:growth_salt', 'minecraft:gold_ingot'])
  fire('refinery/debris', '2x minecraft:ancient_debris', ['minecraft:ancient_debris', 'kubejs:mixed_metal', 'minecraft:blackstone', 'mekanism:ingot_steel', high])
  fire('refinery/star', '2x minecraft:nether_star', ['minecraft:nether_star', 'dimensionworks_cave_factory:umbral_matrix',
    'dimensionworks_cave_factory:decay_matrix', 'minecraft:diamond', 'minecraft:soul_sand', 'minecraft:ghast_tear', high])
  fire('refinery/draconium', '3x draconicevolution:draconium_dust', ['draconicevolution:draconium_ingot', 'kubejs:end_phase_lattice',
    'kubejs:crystal_oscillator', 'minecraft:diamond', 'mekanism:alloy_reinforced'])
  fire('refinery/shulker', '2x minecraft:shulker_shell', ['minecraft:shulker_shell', 'minecraft:popped_chorus_fruit', 'kubejs:pressure_seal', 'minecraft:obsidian'])
  fire('refinery/echo', '2x minecraft:echo_shard', ['minecraft:echo_shard', 'minecraft:amethyst_shard', 'alexscaves:pure_darkness', 'kubejs:crystal_oscillator'])
  fire('refinery/heart', '2x minecraft:heart_of_the_sea', ['minecraft:heart_of_the_sea', 'alexscaves:pearl', 'kubejs:pressure_seal', 'minecraft:diamond'])
  fire('refinery/shell', '3x minecraft:nautilus_shell', ['minecraft:nautilus_shell', 'alexscaves:mussel', 'minecraft:prismarine_crystals', 'minecraft:calcite'])
  const alloys = [
    ['totemic_gold', 'minecraft:gold_ingot', 'minecraft:emerald', 'dimensionworks_cave_factory:genesis_matrix'],
    ['poseidite', 'minecraft:prismarine_crystals', 'minecraft:nautilus_shell', 'dimensionworks_cave_factory:pressure_matrix'],
    ['shulkerate', 'minecraft:shulker_shell', 'minecraft:popped_chorus_fruit', 'kubejs:end_phase_lattice'],
    ['sculkium', 'minecraft:echo_shard', 'minecraft:obsidian', 'dimensionworks_cave_factory:umbral_matrix'],
    ['eternium', 'minecraft:netherite_ingot', 'minecraft:nether_star', 'mekanism:alloy_atomic']
  ]
  alloys.forEach(row => {
    const seed = 'l2complements:' + row[0] + '_ingot'
    fire('refinery/' + row[0], '2x ' + seed, [seed, row[1], row[2], row[3], high])
  })
})
