export function program(gl, vs, fs) {
  const p = gl.createProgram();
  for (const [t, s] of [[gl.VERTEX_SHADER, vs], [gl.FRAGMENT_SHADER, fs]]) {
    const o = gl.createShader(t);
    gl.shaderSource(o, s);
    gl.compileShader(o);
    if (!gl.getShaderParameter(o, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(o) || "shader");
    gl.attachShader(p, o);
  }
  gl.linkProgram(p);
  if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(p) || "link");
  const cache = {};
  return { p, u: (n) => (n in cache ? cache[n] : (cache[n] = gl.getUniformLocation(p, n))) };
}
export const FULL = `#version 300 es
out vec2 texCoord0;void main(){vec2 v=vec2(gl_VertexID==1?3.:-1.,gl_VertexID==2?3.:-1.);texCoord0=v*.5+.5;gl_Position=vec4(v,0,1);}`;
export const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
/** Вызывает tick, только пока элемент на экране и вкладка открыта. */
export function whileVisible(el, tick) {
  let on = false, id = 0, last = 0;
  const loop = (t) => { id = 0; if (!on || document.hidden) return; const dt = Math.min(0.1, (t - (last || t)) / 1000); last = t; tick(dt); id = requestAnimationFrame(loop); };
  const wake = () => { if (on && !id && !document.hidden) { last = 0; id = requestAnimationFrame(loop); } };
  new IntersectionObserver((e) => { on = e[e.length - 1].isIntersecting; wake(); }, { rootMargin: "80px" }).observe(el);
  document.addEventListener("visibilitychange", wake);
}
/** Перетаскивание мышью или пальцем: вертикальная прокрутка страницы пальцем остаётся. */
export function drag(el, move, state) {
  let p = null;
  el.addEventListener("pointerdown", (e) => { if (e.button) return; p = [e.clientX, e.clientY]; el.setPointerCapture(e.pointerId); state?.(true); });
  el.addEventListener("pointermove", (e) => { if (!p) return; move(e.clientX - p[0], e.clientY - p[1]); p = [e.clientX, e.clientY]; });
  for (const n of ["pointerup", "pointercancel"]) el.addEventListener(n, () => { p = null; state?.(false); });
}
