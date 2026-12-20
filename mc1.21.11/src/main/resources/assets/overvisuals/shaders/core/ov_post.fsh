#version 330

// Шейдеры Over Visuals: свечение, лучи, мягкие тени, размытие фона, резкость и цветокоррекция за один проход.
uniform sampler2D Sampler0; // кадр
uniform sampler2D Sampler1; // глубина

layout(std140) uniform OvPost {
    vec4 Size;
    vec4 P1;
    vec4 P2;
    vec4 P3;
    vec4 Sun;
    vec4 G1;
    vec4 G2;
    vec4 G3;
};
#define InSize Size.xy
#define NearFar Size.zw

in vec2 texCoord0;
out vec4 fragColor;

float lin(float d) {
    float z = d * 2.0 - 1.0;
    return 2.0 * NearFar.x * NearFar.y / (NearFar.y + NearFar.x - z * (NearFar.y - NearFar.x));
}

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

float hash(vec2 p) {
    p = fract(p * vec2(443.897, 441.423));
    p += dot(p, p.yx + 19.19);
    return fract((p.x + p.y) * p.x);
}

const vec2 DISC[12] = vec2[](vec2(-0.326, -0.406), vec2(-0.840, -0.074), vec2(-0.696, 0.457), vec2(-0.203, 0.621),
    vec2(0.962, -0.195), vec2(0.473, -0.480), vec2(0.519, 0.767), vec2(0.185, -0.893), vec2(0.507, 0.064),
    vec2(0.896, 0.412), vec2(-0.322, -0.933), vec2(-0.792, -0.598));

// ---------- Ground Shader: мокрая земля и лужи с отражениями (экранные отражения по глубине) ----------
float gnoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

vec3 viewPos(vec2 uv, float d) {
    float z = lin(d);
    vec2 ndc = uv * 2.0 - 1.0;
    return vec3(ndc.x / G1.z * z, ndc.y / G1.w * z, -z);
}

vec2 toScreen(vec3 p) {
    return vec2(p.x * G1.z / -p.z, p.y * G1.w / -p.z) * 0.5 + 0.5;
}

// нормаль по соседним пикселям: берём ближайшего соседа с каждой стороны - без «искр» на краях блоков
vec3 viewNormal(vec2 uv, vec3 vp, vec2 px) {
    vec3 r = viewPos(uv + vec2(px.x, 0.0), texture(Sampler1, uv + vec2(px.x, 0.0)).r) - vp;
    vec3 l = vp - viewPos(uv - vec2(px.x, 0.0), texture(Sampler1, uv - vec2(px.x, 0.0)).r);
    vec3 u = viewPos(uv + vec2(0.0, px.y), texture(Sampler1, uv + vec2(0.0, px.y)).r) - vp;
    vec3 dn = vp - viewPos(uv - vec2(0.0, px.y), texture(Sampler1, uv - vec2(0.0, px.y)).r);
    vec3 dx = abs(r.z) < abs(l.z) ? r : l;
    vec3 dy = abs(u.z) < abs(dn.z) ? u : dn;
    return normalize(cross(dx, dy));
}

// рябь: несколько слоёв капель с кругами
vec2 ripples(vec2 p, float t) {
    vec2 g = vec2(0.0);
    for (int layer = 0; layer < 2; layer++) {
        vec2 q = p * (2.0 + float(layer) * 1.3) + float(layer) * 7.3;
        vec2 cell = floor(q), f = fract(q) - 0.5;
        float tt = fract(t * (0.8 + float(layer) * 0.3) + hash(cell + 3.1));
        vec2 c = (vec2(hash(cell + 1.7), hash(cell + 5.3)) - 0.5) * 0.5;
        vec2 dv = f - c;
        float r = length(dv);
        float front = tt * 0.55;
        float ring = sin((r - front) * 42.0) * smoothstep(0.08, 0.0, abs(r - front)) * (1.0 - tt);
        g += normalize(dv + 0.0001) * ring;
    }
    return g;
}

vec3 ground(vec2 uv, vec3 col, float d, vec2 px) {
    float strength = G1.x, puddles = G1.y;
    if (strength < 0.001 || d >= 0.99999) return col;
    vec3 vp = viewPos(uv, d);
    float dist = -vp.z;
    if (dist > 90.0) return col;
    // нормаль по глубине нужна только чтобы понять, что поверхность горизонтальная
    vec3 n = normalize(cross(dFdx(vp), dFdy(vp)) + vec3(0.0, 0.0, 1e-6));
    if (dot(n, -vp) < 0.0) n = -n;
    float cp = cos(G2.x), sp = sin(G2.x);
    vec3 upv = vec3(0.0, cp, sp);
    float flatK = smoothstep(0.86, 0.97, dot(n, upv));
    if (flatK < 0.01) return col;
    // точка в мире: лужи и рябь привязаны к блокам и не плывут за камерой
    float wy = cp * vp.y + sp * vp.z, wz0 = -sp * vp.y + cp * vp.z;
    float cy = cos(G2.y), sy = sin(G2.y);
    vec3 wp = vec3(-cy * vp.x + sy * wz0, wy, -sy * vp.x - cy * wz0) + G3.xyz;
    // лужи: мягкие пятна по шуму
    float nz = gnoise(wp.xz * 0.19) * 0.7 + gnoise(wp.xz * 0.6 + 13.0) * 0.3;
    float edge = 1.0 - puddles * 0.75;
    float puddle = smoothstep(edge - 0.06, edge + 0.1, nz);
    // вода (озёра, реки) - всегда «лужа»: узнаём по синеве плоской поверхности
    float waterK = smoothstep(0.05, 0.16, col.b - max(col.r, col.g * 0.92)) * flatK;
    puddle = max(puddle, waterK);
    float wet = mix(0.45, 1.0, puddle) * flatK;
    // нормаль: ровно вверх (без шума от глубины), плюс спокойная рябь
    vec3 nn = upv;
    float ring = 0.0;
    if (G2.z > 0.001) {
        vec2 g = ripples(wp.xz, G2.w) * 0.035 * G2.z * (0.35 + puddle * 0.65);
        nn = normalize(nn + vec3(g.x, 0.0, g.y));
        ring = clamp(length(g) * 14.0, 0.0, 1.0) * puddle;
    }
    // тёмная мокрая кайма вокруг лужи
    float rimK = smoothstep(edge - 0.16, edge - 0.05, nz) * (1.0 - puddle) * flatK;
    vec3 v = normalize(vp);
    vec3 r = reflect(v, nn);
    // марш луча по экрану: шаг растёт с расстоянием, потом уточнение пополам
    vec3 p = vp + upv * 0.04;
    float stepLen = 0.2 + dist * 0.015;
    vec2 hitUv = vec2(-1.0);
    float travel = 0.0;
    for (int i = 0; i < 36; i++) {
        p += r * stepLen;
        travel += stepLen;
        stepLen *= 1.1;
        if (p.z > -0.05) break;
        vec2 s = toScreen(p);
        if (s.x < 0.0 || s.y < 0.0 || s.x > 1.0 || s.y > 1.0) break;
        float dz = -p.z - lin(texture(Sampler1, s).r);
        if (dz > 0.0 && dz < stepLen * 2.0 + 0.3) {
            vec3 a = p - r * stepLen, b = p;
            for (int k = 0; k < 5; k++) {
                vec3 m = (a + b) * 0.5;
                if (-m.z > lin(texture(Sampler1, toScreen(m)).r)) b = m; else a = m;
            }
            hitUv = toScreen(b);
            break;
        }
    }
    // небо для лучей, ушедших вверх: средний цвет верхнего края кадра
    // цвет неба приходит из игры (G3.w: RGB, упакованный в одно число) - работает и когда смотришь под ноги
    float pk = G3.w;
    vec3 skyc = vec3(floor(pk / 65536.0), mod(floor(pk / 256.0), 256.0), mod(pk, 256.0)) / 255.0;
    vec3 refl = skyc * 1.2; // гладь отражает небо светлее, чем мокрый камень
    float conf = 0.6;
    if (hitUv.x >= 0.0) {
        // мягкое отражение: на сырой земле сильнее размыто, в лужах почти чёткое
        float bl = mix(3.5, 1.0, puddle);
        vec2 o = px * bl;
        vec3 h = texture(Sampler0, hitUv).rgb * 0.4
               + (texture(Sampler0, hitUv + vec2(o.x, o.y)).rgb + texture(Sampler0, hitUv + vec2(-o.x, o.y)).rgb
               +  texture(Sampler0, hitUv + vec2(o.x, -o.y)).rgb + texture(Sampler0, hitUv + vec2(-o.x, -o.y)).rgb) * 0.15;
        // у краёв экрана и на дальних попаданиях плавно уходим в небо - без резких обрывов
        vec2 e = abs(hitUv - 0.5) * 2.0;
        float f = (1.0 - smoothstep(0.75, 1.0, max(e.x, e.y))) * (1.0 - smoothstep(25.0, 60.0, travel));
        refl = mix(skyc, h, f);
        conf = mix(0.6, 1.0, f);
    }
    // Френель воды
    float fres = 0.04 + 0.96 * pow(1.0 - max(dot(-v, nn), 0.0), 5.0);
    float k = wet * strength * mix(0.55, 1.0, puddle) * (0.25 + 0.75 * fres) * conf * smoothstep(90.0, 55.0, dist) * 1.35;
    // сверху (под ногами) Френель почти ноль - но лужа всё равно видна как тёмная гладь с небом
    k = max(k, puddle * flatK * strength * 0.6 * smoothstep(90.0, 55.0, dist));
    k = clamp(k, 0.0, 0.9);
    // мокрое чуть темнее, в лужах лёгкий холодный оттенок
    vec3 damp = col * mix(1.0, 0.8, wet * strength) * mix(1.0, 0.82, puddle * strength);
    damp = mix(damp, damp * vec3(0.93, 0.97, 1.03), puddle * strength);
    damp *= 1.0 - rimK * 0.25 * strength;
    vec3 outc = mix(damp, refl, k);
    // блики колец от капель
    return outc + vec3(0.9, 0.95, 1.0) * ring * 0.18 * strength;
}

void main() {
    vec2 uv = texCoord0;
    vec2 px = 1.0 / InSize;
    float bloom = P1.x, rays = P1.y, ao = P1.z, dof = P1.w;
    float vib = P2.x, contrast = P2.y, sharp = P2.z, vig = P2.w;
    float chroma = P3.x, grain = P3.y, warm = P3.z, time = P3.w;

    vec3 col;
    if (chroma > 0.001) {
        vec2 dir = (uv - 0.5) * chroma * 0.008;
        col = vec3(texture(Sampler0, uv + dir).r, texture(Sampler0, uv).g, texture(Sampler0, uv - dir).b);
    } else col = texture(Sampler0, uv).rgb;

    float d = texture(Sampler1, uv).r;
    bool sky = d >= 0.99999;
    float ld = lin(d);
    col = ground(uv, col, d, px);

    // резкость (до остальных эффектов)
    if (sharp > 0.001) {
        vec3 n = texture(Sampler0, uv + vec2(px.x, 0)).rgb + texture(Sampler0, uv - vec2(px.x, 0)).rgb
               + texture(Sampler0, uv + vec2(0, px.y)).rgb + texture(Sampler0, uv - vec2(0, px.y)).rgb;
        col = clamp(col + (col * 4.0 - n) * 0.22 * sharp, 0.0, 1.0);
    }

    // размытие фона по глубине (DOF): резкость там, куда смотрит прицел
    if (dof > 0.001) {
        float fd = lin(texture(Sampler1, vec2(0.5)).r);
        float coc = sky ? 1.0 : clamp(abs(ld - fd) / max(fd * 0.8, 2.0), 0.0, 1.0);
        coc *= dof;
        if (coc > 0.02) {
            vec3 acc = col;
            float r = coc * 7.0;
            for (int i = 0; i < 12; i++) acc += texture(Sampler0, uv + DISC[i] * px * r).rgb;
            col = mix(col, acc / 13.0, clamp(coc * 1.4, 0.0, 1.0));
        }
    }

    // мягкие тени в углах и щелях (AO по глубине)
    if (ao > 0.001 && !sky) {
        float occ = 0.0;
        float rad = clamp(24.0 / ld, 2.0, 18.0);
        float rot = hash(uv * InSize) * 6.2831;
        mat2 m = mat2(cos(rot), -sin(rot), sin(rot), cos(rot));
        for (int i = 0; i < 12; i++) {
            vec2 o = m * DISC[i] * px * rad;
            float sd = lin(texture(Sampler1, uv + o).r);
            float diff = ld - sd;
            occ += smoothstep(0.03 * ld * 0.1 + 0.02, 0.6, diff) * (1.0 - smoothstep(1.0, 3.0, diff));
        }
        occ /= 12.0;
        col *= 1.0 - occ * 0.6 * ao;
    }

    // свечение ярких мест (bloom)
    if (bloom > 0.001) {
        vec3 acc = vec3(0.0);
        float rot = hash(uv * InSize + 7.0) * 6.2831;
        mat2 m = mat2(cos(rot), -sin(rot), sin(rot), cos(rot));
        for (int ring = 1; ring <= 2; ring++) {
            float r = float(ring) * 9.0;
            for (int i = 0; i < 12; i++) {
                vec3 c = texture(Sampler0, uv + m * DISC[i] * px * r).rgb;
                acc += max(c - 0.62, 0.0) / float(ring);
            }
        }
        col += acc / 18.0 * bloom * 2.2;
    }

    // лучи солнца/луны (god rays): свет от светила пробивается сквозь листву и блоки
    if (rays > 0.001 && Sun.z > 0.001) {
        vec2 asp = vec2(InSize.x / InSize.y, 1.0);
        vec2 delta = (uv - Sun.xy) / 48.0;
        vec2 c = uv - delta * hash(uv * InSize + time * 13.0);
        float illum = 0.0, decay = 1.0;
        for (int i = 0; i < 48; i++) {
            c -= delta;
            vec2 cc = clamp(c, vec2(0.001), vec2(0.999));
            if (texture(Sampler1, cc).r >= 0.99999) {
                float r = length((c - Sun.xy) * asp);
                illum += (exp(-r * 4.5) * 1.5 + max(luma(texture(Sampler0, cc).rgb) - 0.55, 0.0) * 0.5) * decay;
            }
            decay *= 0.968;
        }
        illum /= 48.0;
        vec3 tint = Sun.w > 0.5 ? vec3(0.55, 0.65, 1.0) : vec3(1.0, 0.80, 0.52);
        float rs = length((uv - Sun.xy) * asp);
        col += tint * illum * rays * Sun.z * 3.3;
        // мягкое сияние вокруг светила
        col += tint * exp(-rs * 6.0) * (sky ? 0.18 : 0.07) * rays * Sun.z;
    }

    // цвет: тёплый свет, контраст, сочность
    col *= vec3(1.0 + warm * 0.10, 1.0 + warm * 0.03, 1.0 - warm * 0.10);
    col = (col - 0.5) * (1.0 + contrast) + 0.5;
    float l = luma(col);
    float sat = max(col.r, max(col.g, col.b)) - min(col.r, min(col.g, col.b));
    col = mix(vec3(l), col, 1.0 + vib * (1.0 - sat));

    // виньетка и плёночное зерно
    vec2 q = uv - 0.5;
    q.x *= InSize.x / InSize.y;
    col *= mix(1.0, smoothstep(1.05, 0.25, length(q)), vig);
    if (grain > 0.001) col += (hash(uv * InSize + time * 61.0) - 0.5) * 0.09 * grain;

    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
