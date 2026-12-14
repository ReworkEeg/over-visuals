#version 330

// Hand Shader: рисунки стилей Skybox на руке и предмете (маска рук снята GlowAura).
uniform sampler2D Sampler0;

layout(std140) uniform OvHand {
    vec4 Tint;   // rgb + режим
    vec4 Params; // сила, время, соотношение сторон, высота окна
};

in vec2 texCoord0;
out vec4 fragColor;

#define T Tint.rgb

float hash3(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}
float noise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash3(i), hash3(i + vec3(1, 0, 0)), f.x), mix(hash3(i + vec3(0, 1, 0)), hash3(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash3(i + vec3(0, 0, 1)), hash3(i + vec3(1, 0, 1)), f.x), mix(hash3(i + vec3(0, 1, 1)), hash3(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}
float fbm(vec3 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) { v += a * noise(p); p = p * 2.03 + vec3(1.7, 9.2, 3.1); a *= 0.5; }
    return v;
}
vec3 hue(vec3 c, float shift) {
    const vec3 k = vec3(0.57735);
    float cs = cos(shift);
    return c * cs + cross(k, c) * sin(shift) + k * dot(k, c) * (1.0 - cs);
}

// Те же рисунки, что у стилей Skybox: рука - как окно в анимированное небо.
vec3 aurora(vec3 d, float t) {
    vec3 col = vec3(0.01, 0.015, 0.04) + T * 0.04;
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float y = 0.35 + fi * 0.13 + 0.06 * sin(d.x * 3.0 + t * 0.4 + fi * 2.0);
        float w = fbm(vec3(d.x * 3.0 + fi * 4.0, t * 0.15, fi)) ;
        float band = exp(-pow((d.y - y - w * 0.12) * 14.0, 2.0));
        float rays = 0.6 + 0.4 * sin(d.x * 60.0 + w * 20.0 + t);
        col += mix(T, hue(T, 1.2), fi / 3.0) * band * rays * 0.9;
    }
    float s = step(0.992, hash3(floor(d * 300.0)));
    return col + s * 0.8;
}
vec3 flow(vec3 d, float t) {
    vec3 p = d * 1.6;
    vec3 q = vec3(fbm(p + vec3(0.0, t * 0.12, 0.0)), fbm(p + vec3(5.2, 1.3, t * 0.1)), fbm(p + vec3(2.1, t * 0.08, 7.7)));
    vec3 r = vec3(fbm(p + 3.5 * q + vec3(1.7, 9.2, t * 0.15)), fbm(p + 3.5 * q + vec3(8.3, 2.8, -t * 0.12)), 0.0);
    float f = fbm(p + 3.0 * r.xyx + vec3(t * 0.05));
    float crest = pow(1.0 - abs(sin(f * 9.0 + t * 0.6)), 10.0);
    float smoke = smoothstep(0.25, 0.9, f);
    vec3 col = mix(T, hue(T, -0.5 + q.x * 0.9), clamp(r.x * 1.3, 0.0, 1.0));
    return col * smoke * 1.1 + mix(col, vec3(1.0), 0.45) * crest * (0.7 + smoke * 1.5) + T * 0.08;
}
vec3 caustics(vec3 d, float t) {
    vec2 uv = d.xz / max(0.12, d.y + 0.35) * 2.0;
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
    return mix(T * 0.15, T * 0.4, d.y) + mix(T, vec3(1.0), 0.5) * clamp(v, 0.0, 1.5);
}
vec3 clouds(vec3 d, float t) {
    vec3 sky = mix(mix(T, vec3(1.0, 0.6, 0.4), 0.45), T * 0.25 + vec3(0.02, 0.03, 0.08), smoothstep(-0.05, 0.9, d.y));
    vec2 uv = d.xz / (d.y + 0.15) * 0.8;
    float n = fbm(vec3(uv + vec2(t * 0.06, t * 0.02), t * 0.02));
    float n2 = fbm(vec3(uv * 2.0 - vec2(t * 0.08, 0.0), 3.0));
    float cl = smoothstep(0.45, 0.85, n * 0.8 + n2 * 0.35);
    vec3 ccol = mix(T * 0.35 + 0.05, mix(T, vec3(1.0), 0.7), smoothstep(0.3, 0.9, n2));
    return mix(sky, ccol, cl);
}
vec3 matrix(vec2 uv, float t) {
    vec2 g = uv * vec2(28.0, 18.0);
    vec2 cell = floor(g), f = fract(g);
    float speed = 2.0 + hash3(vec3(cell.x, 1.0, 7.0)) * 5.0;
    float head = fract(t * speed / 18.0 + hash3(vec3(cell.x, 3.0, 1.0)));
    float trail = fract(head - cell.y / 18.0);
    float bright = pow(1.0 - trail, 5.0);
    float seed = hash3(vec3(cell, floor(t * 6.0 * hash3(vec3(cell.x, 9.0, 2.0)) + 1.0)));
    vec2 q = floor(f * vec2(3.0, 5.0));
    float on = step(0.45, hash3(vec3(q + cell * 7.0, seed * 50.0)));
    float inside = step(0.12, f.x) * step(f.x, 0.88) * step(0.08, f.y) * step(f.y, 0.92);
    float v = on * inside * bright;
    return T * v * 1.4 + vec3(1.0) * v * step(trail, 0.03) * 0.8 + T * 0.06;
}
vec3 stars(vec3 d, float t) {
    vec3 col = vec3(0.01, 0.012, 0.03);
    col += T * pow(fbm(d * 2.5 + vec3(t * 0.03)), 3.0) * 1.2 + hue(T, 2.0) * pow(fbm(d * 5.0 - vec3(t * 0.04)), 4.0) * 0.9;
    for (int l = 0; l < 3; l++) {
        float s = 40.0 * (1.0 + float(l) * 0.9);
        vec3 p = d * s;
        vec3 cell = floor(p);
        float h = hash3(cell + float(l) * 31.0);
        if (h > 0.9) {
            vec3 star = cell + 0.5 + (vec3(hash3(cell + 1.0), hash3(cell + 2.0), hash3(cell + 3.0)) - 0.5) * 0.6;
            float tw = 0.6 + 0.4 * sin(t * (1.0 + h * 4.0) + h * 40.0);
            col += mix(vec3(1.0), T, hash3(cell + 9.0) * 0.5) * pow(max(0.0, 1.0 - length(p - star) * 2.2), 6.0) * tw * 1.8;
        }
    }
    return col;
}
vec3 darkness(vec3 d, float t) {
    float f = fbm(d * 2.2 + vec3(t * 0.08, 0.0, -t * 0.06));
    return T * pow(f, 2.0) * 0.9 + vec3(0.01, 0.01, 0.02);
}

void main() {
    vec4 m = texture(Sampler0, texCoord0);
    if (m.a < 0.01) discard;
    int mode = int(Tint.w + 0.5);
    float power = Params.x, t = Params.y, asp = Params.z;
    vec2 uv = vec2(texCoord0.x * asp, texCoord0.y);
    vec3 d = normalize(vec3((texCoord0.x - 0.5) * asp * 1.4, 0.2 + texCoord0.y * 0.9, 1.0));
    vec3 c;
    if (mode == 0) c = aurora(d, t);
    else if (mode == 1) c = flow(d, t);
    else if (mode == 2) c = caustics(d, t);
    else if (mode == 3) c = clouds(d, t);
    else if (mode == 4) c = matrix(uv, t);
    else if (mode == 5) c = stars(d, t);
    else c = darkness(d, t);
    c = c * 1.6 + T * 0.1;
    c = c / (1.0 + max(c.r, max(c.g, c.b)) * 0.3);
    // немного объёма от исходной текстуры руки
    float shade = 0.75 + 0.45 * dot(m.rgb, vec3(0.299, 0.587, 0.114));
    fragColor = vec4(c * shade, m.a * clamp(power, 0.0, 1.0));
}
