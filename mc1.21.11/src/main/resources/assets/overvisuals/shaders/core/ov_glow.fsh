#version 330

// Сборка ауры за один проход: чёткая маска силуэта + узкое и широкое размытие расширенной маски.
// Свечение рисуется только снаружи силуэта, поэтому сами руки и предметы остаются резкими.
// Smoke > 0: внешний ореол превращается в дым того же цвета - клубится и поднимается вверх.
// Яркая кромка у края остаётся ровной.
uniform sampler2D Sampler0; // маска, полное разрешение
uniform sampler2D Sampler1; // узкое размытие (яркая зона у края)
uniform sampler2D Sampler2; // широкое размытие (мягкий ореол)

layout(std140) uniform OvGlow {
    vec4 ParamA;
    vec4 ParamB;
};
#define GlowColor ParamA
#define Strength ParamB.x
#define Smoke ParamB.y
#define Time ParamB.z
#define Aspect ParamB.w

in vec2 texCoord0;
out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.02 + vec2(3.1, 1.7);
        a *= 0.5;
    }
    return v;
}

void main() {
    float mask = texture(Sampler0, texCoord0).a;
    float nearG = texture(Sampler1, texCoord0).r;
    vec2 uvWide = texCoord0;
    float smokeN = 0.5;
    vec2 q = vec2(0.5);
    if (Smoke > 0.0) {
        // дым поднимается вверх и закручивается (искажение координат шумом)
        vec2 p = texCoord0 * vec2(Aspect, 1.0) * 5.0;
        float t = Time;
        q = vec2(fbm(p + vec2(0.0, -t * 0.55)), fbm(p + vec2(5.2, 1.3 - t * 0.45)));
        smokeN = fbm(p * 1.3 + q * 2.6 + vec2(t * 0.12, -t * 0.7));
        uvWide += ((q - 0.5) * vec2(0.045, 0.03) - vec2(0.0, 0.04 * smokeN)) * Smoke;
    }
    float wideG = texture(Sampler2, uvWide).r;
    float wisps = mix(1.0, 0.15 + 1.6 * smoothstep(0.32, 0.72, smokeN), Smoke);
    // плавное насыщение: у края почти непрозрачно, дальше - мягкий экспоненциальный спад
    float energy = (nearG * 1.7 + wideG * 2.8 * wisps) * Strength;
    float glow = 1.0 - exp(-energy * 1.5);
    float alpha = glow * (1.0 - mask);
    if (alpha < 0.003) discard;
    // цвет один; клубы дыма чуть светлее и темнее по плотности, у самого края свет горячее
    vec3 base = GlowColor.rgb * mix(1.0, 0.8 + 0.4 * smokeN, Smoke);
    float hot = smoothstep(0.35, 0.95, nearG);
    vec3 col = mix(base, vec3(1.0), hot * 0.55);
    fragColor = vec4(col, alpha * GlowColor.a);
}
