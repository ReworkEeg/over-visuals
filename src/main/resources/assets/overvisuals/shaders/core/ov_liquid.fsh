#version 150

// Liquid Glass для интерфейса Over Visuals: панель как толстое стекло со скруглённой кромкой.
// Под стеклом виден снимок экрана (Sampler0): кромка преломляет его как линза, есть дисперсия, матовость, блики.
uniform sampler2D Sampler0;
uniform vec4 Rect;      // x, y (снизу-слева), ширина, высота - в пикселях окна
uniform vec2 Screen;    // размер окна в пикселях
uniform float Radius;   // радиус скругления, пиксели
uniform float Frost;    // радиус матового размытия, пиксели
uniform vec4 Tint;      // цвет подкраски и её сила
uniform vec4 Params;    // x - сила преломления, y - сила блика, z - общая прозрачность, w - масштаб интерфейса
uniform vec2 Extra;     // x - плазменные разводы 0..1, y - фаза времени 0..1 (период 20 минут)
#define Plasma Extra.x
#define GPhase Extra.y
vec2 hsz;
vec2 pos;

out vec4 fragColor;

float roundedBox(vec2 p, vec2 hsz, float r) {
    vec2 q = abs(p) - hsz + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

vec3 tex(vec2 uv) {
    vec2 lo = 0.5 / Screen;
    return texture(Sampler0, clamp(uv, lo, 1.0 - lo)).rgb;
}

// матовое размытие: спираль из 16 выборок (золотой угол), веса гаусса
vec3 frosted(vec2 uv, float radiusPx) {
    vec3 sum = tex(uv);
    if (radiusPx < 0.5) return sum;
    vec2 px = 1.0 / Screen;
    float ws = 1.0;
    for (int i = 1; i <= 16; i++) {
        float f = float(i) / 16.0;
        float a = float(i) * 2.39996;
        float w = exp(-2.2 * f);
        sum += tex(uv + vec2(cos(a), sin(a)) * sqrt(f) * radiusPx * px) * w;
        ws += w;
    }
    return sum / ws;
}

vec3 saturate3(vec3 c, float s) {
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    return mix(vec3(l), c, s);
}

void main() {
    Screen = vec2(textureSize(Sampler0, 0));
    hsz = box.xy;
    pos = localPos;
    vec2 frag = gl_FragCoord.xy;
    float r = min(Radius, min(hsz.x, hsz.y));
    float dist = roundedBox(pos, hsz, r);
    float coverage = clamp(0.5 - dist, 0.0, 1.0);
    if (coverage <= 0.001) discard;

    // нормаль к краю в плоскости экрана
    vec2 q = abs(pos) - hsz + r;
    vec2 corner = max(q, 0.0);
    vec2 n = length(corner) > 0.0001 ? normalize(corner) : (q.x > q.y ? vec2(1.0, 0.0) : vec2(0.0, 1.0));
    n *= sign(pos + 0.00001);

    float scale = Params.w;
    float depth = max(-dist, 0.0);
    float shortSide = min(hsz.x, hsz.y) * 2.0;
    // толщина скруглённой кромки: стекло как линза с круглым профилем
    float thick = max(2.0, min(max(r, 6.0 * scale) * 1.15, min(shortSide * 0.36, 44.0 * scale)));
    float t = clamp(depth / thick, 0.0, 1.0);
    float u = 1.0 - t;
    float slope = min(u / sqrt(max(1.0 - u * u, 0.0025)), 7.0); // наклон поверхности: у края круто, в середине плоско
    float rim = u * u * u;

    // преломление: кромка сильно тянет картинку внутрь, середина слегка увеличивает (как толстая линза)
    float refr = Params.x;
    float mag = min(0.035, 3.5 / max(max(hsz.x, hsz.y), 1.0));
    vec2 bend = (-n * slope * thick * 0.22 - pos * mag * t) * refr;
    vec2 uv = (frag + bend) / Screen;

    vec3 base = frosted(uv, Frost);
    // радужная дисперсия в изогнутой кромке
    if (rim > 0.002 && refr > 0.0) {
        vec2 split = n * slope * 1.4 * scale * refr / Screen;
        float k = clamp(slope / 3.0, 0.0, 1.0);
        base.r = mix(base.r, tex(uv + split).r, k);
        base.b = mix(base.b, tex(uv - split).b, k);
    }

    // «вибрантность»: стекло делает фон чуть сочнее и светлее
    base = saturate3(base, 1.35) * 1.03 + 0.015;
    vec3 glass = mix(base, Tint.rgb, Tint.a);

    // мягкий свет сверху внутри стекла
    float vy = pos.y / max(hsz.y, 1.0); // -1 низ .. 1 верх
    glass += vec3(0.07) * smoothstep(-0.1, 1.0, vy) * Params.y;

    // френелевский блик по кромке: свет сверху-слева, слабое отражение снизу-справа
    vec2 lightDir = normalize(vec2(-0.6, 0.8));
    float l = dot(n, lightDir);
    float spec = pow(max(l, 0.0), 1.6) + 0.45 * pow(max(-l, 0.0), 2.5);
    glass = mix(glass, vec3(1.0), clamp(rim * (0.18 + 0.82 * spec) * 0.6 * Params.y, 0.0, 1.0));
    // тонкая яркая линия по самому краю
    float px = max(0.75, scale * 0.9);
    float lipPos = (depth - px * 0.35) / px;
    float lip = exp(-lipPos * lipPos);
    glass = mix(glass, vec3(1.0), clamp(lip * (0.16 + 0.7 * spec) * Params.y, 0.0, 1.0));
    // тень толщины стекла у нижней кромки
    glass *= 1.0 - 0.12 * rim * max(-n.y, 0.0);

    // плазменные разводы (меню): тонкие переливающиеся струи внутри стекла и белое свечение по внутренней кромке
    if (Plasma > 0.001) {
        float T = GPhase * 6.2831853;
        vec2 p = pos / (70.0 * scale);
        vec2 w = p + 0.75 * vec2(sin(p.y * 1.3 + sin(T * 40.0)), cos(p.x * 1.1 + cos(T * 30.0)));
        w += 0.45 * vec2(sin(w.y * 2.1 - sin(T * 50.0) * 1.5), cos(w.x * 1.9 + cos(T * 60.0) * 1.5));
        float f = sin(w.x * 1.6 + w.y * 1.2 + sin(T * 20.0));
        float g = sin(w.x * 2.7 - w.y * 2.2 + cos(T * 25.0) * 2.0);
        float streak = pow(1.0 - abs(f), 7.0) + 0.55 * pow(1.0 - abs(g), 10.0);
        vec3 film = 0.5 + 0.5 * cos(6.2831853 * (vec3(0.0, 0.33, 0.67) + f * 0.35 + g * 0.2 + GPhase * 20.0));
        vec3 ink = mix(vec3(1.0), film, 0.55) * mix(vec3(1.0), Tint.rgb * 2.0 + 0.4, 0.25);
        float inner = clamp(1.0 - depth / max(4.0, min(hsz.x, hsz.y) * 0.35), 0.0, 1.0);
        float fade = 0.35 + 0.65 * inner; // ближе к краям разводы заметнее
        glass += ink * streak * 0.19 * fade * Plasma;
        glass += mix(film, vec3(1.0), 0.5) * 0.06 * (0.5 + 0.5 * f) * Plasma;
        // широкое белое свечение кромки изнутри (как у толстого жидкого стекла)
        glass = mix(glass, vec3(1.0), pow(inner, 3.0) * 0.22 * Plasma);
    }

    fragColor = vec4(glass, coverage * Params.z);
}
