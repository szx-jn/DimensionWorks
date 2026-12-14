// 专属物品由洞穴工厂的统一页签收录。
StartupEvents.registry('item', event => {
  const stocks = ['ore_binder', 'basalt_grit', 'growth_salt', 'calibrated_gears', 'laminated_busbar',
    'magnetic_mesh', 'etched_board', 'pressure_seal', 'crystal_oscillator']
  stocks.forEach(id => {
    event.create(id).displayName(Text.translate('item.kubejs.' + id))
      .tooltip(Text.translate('item.kubejs.' + id + '.tooltip'))
      .texture('kubejs:item/' + id)
  })

  event.create('crude_sulfur')
    .displayName(Text.translate('item.kubejs.crude_sulfur'))
    .tooltip(Text.translate('item.kubejs.crude_sulfur.tooltip'))
    .texture('minecraft:item/raw_gold')

  event.create('iron_concentrate')
    .displayName(Text.translate('item.kubejs.iron_concentrate'))
    .tooltip(Text.translate('item.kubejs.iron_concentrate.tooltip'))
    .texture('minecraft:item/raw_iron')
})
