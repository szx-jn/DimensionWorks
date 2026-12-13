// Keep both Gear Heart states out of the item browser.
const DW_GEAR_HEART_ITEMS = [
  'kubejs:gear_heart',
  'kubejs:gear_heart_enchanted'
]

RecipeViewerEvents.removeEntries('item', event => {
  DW_GEAR_HEART_ITEMS.forEach(id => event.remove(id))
})
