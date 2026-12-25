import { program, FULL, calm, whileVisible, drag } from "./gl.js";
import { frame, data, count, tex } from "./esp.js";

export const MODES = ["Кристаллы", "Призраки", "Scan", "Круг", "Свечение", "Карты", "Атом", "Сердца", "Квадрат", "Аура", "Молнии", "Кристаллы 2.0", "Птицы", "Рамка", "Кресты"];
const VC = `#version 300 es
layout(location=0) in vec3 p;layout(location=1) in vec4 c;uniform mat4 M;out vec4 k;void main(){k=c.bgra;gl_Position=M*vec4(p,1);}`;
const FC = `#version 300 es
precision highp float;in vec4 k;out vec4 o;void main(){o=k;}`;
const VT = `#version 300 es
layout(location=0) in vec3 p;layout(location=1) in vec4 c;layout(location=2) in vec2 t;uniform mat4 M;out vec4 k;out vec2 u;void main(){k=c.bgra;u=t;gl_Position=M*vec4(p,1);}`;
const FT = `#version 300 es
precision highp float;in vec4 k;in vec2 u;uniform sampler2D T;out vec4 o;void main(){o=texture(T,u)*k;o.rgb*=k.a;}`;
const VB = `#version 300 es
layout(location=0) in vec3 p;layout(location=1) in vec2 t;layout(location=2) in vec3 n;uniform mat4 M;out vec2 u;out float s;void main(){u=t;s=min(1.,.46+.42*max(0.,dot(n,normalize(vec3(.45,.75,.6))))+.3*max(0.,dot(n,normalize(vec3(-.6,.5,.5)))));gl_Position=M*vec4(p,1);}`;
const FB = `#version 300 es
precision highp float;in vec2 u;in float s;uniform sampler2D T;uniform float W;out vec4 o;void main(){vec4 c=texture(T,u);if(c.a<.5)discard;o=W>.5?vec4(1):vec4(c.rgb*s,1);}`;
const BLUR = `#version 300 es
precision highp float;uniform sampler2D Sampler0;uniform vec2 D;uniform float S;in vec2 texCoord0;out vec4 o;void main(){float a=0.,b=0.;float st=max(1.,S*3./16.);for(int i=-16;i<=16;i++){float x=float(i)*st,w=exp(-x*x/(2.*S*S));a+=texture(Sampler0,texCoord0+D*x).r*w;b+=w;}o=vec4(a/b);}`;

/** Собственный скин для просмотра: чёрное худи с белым шестиугольником, серые волосы. */
function skin() {
  const c = document.createElement("canvas");
  c.width = c.height = 64;
  const g = c.getContext("2d");
  let seed = 7;
  const rnd = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);
  const fill = (x, y, w, h, col, n = 0.1) => {
    for (let i = 0; i < w; i++) for (let j = 0; j < h; j++) {
      const k = 1 + (rnd() - 0.5) * n * 2 - (j / h) * n * 0.7;
      g.fillStyle = `rgb(${col.map((v) => Math.min(255, v * k) | 0)})`;
      g.fillRect(x + i, y + j, 1, 1);
    }
  };
  const box = (u, v, w, h, d, col, n) => { fill(u + d, v, w * 2, d, col, n); fill(u, v + d, (w + d) * 2, h, col, n); };
  const px = (x, y, w, h, s) => { g.fillStyle = s; g.fillRect(x, y, w, h); };
  const SKIN = [226, 178, 148], HOOD = [44, 45, 52], HAIR = [198, 202, 212], JEANS = [62, 68, 88], WHITE = "#f1f2f5";
  box(0, 0, 8, 8, 8, SKIN, 0.05);
  box(16, 16, 8, 12, 4, HOOD);
  for (const [u, v] of [[40, 16], [32, 48]]) {
    box(u, v, 4, 12, 4, HOOD);
    for (let i = 0; i < 16; i++) { px(u + i, v + 4 + 3, 1, 1, WHITE); px(u + i, v + 4 + 5, 1, 1, "#8d909b"); }
    fill(u, v + 14, 16, 2, SKIN, 0.05);
    fill(u + 8, v, 4, 4, SKIN, 0.05);
  }
  for (const [u, v] of [[0, 16], [16, 48]]) {
    box(u, v, 4, 12, 4, JEANS);
    fill(u, v + 13, 16, 2, [236, 237, 241], 0.04);
    fill(u, v + 15, 16, 1, [150, 152, 160], 0.04);
    fill(u + 8, v, 4, 4, [150, 152, 160], 0.04);
  }
  // волосы на голове и во втором слое
  fill(8, 0, 8, 8, HAIR);
  fill(24, 8, 8, 8, HAIR);
  for (const x of [0, 16]) for (let i = 0; i < 8; i++) fill(x + i, 8, 1, 4 + ((i * 5 + x) % 3), HAIR);
  fill(8, 8, 8, 2, HAIR);
  fill(40, 0, 8, 8, HAIR);
  fill(56, 8, 8, 6, HAIR);
  for (let i = 0; i < 8; i++) { fill(32 + i, 8, 1, 3 + (i % 3), HAIR); fill(48 + i, 8, 1, 3 + ((i + 1) % 3), HAIR); fill(40 + i, 8, 1, [3, 2, 3, 2, 1, 2, 3, 4][i], HAIR); }
  // лицо: глаза, нос, рот
  px(9, 12, 1, 1, "#fff"); px(10, 12, 1, 1, "#3b4152"); px(13, 12, 1, 1, "#3b4152"); px(14, 12, 1, 1, "#fff");
  px(9, 11, 2, 1, "#8f939f"); px(13, 11, 2, 1, "#8f939f");
  px(11, 13, 2, 1, "#cf9c80"); px(11, 14, 2, 1, "#a96f5b");
  // шестиугольник на груди, карман, шнурки
  px(22, 23, 4, 1, WHITE); px(21, 24, 1, 2, WHITE); px(26, 24, 1, 2, WHITE); px(22, 26, 4, 1, WHITE);
  px(23, 24, 2, 2, "#8d909b"); px(21, 29, 6, 2, "#24252b"); px(22, 20, 1, 2, WHITE); px(25, 20, 1, 2, WHITE);
  px(34, 22, 4, 1, WHITE); px(34, 25, 4, 1, WHITE); px(33, 23, 1, 2, WHITE); px(38, 23, 1, 2, WHITE);
  // капюшон во втором слое туловища
  fill(16, 36, 24, 2, [58, 60, 68]);
  return c;
}
function ranks() {
  const c = document.createElement("canvas");
  c.width = 384; c.height = 64;
  const g = c.getContext("2d");
  g.fillStyle = "#fff"; g.textAlign = "center"; g.textBaseline = "middle"; g.font = "700 58px Arial,sans-serif";
  ["A", "K", "Q", "J", "10", "9"].forEach((s, i) => g.fillText(s, i * 64 + 32, 35, 60));
  return c;
}
const image = (src) => new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = no; i.src = src; });
let assets;

/** st: {mode, color, speed, size, dist, cross}; mini - маленькая панель у меню. */
export async function viewer(canvas, st, mini) {
  const gl = canvas.getContext("webgl2", { alpha: true, antialias: true, premultipliedAlpha: true });
  if (!gl) throw new Error("WebGL2");
  assets ||= Promise.all([skin(), image("fx/square.png"), image("fx/frame.png"), ranks(), fetch("glow.frag").then((r) => r.text())]);
  const [sk, sq, fr, rk, glow] = await assets;
  const col = program(gl, VC, FC), txt = program(gl, VT, FT), bod = program(gl, VB, FB), blur = program(gl, FULL, BLUR), aura = program(gl, FULL, glow);
  const texture = (src, near, premul) => {
    const t = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, t);
    gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, premul);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, src);
    for (const k of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D, k, gl.CLAMP_TO_EDGE);
    for (const k of [gl.TEXTURE_MIN_FILTER, gl.TEXTURE_MAG_FILTER]) gl.texParameteri(gl.TEXTURE_2D, k, near ? gl.NEAREST : gl.LINEAR);
    return t;
  };
  const T = [texture(sq, false, false), texture(fr, false, false), texture(rk, false, true)], SK = texture(sk, true, false);
  const Q = 1 << 15, idx = new Uint32Array(Q * 6);
  for (let i = 0; i < Q; i++) idx.set([i * 4, i * 4 + 1, i * 4 + 2, i * 4, i * 4 + 2, i * 4 + 3], i * 6);
  const ib = gl.createBuffer();
  const vao = (stride, attrs, bytes) => {
    const v = gl.createVertexArray(), b = gl.createBuffer();
    gl.bindVertexArray(v);
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib);
    gl.bindBuffer(gl.ARRAY_BUFFER, b);
    gl.bufferData(gl.ARRAY_BUFFER, bytes, gl.DYNAMIC_DRAW);
    attrs.forEach(([n, type, off], i) => { gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i, n, type, type === gl.UNSIGNED_BYTE, stride, off); });
    return { v, b, bytes };
  };
  gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib);
  gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, idx, gl.STATIC_DRAW);
  const F = gl.FLOAT, B = gl.UNSIGNED_BYTE;
  const vc = vao(16, [[3, F, 0], [4, B, 12]], 1 << 21), vt = vao(24, [[3, F, 0], [4, B, 12], [2, F, 16]], 512 * 24), vb = vao(32, [[3, F, 0], [2, F, 12], [3, F, 20]], 8 * 4 * 6 * 16 * 4), empty = gl.createVertexArray();
  // пол: светлые и тёмные блоки, тают к краю
  const FL = 9, fv = new Float32Array(FL * FL * 16), fi = new Uint32Array(fv.buffer);
  let fn = 0;
  for (let i = 0; i < FL; i++) for (let j = 0; j < FL; j++) for (const [a, b] of [[0, 0], [1, 0], [1, 1], [0, 1]]) {
    const x = i + a - FL / 2, z = j + b - FL / 2, k = Math.max(0, 1 - Math.hypot(x, z) / 3.1), s = (i + j) % 2 ? 34 : 24;
    fv.set([x, 0, z], fn * 4);
    fi[fn * 4 + 3] = (((k * k * 255) | 0) << 24) | (s << 16) | (s << 8) | s;
    fn++;
  }
  const upload = (o, arr) => { gl.bindVertexArray(o.v); gl.bindBuffer(gl.ARRAY_BUFFER, o.b); gl.bufferSubData(gl.ARRAY_BUFFER, 0, arr); };
  const quads = (n, from = 0) => gl.drawElements(gl.TRIANGLES, (n / 4) * 6, gl.UNSIGNED_INT, from * 6);
  const M = new Float32Array(16);
  let yaw = 0.55, pitch = mini ? 0.2 : 0.16, zoom = 1, clock = 0, held = false, idle = 9, fbos = null, last = "";

  function matrix(cam, r, u, f, asp, fov) {
    const t = 1 / Math.tan(fov / 2), n = 0.1, q = 40, a = (q + n) / (n - q), b = (2 * q * n) / (n - q), d = (v) => v[0] * cam[0] + v[1] * cam[1] + v[2] * cam[2];
    const V = [[...r, -d(r)], [...u, -d(u)], [-f[0], -f[1], -f[2], d(f)]];
    for (let c = 0; c < 4; c++) { M[c * 4] = (V[0][c] * t) / asp; M[c * 4 + 1] = V[1][c] * t; M[c * 4 + 2] = V[2][c] * a + (c === 3 ? b : 0); M[c * 4 + 3] = -V[2][c]; }
  }
  function target(w, h) {
    const t = gl.createTexture(), f = gl.createFramebuffer();
    gl.bindTexture(gl.TEXTURE_2D, t);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, w, h, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
    for (const k of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D, k, gl.CLAMP_TO_EDGE);
    for (const k of [gl.TEXTURE_MIN_FILTER, gl.TEXTURE_MAG_FILTER]) gl.texParameteri(gl.TEXTURE_2D, k, gl.LINEAR);
    gl.bindFramebuffer(gl.FRAMEBUFFER, f);
    gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, t, 0);
    return { t, f, w, h };
  }
  function body(white) {
    gl.useProgram(bod.p);
    gl.uniformMatrix4fv(bod.u("M"), false, M);
    gl.uniform1f(bod.u("W"), white ? 1 : 0);
    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, SK);
    gl.bindVertexArray(vb.v);
    quads(count(4));
  }
  const pass = (pr, dst, src, sets) => {
    gl.bindFramebuffer(gl.FRAMEBUFFER, dst.f);
    gl.viewport(0, 0, dst.w, dst.h);
    gl.useProgram(pr.p);
    gl.bindTexture(gl.TEXTURE_2D, src.t);
    sets();
    gl.drawArrays(gl.TRIANGLES, 0, 3);
  };
  /** «Аура»: силуэт в маску, два размытия и сборка тем же шейдером, что в игре. */
  function drawAura(w, h, block) {
    if (!fbos || fbos[0].w !== w || fbos[0].h !== h) {
      fbos?.forEach((x) => { gl.deleteTexture(x.t); gl.deleteFramebuffer(x.f); });
      const s = (k) => target(Math.max(1, w >> k), Math.max(1, h >> k));
      fbos = [s(0), s(1), s(1), s(2), s(2)];
    }
    const [mask, na, nb, wa, wb] = fbos, r = 0.16 * block * st.size;
    gl.bindFramebuffer(gl.FRAMEBUFFER, mask.f);
    gl.viewport(0, 0, w, h);
    gl.clear(gl.COLOR_BUFFER_BIT);
    gl.disable(gl.DEPTH_TEST);
    gl.disable(gl.BLEND);
    body(true);
    gl.bindVertexArray(empty);
    const bl = (dst, src, s, x) => pass(blur, dst, src, () => { gl.uniform1f(blur.u("S"), Math.max(1, s)); gl.uniform2f(blur.u("D"), x ? 1 / src.w : 0, x ? 0 : 1 / src.h); });
    bl(na, mask, r * 0.2, 1);
    bl(nb, na, r * 0.1, 0);
    bl(wa, mask, r * 0.8, 1);
    bl(wb, wa, r * 0.2, 0);
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
    gl.viewport(0, 0, w, h);
    gl.enable(gl.BLEND);
    gl.blendFuncSeparate(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
    gl.useProgram(aura.p);
    [mask, nb, wb].forEach((x, i) => { gl.activeTexture(gl.TEXTURE0 + i); gl.bindTexture(gl.TEXTURE_2D, x.t); gl.uniform1i(aura.u("Sampler" + i), i); });
    gl.uniform4f(aura.u("GlowColor"), ((st.color >> 16) & 255) / 255, ((st.color >> 8) & 255) / 255, (st.color & 255) / 255, 1);
    gl.uniform1f(aura.u("Strength"), 1);
    gl.uniform1f(aura.u("Smoke"), 0);
    gl.uniform1f(aura.u("Time"), clock);
    gl.uniform1f(aura.u("Aspect"), w / h);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.activeTexture(gl.TEXTURE0);
    gl.enable(gl.DEPTH_TEST);
  }
  function draw() {
    const dpr = Math.min(2, devicePixelRatio || 1), w = Math.round(canvas.clientWidth * dpr), h = Math.round(canvas.clientHeight * dpr);
    if (w < 2 || h < 2) return;
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    const asp = w / h, fov = 0.6, reach = 1.25 + Math.max(0, (st.dist - 100) / 100) * 0.75;
    const need = Math.max(1.22, reach / asp) / Math.tan(fov / 2) + 0.4, D = Math.min(24, (need * zoom) / 1), mid = 0.93;
    const S = Math.sin, C = Math.cos, f = [-S(yaw) * C(pitch), -S(pitch), -C(yaw) * C(pitch)], r = [C(yaw), 0, -S(yaw)];
    const u = [r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]], cam = [-f[0] * D, mid - f[1] * D, -f[2] * D];
    matrix(cam, r, u, f, asp, fov);
    frame(st.mode, clock, st.speed, st.size, st.dist, st.cross, st.color | (255 << 24), ...cam, ...r, ...u);
    upload(vb, data(4).subarray(0, count(4) * 8));
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
    gl.viewport(0, 0, w, h);
    gl.clearColor(0, 0, 0, 0);
    gl.depthMask(true);
    gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
    gl.enable(gl.DEPTH_TEST);
    gl.depthFunc(gl.LEQUAL);
    gl.enable(gl.BLEND);
    const normal = () => gl.blendFuncSeparate(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
    normal();
    const flat = () => { gl.useProgram(col.p); gl.uniformMatrix4fv(col.u("M"), false, M); };
    if (!mini && pitch > 0) { flat(); upload(vc, fv); gl.depthMask(false); quads(fn); gl.depthMask(true); }
    if (st.mode === 9) { drawAura(w, h, h / (2 * Math.tan(fov / 2) * D)); normal(); }
    body(false);
    const layer = (k) => { const n = count(k); if (!n) return; flat(); upload(vc, data(k).subarray(0, n * 4)); quads(n); };
    layer(0);
    gl.blendFuncSeparate(gl.SRC_ALPHA, gl.ONE, gl.SRC_ALPHA, gl.ONE);
    layer(1);
    gl.depthMask(false);
    layer(2);
    const n = count(3);
    if (n) {
      gl.useProgram(txt.p);
      gl.uniformMatrix4fv(txt.u("M"), false, M);
      upload(vt, data(3).subarray(0, n * 6));
      for (let i = 0; i < n; i += 4) {
        const t = tex(i / 4);
        if (t < 2) gl.disable(gl.DEPTH_TEST);
        t < 2 ? gl.blendFuncSeparate(gl.ONE, gl.ONE, gl.ZERO, gl.ONE) : gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
        gl.bindTexture(gl.TEXTURE_2D, T[t]);
        quads(4, i);
        gl.enable(gl.DEPTH_TEST);
      }
    }
    gl.depthMask(true);
  }
  const rest = calm;
  whileVisible(canvas, (dt) => {
    idle += dt;
    if (!rest) { clock += dt; if (!held && idle > 2.5) yaw += dt * 0.28; }
    else { const key = [yaw, pitch, zoom, canvas.clientWidth, ...Object.values(st)].join(); if (key === last) return; last = key; clock ||= 1.3; }
    draw();
  });
  drag(canvas, (dx, dy) => { yaw -= dx * 0.011; pitch = Math.max(-0.1, Math.min(1.25, pitch + dy * 0.008)); idle = 0; }, (on) => { held = on; idle = 0; canvas.classList.toggle("held", on); });
  return { zoom: (k) => (zoom = Math.max(0.55, Math.min(1.6, zoom * k))), set: (y, p, c) => { yaw = y; pitch = p; clock = c; idle = -99; draw(); } };
}
