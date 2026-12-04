import * as THREE from 'three';
import './style.css';

const DURATION = 15;
const canvas = document.querySelector('#scene');
const stage = document.querySelector('.stage');
const timeline = document.querySelector('#timeline');
const fill = document.querySelector('#timeline-fill');
const readout = document.querySelector('#time-readout');
const caption = document.querySelector('#scene-caption');
const playButton = document.querySelector('#play-button');
const playIcon = document.querySelector('#play-icon');
const pauseIcon = document.querySelector('#pause-icon');
const fadeCurtain = document.querySelector('.fade-curtain');
const panicBubble = document.querySelector('#panic-bubble');

let randomState = 0x4d575031;
function seededRandom() {
  randomState = (randomState * 1664525 + 1013904223) >>> 0;
  return randomState / 4294967296;
}

const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: false });
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.08;
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;

const scene = new THREE.Scene();
scene.background = new THREE.Color('#9bc7cc');
scene.fog = new THREE.Fog('#a7cdd0', 20, 92);

const camera = new THREE.PerspectiveCamera(39, 16 / 9, 0.1, 180);
camera.position.set(13.5, 11, 19.5);
camera.lookAt(0, 1.2, -8);

const ambient = new THREE.HemisphereLight('#e7f5ed', '#6a7650', 2.0);
scene.add(ambient);
const sun = new THREE.DirectionalLight('#fff0c8', 3.2);
sun.position.set(-12, 22, 10);
sun.castShadow = true;
sun.shadow.mapSize.set(2048, 2048);
sun.shadow.camera.left = -35;
sun.shadow.camera.right = 35;
sun.shadow.camera.top = 38;
sun.shadow.camera.bottom = -38;
sun.shadow.bias = -0.00025;
scene.add(sun);

const mats = {};
for (const [key, color, roughness = 1] of [
  ['grass', '#679247'], ['grassLight', '#7ba650'], ['dirt', '#75583d'], ['dirtSide', '#644a34'],
  ['path', '#ab956d'], ['pathLight', '#c0a87b'], ['pathDark', '#8e7957'], ['bark', '#634832'],
  ['leaf', '#4c7845'], ['leafLight', '#6d914d'], ['cloud', '#f4f0dc'], ['cloudStorm', '#414a54'],
  ['skin', '#c99568'], ['shirt', '#147f91'], ['shirtDark', '#0e6678'], ['pants', '#3c5280'],
  ['pantsDark', '#2f426c'], ['boot', '#433c39'], ['crack', '#090612'], ['crackGlow', '#a96aff'],
  ['rift', '#4c13a6'], ['riftCore', '#c465ff'], ['rim', '#30104f'],
  ['stone', '#847d6a'], ['flowerA', '#f5df9a'], ['flowerB', '#d9a3aa'],
]) mats[key] = new THREE.MeshStandardMaterial({ color, roughness });

function box(parent, material, x, y, z, sx, sy, sz, cast = true) {
  const mesh = new THREE.Mesh(new THREE.BoxGeometry(sx, sy, sz), material);
  mesh.position.set(x, y, z);
  mesh.castShadow = cast;
  mesh.receiveShadow = true;
  parent.add(mesh);
  return mesh;
}

// Voxel terrain banks and the winding country track.
box(scene, mats.grass, 0, -0.55, -20, 100, 1, 100, false);
for (let i = 0; i < 19; i++) {
  const z = 17 - i * 4.2;
  const bend = Math.sin(i * 0.19) * 1.8;
  const width = 4.4 - Math.min(i * 0.035, 1.15);
  box(scene, i % 3 === 0 ? mats.pathLight : mats.path, bend, -0.015, z, width, 0.13, 4.35, false);
  for (let j = 0; j < 5; j++) {
    const side = j % 2 ? 1 : -1;
    const x = bend + side * (seededRandom() * (width * 0.44));
    const pebble = box(scene, [mats.pathDark, mats.stone, mats.pathLight][j % 3], x, 0.07, z + (seededRandom() - .5) * 3.1, .12 + seededRandom() * .22, .045, .12 + seededRandom() * .2, false);
    pebble.rotation.y = seededRandom() * 1.4;
  }
}

// A towering stepped mountain anchors the left side of the valley.
const mountain = new THREE.Group();
mountain.position.set(-31, 0, -20);
scene.add(mountain);
for (const [x, y, z, sx, sy, sz, color] of [
  [0, 4, 0, 26, 8, 30, mats.grass], [-3, 10, -3, 20, 9, 23, mats.grassLight],
  [-1, 16, -5, 14, 8, 17, mats.stone], [-2, 21, -6, 8, 5, 10, mats.cloudStorm],
  [7, 8, 6, 14, 7, 18, mats.grass],
]) box(mountain, color, x, y, z, sx, sy, sz, false);

// Distant stepped hills give the road a clear vanishing point.
for (let i = 0; i < 14; i++) {
  const side = i % 2 ? 1 : -1;
  const row = Math.floor(i / 2);
  const z = -25 - row * 6.8;
  const x = side * (16 + row * 2.6);
  const hill = box(scene, row % 2 ? mats.grass : mats.grassLight, x, 1.1 + (i % 3) * .4, z, 23, 3.2 + (i % 3) * .8, 15, false);
  hill.rotation.y = side * -0.08;
}

function makeTree(x, z, scale = 1, variant = 0) {
  const group = new THREE.Group();
  group.position.set(x, 0, z);
  group.scale.setScalar(scale);
  scene.add(group);
  box(group, mats.bark, 0, 1.45, 0, .58, 2.9, .58);
  box(group, variant ? mats.leafLight : mats.leaf, 0, 3.45, 0, 3.0, 1.9, 3.0);
  box(group, mats.leaf, 0, 4.55, 0, 2.15, 1.45, 2.15);
  box(group, variant ? mats.leaf : mats.leafLight, 0, 2.8, 0, 3.55, .8, 2.8);
  return group;
}

for (let i = 0; i < 34; i++) {
  const z = 13 - (i % 17) * 4.8;
  const side = i < 17 ? -1 : 1;
  const x = side * (7.3 + Math.sin(i * 1.77) * 3.0 + (i % 3) * .72);
  makeTree(x, z, .74 + ((i * 37) % 58) / 100, i % 2);
}
for (let i = 0; i < 54; i++) {
  const x = (seededRandom() - .5) * 46;
  const z = 13 - seededRandom() * 75;
  if (Math.abs(x - Math.sin((17 - z) * .045) * 1.8) < 3.6) continue;
  const color = i % 2 ? mats.flowerA : mats.flowerB;
  box(scene, color, x, .13, z, .12, .22, .12, false);
  box(scene, mats.grassLight, x, .07, z, .08, .14, .08, false);
}

// Steve is a procedural block rig so no external model or skin is required.
const steve = new THREE.Group();
scene.add(steve);
const torso = new THREE.Group();
torso.position.y = 1.22;
steve.add(torso);
box(torso, mats.shirt, 0, .16, 0, .82, .92, .42);
const head = new THREE.Group();
head.position.set(0, .91, 0);
torso.add(head);
box(head, mats.skin, 0, .32, 0, .66, .66, .66);
box(head, mats.bark, 0, .64, 0, .68, .12, .68);
for (const side of [-1, 1]) {
  box(head, mats.pantsDark, side * .14, .33, .337, .065, .055, .025, false);
  box(head, mats.skin, side * .14, .22, .337, .085, .04, .024, false);
}
function makeLimb(material, x, y, width, length) {
  const pivot = new THREE.Group();
  pivot.position.set(x, y, 0);
  torso.add(pivot);
  box(pivot, material, 0, -length / 2, 0, width, length, .38);
  return pivot;
}
const leftArm = makeLimb(mats.shirt, -.54, .53, .34, .83);
const rightArm = makeLimb(mats.shirtDark, .54, .53, .34, .83);
const leftLeg = makeLimb(mats.pants, -.22, -.25, .35, .76);
const rightLeg = makeLimb(mats.pantsDark, .22, -.25, .35, .76);
box(leftLeg, mats.boot, 0, -.38, .08, .36, .14, .48);
box(rightLeg, mats.boot, 0, -.38, .08, .36, .14, .48);
steve.position.set(0, 0, 9.5);

// A broad, jagged violet chasm tears across the road and both banks.
const crackGroup = new THREE.Group();
crackGroup.position.set(-.12, .045, -5.4);
scene.add(crackGroup);
const riftBed = box(crackGroup, mats.crack, 0, -.5, 0, 20, 1.2, 4.1, false);
const riftLight = new THREE.PointLight('#9d36ff', 0, 19, 2);
riftLight.position.set(0, 1.6, 0);
crackGroup.add(riftLight);
const riftCore = box(crackGroup, new THREE.MeshBasicMaterial({ color: '#8f28ff', transparent: true, opacity: .96 }), 0, -.02, 0, 19.5, .07, 2.7, false);
const riftLeftGlow = box(crackGroup, new THREE.MeshBasicMaterial({ color: '#d27aff', transparent: true, opacity: .88 }), 0, .02, -1.95, 19.4, .045, .12, false);
const riftRightGlow = box(crackGroup, new THREE.MeshBasicMaterial({ color: '#7523d4', transparent: true, opacity: .9 }), 0, .02, 1.95, 19.4, .045, .12, false);
const riftEdges = [];
for (const side of [-1, 1]) {
  for (let i = 0; i < 12; i++) {
    const x = -9.1 + i * 1.65;
    const shard = box(crackGroup, side < 0 ? mats.rim : mats.rift, x, .08, side * (2.05 + seededRandom() * .35), .75 + seededRandom() * .7, .26, .55 + seededRandom() * .65, false);
    shard.rotation.y = (seededRandom() - .5) * .48;
    riftEdges.push({ shard, x, side, phase: seededRandom() * Math.PI * 2 });
  }
}

const plates = [];
for (const side of [-1, 1]) {
  for (let i = 0; i < 7; i++) {
    const x = side * (1.15 + (i % 3) * .72);
    const z = -5.6 + Math.floor(i / 3) * 1.25 + (i % 2) * .4;
    const plate = box(scene, i % 2 ? mats.grassLight : mats.grass, x, -.035, z, .82, .16, .82, false);
    plate.userData.baseX = x;
    plate.userData.baseZ = z;
    plate.userData.baseY = -.035;
    plate.userData.baseRot = (Math.random() - .5) * .045;
    plates.push(plate);
  }
}

// Low voxel storm clouds rush across the valley without obscuring the subjects.
const cloudGroups = [];
for (let i = 0; i < 11; i++) {
  const group = new THREE.Group();
  group.position.set(-27 + i * 5.6, 15 + (i % 3) * 1.2, -25 - (i % 4) * 8);
  group.userData.baseX = group.position.x;
  group.userData.speed = .25 + (i % 4) * .12;
  scene.add(group);
  const material = i % 3 ? mats.cloudStorm : mats.cloudStorm;
  box(group, material, 0, 0, 0, 8 + (i % 3) * 1.5, 1.8, 5.4, false);
  box(group, material, -2.2, .75, -.25, 4.8, 1.4, 4.1, false);
  box(group, material, 2.4, .45, .1, 5.5, 1.3, 4.4, false);
  cloudGroups.push(group);
}

// Small deterministic dust motes, each repositioned from the current timeline.
const dust = [];
for (let i = 0; i < 32; i++) {
  const mesh = new THREE.Mesh(new THREE.BoxGeometry(.09, .09, .09), new THREE.MeshBasicMaterial({ color: i % 2 ? '#b5a47b' : '#d6c59b', transparent: true, opacity: 0 }));
  mesh.userData.seed = i;
  mesh.visible = false;
  scene.add(mesh);
  dust.push(mesh);
}

const stormColor = new THREE.Color('#5c6c75');
const clearColor = new THREE.Color('#9bc7cc');
const stormFog = new THREE.Color('#65747b');
const clearFog = new THREE.Color('#a7cdd0');
const clearSun = new THREE.Color('#fff0c8');
const stormSun = new THREE.Color('#758291');
let currentTime = 0;
let playing = true;
let lastStamp = performance.now();

function smooth(a, b, x) {
  const t = THREE.MathUtils.clamp((x - a) / (b - a), 0, 1);
  return t * t * (3 - 2 * t);
}
function formatTime(seconds) {
  const total = Math.floor(seconds);
  return `00:${String(total).padStart(2, '0')}`;
}
function updateCaption(t) {
  if (t < 6.6) caption.textContent = '风吹过草地，远处的小路通向山谷。';
  else if (t < 8.4) caption.textContent = '脚下的土地忽然震动，路面在前方裂开。';
  else if (t < 11.3) caption.textContent = '日光骤暗，乌云与狂风一同压向山谷。';
  else caption.textContent = '史蒂夫惊退半步。裂缝深处，仍看不见答案。';
}
function renderAt(t) {
  currentTime = THREE.MathUtils.clamp(t, 0, DURATION);
  const reveal = smooth(0, 1.25, currentTime);
  const walk = smooth(1.15, 7.15, currentTime);
  const crack = smooth(6.65, 8.05, currentTime);
  const storm = smooth(7.05, 11.1, currentTime);
  const jump = smooth(7.38, 7.62, currentTime) * (1 - smooth(8.48, 9.05, currentTime));
  const startle = smooth(7.35, 7.72, currentTime) * (1 - smooth(9.0, 9.8, currentTime));
  const hold = smooth(8.2, 9.3, currentTime);
  const fadeOut = 1 - reveal;

  scene.background.copy(clearColor).lerp(stormColor, storm);
  scene.fog.color.copy(clearFog).lerp(stormFog, storm);
  ambient.intensity = 2.0 - storm * 1.1;
  ambient.color.set('#e7f5ed').lerp(new THREE.Color('#9aa8ba'), storm);
  sun.color.copy(clearSun).lerp(stormSun, storm);
  sun.intensity = 3.2 - storm * 2.4;
  sun.position.x = -12 + storm * 10;

  const distance = walk * 9.2;
  const isNearCrack = smooth(4.4, 6.8, currentTime);
  const retreat = smooth(7.45, 7.85, currentTime) * (1 - smooth(8.05, 8.6, currentTime));
  steve.position.z = 9.5 - distance + retreat * 1.0;
  steve.position.y = Math.abs(Math.sin(currentTime * 7.1)) * .035 * (1 - isNearCrack) + jump * Math.sin(smooth(7.38, 8.48, currentTime) * Math.PI) * 2.15;
  steve.rotation.y = startle * -.42;
  torso.rotation.x = startle * -.14;
  const gait = (currentTime * 7.1) % (Math.PI * 2);
  leftLeg.rotation.x = Math.sin(gait) * .55 * (1 - isNearCrack) + startle * -.13;
  rightLeg.rotation.x = -Math.sin(gait) * .55 * (1 - isNearCrack) + startle * .17;
  leftArm.rotation.x = -Math.sin(gait) * .36 * (1 - isNearCrack) - startle * .68;
  rightArm.rotation.x = Math.sin(gait) * .36 * (1 - isNearCrack) - startle * .68;
  leftArm.rotation.z = -startle * .18;
  rightArm.rotation.z = startle * .18;
  head.rotation.x = startle * .09;

  crackGroup.scale.set(0.12 + crack * .88, 1, 0.18 + crack * .82);
  crackGroup.position.y = .045 + crack * .005;
  crackGlow.material.opacity = .78 * crack * (1 - storm * .45);
  for (let i = 0; i < plates.length; i++) {
    const plate = plates[i];
    const offset = Math.max(0, crack - (i % 4) * .055);
    const side = Math.sign(plate.userData.baseX);
    plate.position.y = plate.userData.baseY + offset * (.08 + (i % 3) * .035);
    plate.position.x = plate.userData.baseX + side * offset * .18;
    plate.position.z = plate.userData.baseZ;
    plate.rotation.z = plate.userData.baseRot + side * offset * .035;
  }
  for (const cloud of cloudGroups) {
    const drift = Math.max(0, currentTime - 6.1) * cloud.userData.speed;
    cloud.position.x = cloud.userData.baseX + Math.sin(drift * .42 + cloud.userData.baseX) * drift * 1.1;
    cloud.position.z = -28 + ((cloud.userData.baseX * 2.3 + drift * 1.8 + 190) % 52);
    cloud.position.y = 15 - storm * 3.4 + Math.sin(drift + cloud.userData.baseX) * .45;
    cloud.visible = storm > .01;
  }
  const orbit = smooth(8.0, 11.3, currentTime);
  camera.position.lerpVectors(new THREE.Vector3(13.5, 11, 19.5), new THREE.Vector3(18.5, 13.5, 11), orbit);
  camera.lookAt(-3 - orbit * 3, 1.1, -6);
  const bubbleProgress = smooth(7.42, 7.66, currentTime) * (1 - smooth(8.75, 9.15, currentTime));
  panicBubble.style.opacity = String(bubbleProgress);
  panicBubble.style.transform = `translate(-50%, ${18 - bubbleProgress * 22}px) scale(${.35 + bubbleProgress * .78}) rotate(${-12 + bubbleProgress * 8}deg)`;

  const dustStart = smooth(6.7, 6.95, currentTime);
  const dustEnd = 1 - smooth(8.0, 9.0, currentTime);
  for (const particle of dust) {
    const seed = particle.userData.seed;
    const age = Math.max(0, currentTime - 6.75);
    const angle = seed * 2.399963;
    const radius = .3 + (seed % 7) * .17 + age * (.4 + (seed % 3) * .09);
    particle.position.set(Math.cos(angle) * radius, .12 + ((seed * 13) % 9) * .1 + age * (.3 + seed % 4 * .1), -4.7 + Math.sin(angle) * radius * .65);
    particle.material.opacity = dustStart * dustEnd * (.7 - Math.min(age * .2, .45));
    particle.visible = particle.material.opacity > .01;
  }

  renderer.setClearColor(scene.background);
  fadeCurtain.style.opacity = String(fadeOut);
  document.querySelector('.vignette').style.opacity = String(.82 + storm * .18);
  caption.style.opacity = String(reveal);
  readout.innerHTML = `${formatTime(currentTime)} <span>/ 00:15</span>`;
  timeline.value = String(Math.round(currentTime * 1000));
  fill.style.width = `${(currentTime / DURATION) * 100}%`;
  updateCaption(currentTime);

  renderer.render(scene, camera);
}

function resize() {
  const { width, height } = stage.getBoundingClientRect();
  if (!width || !height) return;
  renderer.setSize(width, height, false);
  camera.aspect = width / height;
  camera.fov = width / height < 1.2 ? 48 : 39;
  camera.updateProjectionMatrix();
  renderAt(currentTime);
}
new ResizeObserver(resize).observe(stage);

timeline.addEventListener('input', () => {
  playing = false;
  renderAt(Number(timeline.value) / 1000);
  syncPlayButton();
});
function syncPlayButton() {
  playIcon.style.display = playing ? 'none' : 'block';
  pauseIcon.style.display = playing ? 'block' : 'none';
  playButton.setAttribute('aria-label', playing ? '暂停播放' : '继续播放');
}
playButton.addEventListener('click', () => {
  if (!playing && currentTime >= DURATION) renderAt(0);
  playing = !playing;
  lastStamp = performance.now();
  syncPlayButton();
});
document.querySelector('#restart-button').addEventListener('click', () => {
  renderAt(0);
  playing = true;
  lastStamp = performance.now();
  syncPlayButton();
});

function animate(stamp) {
  requestAnimationFrame(animate);
  const delta = Math.min((stamp - lastStamp) / 1000, .05);
  lastStamp = stamp;
  if (playing) {
    currentTime += delta;
    if (currentTime >= DURATION) {
      currentTime = DURATION;
      playing = false;
      syncPlayButton();
    }
  }
  renderAt(currentTime);
}
resize();
syncPlayButton();
requestAnimationFrame(animate);
