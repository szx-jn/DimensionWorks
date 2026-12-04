import * as THREE from 'three';

// Standard wide-player dimensions and skin UV regions, in Minecraft pixels.
export function createSteve(texture) {
  const material = new THREE.MeshStandardMaterial({map:texture,roughness:1});
  function part(w,h,d,u,v){
    const geo=new THREE.BoxGeometry(w/16,h/16,d/16),uv=geo.attributes.uv;
    const faces=[[u+d+w,v+d,u+d+w+d,v+d+h],[u,v+d,u+d,v+d+h],[u+d,v,u+d+w,v+d],[u+d+w,v,u+d+2*w,v+d],[u+d,v+d,u+d+w,v+d+h],[u+2*d+w,v+d,u+2*d+2*w,v+d+h]];
    faces.forEach(([x0,y0,x1,y1],i)=>{[[x0,y0],[x1,y0],[x0,y1],[x1,y1]].forEach(([x,y],j)=>uv.setXY(i*4+j,x/64,1-y/64));});
    const mesh=new THREE.Mesh(geo,material);mesh.castShadow=true;return mesh;
  }
  const root=new THREE.Group(),body=new THREE.Group();root.add(body);
  const torso=part(8,12,4,16,16);torso.position.y=1.125;body.add(torso);
  const head=new THREE.Group();head.position.y=1.5;body.add(head);const face=part(8,8,8,0,0);face.position.y=.25;head.add(face);
  function limb(x,y,u,v){const pivot=new THREE.Group();pivot.position.set(x,y,0);body.add(pivot);const mesh=part(4,12,4,u,v);mesh.position.y=-.375;pivot.add(mesh);return pivot;}
  const la=limb(.375,1.5,32,48),ra=limb(-.375,1.5,40,16),ll=limb(.125,.75,16,48),rl=limb(-.125,.75,0,16);
  return {root,pose(t,walking,startle){const gait=Math.sin(t*7.5)*walking;ll.rotation.x=gait*.65+startle*.9;rl.rotation.x=-gait*.65-startle*.85;la.rotation.x=-gait*.5-startle*2.2;ra.rotation.x=gait*.5-startle*2.2;la.rotation.z=startle*.3;ra.rotation.z=-startle*.3;body.rotation.x=-startle*.28;head.rotation.x=startle*.18;}};
}
