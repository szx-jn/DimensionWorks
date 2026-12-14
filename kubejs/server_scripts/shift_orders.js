// 每单第一种货放快捷栏首格。其余货可拆栈，数量按整栏合计。复用原版时钟，不创建菜单或计时器。
const DW_SHIFT_ORDERS = {
  trial: [['create:iron_sheet', 2], ['create:copper_sheet', 1]],
  rotor: [['dimensionworks_pressure_crystals:low_pressure_crystal', 1, 'iron'],
    ['dimensionworks_pressure_crystals:low_pressure_crystal', 1, 'copper'],
    ['dimensionworks_pressure_crystals:low_pressure_crystal', 1, 'zinc'],
    ['dimensionworks_pressure_crystals:low_pressure_crystal', 1, 'gold'],
    ['dimensionworks_pressure_crystals:low_pressure_crystal', 1, 'tin'],
    ['dimensionworks_pressure_crystals:low_pressure_crystal', 1, 'osmium']],
  load: [['kubejs:laminated_busbar', 1], ['kubejs:calibrated_gears', 1], ['create:precision_mechanism', 1],
    ['mekanism:basic_control_circuit', 1], ['dimensionworks_pressure_crystals:medium_pressure_crystal', 1]],
  poles: [['alexscaves:energized_galena_neutral', 4], ['alexscaves:raw_scarlet_neodymium', 1], ['alexscaves:raw_azure_neodymium', 1]],
  twins: [['alexscaves:tree_star', 1], ['alexscaves:pewen_sap', 1], ['alexscaves:uranium_shard', 1], ['alexscaves:sulfur_dust', 1]],
  seal: [['alexscaves:marine_snow', 2], ['alexscaves:pure_darkness', 2], ['kubejs:steeleaf_seal_strip', 1]],
  reserve: [['alexscaves:gelatin_pink', 2], ['alexscaves:rock_candy_white', 4], ['minecraft:sweet_berries', 1], ['minecraft:sugar', 1]],
  convergence: [['kubejs:magnetic_mesh', 2], ['kubejs:etched_board', 2], ['kubejs:pressure_seal', 2],
    ['kubejs:crystal_oscillator', 2], ['kubejs:calibrated_gears', 1], ['kubejs:laminated_busbar', 1]],
  copper: [['mekanism:dust_copper', 4], ['minecraft:cobblestone', 1], ['minecraft:raw_copper', 2]],
  sulfur: [['create:cinder_flour', 4], ['kubejs:crude_sulfur', 1], ['mekanism:dust_sulfur', 1]],
  relay: [['dimensionworks_mek_stress:cross_dimension_transmitter_tier1', 2], ['create:shaft', 2], ['create:clutch', 1]],
  rush: [['ae2:logic_processor', 2], ['create:electron_tube', 2], ['mekanism:basic_control_circuit', 2], ['create:precision_mechanism', 1]],
  spare: [['kubejs:end_phase_lattice', 1], ['kubejs:mixed_metal', 1], ['ae2:engineering_processor', 2], ['mekanism:alloy_atomic', 2]],
  morning: [['minecraft:bread', 2], ['create:wrench', 1], ['minecraft:paper', 1]],
  iron: [['minecraft:raw_iron', 2], ['mekanism:dust_iron', 1]],
  sorting: [['create:raw_zinc', 6], ['mekanism:raw_tin', 6], ['mekanism:raw_osmium', 4]],
  fuel: [['minecraft:coal', 16], ['minecraft:raw_copper', 2]],
  repair: [['create:mechanical_pump', 3], ['create:fluid_tank', 4], ['create:clutch', 2], ['create:gearbox', 2]],
  // 六张盲单的最小备货量和末次余料由远端契约检查从相位配方独立推算。
  letter_magnetic: [['alexscaves:scrap_metal_plate', 4], ['alexscaves:energized_galena_neutral', 10]],
  letter_primordial: [['alexscaves:pewen_sap', 14], ['alexscaves:tree_star', 7], ['minecraft:bone_meal', 6], ['alexscaves:limestone', 2]],
  letter_toxic: [['alexscaves:acidic_radrock', 4], ['alexscaves:radrock', 12], ['alexscaves:uranium_shard', 6], ['alexscaves:sulfur_dust', 8]],
  letter_abyssal: [['alexscaves:abyssmarine', 14], ['alexscaves:mussel', 2], ['alexscaves:bioluminesscence', 8], ['alexscaves:marine_snow', 8]],
  letter_forlorn: [['alexscaves:dark_tatters', 14], ['alexscaves:thornwood_log', 6], ['alexscaves:coprolith', 5]],
  letter_candy: [['alexscaves:rock_candy_white', 11], ['alexscaves:gelatin_pink', 12]],
  letter_reply: [['alexscaves:uranium_shard', 1], ['alexscaves:energized_galena_neutral', 2], ['alexscaves:pure_darkness', 1], ['alexscaves:rock_candy_white', 1]]
}

const DW_SHIFT_COMPONENTS = Java.loadClass('net.minecraft.core.component.DataComponents')
const DW_SHIFT_HAND = Java.loadClass('net.minecraft.world.InteractionHand')
const DW_SHIFT_RECORD = Java.loadClass('net.minecraft.resources.ResourceLocation').parse('dimensionworks:shift_orders')

function dwShiftMetal(stack) {
  const data = stack.getComponents().get(DW_SHIFT_COMPONENTS.CUSTOM_DATA)
  return data == null ? '' : String(data.copyTag().getCompound('DimensionWorks').getString('Metal'))
}

// 对本次快照计数，无论结果如何都不修改玩家库存。
function dwShiftMismatch(inventory, order, blind) {
  const totals = order.map(() => 0)
  for (let slot = 0; slot < 9; slot++) {
    const stack = inventory.getStackInSlot(slot)
    if (stack.isEmpty() || stack.id === 'minecraft:clock') continue
    const metal = stack.id === 'dimensionworks_pressure_crystals:low_pressure_crystal' ? dwShiftMetal(stack) : ''
    const index = order.findIndex(line => line[0] === stack.id && (!line[2] || line[2] === metal))
    if (index < 0) return Text.translate('shift.dimensionworks.unexpected', slot + 1, stack.getHoverName())
    totals[index] += stack.getCount()
  }
  for (let i = 0; i < order.length; i++) {
    const line = order[i]
    if (totals[i] === line[1]) continue
    const name = line[2] ? Text.translate('shift.dimensionworks.metal.' + line[2]) : Item.of(line[0]).getHoverName()
    if (blind) return Text.translate('shift.dimensionworks.discrepancy', name)
    return Text.translate('shift.dimensionworks.quantity', name, totals[i], line[1])
  }
  return null
}

ItemEvents.rightClicked('minecraft:clock', event => {
  const player = event.player
  if (!DW_SHIFT_HAND.MAIN_HAND.equals(event.hand) || player.isSpectator() || player.level().isClientSide()) return
  const inventory = player.inventory
  const first = inventory.getStackInSlot(0).id
  const code = Object.keys(DW_SHIFT_ORDERS).find(key => DW_SHIFT_ORDERS[key][0][0] === first)
  if (!code) {
    player.displayClientMessage(Text.translate('shift.dimensionworks.first'), true)
    return
  }
  const mismatch = dwShiftMismatch(inventory, DW_SHIFT_ORDERS[code], code.startsWith('letter_'))
  if (mismatch) {
    player.displayClientMessage(mismatch, true)
    return
  }
  const record = player.server.getAdvancements().get(DW_SHIFT_RECORD)
  if (record == null || player.getAdvancements().getOrStartProgress(record).getCriterion(code) == null) {
    throw new Error('交接单缺少对应进度条件 ' + code)
  }
  const signed = player.getAdvancements().award(record, code)
  player.displayClientMessage(Text.translate(signed ? 'shift.dimensionworks.signed' : 'shift.dimensionworks.recheck'), true)
})
