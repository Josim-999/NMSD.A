import * as THREE from './vendor/three.module.min.js';
import { POSES, createFigure, poseIcon } from './poses.js';

const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
const finePointer = matchMedia('(hover: hover) and (pointer: fine)').matches;
const isMobile = matchMedia('(max-width: 820px)').matches;
const { gsap, ScrollTrigger } = window;
gsap.registerPlugin(ScrollTrigger);

/* ---------- Split text into words ---------- */
function splitWords(el) {
  const words = el.textContent.trim().split(/\s+/);
  el.innerHTML = words.map(w => `<span class="w"><span>${w}</span></span>`).join(' ');
  return el.querySelectorAll('.w > span');
}
document.querySelectorAll('.split').forEach(splitWords);
document.querySelectorAll('[data-words]').forEach(el => {
  const words = el.textContent.trim().split(/\s+/);
  el.innerHTML = words.map(w => `<span class="w">${w}</span>`).join(' ');
});

/* ---------- Smooth scroll ---------- */
let lenis = null;
if (!reduce && window.Lenis) {
  lenis = new window.Lenis({ duration: 1.15, easing: t => Math.min(1, 1.001 - Math.pow(2, -10 * t)), smoothWheel: true });
  lenis.on('scroll', ScrollTrigger.update);
  gsap.ticker.add(t => lenis.raf(t * 1000));
  gsap.ticker.lagSmoothing(0);
  lenis.stop();
}
document.querySelectorAll('a[href^="#"]').forEach(a => a.addEventListener('click', e => {
  const id = a.getAttribute('href');
  if (id.length < 2) return;
  const target = document.querySelector(id);
  if (!target) return;
  e.preventDefault();
  closeMenu();
  lenis ? lenis.scrollTo(target, { offset: 0, duration: 1.6 }) : target.scrollIntoView({ behavior: reduce ? 'auto' : 'smooth' });
}));

/* ---------- Menu ---------- */
const burger = document.querySelector('.burger');
const menu = document.getElementById('menu');
function closeMenu() { menu.classList.remove('open'); burger.setAttribute('aria-expanded', 'false'); }
burger.addEventListener('click', () => {
  const open = menu.classList.toggle('open');
  burger.setAttribute('aria-expanded', String(open));
});

/* ---------- Next class badge ---------- */
(function nextClass() {
  const now = new Date(), d = now.getDay(), h = now.getHours() + now.getMinutes() / 60;
  const classes = [
    { day: 0, start: 11.5, end: 13, label: 'Sunday · 11:30 a.m. · Leadbetter Beach' },
    { day: 3, start: 17.5, end: 18.75, label: 'Wednesday · 5:30 p.m. · Blueberry Hill Park' }];
  let best = null, bestDiff = Infinity;
  for (const c of classes) {
    let diff = ((c.day - d + 7) % 7) * 24 + (c.start - h);
    if (diff < -(c.end - c.start)) diff += 168;
    if (diff < bestDiff) { bestDiff = diff; best = c; }
  }
  const live = bestDiff <= 0, today = !live && best.day === d;
  document.getElementById('next').textContent = (live ? 'Happening now · ' : today ? 'Today · ' : 'Next class · ') + best.label;
  document.getElementById('yr').textContent = now.getFullYear();
})();

/* ---------- WebGL hero: breathing orb + orbit rings + particles ---------- */
const canvas = document.getElementById('gl');
let glState = { progress: 0, mx: 0, my: 0 };

function initGL() {
  let renderer;
  try { renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true, powerPreference: 'high-performance' }); }
  catch (e) { canvas.remove(); return; }
  renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
  const scene = new THREE.Scene();
  const camera = new THREE.PerspectiveCamera(40, 1, 0.1, 100);
  camera.position.set(0, 0, 9);

  const group = new THREE.Group();
  scene.add(group);

  const noise = /* glsl */`
    vec3 mod289(vec3 x){return x-floor(x*(1./289.))*289.;}
    vec4 mod289(vec4 x){return x-floor(x*(1./289.))*289.;}
    vec4 permute(vec4 x){return mod289(((x*34.)+1.)*x);}
    vec4 taylorInvSqrt(vec4 r){return 1.79284291400159-.85373472095314*r;}
    float snoise(vec3 v){
      const vec2 C=vec2(1./6.,1./3.);const vec4 D=vec4(0.,.5,1.,2.);
      vec3 i=floor(v+dot(v,C.yyy));vec3 x0=v-i+dot(i,C.xxx);
      vec3 g=step(x0.yzx,x0.xyz);vec3 l=1.-g;vec3 i1=min(g.xyz,l.zxy);vec3 i2=max(g.xyz,l.zxy);
      vec3 x1=x0-i1+C.xxx;vec3 x2=x0-i2+C.yyy;vec3 x3=x0-D.yyy;i=mod289(i);
      vec4 p=permute(permute(permute(i.z+vec4(0.,i1.z,i2.z,1.))+i.y+vec4(0.,i1.y,i2.y,1.))+i.x+vec4(0.,i1.x,i2.x,1.));
      float n_=.142857142857;vec3 ns=n_*D.wyz-D.xzx;vec4 j=p-49.*floor(p*ns.z*ns.z);
      vec4 x_=floor(j*ns.z);vec4 y_=floor(j-7.*x_);vec4 x=x_*ns.x+ns.yyyy;vec4 y=y_*ns.x+ns.yyyy;vec4 h=1.-abs(x)-abs(y);
      vec4 b0=vec4(x.xy,y.xy);vec4 b1=vec4(x.zw,y.zw);vec4 s0=floor(b0)*2.+1.;vec4 s1=floor(b1)*2.+1.;vec4 sh=-step(h,vec4(0.));
      vec4 a0=b0.xzyw+s0.xzyw*sh.xxyy;vec4 a1=b1.xzyw+s1.xzyw*sh.zzww;
      vec3 p0=vec3(a0.xy,h.x);vec3 p1=vec3(a0.zw,h.y);vec3 p2=vec3(a1.xy,h.z);vec3 p3=vec3(a1.zw,h.w);
      vec4 norm=taylorInvSqrt(vec4(dot(p0,p0),dot(p1,p1),dot(p2,p2),dot(p3,p3)));p0*=norm.x;p1*=norm.y;p2*=norm.z;p3*=norm.w;
      vec4 m=max(.6-vec4(dot(x0,x0),dot(x1,x1),dot(x2,x2),dot(x3,x3)),0.);m=m*m;
      return 42.*dot(m*m,vec4(dot(p0,x0),dot(p1,x1),dot(p2,x2),dot(p3,x3)));}`;

  // Breathing orb
  const orbMat = new THREE.ShaderMaterial({
    uniforms: { uTime: { value: 0 }, uBreath: { value: 0 }, uMouse: { value: new THREE.Vector2() } },
    vertexShader: noise + /* glsl */`
      uniform float uTime; uniform float uBreath; uniform vec2 uMouse;
      varying vec3 vN; varying vec3 vView; varying float vD;
      void main(){
        vec3 p=position;
        float n=snoise(normal*1.4+vec3(uTime*.25,uTime*.18,0.)+vec3(uMouse,0.)*.6);
        float n2=snoise(normal*3.2-uTime*.3)*.25;
        float d=(n+n2)*(.05+uBreath*.03);
        p+=normal*(d+uBreath*.06);
        vD=d;
        vec4 mv=modelViewMatrix*vec4(p,1.);
        vN=normalize(normalMatrix*normal); vView=normalize(-mv.xyz);
        gl_Position=projectionMatrix*mv;
      }`,
    fragmentShader: /* glsl */`
      uniform float uTime; varying vec3 vN; varying vec3 vView; varying float vD;
      void main(){
        float f=pow(1.-max(dot(vN,vView),0.),2.);
        vec3 core=vec3(1.,.93,.72), gold=vec3(.98,.70,.38), coral=vec3(.93,.42,.30);
        float h=vN.y*.5+.5;
        vec3 col=mix(coral,gold,smoothstep(.0,.75,h));
        col=mix(col,core,(1.-f)*.55*(.8+.2*sin(uTime*1.3+vD*8.)));
        col+=vec3(1.,.8,.5)*pow(f,2.5)*.9;
        gl_FragColor=vec4(col,1.);
      }`,
    transparent: true
  });
  const orb = new THREE.Mesh(new THREE.IcosahedronGeometry(.95, isMobile ? 48 : 96), orbMat);
  group.add(orb);

  // Orbit rings (3D structures)
  const rings = [];
  const ringCfg = [[2.35, 0.006, 0xf2b56b, 1.1, 0.35], [2.8, 0.004, 0x4fc2b8, -0.7, -0.6], [3.25, 0.003, 0xee7d5b, 0.5, 1.0]];
  ringCfg.forEach(([r, t, c, speed, tilt]) => {
    const m = new THREE.Mesh(new THREE.TorusGeometry(r, t, 8, 220), new THREE.MeshBasicMaterial({ color: c, transparent: true, opacity: .7 }));
    m.rotation.x = Math.PI / 2 + tilt; m.userData.speed = speed;
    // a bead travelling on each ring
    const bead = new THREE.Mesh(new THREE.SphereGeometry(0.05, 16, 16), new THREE.MeshBasicMaterial({ color: c }));
    bead.position.x = r; m.add(bead);
    group.add(m); rings.push(m);
  });

  // 3D lotus that opens with the breath
  const lotus = new THREE.Group();
  const petalGeo = new THREE.SphereGeometry(1, 32, 20);
  petalGeo.translate(0, 1, 0);
  const petalMat = new THREE.ShaderMaterial({
    uniforms: { uTime: { value: 0 } },
    vertexShader: `varying vec2 vUv; varying vec3 vN; varying vec3 vV;
      void main(){ vUv=uv; vec4 mv=modelViewMatrix*vec4(position,1.); vN=normalize(normalMatrix*normal); vV=normalize(-mv.xyz); gl_Position=projectionMatrix*mv; }`,
    fragmentShader: `uniform float uTime; varying vec2 vUv; varying vec3 vN; varying vec3 vV;
      void main(){ float f=pow(1.-abs(dot(vN,vV)),1.6);
        vec3 base=vec3(.93,.42,.40), mid=vec3(.98,.66,.55), tip=vec3(1.,.86,.62);
        float h=vUv.y; vec3 c=mix(base,mid,smoothstep(.0,.5,h)); c=mix(c,tip,smoothstep(.5,1.,h));
        c*= .55+.45*f; c+=tip*pow(f,3.)*.6;
        gl_FragColor=vec4(c,.62+f*.38); }`,
    transparent: true, side: THREE.DoubleSide, depthWrite: false
  });
  const petals = [];
  [[9, .42, 1.15, 1.05, 0], [9, .34, .95, .55, Math.PI / 9], [6, .26, .7, .2, 0]].forEach(([n, w, len, tilt, off], layer) => {
    for (let i = 0; i < n; i++) {
      const pivot = new THREE.Group();
      pivot.rotation.y = off + i * Math.PI * 2 / n;
      const m = new THREE.Mesh(petalGeo, petalMat);
      m.scale.set(w, len, w * .28);
      m.position.z = .12 + layer * .02;
      pivot.add(m);
      m.userData.baseTilt = tilt; m.userData.layer = layer;
      lotus.add(pivot); petals.push(m);
    }
  });
  const lotusCore = new THREE.Mesh(new THREE.SphereGeometry(.28, 24, 24), new THREE.MeshBasicMaterial({ color: 0xffd59a }));
  lotusCore.position.y = .2; lotus.add(lotusCore);
  lotus.position.y = -2.25; lotus.scale.setScalar(1.05);
  group.add(lotus);

  // Wire geodesic cage
  const cage = new THREE.LineSegments(
    new THREE.WireframeGeometry(new THREE.IcosahedronGeometry(3.9, 1)),
    new THREE.LineBasicMaterial({ color: 0xf3ede2, transparent: true, opacity: .06 }));
  group.add(cage);

  // Particles
  const count = isMobile ? 600 : 1400;
  const pos = new Float32Array(count * 3), seeds = new Float32Array(count);
  for (let i = 0; i < count; i++) {
    const r = 3 + Math.random() * 7, th = Math.random() * Math.PI * 2, ph = Math.acos(2 * Math.random() - 1);
    pos.set([r * Math.sin(ph) * Math.cos(th), r * Math.sin(ph) * Math.sin(th) * .6, r * Math.cos(ph)], i * 3);
    seeds[i] = Math.random();
  }
  const pGeo = new THREE.BufferGeometry();
  pGeo.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  pGeo.setAttribute('aSeed', new THREE.BufferAttribute(seeds, 1));
  const pMat = new THREE.ShaderMaterial({
    uniforms: { uTime: { value: 0 }, uPR: { value: renderer.getPixelRatio() } },
    vertexShader: `attribute float aSeed; uniform float uTime; uniform float uPR; varying float vA;
      void main(){ vec3 p=position; p.y+=sin(uTime*.4+aSeed*20.)*.25; p.x+=cos(uTime*.3+aSeed*12.)*.2;
        vec4 mv=modelViewMatrix*vec4(p,1.); gl_Position=projectionMatrix*mv;
        gl_PointSize=(1.5+aSeed*3.)*uPR*(8./-mv.z); vA=.25+.75*(.5+.5*sin(uTime*1.5+aSeed*40.)); }`,
    fragmentShader: `varying float vA; void main(){ float d=length(gl_PointCoord-.5); if(d>.5) discard;
      gl_FragColor=vec4(vec3(1.,.82,.6),(1.-d*2.)*vA*.8); }`,
    transparent: true, depthWrite: false, blending: THREE.AdditiveBlending
  });
  const points = new THREE.Points(pGeo, pMat);
  scene.add(points);

  function layout() {
    const w = canvas.clientWidth, h = canvas.clientHeight;
    renderer.setSize(w, h, false);
    camera.aspect = w / h; camera.updateProjectionMatrix();
    const s = w < 820 ? .38 : w < 1200 ? .85 : 1;
    group.scale.setScalar(s);
    group.position.set(w < 820 ? 0.9 : 2.4, w < 820 ? 2.15 : 0.4, 0);
  }
  layout();
  addEventListener('resize', layout);

  let visible = true;
  new IntersectionObserver(([e]) => { visible = e.isIntersecting; }).observe(canvas);

  const clock = new THREE.Clock();
  let smx = 0, smy = 0;
  function frame() {
    requestAnimationFrame(frame);
    if (!visible) return;
    const t = reduce ? 0 : clock.getElapsedTime();
    smx += (glState.mx - smx) * .05; smy += (glState.my - smy) * .05;
    // 4-second inhale / exhale cycle
    const breath = .5 + .5 * Math.sin(t * Math.PI / 4);
    orbMat.uniforms.uTime.value = t;
    orbMat.uniforms.uBreath.value = breath;
    orbMat.uniforms.uMouse.value.set(smx, smy);
    pMat.uniforms.uTime.value = t;
    orb.rotation.y = t * .12;
    rings.forEach((r, i) => { r.rotation.z = t * .3 * r.userData.speed; r.rotation.y = smx * .3 * (i + 1) * .3; });
    cage.rotation.y = -t * .04; cage.rotation.x = t * .02;
    petals.forEach(p => { p.rotation.x = p.userData.baseTilt + breath * (.35 - p.userData.layer * .1); });
    lotus.rotation.y = t * .15;
    lotus.position.y = -2.25 + Math.sin(t * Math.PI / 4) * .06;
    orb.position.y = .55 + Math.sin(t * Math.PI / 4) * .12;
    lotusCore.scale.setScalar(.9 + breath * .3);
    group.rotation.x = smy * .25; group.rotation.y = smx * .35;
    const p = glState.progress;
    group.position.z = -p * 4;
    camera.position.y = -p * 1.5;
    points.rotation.y = t * .015 + smx * .1;
    renderer.render(scene, camera);
  }
  frame();
}
initGL();

addEventListener('pointermove', e => {
  glState.mx = (e.clientX / innerWidth) * 2 - 1;
  glState.my = (e.clientY / innerHeight) * 2 - 1;
});

/* ---------- Cursor ---------- */
if (finePointer && !reduce) {
  const cur = document.querySelector('.cursor');
  const dot = cur.querySelector('.cursor-dot'), ring = cur.querySelector('.cursor-ring');
  const dx = gsap.quickTo(dot, 'x', { duration: .1 }), dy = gsap.quickTo(dot, 'y', { duration: .1 });
  const rx = gsap.quickTo(ring, 'x', { duration: .5, ease: 'power3' }), ry = gsap.quickTo(ring, 'y', { duration: .5, ease: 'power3' });
  addEventListener('pointermove', e => { dx(e.clientX); dy(e.clientY); rx(e.clientX); ry(e.clientY); });
  document.querySelectorAll('a, button').forEach(el => {
    el.addEventListener('mouseenter', () => cur.classList.add('hover'));
    el.addEventListener('mouseleave', () => cur.classList.remove('hover'));
  });
  document.querySelectorAll('.g, .offer-img, .tilt-media').forEach(el => {
    el.addEventListener('mouseenter', () => cur.classList.add('view'));
    el.addEventListener('mouseleave', () => cur.classList.remove('view'));
  });

  /* Magnetic buttons */
  document.querySelectorAll('[data-magnetic]').forEach(el => {
    const xTo = gsap.quickTo(el, 'x', { duration: .6, ease: 'elastic.out(1,.4)' });
    const yTo = gsap.quickTo(el, 'y', { duration: .6, ease: 'elastic.out(1,.4)' });
    el.addEventListener('mousemove', e => {
      const r = el.getBoundingClientRect();
      xTo((e.clientX - r.left - r.width / 2) * .3); yTo((e.clientY - r.top - r.height / 2) * .4);
    });
    el.addEventListener('mouseleave', () => { xTo(0); yTo(0); });
  });

  /* 3D tilt cards */
  document.querySelectorAll('[data-tilt]').forEach(card => {
    const rX = gsap.quickTo(card, 'rotationX', { duration: .8, ease: 'power3' });
    const rY = gsap.quickTo(card, 'rotationY', { duration: .8, ease: 'power3' });
    card.addEventListener('mousemove', e => {
      const r = card.getBoundingClientRect();
      const px = (e.clientX - r.left) / r.width, py = (e.clientY - r.top) / r.height;
      rY((px - .5) * 16); rX((.5 - py) * 14);
      card.style.setProperty('--gx', px * 100 + '%'); card.style.setProperty('--gy', py * 100 + '%');
    });
    card.addEventListener('mouseleave', () => { rX(0); rY(0); });
  });
}

/* ---------- 3D review ring ---------- */
(function ringCarousel() {
  const ring = document.getElementById('ring');
  const cards = [...ring.children];
  const n = cards.length;
  const cardW = ring.offsetWidth || 300;
  const radius = Math.round((cardW / 2) / Math.tan(Math.PI / n)) + 60;
  cards.forEach((c, i) => { c.style.transform = `rotateY(${i * 360 / n}deg) translateZ(${radius}px)`; });
  let angle = 0, vel = reduce ? 0 : -0.08, dragging = false, lastX = 0, inView = false;
  const stage = ring.parentElement;
  stage.addEventListener('pointerdown', e => { dragging = true; lastX = e.clientX; stage.setPointerCapture(e.pointerId); });
  stage.addEventListener('pointermove', e => { if (!dragging) return; const d = e.clientX - lastX; lastX = e.clientX; angle += d * .25; vel = d * .25; });
  const end = () => { dragging = false; };
  stage.addEventListener('pointerup', end); stage.addEventListener('pointercancel', end);
  new IntersectionObserver(([e]) => { inView = e.isIntersecting; }).observe(stage);
  gsap.ticker.add(() => {
    if (!inView) return;
    if (!dragging) { vel += ((reduce ? 0 : -0.08) - vel) * .03; angle += vel; }
    ring.style.transform = `translateZ(-${radius}px) rotateX(-6deg) rotateY(${angle}deg)`;
    cards.forEach((c, i) => {
      const a = ((i * 360 / n + angle) % 360 + 360) % 360;
      const facing = Math.cos(a * Math.PI / 180);
      c.style.opacity = (.25 + .75 * Math.max(0, facing)).toFixed(3);
    });
  });
})();

/* ---------- Yoga figures ---------- */
const FLOW = ['mountain', 'salute', 'fold', 'plank', 'dog', 'warrior', 'triangle', 'tree', 'dancer', 'lotus'];
const liveFigures = new Set();
gsap.ticker.add(() => liveFigures.forEach(f => f.render()));

// marquee pose icons
const mqNames = ['tree', 'warrior', 'lotus', 'dancer', 'triangle', 'salute'];
document.querySelectorAll('.mq-pose').forEach((b, i) => { b.innerHTML = poseIcon(mqNames[i % mqNames.length]); });

// floating background poses
document.querySelectorAll('.float-poses').forEach(box => {
  box.dataset.poses.split(',').forEach((n, i) => {
    box.insertAdjacentHTML('beforeend', poseIcon(n));
    const el = box.lastElementChild;
    el.style.left = [6, 72, 40][i] + '%'; el.style.top = [8, 30, 68][i] + '%';
    if (!reduce) gsap.to(el, { y: -40 - i * 25, rotation: i % 2 ? 6 : -6, duration: 6 + i * 2, ease: 'sine.inOut', yoyo: true, repeat: -1 });
  });
});

// contact: meditating figure that breathes
const contactFig = createFigure(document.getElementById('contactFig'), { stroke: 8, ghosts: 0 });
contactFig.set('lotus');

// flow section setup
const flowFig = createFigure(document.getElementById('flowFig'), { stroke: 6.5, ghosts: 3 });
flowFig.set('mountain');
liveFigures.add(flowFig);
const flowList = document.getElementById('flowList');
flowList.innerHTML = FLOW.map(n => `<li>${POSES[n].name}</li>`).join('');
document.getElementById('flowTotal').textContent = String(FLOW.length).padStart(2, '0');
const ring = document.getElementById('flowRing');
const ringR = Math.min(innerWidth * .2, 270);
FLOW.forEach((n, i) => {
  const sp = document.createElement('span');
  sp.textContent = POSES[n].sk;
  sp.style.transform = `rotate(${i * 360 / FLOW.length}deg) translateY(-${ringR}px)`;
  ring.appendChild(sp);
});
let flowIdx = -1;
function setFlowText(i) {
  if (i === flowIdx) return; flowIdx = i;
  const p = POSES[FLOW[i]];
  const els = ['flowName', 'flowSk', 'flowNote'].map(id => document.getElementById(id));
  gsap.to(els, { y: -14, opacity: 0, duration: .2, stagger: .04, onComplete: () => {
    els[0].textContent = p.name; els[1].textContent = p.sk; els[2].textContent = p.note;
    gsap.fromTo(els, { y: 18, opacity: 0 }, { y: 0, opacity: 1, duration: .5, stagger: .06, ease: 'expo.out' });
  } });
  document.getElementById('flowNum').textContent = String(i + 1).padStart(2, '0');
  [...flowList.children].forEach((li, k) => li.classList.toggle('on', k === i));
}
setFlowText(0);

/* ---------- Count-up helper ---------- */
function countUp(el) {
  const target = +el.dataset.count, obj = { v: 0 };
  gsap.to(obj, { v: target, duration: 2, ease: 'power2.out', onUpdate: () => { el.textContent = Math.round(obj.v); } });
}

/* ---------- Scroll animations ---------- */
function setupScroll() {
  if (reduce) {
    document.querySelectorAll('[data-count]').forEach(el => el.textContent = el.dataset.count);
    return;
  }

  // flow: scroll scrubs the yogi through a sun salutation
  const ftl = gsap.timeline({ defaults: { ease: 'power2.inOut', duration: 1 },
    scrollTrigger: { trigger: '.flow', start: 'top top', end: 'bottom bottom', scrub: .8,
      onUpdate: st => { setFlowText(Math.min(FLOW.length - 1, Math.round(st.progress * (FLOW.length - 1)))); gsap.set('#flowBar', { scaleX: st.progress }); } } });
  FLOW.slice(1).forEach(n => ftl.to(flowFig.flat, { ...flowFig.target(n), onUpdate: flowFig.sync }).to({}, { duration: .35 }));
  gsap.from('.flow-stage', { scale: .7, opacity: 0, ease: 'none', scrollTrigger: { trigger: '.flow', start: 'top 90%', end: 'top top', scrub: true } });
  gsap.fromTo('.flow-ring', { rotateX: 62 }, { rotateX: 74, ease: 'none', scrollTrigger: { trigger: '.flow', start: 'top top', end: 'bottom bottom', scrub: true } });

  // contact figure breathes
  gsap.to('#contactFig', { scale: 1.06, transformOrigin: '50% 90%', duration: 2, ease: 'sine.inOut', yoyo: true, repeat: -1 });

  // progress bar
  gsap.to('.progress span', { scaleX: 1, ease: 'none', scrollTrigger: { start: 0, end: 'max', scrub: .3 } });

  // nav hide on scroll down
  const nav = document.querySelector('.nav');
  ScrollTrigger.create({ start: 'top -120', onUpdate: s => nav.classList.toggle('hide', s.direction === 1 && s.scroll() > 400) });

  // hero parallax + gl progress
  gsap.to('.hero-bg img', { yPercent: 18, scale: 1.25, ease: 'none', scrollTrigger: { trigger: '.hero', start: 'top top', end: 'bottom top', scrub: true } });
  gsap.to('.hero-inner', { yPercent: -30, opacity: 0, ease: 'none', scrollTrigger: { trigger: '.hero', start: '20% top', end: 'bottom top', scrub: true } });
  ScrollTrigger.create({ trigger: '.hero', start: 'top top', end: 'bottom top', onUpdate: s => { glState.progress = s.progress; } });

  // titles: word rise
  document.querySelectorAll('section:not(.hero) .split').forEach(el => {
    gsap.from(el.querySelectorAll('.w > span'), {
      yPercent: 110, rotate: 4, duration: 1.2, ease: 'expo.out', stagger: .06,
      scrollTrigger: { trigger: el, start: 'top 88%' }
    });
  });

  // big text word illumination
  const words = document.querySelectorAll('.big-text .w');
  gsap.to(words, { opacity: 1, stagger: .1, ease: 'none', scrollTrigger: { trigger: '.big-text', start: 'top 80%', end: 'bottom 45%', scrub: .5 } });

  // stats count
  document.querySelectorAll('[data-count]').forEach(el => ScrollTrigger.create({ trigger: el, start: 'top 90%', once: true, onEnter: () => countUp(el) }));

  // generic fade-ups
  gsap.utils.toArray('.lede, .stat, .chips, .retreat-list li, .contact-pill, blockquote').forEach(el => {
    gsap.from(el, { y: 40, opacity: 0, duration: 1.1, ease: 'expo.out', scrollTrigger: { trigger: el, start: 'top 92%' } });
  });

  // tilt cards entrance: 3D flip up
  gsap.from('.tilt-card', {
    rotationX: -35, y: 120, opacity: 0, transformOrigin: '50% 100%', duration: 1.4, ease: 'expo.out', stagger: .15,
    scrollTrigger: { trigger: '.tilt-grid', start: 'top 85%' }
  });

  // horizontal offers (desktop)
  const mm = gsap.matchMedia();
  mm.add('(min-width: 821px)', () => {
    const track = document.querySelector('.offers-track');
    const dist = () => track.scrollWidth - innerWidth + document.querySelector('.offers-head').offsetWidth * .2;
    const tween = gsap.to(track, {
      x: () => -dist(), ease: 'none',
      scrollTrigger: { trigger: '.offers', start: 'top top', end: () => '+=' + dist(), pin: '.offers-pin', scrub: 1, invalidateOnRefresh: true }
    });
    gsap.utils.toArray('.offer').forEach(o => {
      gsap.fromTo(o, { rotationY: -18, z: -120 }, {
        rotationY: 0, z: 0, ease: 'none',
        scrollTrigger: { trigger: o, containerAnimation: tween, start: 'left 100%', end: 'left 55%', scrub: true }
      });
    });
    gsap.set('.offers-track', { perspective: 1200 });
  });
  mm.add('(max-width: 820px)', () => {
    gsap.utils.toArray('.offer').forEach(o => gsap.from(o, { y: 60, opacity: 0, duration: 1, ease: 'expo.out', scrollTrigger: { trigger: o, start: 'top 90%' } }));
  });

  // mission
  gsap.fromTo('.clip-reveal', { clipPath: 'inset(100% 0% 0% 0% round 22px)' }, { clipPath: 'inset(0% 0% 0% 0% round 22px)', duration: 1.6, ease: 'expo.inOut', scrollTrigger: { trigger: '.mission-photo', start: 'top 80%' } });
  gsap.to('.mission-photo img', { yPercent: -15, ease: 'none', scrollTrigger: { trigger: '.mission', start: 'top bottom', end: 'bottom top', scrub: true } });
  gsap.to('.mission-bg img', { yPercent: 12, ease: 'none', scrollTrigger: { trigger: '.mission', start: 'top bottom', end: 'bottom top', scrub: true } });

  // retreat: frame expands, image settles
  mm.add('(min-width: 821px)', () => {
    const tl = gsap.timeline({ scrollTrigger: { trigger: '.retreat', start: 'top top', end: 'bottom bottom', scrub: 1 } });
    tl.to('.retreat-frame', { clipPath: 'inset(0% 0% 0% 0% round 0px)', ease: 'none' }, 0)
      .to('.retreat-frame img', { scale: 1, ease: 'none' }, 0)
      .from('.retreat-copy', { x: -60, opacity: 0, ease: 'none', duration: .25 }, 0);
  });

  // gallery parallax
  gsap.utils.toArray('.g').forEach(g => {
    const s = parseFloat(g.dataset.speed) || 0;
    gsap.fromTo(g, { y: () => -s * 300 }, { y: () => s * 300, ease: 'none', scrollTrigger: { trigger: '.gallery-grid', start: 'top bottom', end: 'bottom top', scrub: true, invalidateOnRefresh: true } });
    gsap.from(g.querySelector('img'), { scale: 1.4, duration: 1.8, ease: 'expo.out', scrollTrigger: { trigger: g, start: 'top 95%' } });
  });

  // contact bg drift
  gsap.fromTo('.contact-bg img', { scale: 1.3 }, { scale: 1, ease: 'none', scrollTrigger: { trigger: '.contact', start: 'top bottom', end: 'bottom bottom', scrub: true } });
}

/* ---------- Preloader → intro ---------- */
function intro() {
  const heroWords = document.querySelectorAll('.hero-title .w > span');
  const tl = gsap.timeline();
  if (!reduce) {
    gsap.set(heroWords, { yPercent: 120, rotate: 6 });
    gsap.set('.reveal-up', { y: 30, opacity: 0 });
    gsap.set('.nav', { y: -100, opacity: 0 });
    gsap.set('#gl', { opacity: 0, scale: .6 });
  }
  tl.to('.loader', { clipPath: 'inset(0 0 100% 0)', duration: reduce ? 0 : 1.1, ease: 'expo.inOut', onComplete: () => document.querySelector('.loader').remove() })
    .add(() => { document.body.classList.remove('is-loading'); lenis && lenis.start(); setupScroll(); ScrollTrigger.refresh(); }, reduce ? 0 : '-=.3');
  if (!reduce) {
    tl.to('#gl', { opacity: 1, scale: 1, duration: 2, ease: 'expo.out' }, '-=.6')
      .to(heroWords, { yPercent: 0, rotate: 0, duration: 1.4, ease: 'expo.out', stagger: .12 }, '<')
      .to('.reveal-up', { y: 0, opacity: 1, duration: 1.2, ease: 'expo.out', stagger: .1 }, '-=1')
      .to('.nav', { y: 0, opacity: 1, duration: 1.2, ease: 'expo.out' }, '<');
  }
}

(function loader() {
  const countEl = document.getElementById('count');
  const ringEl = document.querySelector('.lr-fill');
  const nameEl = document.getElementById('lpName'), skEl = document.getElementById('lpSk');
  const fig = createFigure(document.getElementById('loaderFig'), { stroke: 7, ghosts: 3 });
  fig.set('mountain');
  liveFigures.add(fig);
  const seq = ['salute', 'tree', 'warrior', 'triangle', 'dancer', 'lotus'];
  const C = 880;
  const imgs = [...document.images].filter(i => i.loading !== 'lazy');
  let loaded = 0; const total = Math.max(imgs.length, 1);
  const shown = { v: 0 };
  let loadPct = 0, seqPct = 0;
  const update = () => {
    const target = Math.min(loadPct, seqPct);
    gsap.to(shown, { v: target, duration: .5, overwrite: true, onUpdate: () => {
      countEl.textContent = Math.round(shown.v);
      ringEl.style.strokeDashoffset = C - (C * shown.v / 100);
    } });
  };
  const bump = () => { loaded++; loadPct = loaded / total * 100; update(); };
  imgs.forEach(i => i.complete ? bump() : (i.addEventListener('load', bump, { once: true }), i.addEventListener('error', bump, { once: true })));
  const ready = Promise.all([document.fonts ? document.fonts.ready : null, new Promise(r => { if (document.readyState === 'complete') r(); else addEventListener('load', r, { once: true }); })]);
  const cap = new Promise(r => setTimeout(r, 7000));
  Promise.race([ready, cap]).then(() => { loadPct = 100; update(); });

  const flow = new Promise(res => {
    if (reduce) { seqPct = 100; return res(); }
    const tl = gsap.timeline({ delay: .5, onComplete: res });
    seq.forEach((n, k) => {
      tl.to(fig.flat, { ...fig.target(n), duration: .62, ease: 'power3.inOut', onUpdate: fig.sync,
        onStart: () => {
          gsap.to([nameEl, skEl], { opacity: 0, y: -8, duration: .15, onComplete: () => {
            nameEl.textContent = POSES[n].name; skEl.textContent = POSES[n].sk;
            gsap.to([nameEl, skEl], { opacity: 1, y: 0, duration: .35, ease: 'expo.out' });
          } });
        },
        onComplete: () => { seqPct = (k + 1) / seq.length * 100; update(); } })
        .to({}, { duration: .2 });
    });
  });
  Promise.all([flow, Promise.race([ready, cap])]).then(() => {
    loadPct = seqPct = 100; update();
    gsap.delayedCall(.5, () => { liveFigures.delete(fig); intro(); });
  });
})();
