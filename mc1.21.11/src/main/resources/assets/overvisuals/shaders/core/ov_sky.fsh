#version 330

// Анимированное небо Over Visuals. Луч взгляда строится из направления камеры,
// поэтому рисунок "висит" в мире и не ездит вместе с экраном.
layout(std140) uniform OvSky {
    vec4 CamF4;
    vec4 CamR4;
    vec4 CamU4;
    vec4 Tint4;
    vec4 Params4;
    vec4 Misc4; // Lens.xy, Time, Mode
};
#define CamF CamF4.xyz
#define CamR CamR4.xyz
#define CamU CamU4.xyz
#define Tint Tint4.xyz
#define Params Params4.xyz
#define Lens Misc4.xy
#define Time Misc4.z
#define Mode Misc4.w
#define Fog vec4(CamF4.w, CamR4.w, CamU4.w, Tint4.w)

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
