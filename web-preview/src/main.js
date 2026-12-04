import * as THREE from 'three';
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js';
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js';
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js';
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js';
import { loadBlockAssets } from './block-assets.js';
import { createSteve } from './steve.js';
import './style.css';

const $ = (selector) => document.querySelector(selector);
const stage = $('.stage'), canvas = $('#scene'), timeline = $('#timeline');
const duration = 15;
const smooth = (a, b, t) => THREE.MathUtils.smoothstep(t, a, b);
let seed = 42071;
const random = () => { seed = (seed * 1664525 + 1013904223) >>> 0; return seed / 4294967296; };
const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(51, 16 / 9, .15, 240);
const renderer = new THREE.WebGLRenderer({ canvas, antialias: true });
renderer.setPixelRatio(Math.min(devicePixelRatio, 1.6));
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.05;
const composer = new EffectComposer(renderer);
composer.addPass(new RenderPass(scene, camera));
const bloom = new UnrealBloomPass(new THREE.Vector2(1000, 600), .65, .65, 1.1);
composer.addPass(bloom);
composer.addPass(new OutputPass());
const ambient = new THREE.HemisphereLight('#dbe9ff', '#718653', 2.5);
scene.add(ambient);
const sun = new THREE.DirectionalLight('#fff0c4', 3.2);
sun.position.set(-18, 30, 18);
sun.castShadow = true;
sun.shadow.mapSize.set(2048, 2048);
Object.assign(sun.shadow.camera, { left: -45, right: 45, top: 45, bottom: -45, far: 130 });
sun.shadow.normalBias = .045;
scene.add(sun);
scene.fog = new THREE.FogExp2('#b1c8b3', .009);

const skyUniforms = { storm: {value:0}, time: {value:0} };
const sky = new THREE.Mesh(new THREE.SphereGeometry(160, 40, 24), new THREE.ShaderMaterial({
  side: THREE.BackSide, depthWrite: false, uniforms: skyUniforms,
  vertexShader: 'varying vec3 dir; void main(){dir=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
  fragmentShader: `varying vec3 dir; uniform float storm; uniform float time;
  float hash(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}
  float noise(vec2 p){vec2 i=floor(p),f=fract(p); f=f*f*(3.-2.*f); return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);}
  float fbm(vec2 p){float v=0.,a=.5;for(int i=0;i<5;i++){v+=a*noise(p);p=p*2.03+13.;a*=.5;}return v;}
  void main(){vec3 d=normalize(dir);float h=max(d.y,0.);vec3 clear=mix(vec3(.77,.85,.77),vec3(.20,.48,.69),pow(h,.6));
  vec3 dark=mix(vec3(.39,.43,.50),vec3(.24,.29,.39),h);vec3 col=mix(clear,dark,storm);
  // Wind-driven cloud banks enter from the distant horizon and remain textured, not a flat dark overlay.
  vec2 p=d.xz/(abs(d.y)+.16)*1.65+vec2(time*.055,time*.012);float n=fbm(p);float c=smoothstep(.57-storm*.22,.77-storm*.20,n)*smoothstep(-.04,.24,d.y);
  vec3 cloud=mix(vec3(.96,.96,.85),mix(vec3(.25,.29,.36),vec3(.49,.52,.57),n),storm);
  col=mix(col,cloud,c);gl_FragColor=vec4(col,1.);}`,
}));
scene.add(sky);

let assets;
try { assets = await loadBlockAssets(); }
catch (error) {
  $('#scene-caption').textContent = `资源加载失败：${error.message}。请运行 npm run assets。`;
  throw error;
}
const nearBank = new THREE.Group(), farBank = new THREE.Group();
scene.add(nearBank, farBank);
const seam = (x) => -11 + Math.sin(x * .36) * 1.7 + Math.sin(x * .87) * .65;
// One world unit is one Minecraft block. Every visible block comes from extracted model JSON.
const batches = new Map();
function block(name, x, y, z, parent = nearBank, ry = 0) {
  const key = `${parent.uuid}:${name}`;
  if (!batches.has(key)) batches.set(key, { name, parent, transforms: [] });
  const matrix = new THREE.Matrix4().compose(new THREE.Vector3(x, y, z), new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0,1,0), ry), new THREE.Vector3(1,1,1));
  batches.get(key).transforms.push(matrix);
}
const heightAt = (x, z) => {
  const mountain = 34 * Math.exp(-((x + 28) ** 2 / 245 + (z + 34) ** 2 / 390));
  const shoulder = 11 * Math.exp(-((x + 42) ** 2 / 260 + (z + 12) ** 2 / 290));
  const rightHill = 6 * Math.exp(-((x - 37) ** 2 / 240 + (z + 45) ** 2 / 320));
  return Math.floor(mountain + shoulder + rightHill);
};
for (let x = -46; x <= 46; x++) for (let z = -62; z <= 22; z++) {
  const h = heightAt(x,z), edge = Math.floor(seam(x));
  const parent = z > edge ? nearBank : farBank;
  const road = Math.abs(x - Math.sin(z * .10) * 1.4) < 1.6 && h < 2;
  const steep = Math.abs(h-heightAt(x+1,z)) > 1 || Math.abs(h-heightAt(x,z+1)) > 1;
  const name = road ? 'dirt_path' : h > 21 ? 'snow_block' : (h > 9 && steep) ? 'stone' : 'grass_block';
  block(name,x,h-1,z,parent);
  const bottom = Math.min(heightAt(x-1,z),heightAt(x+1,z),heightAt(x,z-1),heightAt(x,z+1))-1;
  for(let y=h-2; y>=bottom; y--) block(y>h-4?'dirt':'stone',x,y,z,parent);
  // The seam has actual exposed cliff faces, not a surface decal.
  if (z === edge || z === edge+1) for(let y=h-2; y>=-10; y--) {
    const vein = y < -3 && ((x*7+y*13)%17===0);
    block(vein?'crying_obsidian':y<-5?'obsidian':y<-2?'stone':'dirt',x,y,z,parent);
  }
  if (!road && h<7 && Math.abs(z-edge)>2 && random()<.13) block(random()<.12?'poppy':random()<.18?'dandelion':'short_grass',x,h,z,parent,Math.floor(random()*4)*Math.PI/2);
}
// Irregular, open tree spacing keeps the hero, chasm and mountain readable.
for (const [x,z] of [[-8,8],[11,9],[-13,-2],[14,-4],[-17,-18],[19,-21],[-22,-38],[9,-37],[25,-48],[-4,-48],[-37,12],[32,15],[-42,-3],[38,-11]]) {
  const h=heightAt(x,z), parent=z>seam(x)?nearBank:farBank;
  const trunk=4+Math.floor(random()*2);
  for(let y=0;y<trunk;y++)block('oak_log',x,h+y,z,parent);
  for(let dy=-2;dy<=1;dy++)for(let dx=-2;dx<=2;dx++)for(let dz=-2;dz<=2;dz++){
    const radius=dy===1?1:2;
    if(Math.abs(dx)>radius||Math.abs(dz)>radius|| (Math.abs(dx)===radius&&Math.abs(dz)===radius&&random()<.65))continue;
    if(dx===0&&dz===0&&dy<0)continue;
    block('oak_leaves',x+dx,h+trunk+dy,z+dz,parent);
  }
}
for(const {name,parent,transforms} of batches.values()) {
  const source=assets.models.get(name);
  if(!source)throw new Error(`Missing block model: ${name}`);
  source.updateMatrixWorld(true);
  source.traverse(part=>{
    if(!part.isMesh)return;
    const instanced=new THREE.InstancedMesh(part.geometry,part.material,transforms.length);
    const m=new THREE.Matrix4();
    transforms.forEach((transform,i)=>{m.multiplyMatrices(transform,part.matrixWorld);instanced.setMatrixAt(i,m);});
    instanced.castShadow=name==='oak_log'||name==='oak_leaves';instanced.receiveShadow=true;
    instanced.computeBoundingSphere();parent.add(instanced);
  });
}

// Minecraft snow-block models form distinct incoming cloud banks above the valley.
const cloudBanks=[];
const cloudMaterial=(source)=>source.clone();
const cloudSource=assets.models.get('snow_block');
for(let bankIndex=0;bankIndex<9;bankIndex++){
  const cloud=new THREE.Group();
  const baseX=-42+bankIndex*10.5;
  const baseZ=-54+(bankIndex%3)*6;
  const baseY=29+(bankIndex%3)*1.2;
  cloud.position.set(baseX,baseY,baseZ);
  scene.add(cloud);
  cloudSource.updateMatrixWorld(true);
  const count=34+(bankIndex%3)*8;
  const blockMatrices=Array.from({length:count},()=>new THREE.Matrix4().compose(
    new THREE.Vector3((random()-.5)*27,Math.floor(random()*3)*.75+(random()-.5)*.28,(random()-.5)*9),
    new THREE.Quaternion(),new THREE.Vector3(1,1,1)));
  cloudSource.traverse(part=>{
    if(!part.isMesh)return;
    const material=cloudMaterial(part.material);
    material.color.set('#ffffff');material.transparent=true;material.opacity=.94;material.depthWrite=false;
    const instanced=new THREE.InstancedMesh(part.geometry,material,count);
    const matrix=new THREE.Matrix4();
    blockMatrices.forEach((blockMatrix,i)=>instanced.setMatrixAt(i,matrix.multiplyMatrices(blockMatrix,part.matrixWorld)));
    instanced.computeBoundingSphere();cloud.add(instanced);
  });
  cloudBanks.push({cloud,baseX,baseY,baseZ,offset:bankIndex*1.7});
}

const hero = createSteve(assets.skin);
scene.add(hero.root);
const rift = new THREE.Group();scene.add(rift);
const riftUniforms = { time:{value:0}, opening:{value:0} };
const riftMaterial = new THREE.ShaderMaterial({uniforms:riftUniforms,side:THREE.DoubleSide,
vertexShader:'varying vec2 vUv;void main(){vUv=uv;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
fragmentShader:`varying vec2 vUv;uniform float time;uniform float opening;
void main(){vec2 p=vUv;float vein=pow(.5+.5*sin(p.x*45.+sin(p.y*18.-time*1.6)*2.8),18.);float veins=pow(.5+.5*sin(p.x*120.+p.y*12.+time),28.);float center=pow(max(0.,1.-abs(p.y-.5)*2.),3.);vec3 col=vec3(.08,.001,.21)+vec3(.7,.08,1.9)*(vein*.5+veins*.18+center*.4);gl_FragColor=vec4(col*opening,1.);}`});
const floorVertices=[],floorUvs=[];
for(let x=-46;x<46;x++){
  const z0=seam(x),z1=seam(x+1);
  floorVertices.push(x,-7,z0-5,x+1,-7,z1-5,x+1,-7,z1+5,x,-7,z0-5,x+1,-7,z1+5,x,-7,z0+5);
  floorUvs.push((x+46)/92,0,(x+47)/92,0,(x+47)/92,1,(x+46)/92,0,(x+47)/92,1,(x+46)/92,1);
}
const floorGeo=new THREE.BufferGeometry();floorGeo.setAttribute('position',new THREE.Float32BufferAttribute(floorVertices,3));floorGeo.setAttribute('uv',new THREE.Float32BufferAttribute(floorUvs,2));floorGeo.computeVertexNormals();
rift.add(new THREE.Mesh(floorGeo,riftMaterial));
const riftLights=[];
for(let x=-25;x<=25;x+=10){const l=new THREE.PointLight('#9d28ff',0,21,1.3);l.position.set(x,-2,seam(x));rift.add(l);riftLights.push(l);}
// Broken terrain and energy sparks rise from the same world-space fracture.
const debris=[];
for(let i=0;i<42;i++){
  const shard=assets.models.get(i%3?'stone':'crying_obsidian').clone();
  const size=.16+random()*.36;shard.scale.setScalar(size);
  shard.userData={x:(random()-.5)*38,phase:random()*6.28,size};scene.add(shard);debris.push(shard);
}
const sparkPositions=new Float32Array(180*3);
const sparks=new THREE.Points(new THREE.BufferGeometry(),new THREE.PointsMaterial({color:new THREE.Color(2,.25,5),size:.10,transparent:true,opacity:.8,depthWrite:false,blending:THREE.AdditiveBlending}));
sparks.geometry.setAttribute('position',new THREE.BufferAttribute(sparkPositions,3));scene.add(sparks);
const bubblePoint=new THREE.Vector3();
let currentTime=0,playing=true,lastStamp=performance.now();
const startCamera=new THREE.Vector3(6.5,4.7,12.5),endCamera=new THREE.Vector3(27,15,17),target=new THREE.Vector3();
const clearFog=new THREE.Color('#b1c8b3'),stormFog=new THREE.Color('#697487');
function renderAt(t){
  currentTime=THREE.MathUtils.clamp(t,0,duration);
  const opening=smooth(6.6,8.5,t),storm=smooth(6.9,11.4,t),orbit=smooth(8.7,12.5,t);
  nearBank.position.z=opening*3.4;farBank.position.z=-opening*3.4;
  skyUniforms.storm.value=storm;skyUniforms.time.value=t;
  scene.fog.color.copy(clearFog).lerp(stormFog,storm);scene.fog.density=.0075+storm*.0008;
  // Keep readable daylight under the incoming clouds; the sky and cloud shadows carry the drama.
  sun.intensity=3.2-storm*1.75;ambient.intensity=2.5-storm*.25;
  ambient.color.setRGB(1-storm*.17,1-storm*.20,1-storm*.10);
  for(const {cloud,baseX,baseY,baseZ,offset} of cloudBanks){
    const arrival=smooth(6.4+offset*.09,11.6+offset*.09,t);
    cloud.visible=arrival>.001;
    cloud.position.set(baseX+arrival*7,baseY-arrival*8,baseZ+arrival*26);
    cloud.rotation.y=arrival*.12;
    cloud.traverse(part=>{if(part.isInstancedMesh){part.material.color.setRGB(1-storm*.42,1-storm*.40,1-storm*.33);part.material.opacity=.94;}});
  }
  rift.visible=opening>0;riftUniforms.time.value=t;riftUniforms.opening.value=opening;
  riftLights.forEach(l=>{l.intensity=opening*15;});
  const walk=smooth(.8,6.6,t),jump=smooth(7.05,7.43,t)*(1-smooth(8.55,9.08,t));
  const recoil=smooth(7.05,8.05,t),pose=smooth(7,7.4,t)*(1-smooth(9.05,9.65,t));
  hero.root.position.set(Math.sin((8-walk*11)*.10)*1.4, jump*2.9,5.2-walk*8.5+opening*3.4+recoil*2.7);
  hero.root.rotation.set(0,Math.PI-pose*.35,0);
  hero.pose(t,(1-smooth(6.2,6.7,t))*smooth(.8,1.4,t),pose);
  camera.position.lerpVectors(startCamera,endCamera,orbit);
  target.set(-orbit*7,1.6+orbit*1.3,-7-orbit*6);camera.lookAt(target);
  camera.updateMatrixWorld();
  for(const shard of debris){const {x,phase}=shard.userData;shard.visible=opening>.1;shard.position.set(x+Math.sin(phase+t)*opening*.3,-.6+opening*(1.3+Math.sin(phase+t)*.6),seam(x)+Math.cos(phase)*opening*3);shard.rotation.set(opening*(phase+t*.2),phase,opening*.4);}
  for(let i=0;i<180;i++){const x=Math.sin(i*37.4)*37;const rise=((t-6.6)*.52+i*.137)%1; sparkPositions.set([x,-5+rise*12,seam(x)+Math.sin(i*13.7)*opening*2.7],i*3);}
  sparks.visible=opening>0;sparks.material.opacity=opening*.8;sparks.geometry.attributes.position.needsUpdate=true;
  hero.root.updateMatrixWorld(true);hero.root.localToWorld(bubblePoint.set(0,3.8,0));bubblePoint.project(camera);
  const rect=stage.getBoundingClientRect();const bubble=smooth(7.12,7.38,t)*(1-smooth(8.7,9.15,t));
  $('#panic-bubble').style.left=`${(bubblePoint.x*.5+.5)*100}%`;
  $('#panic-bubble').style.top=`${(-bubblePoint.y*.5+.5)*100}%`;
  $('#panic-bubble').style.opacity=String(bubble);
  $('#panic-bubble').style.transform=`translate(-50%,-100%) scale(${.4+bubble*.8}) rotate(-8deg)`;
  $('.fade-curtain').style.opacity=String(1-smooth(0,1.1,t));
  $('.scene-copy').style.opacity=String(1-smooth(4.5,6.5,t));
  $('#scene-caption').textContent=t<6.6?'风吹过草地，远处的小路通向山谷。':'山谷正在撕裂。';
  $('#time-readout').innerHTML=`00:${String(Math.floor(t)).padStart(2,'0')} <span>/ 00:15</span>`;
  timeline.value=String(Math.round(t*1000));$('#timeline-fill').style.width=`${t/duration*100}%`;
  composer.render();
}
function syncButtons(){ $('#play-icon').style.display=playing?'none':'block';$('#pause-icon').style.display=playing?'block':'none';$('#play-button').setAttribute('aria-label',playing?'暂停播放':'继续播放'); }
function resize(){const {width,height}=stage.getBoundingClientRect();renderer.setSize(width,height,false);composer.setSize(width,height);camera.aspect=width/height;camera.updateProjectionMatrix();renderAt(currentTime);}
new ResizeObserver(resize).observe(stage);
timeline.addEventListener('input',()=>{playing=false;renderAt(Number(timeline.value)/1000);syncButtons();});
$('#play-button').addEventListener('click',()=>{if(currentTime>=duration)currentTime=0;playing=!playing;lastStamp=performance.now();syncButtons();});
$('#restart-button').addEventListener('click',()=>{currentTime=0;playing=true;lastStamp=performance.now();syncButtons();});
function animate(stamp){const dt=Math.min((stamp-lastStamp)/1000,.1);lastStamp=stamp;if(playing){currentTime=Math.min(duration,currentTime+dt);if(currentTime>=duration){playing=false;syncButtons();}}renderAt(currentTime);requestAnimationFrame(animate);}
resize();syncButtons();requestAnimationFrame(animate);
