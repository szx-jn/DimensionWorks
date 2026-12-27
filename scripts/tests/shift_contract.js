// 在配置工作流核对脚本注册的物料账。游戏内配方解码和机械运动需要单独验收。
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const read = file => fs.readFileSync(file, 'utf8')
const json = file => JSON.parse(read(file))
const chapters = 'config/ftbquests/quests/chapters/'
const phases = 'kubejs/data/dimensionworks_cave_factory/recipe/dimensional_processing/'
const scripts = 'kubejs/server_scripts/'
const recipes = new Map()
const records = new Set()
const mainHand = { equals: value => value === mainHand }
let inspect
function add(recipe) {
  return {
    id(value) {
      assert(!recipes.has(value), value)
      recipes.set(value, recipe)
    },
    heated() { recipe.heat = 'heated'; return this },
    superheated() { recipe.heat = 'superheated'; return this }
  }
}
const machine = new Proxy({}, {
  get: (_, type) => (output, ...args) => add({type, output, inputs: args.flat()})
})
const event = { recipes: { create: machine, mekanism: machine }, custom: add }
const context = vm.createContext({
  console: { info() {} }, ServerEvents: { recipes: register => register(event) },
  DimensionWorksGrinding: { register: (_, r) => add(r).id(r.id) },
  Fluid: { of: (fluid, amount) => ({ fluid, amount }) },
  ItemEvents: { rightClicked(id, callback) { assert.equal(id, 'minecraft:clock'); inspect = callback } },
  Java: { loadClass: () => ({ MAIN_HAND: mainHand, parse: id => id }) },
  Text: { translate: (key, ...args) => ({ key, args }) }, Item: { of: id => ({ getHoverName: () => id }) }
})
for (const name of ['workshop_parts', 'industrial_supply', 'basic_mineral_propagation', 'gear_heart_recipes', 'shift_orders']) {
  vm.runInContext(read(scripts + name + '.js'), context, {filename: name})
}
const orders = JSON.parse(vm.runInContext('JSON.stringify(DW_SHIFT_ORDERS)', context))
const criteria = json('kubejs/data/dimensionworks/advancement/shift_orders.json').criteria
const tasks = fs.readdirSync(chapters).filter(f => f.endsWith('.snbt')).flatMap(f => json(chapters + f).quests)
  .flatMap(q => q.tasks).filter(t => t.advancement === 'dimensionworks:shift_orders')
assert.deepEqual(tasks.map(t => t.criterion).sort(), Object.keys(orders).sort())
assert.deepEqual(Object.keys(criteria).sort(), Object.keys(orders).sort())
assert.equal(new Set(Object.values(orders).map(order => order[0][0])).size, tasks.length)

function check(lines) {
  let message
  const stacks = lines.concat([['minecraft:clock', 1]]).map(([id, count, metal]) => ({
    id, isEmpty: () => false, getCount: () => count, getHoverName: () => id,
    getComponents: () => ({ get: () => metal ? { copyTag: () => ({getCompound: () => ({getString: () => metal})}) } : null })
  }))
  const player = {
    isSpectator: () => false, level: () => ({isClientSide: () => false}),
    inventory: { getStackInSlot(i) { assert(i >= 0 && i < 9); return stacks[i] || { isEmpty: () => true } } },
    server: { getAdvancements: () => ({get: name => name === 'dimensionworks:shift_orders' ? criteria : null}) },
    getAdvancements: () => ({
      getOrStartProgress: record => ({ getCriterion: key => record[key] }),
      award(record, key) { if (records.has(key)) return false; records.add(key); return true }
    }),
    displayClientMessage(value) { message = value }
  }
  inspect({player, hand: mainHand})
  return message
}
assert.equal(check([['minecraft:stick', 1]]).key, 'shift.dimensionworks.first')
assert.equal(check([['create:iron_sheet', 1], ['create:copper_sheet', 1]]).key, 'shift.dimensionworks.quantity')
assert.equal(check([...orders.trial, ['minecraft:stick', 1]]).key, 'shift.dimensionworks.unexpected')
assert.equal(check([[orders.rotor[0][0], 6, 'iron']]).key, 'shift.dimensionworks.quantity')
assert.equal(check([[orders.rotor[0][0], 6]]).key, 'shift.dimensionworks.unexpected')
assert.equal(check([['alexscaves:pewen_sap', 1]]).args.length, 1)
assert.equal(records.size, 0)
for (const [code, order] of Object.entries(orders)) {
  const [first, ...rest] = order
  const lines = first[1] > 1 ? [[first[0], 1], ...rest.reverse(), [first[0], first[1] - 1]] : order
  assert(lines.length <= 8)
  assert.equal(check(lines).key, 'shift.dimensionworks.signed', code)
  assert(records.has(code))
  assert.equal(check(order).key, 'shift.dimensionworks.recheck', code)
}

// 先检查当批缺口，再结转本批返料。最后一次返料不能抵扣此前的欠料。
const left = {}
for (const [phase, sequence] of Object.entries({
  magnetic_polarity: 'baba', primordial_biomass: 'bbba', toxic_decay: 'abbb',
  abyssal_pressure: 'abba', forlorn_umbral: 'bbab', candy_crystal: 'abab'
})) {
  const stock = {}, needed = {}
  const variants = ['a','b'].map(letter => json(phases + phase + '_phase_' + letter + '.json'))
  assert.notDeepEqual(...variants.map(r => r.ingredients.map(x => JSON.stringify(x)).sort()))
  for (const letter of sequence) {
    const batch = variants[letter === 'a' ? 0 : 1]
    assert.equal(batch.results.find(r => r.amount).amount, 250)
    for (const {item} of batch.ingredients) {
      if (!item) continue
      if (!stock[item]) needed[item] = (needed[item] || 0) + 1
      else stock[item]--
    }
    for (const {id, count} of batch.results) if (count) stock[id] = (stock[id] || 0) + count
  }
  assert.deepEqual(needed, Object.fromEntries(orders['letter_' + phase.split('_')[0]]))
  for (const [id, amount] of Object.entries(stock)) {
    if (amount && variants.some(r => r.ingredients.some(i => i.item === id))) left[id] = (left[id] || 0) + amount
  }
}
assert.deepEqual(left, Object.fromEntries(orders.letter_reply))
for (const kind of ['polarity','genesis','decay','pressure','umbral','crystal']) {
  const matrix = json(phases + kind + '_matrix.json')
  assert.equal(matrix.ingredients[0].amount, 1000)
  for (const suffix of ['matrix', 'residue']) {
    assert(matrix.results.some(r => r.id === `dimensionworks_cave_factory:${kind}_${suffix}` && r.count === 1))
  }
}

// 排除重构配方，核对所有常备件仍有下游。检查 Create 的真实扣料写法和同料冲突。
const uses = new Set(), signatures = new Map(), outputs = new Set()
for (const [name, recipe] of recipes) {
  if (!recipe.inputs) continue
  if (typeof recipe.output === 'string') outputs.add(recipe.output.split(' ').pop())
  if (recipe.type !== 'combining') {
    assert(!recipe.inputs.some(i => /^\d+x /.test(i)), name)
    assert(recipe.inputs.length <= 9, name)
  }
  for (const item of recipe.inputs) if (typeof item === 'string') uses.add(item.split(' ').pop())
  const key = JSON.stringify([recipe.type, recipe.inputs.map(i => JSON.stringify(i)).sort()])
  assert(!signatures.has(key), `${name} / ${signatures.get(key)}`)
  signatures.set(key, name)
}
for (const id of outputs) {
  if (!id.startsWith('kubejs:')) continue
  assert(uses.has(id), id)
  const name = id.split(':')[1]
  for (const locale of ['zh_cn','en_us']) {
    const lang = json(`kubejs/assets/kubejs/lang/${locale}.json`)
    assert(lang['item.kubejs.' + name] && lang['item.kubejs.' + name + '.tooltip'], id)
  }
  if (name !== 'iron_concentrate') assert(fs.existsSync(`kubejs/assets/kubejs/textures/item/${name}.png`), id)
}
for (const name of ['coal','diamond','emerald','nether_star','ancient_debris','end_stone','echo_shard','shulker_shell']) {
  const id = 'minecraft:' + name
  assert([...recipes.values()].some(r => r.results?.some(x => x.id === id) ||
    (typeof r.output === 'string' && r.output.split(' ').pop() === id &&
      (parseInt(r.output) || 1) > r.inputs.filter(i => i === id).length)), id)
}
const chip = n => recipes.get('kubejs:gear_heart_repair_fragment_' + n)
assert.equal(chip(1).sequence.length, 7)
assert.equal(chip(2).ingredients.length, 5)
assert.equal(chip(3).ingredients.length, 5)
for (let n = 4; n <= 7; n++) {
  const {pattern, key} = chip(n)
  assert.equal(pattern.join('').length, n === 7 ? 25 : 9)
  for (const letter of pattern.join('')) assert(key[letter].item)
  assert(!/memory_drive|reactor_|cross_dimension_transmitter/.test(JSON.stringify(key)))
}
for (const [id, count] of orders.convergence) {
  assert.equal([...chip(7).pattern.join('')].filter(k => chip(7).key[k].item === id).length, count)
}
