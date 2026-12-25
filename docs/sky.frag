#version 300 es
precision highp float;precision highp int;

// Анимированное небо Over Visuals. Луч взгляда строится из направления камеры,
// поэтому рисунок "висит" в мире и не ездит вместе с экраном.
uniform vec3 CamF;
uniform vec3 CamR;
uniform vec3 CamU;
uniform vec2 Lens;    // tan(fov/2) * aspect, tan(fov/2)
uniform float Time;
uniform float Mode;   // 0 волны, 1 каустика, 2 облака, 3 матрица, 4 звёзды, 5 тьма
uniform vec3 Tint;
uniform vec3 Params;  // масштаб, яркость, прозрачность
uniform vec4 Fog;     // цвет тумана у горизонта, сила слияния

in vec2 texCoord0;
out vec4 fragColor;

float hash3(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash3(i), hash3(i + vec3(1, 0, 0)), f.x),
                   mix(hash3(i + vec3(0, 1, 0)), hash3(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash3(i + vec3(0, 0, 1)), hash3(i + vec3(1, 0, 1)), f.x),
                   mix(hash3(i + vec3(0, 1, 1)), hash3(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return v;
}

vec3 hue(vec3 c, float shift) {
    // поворот оттенка вокруг серой оси
    const vec3 k = vec3(0.57735);
    float cs = cos(shift);
    return c * cs + cross(k, c) * sin(shift) + k * dot(k, c) * (1.0 - cs);
}

// Светящиеся волны: тянущийся "дым" из света с яркими гребнями.
vec3 flow(vec3 d, float t, float sc) {
    vec3 p = d * 1.6 * sc;
    vec3 q = vec3(fbm(p + vec3(0.0, t * 0.12, 0.0)), fbm(p + vec3(5.2, 1.3, t * 0.1)), fbm(p + vec3(2.1, t * 0.08, 7.7)));
    vec3 r = vec3(fbm(p + 3.5 * q + vec3(1.7, 9.2, t * 0.15)), fbm(p + 3.5 * q + vec3(8.3, 2.8, -t * 0.12)), 0.0);
    float f = fbm(p + 3.0 * r.xyx + vec3(t * 0.05));
    float band = abs(sin(f * 9.0 + t * 0.6));
    float crest = pow(1.0 - band, 10.0);
    float smoke = smoothstep(0.25, 0.9, f);
    vec3 a = Tint;
    vec3 b = hue(Tint, -0.5 + q.x * 0.9);
    vec3 col = mix(a, b, clamp(r.x * 1.3, 0.0, 1.0));
    vec3 c = col * smoke * 1.1 + mix(col, vec3(1.0), 0.45) * crest * (0.7 + smoke * 1.5) + Tint * 0.05;
    float horizon = smoothstep(-0.25, 0.25, d.y);
    return c * (0.35 + 0.65 * horizon) + vec3(0.01, 0.008, 0.02);
}

// Каустика: сияющая "сетка" как свет на дне бассейна, только в небе.
vec3 caustics(vec3 d, float t, float sc) {
    vec2 uv = d.xz / max(0.12, d.y + 0.35) * 2.0 * sc;
    vec2 p = mod(uv * 6.28318, 6.28318) - 250.0;
    vec2 i = p;
    float c = 1.0;
    for (int n = 0; n < 5; n++) {
        float tt = t * 0.5 * (1.0 - 3.5 / float(n + 1));
        i = p + vec2(cos(tt - i.x) + sin(tt + i.y), sin(tt - i.y) + cos(tt + i.x));
        c += 1.0 / length(vec2(p.x / (sin(i.x + tt) / 0.005), p.y / (cos(i.y + tt) / 0.005)));
    }
    c /= 5.0;
    c = 1.17 - pow(c, 1.4);
    float v = pow(abs(c), 8.0);
    vec3 base = mix(Tint * 0.12, Tint * 0.35, d.y * 0.5 + 0.5);
    return base + mix(Tint, vec3(1.0), 0.5) * clamp(v, 0.0, 1.5) * smoothstep(-0.3, 0.3, d.y);
}

// Медленные объёмные облака на цветном закатном небе.
vec3 clouds(vec3 d, float t, float sc) {
    vec3 top = Tint * 0.25 + vec3(0.02, 0.03, 0.08);
    vec3 low = mix(Tint, vec3(1.0, 0.6, 0.4), 0.45);
    vec3 sky = mix(low, top, smoothstep(-0.05, 0.6, d.y));
    if (d.y < 0.0) return sky;
    vec2 uv = d.xz / (d.y + 0.15) * 0.8 * sc;
    float n = fbm(vec3(uv + vec2(t * 0.03, t * 0.01), t * 0.02));
    float n2 = fbm(vec3(uv * 2.0 - vec2(t * 0.05, 0.0), 3.0));
    float cl = smoothstep(0.45, 0.85, n * 0.8 + n2 * 0.35);
    float lit = smoothstep(0.3, 0.9, n2);
    vec3 ccol = mix(Tint * 0.35 + 0.05, mix(Tint, vec3(1.0), 0.7), lit);
    float fade = smoothstep(0.0, 0.25, d.y);
    return mix(sky, ccol, cl * fade);
}

// Падающие светящиеся символы.
vec3 matrix(vec3 d, float t, float sc) {
    float az = atan(d.z, d.x);
    vec2 uv = vec2(az / 6.28318 * 120.0 * sc, d.y * 40.0 * sc);
    vec2 cell = floor(uv);
    vec2 f = fract(uv);
    float colSpeed = 2.0 + hash3(vec3(cell.x, 1.0, 7.0)) * 5.0;
    float head = fract(-t * colSpeed / 40.0 + hash3(vec3(cell.x, 3.0, 1.0)));
    float y = fract(cell.y / 40.0 * sc * 0.25 + 0.5);
    float trail = fract(y - head);
    float bright = pow(1.0 - trail, 6.0);
    float glyphSeed = hash3(vec3(cell, floor(t * 6.0 * hash3(vec3(cell.x, 9.0, 2.0)) + 1.0)));
    vec2 g = floor(f * vec2(3.0, 5.0));
    float on = step(0.45, hash3(vec3(g + cell * 7.0, glyphSeed * 50.0)));
    float inside = step(0.12, f.x) * step(f.x, 0.88) * step(0.08, f.y) * step(f.y, 0.92);
    float v = on * inside * bright;
    vec3 c = Tint * v * 1.3 + vec3(1.0) * v * step(trail, 0.02) * 0.8;
    return c + Tint * 0.03;
}

// Звёздное поле с туманностью.
vec3 stars(vec3 d, float t, float sc) {
    vec3 col = vec3(0.005, 0.006, 0.015);
    float neb = fbm(d * 2.5 * sc + vec3(t * 0.01));
    float neb2 = fbm(d * 5.0 * sc - vec3(t * 0.015));
    col += Tint * pow(neb, 3.0) * 0.9 + hue(Tint, 2.0) * pow(neb2, 4.0) * 0.6;
    for (int l = 0; l < 3; l++) {
        float s = 90.0 * sc * (1.0 + float(l) * 0.9);
        vec3 p = d * s;
        vec3 cell = floor(p);
        float h = hash3(cell + float(l) * 31.0);
        if (h > 0.93) {
            vec3 star = cell + 0.5 + (vec3(hash3(cell + 1.0), hash3(cell + 2.0), hash3(cell + 3.0)) - 0.5) * 0.6;
            float dist = length(p - star);
            float tw = 0.6 + 0.4 * sin(t * (1.0 + h * 4.0) + h * 40.0);
            float b = pow(max(0.0, 1.0 - dist * 2.2), 6.0) * tw;
            col += mix(vec3(1.0), Tint, hash3(cell + 9.0) * 0.5) * b * 1.6;
        }
    }
    return col;
}

// Тьма: почти чёрное небо с медленно ползущей цветной дымкой у горизонта.
vec3 darkness(vec3 d, float t, float sc) {
    float f = fbm(d * 1.6 * sc + vec3(t * 0.04, 0.0, -t * 0.03));
    float h = exp(-abs(d.y) * 4.0);
    vec3 c = Tint * pow(f, 2.5) * (0.12 + h * 0.5);
    return c + vec3(0.004, 0.004, 0.008);
}

// Жидкий шёлк: широкая глянцевая волна с внутренними потоками на чёрном фоне.
vec3 liquid(vec2 p, float t) {
    float bend = 0.40 * cos(p.x * 1.45 + 0.35 + t * 0.10) + 0.13 * sin(p.x * 1.1 - t * 0.13) - 0.10;
    float width = 0.52 + 0.13 * sin(p.x * 1.3 + 1.0 + t * 0.17) + 0.05 * sin(p.x * 2.9 - t * 0.21);
    float v = (p.y + bend) / width; // -1..1 поперёк волны
    // потоки внутри: координаты несколько раз закручиваются сами собой
    vec2 q = vec2(p.x * 1.15 + t * 0.05, v * 1.05);
    for (int i = 1; i < 5; i++) {
        float k = float(i);
        q.x += 0.42 / k * sin(k * 1.55 * q.y + t * 0.16 + k * 1.7);
        q.y += 0.34 / k * sin(k * 1.35 * q.x - t * 0.13 + k * 2.3);
    }
    float a = 0.5 + 0.5 * sin(q.y * 5.2 + q.x * 0.7);
    float b = 0.5 + 0.5 * sin(q.y * 9.5 - q.x * 1.3 + 1.4);
    float light = smoothstep(0.38, 1.0, a) * (0.62 + 0.38 * b);
    float groove = smoothstep(0.0, 0.11, a) * (0.60 + 0.40 * smoothstep(0.0, 0.16, b)) * (0.88 + 0.12 * sin(q.y * 21.0 + q.x * 2.0));
    vec3 deep = Tint * Tint * 0.62 + Tint * 0.10, pale = mix(Tint, vec3(0.86, 0.85, 0.93), 0.78);
    vec3 c = mix(deep, Tint * 0.86, smoothstep(0.1, 0.65, a));
    c = mix(c, pale, light) * groove;
    // ровная цветная кромка и мягкий край
    float e = abs(v);
    c = mix(c, mix(Tint * 0.85, pale, 0.25), smoothstep(0.74, 0.90, e) * 0.85);
    float mask = 1.0 - smoothstep(0.93, 1.05, e);
    vec3 back = vec3(0.004, 0.004, 0.008) + Tint * 0.075 * exp(-max(0.0, e - 1.0) * 3.2);
    return mix(back, c, mask);
}

// ---------- Interstellar / BetterSky / Space ----------
// Направление -> клетка на грани куба (без сгущения у полюсов): xy - координаты, z - номер грани.
vec3 cube(vec3 d) {
    vec3 a = abs(d);
    vec2 u;
    float face;
    if (a.x >= a.y && a.x >= a.z) { u = d.zy / a.x; face = d.x > 0.0 ? 0.0 : 1.0; }
    else if (a.y >= a.z) { u = d.xz / a.y; face = d.y > 0.0 ? 2.0 : 3.0; }
    else { u = d.xy / a.z; face = d.z > 0.0 ? 4.0 : 5.0; }
    return vec3(atan(u) * 1.27324, face);
}

// Плоскость, касательная к куполу в точке b: координаты луча относительно неё (z < 0 - луч смотрит назад).
vec3 tangent(vec3 d, vec3 b) {
    vec3 r = normalize(cross(vec3(0.0, 1.0, 0.0), b));
    vec3 u = cross(b, r);
    float z = dot(d, b);
    return vec3(dot(d, r) / max(z, 1e-3), dot(d, u) / max(z, 1e-3), z);
}

vec2 turn(vec2 p, float a) {
    float c = cos(a), s = sin(a);
    return vec2(p.x * c - p.y * s, p.x * s + p.y * c);
}

// Мелкие ровные звёзды: count - клеток на грань, part - доля пустых клеток, size - размер звезды в клетке.
float dots(vec3 d, float count, float part, float size, float t) {
    vec3 q = cube(d);
    vec2 g = (q.xy * 0.5 + 0.5) * count;
    vec3 id = vec3(floor(g), q.z * 17.0 + count);
    float h = hash3(id);
    if (h < part) return 0.0;
    vec2 c = 0.25 + 0.5 * vec2(hash3(id + 3.7), hash3(id + 8.1));
    vec2 o = abs(fract(g) - c);
    float s = size * (0.5 + 0.8 * hash3(id + 5.3));
    float power = 0.35 + 0.65 * hash3(id + 1.9);
    return (1.0 - smoothstep(s * 0.75, s, max(o.x, o.y))) * power * (0.8 + 0.2 * sin(t * (0.6 + h * 2.0) + h * 90.0));
}

// Рисунок раскалённого газа в точке диска: струи закручены вращением и всё время сползают к дыре.
float gas(float r, float a, float t) {
    float v = 0.0;
    for (int i = 0; i < 2; i++) { // две сменяющие друг друга фазы: иначе струи со временем скручивались бы в кашу
        float f = fract(t / 16.0 + float(i) * 0.5);
        float w = a - (f - 0.5) * 16.0 * 2.6 / pow(max(r, 1.5), 1.5) + float(i) * 2.1;
        vec2 c = vec2(cos(w), sin(w));
        float n = noise(vec3(c * 2.2, r * 2.6 + t * 0.55)) * 0.55 + noise(vec3(c * 4.5 + 9.0, r * 7.5 + t * 1.5)) * 0.45;
        v += n * (1.0 - abs(f * 2.0 - 1.0));
    }
    return v;
}

// Сгустки вещества, которые по спирали падают в дыру и ярко вспыхивают у самого края.
float falling(float r, float a, float t) {
    float v = 0.0;
    for (int i = 0; i < 4; i++) {
        float f = fract(t / 11.0 + float(i) * 0.25);
        float ri = mix(1.9, 10.5, pow(1.0 - f, 0.62));
        float ai = 14.0 / sqrt(ri) + float(i) * 2.4 + t * 0.10;
        float da = mod(ai - a, 6.28318), w = 0.18 + 0.055 * ri;
        // хвост тянется позади сгустка и лежит чуть дальше от центра, нос мягко сходит на нет
        float tail = exp(-da * 0.95) * exp(-pow((r - ri - da * 0.40) / w, 2.0));
        float nose = exp(-pow((6.28318 - da) * 3.2, 2.0)) * exp(-pow((r - ri) / w, 2.0));
        v += max(tail, nose) * smoothstep(0.0, 0.15, f);
    }
    return v;
}

// Чёрная дыра: луч света честно искривляется притяжением, поэтому дальняя сторона диска видна над и под тенью.
vec3 interstellar(vec3 d, float t, float sc) {
    float up = clamp(d.y, 0.0, 1.0);
    vec3 b = normalize(vec3(0.0, 0.70, 1.0));
    vec3 q = tangent(d, b);
    float front = step(0.05, q.z);
    vec2 p = turn(q.xy / (sc * 1.42), -0.04);
    float r = length(p);
    vec3 col = mix(vec3(0.105, 0.115, 0.150), vec3(0.012, 0.018, 0.036), smoothstep(0.0, 0.60, up));
    vec3 star = d;
    vec4 disk = vec4(0.0);
    float hole = 0.0, fade = front * (1.0 - smoothstep(0.95, 1.30, abs(p.x))) * (1.0 - smoothstep(0.62, 0.85, abs(p.y)));

    if (fade > 0.0) {
        const float D = 22.0, TILT = 0.047, OUT = 11.5;
        vec3 o = vec3(0.0, D * sin(TILT), -D * cos(TILT));
        vec3 f = -o / D, u = vec3(0.0, cos(TILT), sin(TILT));
        vec3 v0 = normalize(f + (vec3(1.0, 0.0, 0.0) * p.x + u * p.y) * 0.56), v = v0;
        float m = dot(o, v), h = m * m - (D * D - 169.0);
        if (h > 0.0) {
            vec3 x = o + v * (-m - sqrt(h));
            vec3 l = cross(x, v);
            float pull = -1.5 * dot(l, l);
            float side = x.y;
            for (int i = 0; i < 72; i++) {
                float rr = length(x);
                if (rr < 1.02) { hole = 1.0; break; }
                if (rr > 13.2 && dot(x, v) > 0.0) break;
                float s = clamp((rr - 1.08) * 0.24, 0.05, 1.10);
                vec3 n = x + v * s;
                v = v + x * (pull * s / pow(rr, 5.0));
                // края диска чуть волнуются
                float now = n.y - 0.10 * sin(n.x * 0.75 + t * 0.35) * sin(n.z * 0.6 - t * 0.2) * smoothstep(5.0, OUT, rr);
                if (now * side < 0.0) {
                    vec3 c = mix(x, n, abs(side) / max(abs(side) + abs(now), 1e-5));
                    float cr = length(c.xz);
                    if (cr > 1.7 && cr < OUT) {
                        float a = atan(c.z, c.x), g = gas(cr, a, t);
                        float edge = smoothstep(1.9, 2.9, cr) * (1.0 - smoothstep(5.0, OUT, cr + (g - 0.5) * 5.0));
                        float fall = falling(cr, a, t) * smoothstep(1.75, 2.4, cr);
                        float dens = clamp(edge * (0.34 + g * 1.20) + fall * 0.70, 0.0, 1.0);
                        float heat = clamp(1.25 - (cr - 2.4) / 6.2, 0.0, 1.0);
                        // сторона, что летит к нам, ярче
                        float beam = 1.0 + 0.14 * c.x / cr * inversesqrt(max(cr * 0.4, 1.0));
                        vec3 hot = mix(mix(Tint, vec3(0.80, 0.62, 0.56), 0.62), vec3(1.0, 0.965, 0.985), smoothstep(0.05, 0.85, heat));
                        vec3 e = hot * (0.44 + 0.56 * heat + 0.52 * (g - 0.42) + fall * 0.40) * beam;
                        disk.rgb += (1.0 - disk.a) * e * dens;
                        disk.a += (1.0 - disk.a) * dens * 0.93;
                    }
                }
                side = now;
                x = n;
                if (disk.a > 0.985) break;
            }
            // куда ушёл искривлённый луч: по нему берутся звёзды
            vec3 k = normalize(v) - v0;
            vec3 rgt = normalize(cross(vec3(0.0, 1.0, 0.0), b)), top = cross(b, rgt);
            star = normalize(d + (rgt * k.x + top * dot(k, u) + b * dot(k, f)) * 0.8 * fade);
        }
    }

    float st = dots(star, 46.0, 0.80, 0.055, t) + 0.55 * dots(star.zxy, 90.0, 0.86, 0.07, t);
    col += vec3(0.88, 0.92, 1.0) * st * smoothstep(0.02, 0.22, up) * (1.0 - hole);

    if (front > 0.5) {
        // мягкое сияние: широкое синеватое, ближе к кольцу - белое с сиреневым
        float pulse = 1.0 + 0.05 * sin(t * 0.9) + 0.03 * sin(t * 2.3);
        float away = max(0.0, r - 0.33);
        float line = length(vec2(max(0.0, abs(p.x) - 0.45), p.y * 1.7));
        vec3 aura = vec3(0.20, 0.235, 0.33) * exp(-away * 3.2) * 0.72 + vec3(0.62, 0.55, 0.60) * exp(-away * 7.0) * 0.55;
        aura += vec3(0.60, 0.50, 0.52) * exp(-line * 8.0) * 0.30;
        // тень не чёрная, а подсвечена сиянием, как на снимке через объектив
        vec3 shade = mix(vec3(0.40, 0.385, 0.46), vec3(0.60, 0.57, 0.65), smoothstep(0.04, 0.27, r));
        col = mix(col, vec3(0.0), hole);
        col = mix(col + aura * pulse * (1.0 - hole), shade * pulse, max(hole, 1.0 - smoothstep(0.24, 0.32, r)));
        col = mix(col, disk.rgb / max(disk.a, 1e-3), disk.a * fade);
        col += vec3(0.90, 0.88, 0.98) * exp(-pow((r - 0.1520) / 0.0030, 2.0)) * 0.50 * (1.0 - disk.a);
        col += vec3(0.75, 0.70, 0.82) * disk.a * exp(-away * 14.0) * 0.10;
    }
    return col;
}

float strands(vec2 p) {
    float v = 0.0, a = 0.55;
    for (int i = 0; i < 4; i++) {
        v += a * noise(vec3(p, 3.0 + float(i) * 5.0));
        p = turn(p, 0.22) * vec2(1.9, 2.25) + 4.3;
        a *= 0.5;
    }
    return v;
}

// Сумеречное небо с перистыми облаками: длинные тонкие пряди на большой высоте.
vec3 bettersky(vec3 d, float t, float sc) {
    float up = clamp(d.y, 0.0, 1.0);
    vec3 low = Tint * 1.06, high = Tint * vec3(0.47, 0.44, 0.52);
    vec3 col = mix(low, high, smoothstep(0.0, 0.62, pow(up, 0.80)));
    float st = dots(d, 40.0, 0.80, 0.052, t) + 0.6 * dots(d.yzx, 74.0, 0.88, 0.06, t);
    col += vec3(0.62, 0.70, 0.86) * st * 0.95 * smoothstep(0.03, 0.25, up);
    if (d.y < 0.004) return col;
    vec2 uv = d.xz / (d.y + 0.16) * 1.75 / sc + vec2(t * 0.010, t * 0.004);
    // крупный изгиб прядей
    vec2 w = vec2(noise(vec3(uv * 0.55, 1.0)), noise(vec3(uv * 0.55 + 7.3, 2.0))) - 0.5;
    vec2 k = turn(uv + w * 1.05, 0.55 + w.x * 0.65);
    vec2 w2 = vec2(noise(vec3(k * vec2(0.9, 2.2), 4.0 + t * 0.01)), noise(vec3(k * vec2(1.1, 2.0) + 3.1, 6.0))) - 0.5;
    float a = strands(k * vec2(0.80, 3.3) + w2 * 0.95);
    float b = strands(turn(k, -0.35) * vec2(1.9, 8.0) + w2 * 1.7 + 11.0);
    float field = noise(vec3(uv * 0.42 + 5.0, 8.0)) * 0.65 + noise(vec3(uv * 1.05, 9.0)) * 0.35;
    float veil = smoothstep(0.40, 0.85, a * 0.75 + field * 0.42) * 0.42;
    float wisp = smoothstep(0.50, 0.90, a * 0.60 + b * 0.38 + (field - 0.5) * 0.70);
    float core = smoothstep(0.62, 0.90, a * 0.55 + b * 0.45 + (field - 0.5) * 0.95);
    float far = smoothstep(0.0, 0.10, d.y);
    vec3 mist = mix(Tint * 1.25, vec3(0.60, 0.68, 0.88), 0.45), light = mix(Tint, vec3(0.90, 0.94, 1.0), 0.78);
    col = mix(col, mist, veil * 0.62 * far);
    col = mix(col, mist * 1.18, wisp * 0.72 * far);
    return mix(col, light, core * 0.85 * far);
}

// Пиксельная звёздочка или крошечная галактика в клетке сетки.
vec4 sprite(vec3 d, float count, float part, float px, float t) {
    vec3 q = cube(d);
    vec2 g = (q.xy * 0.5 + 0.5) * count;
    vec3 id = vec3(floor(g), q.z * 13.0 + count);
    float h = hash3(id);
    if (h < part) return vec4(0.0);
    float kind = hash3(id + 2.3), a = hash3(id + 6.1) * 6.28318;
    vec2 c = 0.32 + 0.36 * vec2(hash3(id + 3.7), hash3(id + 8.1));
    vec2 o = floor(turn((fract(g) - c) * px, a) + 0.5), m = abs(o);
    float on = 0.0, white = 0.0;
    if (kind < 0.16) { // галактика: сплющенное колечко с ядром
        float e = length(o * vec2(1.0, 1.9));
        on = step(2.6, e) * step(e, 4.4) * step(0.0, o.x * o.y + 3.0);
        white = step(e, 1.5);
        on = max(on, white);
    } else {
        float arm = floor(1.0 + hash3(id + 4.9) * 3.6);
        on = max(step(m.x, 0.5) * step(m.y, arm), step(m.y, 0.5) * step(m.x, arm + 1.0));
        if (arm > 2.5) on = max(on, step(abs(m.x - m.y), 0.5) * step(m.x, arm - 1.5));
        white = step(m.x + m.y, max(1.0, arm - 1.0));
    }
    float tw = 0.72 + 0.28 * sin(t * (0.7 + h * 2.2) + h * 70.0);
    vec3 col = mix(mix(Tint, vec3(1.0, 0.75, 1.0), 0.35) * 1.05, vec3(1.0, 0.95, 1.0), white);
    return vec4(col, on * tw * (0.55 + 0.45 * hash3(id + 7.7)));
}

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 k = b - a;
    return length(p - a - k * clamp(dot(p - a, k) / dot(k, k), 0.0, 1.0));
}

// Квадратное пиксельное кольцо со срезанными углами: 0 - пусто, иначе номер пикселя в целых координатах.
float loop(vec2 o, float half_) {
    vec2 m = abs(o);
    float big = max(m.x, m.y);
    return step(big, half_) * step(half_ - 1.5, big) * step(m.x + m.y, half_ * 2.0 - 1.0);
}

// Пиксельный космос: фиолетовая дымка, звёзды-спрайты, созвездие и планеты.
vec3 space(vec3 d, float t, float sc) {
    vec3 col = vec3(0.058, 0.047, 0.088);
    float wave = 0.20 * noise(d * 1.7 + vec3(0.0, 4.0, t * 0.006)) + 0.10 * noise(d * 4.1 + 3.0);
    float haze = 1.0 - smoothstep(-0.10, 0.50, d.y - wave + 0.12);
    float glow = noise(d * 2.3 + vec3(t * 0.008, 1.0, 9.0));
    col = mix(col, Tint * vec3(0.27, 0.22, 0.32) + 0.035, smoothstep(0.0, 0.55, haze) * 0.8);
    col = mix(col, Tint * vec3(0.60, 0.56, 0.61), haze * haze * (0.45 + 0.55 * glow));
    // косая полоса дымки через всё небо
    float s = dot(d, normalize(vec3(0.62, 0.70, 0.35))) + 0.05 * noise(d * 5.0);
    float belt = smoothstep(0.02, 0.09, s) * (1.0 - smoothstep(0.17, 0.30, s));
    col = mix(col, Tint * vec3(0.40, 0.36, 0.46) + 0.03, belt * 0.85);

    float seen = smoothstep(-0.02, 0.10, d.y);
    vec4 a = sprite(d, 9.0 / sc, 0.55, 46.0, t), b = sprite(d.zxy, 19.0 / sc, 0.62, 42.0, t);
    col = mix(col, b.rgb * 0.9, b.a * seen);
    col = mix(col, a.rgb, a.a * seen);
    col += mix(Tint, vec3(1.0), 0.6) * dots(d.yzx, 60.0 / sc, 0.80, 0.055, t) * 0.7 * seen;

    // созвездие
    vec3 q = tangent(d, normalize(vec3(0.25, 0.95, 1.0)));
    if (q.z > 0.6) {
        vec2 p = q.xy / sc * 3.4;
        vec2 v[8] = vec2[8](vec2(-0.55, 0.78), vec2(-0.30, 0.34), vec2(0.02, 0.02), vec2(0.34, 0.25), vec2(0.64, 0.48), vec2(0.18, -0.40), vec2(-0.27, -0.33), vec2(-0.30, 0.34));
        float l = 9.0, n = 9.0;
        for (int i = 0; i < 4; i++) l = min(l, segment(p, v[i], v[i + 1]));
        l = min(l, min(segment(p, v[2], v[5]), min(segment(p, v[5], v[6]), segment(p, v[6], v[7]))));
        for (int i = 0; i < 7; i++) {
            vec2 o = abs(floor((p - v[i]) * 130.0 + 0.5));
            n = min(n, i == 2 ? min(max(o.x * 0.3, o.y), max(o.x, o.y * 0.3)) : min(max(o.x * 0.5, o.y), max(o.x, o.y * 0.5)));
        }
        col = mix(col, Tint * 0.45 + 0.16, (1.0 - smoothstep(0.0035, 0.0075, l)) * 0.65);
        col = mix(col, vec3(0.95, 0.86, 1.0), step(n, 1.0));
    }
    // планета с двойным кольцом и маленькая луна
    q = tangent(d, normalize(vec3(1.0, 0.52, 0.55)));
    if (q.z > 0.5) {
        vec2 p = turn(q.xy / sc, 0.22 + sin(t * 0.05) * 0.04);
        p.x -= p.y * 0.42;
        vec2 o = floor(p * 66.0 + 0.5);
        float grain = hash3(vec3(o, 5.0));
        vec2 back = o + vec2(3.0, 1.0), near = o - vec2(3.0, 0.0);
        if (loop(back, 6.0) > 0.5) col = mix(Tint * 0.55, Tint * 1.05, grain);
        if (loop(near, 6.0) > 0.5) col = near.x < -3.5 || near.y > 4.5 && near.x < 1.0 ? mix(vec3(0.80, 0.70, 0.86), vec3(0.96, 0.93, 0.98), grain) : mix(Tint * 0.80, mix(Tint, vec3(1.0, 0.6, 1.0), 0.35), grain);
        if (near.x > -4.5 && near.x < -1.5 && abs(near.y) < 3.5) col = mix(Tint, vec3(0.93, 0.55, 0.98), 0.55 + grain * 0.3);
        vec2 l = o + vec2(17.0, 5.0);
        if (abs(l.x) < 3.5 && abs(l.y) < 2.5) col = mix(vec3(0.62, 0.58, 0.60), vec3(0.90, 0.82, 0.88), step(l.x, 0.0) * 0.7 + grain * 0.3);
    }
    // дальняя планета-ромб
    q = tangent(d, normalize(vec3(-0.55, 0.30, 1.0)));
    if (q.z > 0.5) {
        vec2 o = floor(turn(q.xy / sc, 0.72 + t * 0.006) * 110.0 + 0.5);
        if (max(abs(o.x), abs(o.y)) < 4.5) col = mix(Tint * 0.62, mix(Tint, vec3(0.9, 0.4, 0.9), 0.35), hash3(vec3(floor(o * vec2(1.0, 0.5)), 2.0)));
    }
    return col + (hash3(floor(d * 420.0)) - 0.5) * 0.010;
}

void main() {
    vec2 ndc = texCoord0 * 2.0 - 1.0;
    vec3 d = normalize(CamF + CamR * (ndc.x * Lens.x) + CamU * (ndc.y * Lens.y));
    float sc = Params.x;
    vec3 c;
    int m = int(Mode + 0.5);
    if (m == 0) c = flow(d, Time, sc);
    else if (m == 1) c = caustics(d, Time, sc);
    else if (m == 2) c = clouds(d, Time, sc);
    else if (m == 3) c = matrix(d, Time, sc);
    else if (m == 4) c = stars(d, Time, sc);
    else if (m >= 7) { // готовые небеса со своими цветами: без тонирования, у горизонта растворяются в тумане мира
        if (Fog.w > 0.5 && d.y < -0.02) { // ниже горизонта только туман - считать нечего
            fragColor = vec4(Fog.rgb, Params.z);
            return;
        }
        c = m == 7 ? interstellar(d, Time, sc) : m == 8 ? bettersky(d, Time, sc) : space(d, Time, sc);
        c = clamp(c * Params.y, 0.0, 1.0);
        if (Fog.w > 0.001) c = mix(Fog.rgb, c, mix(1.0, smoothstep(-0.02, m == 7 ? 0.16 : 0.10, d.y), Fog.w));
        fragColor = vec4(c, Params.z);
        return;
    }
    else c = darkness(d, Time, sc);
    if (m == 6) { // фон меню, а не купол: без камеры и тонирования
        fragColor = vec4(liquid(ndc * vec2(Lens.x / Lens.y, 1.0), Time), 1.0);
        return;
    }
    c *= Params.y;
    // мягкое тонирование, чтобы яркие гребни не выгорали в белое пятно
    c = c / (1.0 + max(c.r, max(c.g, c.b)) * 0.35);
    // рисунок висит на бесконечно далёком куполе и у горизонта растворяется в тумане мира - без шва и "коробки"
    if (Fog.w > 0.001) c = mix(Fog.rgb, c, mix(1.0, smoothstep(-0.03, 0.3, d.y), Fog.w));
    fragColor = vec4(c, Params.z);
}
