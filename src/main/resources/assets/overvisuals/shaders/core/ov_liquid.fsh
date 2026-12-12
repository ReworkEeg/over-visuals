#version 150

// Liquid Glass для интерфейса Over Visuals: скруглённая панель как толстое стекло.
// За панелью видно то, что нарисовано под ней (снимок экрана в Sampler0):
//  - у краёв стекло преломляет картинку как линза (изгиб к центру), середина почти не искажена;
//  - лёгкое матовое размытие, чтобы текст на стекле читался;
//  - радужная дисперсия только в изогнутой кромке;
//  - направленный блик: свет сверху-слева, слабый отражённый снизу-справа.
uniform sampler2D Sampler0;
uniform vec4 Rect;      // x, y (снизу-слева), ширина, высота - в пикселях окна
uniform vec2 Screen;    // размер окна в пикселях
uniform float Radius;   // радиус скругления, пиксели
uniform float Frost;    // радиус матового размытия, пиксели
uniform vec4 Tint;      // цвет подкраски и её сила
uniform vec4 Params;    // x - сила преломления, y - сила блика, z - общая прозрачность, w - масштаб интерфейса

out vec4 fragColor;

float roundedBox(vec2 p, vec2 hsz, float r) {
    vec2 q = abs(p) - hsz + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

vec3 frosted(vec2 uv, float radiusPx) {
    vec2 px = 1.0 / Screen;
    vec3 sum = texture(Sampler0, uv).rgb * 2.0;
    float wsum = 2.0;
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 0.5235988;
        float rr = (i % 2 == 0) ? radiusPx : radiusPx * 0.5;
        sum += texture(Sampler0, uv + vec2(cos(a), sin(a)) * rr * px).rgb;
        wsum += 1.0;
    }
    return sum / wsum;
}

void main() {
    vec2 frag = gl_FragCoord.xy;
    vec2 hsz = Rect.zw * 0.5;
    vec2 pos = frag - (Rect.xy + hsz);
    float r = min(Radius, min(hsz.x, hsz.y));
    float dist = roundedBox(pos, hsz, r);
    float coverage = clamp(0.5 - dist, 0.0, 1.0);
    if (coverage <= 0.001) discard;

    // нормаль к краю (в плоскости экрана)
    vec2 q = abs(pos) - hsz + r;
    vec2 corner = max(q, 0.0);
    vec2 n = length(corner) > 0.0001 ? normalize(corner) : (q.x > q.y ? vec2(1.0, 0.0) : vec2(0.0, 1.0));
    n *= sign(pos + 0.00001);

    float depth = max(-dist, 0.0);
    float shortSide = min(Rect.z, Rect.w);
    float bevel = max(1.0, min(r * 0.9, min(shortSide * 0.32, 34.0 * Params.w)));
    float edge = 1.0 - smoothstep(0.0, bevel, depth);
    float curved = edge * edge;

    // преломление: кромка тянет изображение внутрь, середина чуть увеличивает
    float mag = min(0.03, 3.0 / max(max(hsz.x, hsz.y), 1.0));
    vec2 bend = -n * curved * min(bevel * 0.85, 26.0 * Params.w) - pos * mag * (1.0 - edge);
    bend *= Params.x;
    vec2 uv = (frag + bend) / Screen;
    vec2 lo = 0.5 / Screen, hi = 1.0 - lo;

    vec3 base = frosted(clamp(uv, lo, hi), Frost);
    // дисперсия - только в изогнутой кромке
    vec2 split = n * curved * 1.6 * Params.w / Screen * Params.x;
    if (curved > 0.001) {
        base.r = mix(base.r, texture(Sampler0, clamp(uv + split, lo, hi)).r, curved);
        base.b = mix(base.b, texture(Sampler0, clamp(uv - split, lo, hi)).b, curved);
    }

    // подкраска стекла (для читаемости текста) и лёгкое осветление тела
    vec3 glass = mix(base, Tint.rgb, Tint.a);
    glass += vec3(0.035) * (1.0 - edge);

    // направленный свет по кромке
    vec2 lightDir = normalize(vec2(-0.65, 0.76)); // сверху-слева (ось Y экрана вверх)
    float l = dot(n, lightDir);
    float glint = pow(max(l, 0.0), 3.0) + pow(max(-l, 0.0), 10.0) * 0.18;
    float px = 1.0 * Params.w;
    float lipPos = (depth - px * 0.4) / max(px * 0.9, 0.6);
    float lip = exp(-lipPos * lipPos);
    float reflection = clamp((lip * 0.75 + curved * 0.35) * glint * Params.y, 0.0, 1.0);
    glass = mix(glass, vec3(1.0), reflection);
    // тонкая светлая кайма по всему краю, чтобы форма читалась на любом фоне
    glass = mix(glass, vec3(1.0), lip * 0.12);

    fragColor = vec4(glass, coverage * Params.z);
}
