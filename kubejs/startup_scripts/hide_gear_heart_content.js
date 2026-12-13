// Gear Hearts remain obtainable through the questline and equipment slot, but
// are not direct creative-tab items.
const DW_GEAR_HEART_ITEMS = [
  'kubejs:gear_heart',
  'kubejs:gear_heart_enchanted'
]

StartupEvents.modifyCreativeTab('dimensionworks_cave_factory:main', event => {
  DW_GEAR_HEART_ITEMS.forEach(id => event.remove(id))
})
