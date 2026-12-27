// DimensionWorks chemistry gases belong exclusively to CCB.
const DW_CHEMISTRY_GASES = [
  { id: 'dimensionworks:carbon_dioxide', tint: 0x9AA5B1 },
  { id: 'dimensionworks:carbon_monoxide', tint: 0x7D8791 },
  { id: 'dimensionworks:nitrogen', tint: 0x9EB9D8 },
  { id: 'dimensionworks:ammonia', tint: 0xB8E0E8 },
  { id: 'dimensionworks:nitric_oxide', tint: 0xA5B8C8 },
  { id: 'dimensionworks:nitrogen_dioxide', tint: 0xB86A35 },
  { id: 'dimensionworks:nitrous_oxide', tint: 0xB8C7D5 },
  { id: 'dimensionworks:hydrogen_sulfide', tint: 0xD5D56B },
  { id: 'dimensionworks:methane', tint: 0xB6C8A0 },
  { id: 'dimensionworks:ethyne', tint: 0xC6B5A5 },
  { id: 'dimensionworks:ozone', tint: 0x8A9CFF },
  { id: 'dimensionworks:nitric_acid', tint: 0xD8C5A8 },
  { id: 'dimensionworks:hydrogen', tint: 0xD8EAF5 },
  { id: 'dimensionworks:oxygen', tint: 0x8CAEFF }
]

StartupEvents.registry('createcraftedbeginning:gas', event => {
  DW_CHEMISTRY_GASES.forEach(gas => {
    event.create(gas.id)
      .tint(gas.tint)
      .alpha(255)
      .usableInEquipment(true)
  })
})
