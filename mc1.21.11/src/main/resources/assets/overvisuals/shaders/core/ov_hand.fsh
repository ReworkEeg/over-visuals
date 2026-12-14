#version 330

// Hand Shader: перелив поверх рук и предмета (маска рук снята GlowAura).
uniform sampler2D Sampler0;

layout(std140) uniform OvHand {
    vec4 Tint;   // rgb + режим
    vec4 Params; // сила, время, соотношение сторон, высота окна
};

in vec2 texCoord0;
out vec4 fragColor;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) { v += a * noise(p); p *= 2.03; a *= 0.5; }
    return v;
}
vec3 hsv(float h, float s, float v) {
    vec3 k = clamp(abs(mod(h * 6.0 + vec3(0, 4, 2), 6.0) - 3.0) - 1.0, 0.0, 1.0);
    return v * mix(vec3(1.0), k, s);
}

void main() {
    vec4 m = texture(Sampler0, texCoord0);
    if (m.a < 0.01) discard;
    float mode = Tint.w, power = Params.x, t = Params.y;
    vec2 p = vec2(texCoord0.x * Params.z, texCoord0.y);
    float shade = 0.55 + 0.6 * dot(m.rgb, vec3(0.299, 0.587, 0.114));
    vec3 c;
    float a = power;
    if (mode < 0.5) {            // радуга
        c = hsv(fract(p.x * 0.8 + p.y * 0.4 - t * 0.25), 0.75, 1.0);
    } else if (mode < 1.5) {     // цвет темы с переливом
        float w = 0.5 + 0.5 * sin(p.x * 6.0 - p.y * 4.0 + t * 2.5);
        c = mix(Tint.rgb * 0.55, mix(Tint.rgb, vec3(1.0), 0.35), w);
    } else if (mode < 2.5) {     // галактика
        vec2 q = p * 3.0 + vec2(t * 0.05, t * 0.03);
        float n = fbm(q);
        c = mix(vec3(0.05, 0.02, 0.15), vec3(0.45, 0.15, 0.75), n);
        c = mix(c, vec3(0.1, 0.5, 0.9), smoothstep(0.55, 0.85, fbm(q * 1.7 + 4.0)));
        float star = step(0.985, hash(floor(p * 220.0)));
        c += star * (0.6 + 0.4 * sin(t * 6.0 + hash(floor(p * 220.0)) * 30.0));
        shade = 1.0;
        a = min(1.0, power * 1.25);
    } else if (mode < 3.5) {     // хром
        float band = sin(p.y * 18.0 + p.x * 6.0) * 0.5 + 0.5;
        c = mix(vec3(0.25, 0.27, 0.3), vec3(0.95), band);
        float sweep = smoothstep(0.08, 0.0, abs(fract(p.x * 0.6 + p.y * 0.4 - t * 0.35) - 0.5));
        c += sweep * 0.8;
    } else if (mode < 4.5) {     // голограмма
        float scan = 0.65 + 0.35 * sin(texCoord0.y * Params.w * 0.5 - t * 8.0);
        float flick = 0.9 + 0.1 * sin(t * 37.0);
        float edge = 0.0;
        vec2 px = vec2(1.0 / (Params.w * Params.z), 1.0 / Params.w) * 3.0;
        edge += 1.0 - texture(Sampler0, texCoord0 + vec2(px.x, 0)).a;
        edge += 1.0 - texture(Sampler0, texCoord0 - vec2(px.x, 0)).a;
        edge += 1.0 - texture(Sampler0, texCoord0 + vec2(0, px.y)).a;
        edge += 1.0 - texture(Sampler0, texCoord0 - vec2(0, px.y)).a;
        c = Tint.rgb * scan * flick + Tint.rgb * clamp(edge, 0.0, 1.0) * 1.5;
        shade = 1.0;
        a = power * (0.55 + 0.45 * clamp(edge, 0.0, 1.0));
    } else {                     // огонь
        vec2 q = vec2(p.x * 4.0, p.y * 3.0 + t * 1.6);
        float n = fbm(q) * 1.2 - (1.0 - texCoord0.y) * 0.35;
        c = mix(vec3(0.6, 0.05, 0.0), vec3(1.0, 0.55, 0.05), smoothstep(0.2, 0.7, n));
        c = mix(c, vec3(1.0, 0.95, 0.6), smoothstep(0.65, 0.95, n));
        shade = 1.0;
    }
    fragColor = vec4(c * shade, m.a * clamp(a, 0.0, 1.0));
}
