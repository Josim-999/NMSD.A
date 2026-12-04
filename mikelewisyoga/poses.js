// Line-art yogi: a simple skeleton whose joints tween between pose keyframes.
// viewBox 0 0 200 240, ground at y = 220.
const J = ['head', 'neck', 'hip', 'lElbow', 'lHand', 'rElbow', 'rHand', 'lKnee', 'lFoot', 'rKnee', 'rFoot'];

const P = (o) => o;
export const POSES = {
  mountain: P({ name: 'Mountain', sk: 'Tadasana', note: 'Root down, rise tall.',
    head: [100, 40], neck: [100, 64], hip: [100, 130], lElbow: [88, 98], lHand: [85, 130], rElbow: [112, 98], rHand: [115, 130], lKnee: [95, 176], lFoot: [93, 220], rKnee: [105, 176], rFoot: [107, 220] }),
  salute: P({ name: 'Upward Salute', sk: 'Urdhva Hastasana', note: 'Inhale. Reach for the sky.',
    head: [100, 42], neck: [100, 66], hip: [100, 132], lElbow: [84, 40], lHand: [94, 8], rElbow: [116, 40], rHand: [106, 8], lKnee: [95, 177], lFoot: [93, 220], rKnee: [105, 177], rFoot: [107, 220] }),
  fold: P({ name: 'Forward Fold', sk: 'Uttanasana', note: 'Exhale. Let it all go.',
    head: [128, 178], neck: [122, 154], hip: [96, 110], lElbow: [120, 190], lHand: [116, 220], rElbow: [127, 190], rHand: [123, 220], lKnee: [96, 166], lFoot: [94, 220], rKnee: [100, 166], rFoot: [100, 220] }),
  plank: P({ name: 'Plank', sk: 'Phalakasana', note: 'Strong and steady.',
    head: [40, 150], neck: [58, 160], hip: [118, 176], lElbow: [56, 190], lHand: [56, 220], rElbow: [62, 190], rHand: [62, 220], lKnee: [148, 194], lFoot: [178, 214], rKnee: [150, 196], rFoot: [180, 216] }),
  dog: P({ name: 'Downward Dog', sk: 'Adho Mukha Svanasana', note: 'Lengthen every line.',
    head: [56, 176], neck: [68, 158], hip: [104, 86], lElbow: [50, 188], lHand: [36, 220], rElbow: [56, 188], rHand: [42, 220], lKnee: [128, 152], lFoot: [152, 220], rKnee: [132, 152], rFoot: [158, 220] }),
  warrior: P({ name: 'Warrior II', sk: 'Virabhadrasana II', note: 'Fierce focus, soft breath.',
    head: [100, 50], neck: [100, 74], hip: [100, 142], lElbow: [62, 76], lHand: [24, 76], rElbow: [138, 76], rHand: [176, 76], lKnee: [56, 162], lFoot: [54, 220], rKnee: [140, 182], rFoot: [176, 220] }),
  triangle: P({ name: 'Triangle', sk: 'Trikonasana', note: 'Open the heart sideways.',
    head: [46, 100], neck: [64, 108], hip: [100, 142], lElbow: [58, 146], lHand: [54, 184], rElbow: [70, 72], rHand: [76, 34], lKnee: [72, 182], lFoot: [46, 220], rKnee: [130, 182], rFoot: [158, 220] }),
  tree: P({ name: 'Tree', sk: 'Vrksasana', note: 'Balance is a practice.',
    head: [100, 42], neck: [100, 66], hip: [100, 132], lElbow: [82, 34], lHand: [100, 6], rElbow: [118, 34], rHand: [100, 6], lKnee: [98, 177], lFoot: [98, 220], rKnee: [142, 152], rFoot: [104, 170] }),
  dancer: P({ name: 'Dancer', sk: 'Natarajasana', note: 'Grace meets strength.',
    head: [76, 58], neck: [86, 80], hip: [110, 136], lElbow: [58, 62], lHand: [36, 40], rElbow: [150, 96], rHand: [176, 74], lKnee: [108, 178], lFoot: [106, 220], rKnee: [150, 140], rFoot: [178, 92] }),
  lotus: P({ name: 'Lotus', sk: 'Padmasana', note: 'Stillness. Breathe.',
    head: [100, 100], neck: [100, 124], hip: [100, 190], lElbow: [72, 166], lHand: [58, 198], rElbow: [128, 166], rHand: [142, 198], lKnee: [54, 206], lFoot: [116, 200], rKnee: [146, 206], rFoot: [84, 200] }),
};

const SVGNS = 'http://www.w3.org/2000/svg';
let uid = 0;

function pathFor(p) {
  const f = (k) => p[k][0].toFixed(1) + ' ' + p[k][1].toFixed(1);
  return {
    body: `M${f('neck')} L${f('hip')}`,
    arms: `M${f('lHand')} L${f('lElbow')} L${f('neck')} L${f('rElbow')} L${f('rHand')}`,
    legs: `M${f('lFoot')} L${f('lKnee')} L${f('hip')} L${f('rKnee')} L${f('rFoot')}`,
  };
}

/** Create an animated figure inside an <svg>. Returns { state, render, to(name, dur) } */
export function createFigure(svg, { stroke = 7, ghosts = 2, ground = true } = {}) {
  const id = 'fg' + (uid++);
  svg.setAttribute('viewBox', '0 0 200 240');
  svg.innerHTML = `
    <defs>
      <linearGradient id="${id}g" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="0" y2="240">
        <stop offset="0" stop-color="#ffd59a"/><stop offset=".55" stop-color="#f2b56b"/><stop offset="1" stop-color="#ee7d5b"/>
      </linearGradient>
      <filter id="${id}b" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="6"/></filter>
      <radialGradient id="${id}s"><stop offset="0" stop-color="#f2b56b" stop-opacity=".35"/><stop offset="1" stop-color="#f2b56b" stop-opacity="0"/></radialGradient>
    </defs>
    ${ground ? `<ellipse class="fig-shadow" cx="100" cy="222" rx="70" ry="7" fill="url(#${id}s)"/>` : ''}
    <g class="fig-ghosts"></g>
    <g class="fig-glow" filter="url(#${id}b)" opacity=".75"></g>
    <g class="fig-main"></g>`;
  const mk = (parent, op, w) => {
    const g = document.createElementNS(SVGNS, 'g');
    g.setAttribute('fill', 'none'); g.setAttribute('stroke', `url(#${id}g)`);
    g.setAttribute('stroke-width', w); g.setAttribute('stroke-linecap', 'round'); g.setAttribute('stroke-linejoin', 'round');
    g.setAttribute('opacity', op);
    const paths = ['body', 'arms', 'legs'].map(() => { const p = document.createElementNS(SVGNS, 'path'); g.appendChild(p); return p; });
    const head = document.createElementNS(SVGNS, 'circle'); head.setAttribute('r', 12.5);
    head.setAttribute('fill', `url(#${id}g)`); head.setAttribute('stroke', 'none'); g.appendChild(head);
    parent.appendChild(g);
    return { paths, head };
  };
  const layers = [mk(svg.querySelector('.fig-main'), 1, stroke), mk(svg.querySelector('.fig-glow'), 1, stroke + 2)];
  const ghostLayers = [];
  for (let i = 0; i < ghosts; i++) ghostLayers.push(mk(svg.querySelector('.fig-ghosts'), (0.22 / (i + 1)).toFixed(2), stroke - 1));

  const state = {}; J.forEach(k => state[k] = [...POSES.mountain[k]]);
  const trail = ghostLayers.map(() => { const s = {}; J.forEach(k => s[k] = [...state[k]]); return s; });

  const draw = (L, p) => { const d = pathFor(p); L.paths[0].setAttribute('d', d.body); L.paths[1].setAttribute('d', d.arms); L.paths[2].setAttribute('d', d.legs); L.head.setAttribute('cx', p.head[0]); L.head.setAttribute('cy', p.head[1]); };
  function render() {
    layers.forEach(L => draw(L, state));
    trail.forEach((t, i) => {
      const src = i === 0 ? state : trail[i - 1];
      J.forEach(k => { t[k][0] += (src[k][0] - t[k][0]) * .18; t[k][1] += (src[k][1] - t[k][1]) * .18; });
      draw(ghostLayers[i], t);
    });
  }
  render();

  // A flat object of numbers so GSAP can tween between any two poses.
  const flat = {}; J.forEach(k => { flat[k + 'x'] = state[k][0]; flat[k + 'y'] = state[k][1]; });
  const sync = () => { J.forEach(k => { state[k][0] = flat[k + 'x']; state[k][1] = flat[k + 'y']; }); };
  const target = (name) => { const t = {}; J.forEach(k => { t[k + 'x'] = POSES[name][k][0]; t[k + 'y'] = POSES[name][k][1]; }); return t; };

  return {
    state, render, flat, sync, target,
    set(name) { Object.assign(flat, target(name)); sync(); render(); },
  };
}

/** Static mini pose icon (for marquee / decorations). */
export function poseIcon(name, cls = 'pose-icon') {
  const p = POSES[name], d = pathFor(p);
  return `<svg class="${cls}" viewBox="0 0 200 240" aria-hidden="true"><g fill="none" stroke="currentColor" stroke-width="9" stroke-linecap="round" stroke-linejoin="round"><path d="${d.body}"/><path d="${d.arms}"/><path d="${d.legs}"/></g><circle cx="${p.head[0]}" cy="${p.head[1]}" r="14" fill="currentColor"/></svg>`;
}
