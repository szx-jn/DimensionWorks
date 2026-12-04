import * as THREE from 'three';

const BASE = '/minecraft/';
const resource = (id, kind, extension) => {
  const [namespace, name] = id.includes(':') ? id.split(':') : ['minecraft', id];
  return `${BASE}assets/${namespace}/${kind}/${name}${extension}`;
};

async function readJson(url) {
  const response = await fetch(url);
  if (!response.ok) throw new Error(`Missing Minecraft resource: ${url} (${response.status})`);
  return response.json();
}

/** Load actual Minecraft JSON models. Geometry/materials are shared by clones. */
export async function loadBlockAssets() {
  const manifest = await readJson(`${BASE}index.json`);
  const definitions = new Map();
  const textures = new Map();
  const materials = new Map();
  const loader = new THREE.TextureLoader();

  function texture(url) {
    if (!textures.has(url)) textures.set(url, loader.loadAsync(url).then((map) => {
      map.colorSpace = THREE.SRGBColorSpace;
      map.magFilter = THREE.NearestFilter;
      map.minFilter = THREE.NearestMipmapNearestFilter;
      // Animated block atlases contain vertically stacked square frames.
      if (map.image.height > map.image.width && map.image.height % map.image.width === 0) {
        map.repeat.y = map.image.width / map.image.height;
        map.offset.y = 1 - map.repeat.y;
      }
      return map;
    }));
    return textures.get(url);
  }

  function definition(id) {
    if (!definitions.has(id)) definitions.set(id, (async () => {
      const own = await readJson(resource(id, 'models', '.json'));
      const inherited = own.parent && !own.parent.startsWith('builtin/') ? await definition(own.parent) : {};
      return { ...inherited, ...own, textures: { ...inherited.textures, ...own.textures }, elements: own.elements ?? inherited.elements ?? [] };
    })());
    return definitions.get(id);
  }

  async function material(reference, tint, name, model) {
    const visited = new Set();
    while (reference.startsWith('#')) {
      if (visited.has(reference)) throw new Error(`Cyclic Minecraft texture: ${reference}`);
      visited.add(reference);
      const resolved = model.textures[reference.slice(1)];
      if (!resolved) throw new Error(`Unresolved Minecraft texture: ${reference}`);
      reference = resolved;
    }
    const color = tint === undefined ? '#ffffff' : name.includes('leaves') ? '#679b46' : '#81ac52';
    const key = `${reference}:${color}`;
    if (!materials.has(key)) materials.set(key, texture(resource(reference, 'textures', '.png')).then((map) => new THREE.MeshStandardMaterial({
      map, color, roughness: 1, metalness: 0, alphaTest: .5,
      emissive: name === 'crying_obsidian' ? '#3d096a' : '#000000',
      emissiveIntensity: name === 'crying_obsidian' ? .4 : 0,
    })));
    return materials.get(key);
  }

  const models = new Map();
  await Promise.all(Object.entries(manifest.blocks).map(async ([name, id]) => {
    const model = await definition(id);
    const root = new THREE.Group();
    root.name = id;
    for (const element of model.elements) {
      const [x0, y0, z0] = element.from.map(v => v / 16);
      const [x1, y1, z1] = element.to.map(v => v / 16);
      const pivot = new THREE.Group();
      root.add(pivot);
      const positions = {
        north: [(x0 + x1) / 2, (y0 + y1) / 2, z0, x1 - x0, y1 - y0, 0, Math.PI, 0],
        south: [(x0 + x1) / 2, (y0 + y1) / 2, z1, x1 - x0, y1 - y0, 0, 0, 0],
        west: [x0, (y0 + y1) / 2, (z0 + z1) / 2, z1 - z0, y1 - y0, 0, -Math.PI / 2, 0],
        east: [x1, (y0 + y1) / 2, (z0 + z1) / 2, z1 - z0, y1 - y0, 0, Math.PI / 2, 0],
        up: [(x0 + x1) / 2, y1, (z0 + z1) / 2, x1 - x0, z1 - z0, -Math.PI / 2, 0, 0],
        down: [(x0 + x1) / 2, y0, (z0 + z1) / 2, x1 - x0, z1 - z0, Math.PI / 2, 0, 0],
      };
      for (const [direction, face] of Object.entries(element.faces)) {
        const [x, y, z, width, height, rx, ry, rz] = positions[direction];
        const geometry = new THREE.PlaneGeometry(width, height);
        const defaultUV = {
          down: [x0 * 16, (1 - z1) * 16, x1 * 16, (1 - z0) * 16],
          up: [x0 * 16, z0 * 16, x1 * 16, z1 * 16],
          north: [(1 - x1) * 16, (1 - y1) * 16, (1 - x0) * 16, (1 - y0) * 16],
          south: [x0 * 16, (1 - y1) * 16, x1 * 16, (1 - y0) * 16],
          west: [z0 * 16, (1 - y1) * 16, z1 * 16, (1 - y0) * 16],
          east: [(1 - z1) * 16, (1 - y1) * 16, (1 - z0) * 16, (1 - y0) * 16],
        };
        const [u0, v0, u1, v1] = (face.uv ?? defaultUV[direction]).map(v => v / 16);
        const corners = [[u0, 1 - v0], [u0, 1 - v1], [u1, 1 - v1], [u1, 1 - v0]];
        const shift = (face.rotation ?? 0) / 90;
        // PlaneGeometry vertex order: top-left, top-right, bottom-left, bottom-right.
        const uv = geometry.attributes.uv;
        [0, 3, 1, 2].forEach((corner, index) => uv.setXY(index, ...corners[(corner + shift) % 4]));
        const mesh = new THREE.Mesh(geometry, await material(face.texture, face.tintindex, name, model));
        mesh.position.set(x, y, z);
        mesh.rotation.set(rx, ry, rz);
        mesh.castShadow = true;
        mesh.receiveShadow = true;
        mesh.userData.cullface = face.cullface;
        pivot.add(mesh);
      }
      if (element.rotation) {
        const { axis, angle, origin, rescale } = element.rotation;
        const center = new THREE.Vector3(...origin.map(v => v / 16));
        for (const mesh of pivot.children) mesh.position.sub(center);
        pivot.position.copy(center);
        pivot.rotation[axis] = THREE.MathUtils.degToRad(angle);
        if (rescale) {
          const factor = 1 / Math.cos(THREE.MathUtils.degToRad(angle));
          for (const other of ['x', 'y', 'z']) if (other !== axis) pivot.scale[other] = factor;
        }
      }
    }
    models.set(name, root);
  }));
  const skin = await texture(`${BASE}assets/minecraft/textures/entity/player/wide/steve.png`);
  skin.repeat.set(1, 1);
  skin.offset.set(0, 0);
  return { models, skin };
}
