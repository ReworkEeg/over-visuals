#version 330

// Chams: рука или тело игрока своим цветом (силуэт и глубина сняты GlowAura).
uniform sampler2D Sampler0; // силуэт с цветом
uniform sampler2D Sampler1; // глубина силуэта
uniform sampler2D Sampler2; // глубина мира

layout(std140) uniform OvChams {
    vec4 First;  // цвет 1, m00
    vec4 Second; // цвет 2, m11
    vec4 Params; // вид, плотность, кромка, время
    vec4 Screen; // ширина, высота, дальняя плоскость, 1 - сравнивать с миром
};

#define EFFECT Params.x
#define POWER Params.y
#define RIM Params.z
#define TIME Params.w

in vec2 texCoord0;
out vec4 fragColor;

float lin(float d) {
    float z = d * 2.0 - 1.0;
    return 2.0 * 0.05 * Screen.z / (Screen.z + 0.05 - z * (Screen.z - 0.05));
}
float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }
vec3 view(vec2 uv) {
    float z = lin(texture(Sampler1, uv).r);
    vec2 n = uv * 2.0 - 1.0;
    return vec3(n.x / First.w * z, n.y / Second.w * z, -z);
}

void main() {
    vec2 uv = texCoord0, px = 1.0 / Screen.xy;
    vec4 m = texture(Sampler0, uv);
    if (m.a < 0.05) discard;
    float d = texture(Sampler1, uv).r;
    // тело закрыто блоком или мобом - красим только то, что видно
    if (Screen.w > 0.5 && lin(d) > lin(texture(Sampler2, uv).r) + 0.06 + lin(d) * 0.004) discard;
    // нормаль из глубины: по ней свет, кромка и отражения
    vec3 p = view(uv);
    vec3 r = view(uv + vec2(px.x, 0.0)) - p, l = p - view(uv - vec2(px.x, 0.0));
    vec3 u = view(uv + vec2(0.0, px.y)) - p, b = p - view(uv - vec2(0.0, px.y));
    vec3 n = normalize(cross(abs(r.z) < abs(l.z) ? r : l, abs(u.z) < abs(b.z) ? u : b) + vec3(0.0, 0.0, 1e-7));
    if (dot(n, -p) < 0.0) n = -n;
    float facing = clamp(dot(n, normalize(-p)), 0.0, 1.0);
    float light = 0.62 + 0.38 * clamp(dot(n, normalize(vec3(-0.35, 0.8, 0.5))), 0.0, 1.0);
    // край силуэта
    float w = max(1.5, Screen.y / 420.0), edge = 0.0;
    for (int i = 0; i < 8; i++) {
        float a = float(i) * 0.7854;
        edge += 1.0 - step(0.05, texture(Sampler0, uv + vec2(cos(a), sin(a)) * px * w).a);
    }
    edge = min(1.0, edge / 3.0);
    float rim = clamp(pow(1.0 - facing, 2.5) + edge, 0.0, 1.0);

    float wave = 0.5 + 0.5 * sin(uv.y * 7.0 + uv.x * 3.0 - TIME * 1.6);
    vec3 A = First.rgb, B = Second.rgb, col;
    float alpha = POWER;
    if (EFFECT > 4.5) {                                                 // серебро: матовый металл с крупными мягкими переливами
        vec2 q = (uv - 0.5) * vec2(Screen.x / Screen.y, 1.0);
        float s = sin(q.x * 4.6 + 1.5 * sin(q.y * 3.1 + TIME * 0.35) + n.x * 1.3 + TIME * 0.22)
                + 0.75 * sin(q.y * 5.4 - q.x * 2.2 + n.y * 1.5 - TIME * 0.30);
        float g = mix(0.30, 0.90, smoothstep(-1.25, 1.45, s)) * (0.80 + 0.26 * light) + edge * RIM * 0.10;
        fragColor = vec4(vec3(clamp(g, 0.0, 1.0)), min(1.0, POWER * 1.18));
        return;
    }
    if (EFFECT < 0.5) col = A * light;                                  // заливка
    else if (EFFECT < 1.5) col = mix(A, B, smoothstep(0.1, 0.9, wave)) * light; // градиент
    else if (EFFECT < 2.5) {                                            // неон: тёмное тело, светящиеся грани
        float t = luma(m.rgb);
        col = mix(A, B, wave) * (0.10 + 0.16 * t + rim * 1.25);
    } else if (EFFECT < 3.5) {                                          // металл: полосы отражений бегут по граням
        vec3 q = reflect(normalize(p), n);
        float s = sin(q.y * 6.0 + q.x * 3.5 + uv.y * 9.0 - TIME * 0.9) * 0.5 + 0.5;
        float band = smoothstep(0.35, 0.65, s);
        col = mix(A * 0.28, mix(A, vec3(1.0), 0.35), band) + B * pow(s, 14.0) * 0.8;
        col *= 0.75 + 0.35 * light;
    } else {                                                            // голограмма: строки и бегущая полоса
        float line = 0.72 + 0.28 * sin(uv.y * Screen.y * 1.6);
        float scan = exp(-pow(fract(uv.y * 0.9 + TIME * 0.12) * 9.0 - 4.5, 2.0));
        col = mix(A, B, uv.y) * (0.45 + 0.75 * luma(m.rgb)) * line + B * scan * 0.7;
        alpha *= 0.9;
    }
    col += mix(mix(A, B, wave), vec3(1.0), 0.55) * rim * RIM * (EFFECT > 1.5 && EFFECT < 2.5 ? 0.9 : 0.55);
    fragColor = vec4(clamp(col, 0.0, 1.0), clamp(max(alpha, rim * RIM), 0.0, 1.0));
}
