// 物料表同时描述压制和结合两种补矿方式。磁选列是含回种在内的整批产量。
const BASIC_MINERAL_RECIPES = 'dimensionworks_cave_factory:self_propagation/basic_minerals/'
const BASIC_MINERAL_LINES = [
  {"path":"iron", "item":"minecraft:raw_iron", "pressingInput":"mekanism:dust_iron", "mekanismCarrier":"mekanism:dust_iron", "mekanismCarrierCount":2},
  {"path":"zinc", "item":"create:raw_zinc", "compactingInputs":["minecraft:cobblestone"], "mekanismCarrier":"kubejs:ore_binder", "mekanismCarrierCount":2, "magnetic":7},
  {"path":"gold", "item":"minecraft:raw_gold", "compactingInputs":["minecraft:netherrack","minecraft:soul_sand"], "mekanismCarrier":"kubejs:basalt_grit", "mekanismCarrierCount":3},
  {"path":"lapis", "item":"minecraft:lapis_lazuli", "compactingInputs":["minecraft:clay_ball"], "mekanismCarrier":"kubejs:growth_salt", "mekanismCarrierCount":2},
  {"path":"quartz", "item":"minecraft:quartz", "compactingInputs":["minecraft:soul_sand"], "mekanismCarrier":"kubejs:basalt_grit", "mekanismCarrierCount":2},
  {"path":"amethyst", "item":"minecraft:amethyst_shard", "compactingInputs":["minecraft:calcite"], "mekanismCarrier":"kubejs:growth_salt", "mekanismCarrierCount":2},
  {"path":"tin", "item":"mekanism:raw_tin", "compactingInputs":["minecraft:gravel"], "mekanismCarrier":"kubejs:ore_binder", "mekanismCarrierCount":2, "magnetic":7},
  {"path":"lead", "item":"mekanism:raw_lead", "compactingInputs":["minecraft:flint","minecraft:gravel"], "mekanismCarrier":"kubejs:ore_binder", "mekanismCarrierCount":2},
  {"path":"osmium", "item":"mekanism:raw_osmium", "compactingInputs":["minecraft:deepslate","minecraft:iron_nugget"], "mekanismCarrier":"kubejs:basalt_grit", "mekanismCarrierCount":3, "magnetic":5},
  {"path":"fluorite", "item":"mekanism:fluorite_gem", "compactingInputs":["minecraft:calcite","minecraft:glowstone_dust"], "mekanismCarrier":"kubejs:growth_salt", "mekanismCarrierCount":3}
]

ServerEvents.recipes(event => {
  // 两块粗铁保底四粉，取一粉压片、两粉结合，额外掉落全部外供。
  DimensionWorksGrinding.register(event, {
    id: BASIC_MINERAL_RECIPES + 'iron/dust_from_raw_iron',
    machine: 'create:milling',
    input: 'minecraft:raw_iron',
    outputs: [
      { item: 'mekanism:dust_iron', count: 2 },
      { item: 'mekanism:dust_iron', count: 1, chance: 0.7 }
    ]
  })

  let count = 1
  BASIC_MINERAL_LINES.forEach(mineral => {
    const item = mineral.item
    const recipePath = BASIC_MINERAL_RECIPES + mineral.path + '/'
    const pressed = mineral.pressingInput ? 'kubejs:iron_concentrate' : item
    const growth = mineral.pressingInput
      ? event.recipes.create.pressing(pressed, mineral.pressingInput)
      : event.recipes.create.compacting('2x ' + item, [item, mineral.mekanismCarrier].concat(mineral.compactingInputs))
    growth.id(recipePath + 'mechanical_growth')
    event.recipes.mekanism.combining(
      '2x ' + item, pressed, mineral.mekanismCarrierCount + 'x ' + mineral.mekanismCarrier
    ).id(recipePath + 'mekanism_combining')
    count += 2
    if (mineral.magnetic) {
      event.recipes.create.mixing(mineral.magnetic + 'x ' + item, [
        item, 'kubejs:magnetic_mesh', 'minecraft:gravel', 'minecraft:gravel', Fluid.of('minecraft:water', 500)
      ]).id(recipePath + 'magnetic_sorting')
      count++
    }
  })
  console.info('[DimensionWorks] BASIC_MINERAL_RECIPES_REGISTERED targets=' + BASIC_MINERAL_LINES.length + ' recipes=' + count)
})
