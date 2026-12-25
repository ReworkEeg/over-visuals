import { program, FULL, calm, whileVisible, drag } from "./gl.js";
const SKIES = {
  interstellar: { mode: 7, tint: [1, 0.56, 0.18], fog: [0.105, 0.115, 0.15, 1], yaw: 0, pitch: -28 },
  bettersky: { mode: 8, tint: [0.33, 0.435, 0.63], fog: [0.35, 0.46, 0.67, 1], yaw: 140, pitch: -26 },
  space: { mode: 9, tint: [0.55, 0.19, 0.85], fog: [0.23, 0.09, 0.38, 1], yaw: -20, pitch: -30 },
};
export async function sky(canvas, hero) {
  const gl = canvas.getContext("webgl2", { alpha: false, antialias: false, powerPreference: "high-performance" });
  if (!gl) return;
  const src = await (await fetch("sky.frag")).text(), pr = program(gl, FULL, src), u = pr.u;
  gl.useProgram(pr.p);
  let cur = SKIES.interstellar, time = 20, yaw = 0, pitch = 0, ty = 0, tp = 0, scale = 0.6, sum = 0, n = 0, dirty = true, frozen = calm;
  const wide = () => canvas.clientWidth > 900;
  function draw() {
    const w = Math.max(2, Math.round(canvas.clientWidth * scale)), h = Math.max(2, Math.round(canvas.clientHeight * scale));
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    gl.viewport(0, 0, w, h);
    const asp = w / h, lens = asp > 1 ? 0.7 : Math.min(1.7, 0.82 / asp);
    // на широком экране дыра справа от заголовка, на телефоне - над ним
    const a = ((cur.yaw + (wide() ? -17 * Math.min(1.2, asp / 1.78) : 0) + yaw) * Math.PI) / 180, b = ((cur.pitch + (wide() ? 2 : 24) + pitch) * Math.PI) / 180;
    const S = Math.sin, C = Math.cos, f = [-S(a) * C(b), -S(b), C(a) * C(b)], r = [-C(a), 0, -S(a)];
    gl.uniform3f(u("CamF"), ...f);
    gl.uniform3f(u("CamR"), ...r);
    gl.uniform3f(u("CamU"), -r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1]);
    gl.uniform2f(u("Lens"), lens * asp, lens);
    gl.uniform1f(u("Time"), time);
    gl.uniform1f(u("Mode"), cur.mode);
    gl.uniform3f(u("Tint"), ...cur.tint);
    gl.uniform3f(u("Params"), 1, 1, 1);
    gl.uniform4f(u("Fog"), ...cur.fog);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    canvas.classList.add("on");
  }
  whileVisible(canvas, (dt) => {
    const k = 1 - Math.exp(-dt * 7);
    yaw += (ty - yaw) * k;
    pitch += (tp - pitch) * k;
    const moving = Math.abs(ty - yaw) + Math.abs(tp - pitch) > 0.02;
    if (frozen && !dirty && !moving) return;
    if (!frozen) time += dt;
    draw();
    dirty = false;
    // подбираем чёткость под видеокарту: слабой - ниже разрешение, совсем слабой - неподвижная картинка
    if (dt > 0) { sum += dt; n++; }
    if (n === 24) {
      const avg = sum / n;
      sum = n = 0;
      if (avg > 0.028 && scale > 0.26) scale = Math.max(0.26, scale * 0.78);
      else if (avg > 0.07) frozen = true;
      else if (avg < 0.0175 && scale < 0.85 && devicePixelRatio > 1) scale = Math.min(0.85, scale * 1.08);
    }
  });
  new ResizeObserver(() => (dirty = true)).observe(canvas);
  drag(hero, (dx, dy) => { ty -= dx * 0.09; tp = Math.max(-28, Math.min(24, tp - dy * 0.07)); });
  return (name) => { cur = SKIES[name]; ty = tp = yaw = pitch = 0; dirty = true; };
}
