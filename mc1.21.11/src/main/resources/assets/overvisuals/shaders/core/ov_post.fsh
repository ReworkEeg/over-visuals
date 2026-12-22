#version 330

// Шейдеры Over Visuals: свечение, лучи, мягкие тени, размытие фона, резкость и цветокоррекция за один проход.
uniform sampler2D Sampler0; // кадр
uniform sampler2D Sampler1; // глубина
uniform sampler2D Sampler2; // перевёрнутая копия игрока и мобов

layout(std140) uniform OvPost {
    vec4 Size;
    vec4 P1;
    vec4 P2;
    vec4 P3;
    vec4 Sun;
    vec4 G1;
    vec4 G2;
    vec4 G3;
    vec4 G4;
    vec4 G5;
    vec4 S1;
    vec4 S2;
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

// направление: взгляд -> мир и обратно (поворот камеры)
vec3 toWorld(vec3 v) {
    float cp = cos(G2.x), sp = sin(G2.x), cy = cos(G2.y), sy = sin(G2.y);
    float z = -sp * v.y + cp * v.z;
    return vec3(-cy * v.x + sy * z, cp * v.y + sp * v.z, -sy * v.x - cy * z);
}
vec3 toView(vec3 w) {
    float cp = cos(G2.x), sp = sin(G2.x), cy = cos(G2.y), sy = sin(G2.y);
    float z = sy * w.x - cy * w.z;
    return vec3(-cy * w.x - sy * w.z, cp * w.y - sp * z, sp * w.y + cp * z);
}

vec3 skyColor() { return vec3(floor(G3.w / 65536.0), mod(floor(G3.w / 256.0), 256.0), mod(G3.w, 256.0)) / 255.0; }
vec3 sunTint() { return mix(vec3(1.0, 0.93, 0.80), vec3(1.0, 0.58, 0.30), S2.x); }

// небо для отражений: облака плывут, солнце даёт блик
vec3 reflectedSky(vec3 r, vec3 wp, float clouds, int q) {
    vec3 c = mix(skyColor(), vec3(luma(skyColor())), 0.3) * 1.12;
    c = mix(c, sunTint() * 0.75, S2.x * 0.45 * smoothstep(0.9, 0.1, r.y));
    if (clouds > 0.5 && r.y > 0.04) {
        vec2 o = wp.xz * 0.02 + r.xz / r.y * 1.6 + vec2(P3.w * 0.02, 0.0);
        float n = gnoise(o) * 0.6 + gnoise(o * 2.3 + 5.0) * 0.4;
        if (q > 0) n = n * 0.85 + gnoise(o * 4.6 + 9.0) * 0.15;
        c = mix(c, vec3(luma(c) * 1.25 + 0.06), smoothstep(0.48, 0.75, n) * 0.75 * smoothstep(0.04, 0.3, r.y));
    }
    float s = max(dot(r, S1.xyz), 0.0);
    return c + sunTint() * (pow(s, 600.0) * 2.5 + pow(s, 40.0) * 0.25) * S2.w;
}

// рябь: слои капель, каждый круг появляется в новом месте
vec2 ripples(vec2 p, float t, int layers) {
    vec2 g = vec2(0.0);
    for (int layer = 0; layer < 3; layer++) {
        if (layer >= layers) break;
        float fl = float(layer);
        vec2 q = p * (1.7 + fl * 0.9) / max(G5.z, 0.3) + fl * 7.3;
        vec2 cell = floor(q), f = fract(q) - 0.5;
        float h = hash(cell * 0.137 + fl + 3.1);
        float tt = t * G5.y * (0.7 + h * 0.6) + h * 17.0, cyc = floor(tt);
        tt -= cyc;
        if (hash(cell * 0.219 + cyc * 0.071 + 0.5) > G5.x) continue;
        vec2 c = (vec2(hash(cell * 0.171 + cyc * 0.113 + 1.7), hash(cell * 0.193 + cyc * 0.127 + 5.3)) - 0.5) * 0.45;
        vec2 dv = f - c;
        float r = length(dv);
        float ring = sin((r - tt * 0.3) * 55.0) * smoothstep(0.075, 0.0, abs(r - tt * 0.3)) * (1.0 - tt) * smoothstep(0.5, 0.4, max(abs(f.x), abs(f.y)));
        g += dv / (r + 0.0001) * ring;
    }
    return g;
}

// raw - кадр как есть (по нему узнаём воду), light - солнечный свет
vec3 ground(vec2 uv, vec3 raw, vec3 light, float d, vec2 px) {
    vec3 col = raw * light;
    float strength = G1.x, puddles = G1.y;
    if (max(strength, S2.z) < 0.001 || d >= 0.99999) return col;
    vec3 vp = viewPos(uv, d);
    float dist = -vp.z;
    if (dist > 90.0) return col;
    // качество: 0 - быстро, 1 - обычно, 2 - красиво; лишнюю работу не делаем там, где её всё равно не видно
    int q = int(G5.w * 0.5);
    float clouds = mod(G5.w, 2.0);
    // нормаль по глубине нужна только чтобы понять, что поверхность горизонтальная
    vec3 n = normalize(cross(dFdx(vp), dFdy(vp)) + vec3(0.0, 0.0, 1e-6));
    if (dot(n, -vp) < 0.0) n = -n;
    float cp = cos(G2.x), sp = sin(G2.x);
    vec3 upv = vec3(0.0, cp, sp);
    float flatK = smoothstep(0.86, 0.97, dot(n, upv));
    if (flatK < 0.01) return col;
    // точка в мире: лужи и рябь привязаны к блокам и не плывут за камерой
    vec3 wp = toWorld(vp) + G3.xyz;
    // лужи: мягкие пятна по шуму
    float nz = gnoise(wp.xz * 0.19) * 0.7 + gnoise(wp.xz * 0.6 + 13.0) * 0.3;
    float edge = 1.0 - puddles * 0.75;
    float puddle = smoothstep(edge - 0.06, edge + 0.1, nz);
    // вода (озёра, реки) - всегда «лужа»: узнаём по синеве плоской поверхности
    float waterK = smoothstep(0.05, 0.16, raw.b - max(raw.r, raw.g * 0.92)) * flatK;
    if (strength < 0.001) { puddle = 0.0; nz = 0.0; } // Ground Shader выключен: отражает только вода
    strength = max(strength, waterK * S2.z);
    if (strength < 0.001) return col;
    puddle = max(puddle, waterK);
    float wet = mix(0.45, 1.0, puddle) * flatK;
    // нормаль: ровно вверх (без шума от глубины), плюс спокойная рябь
    vec3 nn = upv;
    float ring = 0.0;
    vec2 g = vec2(0.0);
    if (waterK > 0.01) { // спокойные волны на воде
        float a = P3.w * 1.3;
        g += vec2(sin(wp.x * 2.2 + a) + sin(wp.z * 3.1 - a * 1.3), cos(wp.z * 2.5 + a * 0.9) + sin(wp.x * 3.7 + a * 1.6)) * 0.011 * waterK;
        nn = normalize(nn + toView(vec3(g.x, 0.0, g.y)));
    }
    if (G2.z > 0.001 && dist < 32.0 && (q > 1 || puddle > 0.02)) {
        g += ripples(wp.xz, G2.w, q > 0 ? 3 : 2) * 0.05 * G2.z * (0.35 + puddle * 0.65) * smoothstep(32.0, 18.0, dist);
        nn = normalize(upv + toView(vec3(g.x, 0.0, g.y)));
        ring = clamp(length(g) * 12.0, 0.0, 1.0) * mix(0.35, 1.0, puddle) * (1.0 - waterK * 0.6);
    }
    // тёмная мокрая кайма вокруг лужи
    float rimK = smoothstep(edge - 0.16, edge - 0.05, nz) * (1.0 - puddle) * flatK;
    vec3 v = normalize(vp);
    vec3 r = reflect(v, nn);
    // марш луча по экрану: только там, где отражение заметно (лужи и вода), шаг растёт, потом уточнение пополам
    vec2 hitUv = vec2(-1.0);
    float travel = 0.0;
    if ((puddle > 0.05 || q > 1) && dist < 34.0 + float(q) * 22.0) {
        vec3 p = vp + upv * 0.04;
        float grow = q == 0 ? 1.3 : q == 1 ? 1.16 : 1.1;
        float stepLen = 0.22 + dist * 0.02;
        int steps = 11 + q * 9;
        for (int i = 0; i < 30; i++) {
            if (i >= steps) break;
            p += r * stepLen;
            travel += stepLen;
            if (p.z > -0.05) break;
            vec2 s = toScreen(p);
            if (s.x < 0.0 || s.y < 0.0 || s.x > 1.0 || s.y > 1.0) break;
            float dz = -p.z - lin(texture(Sampler1, s).r);
            if (dz > 0.0 && dz < stepLen * 2.0 + 0.3) {
                vec3 a = p - r * stepLen, b = p;
                for (int k = 0; k < 4 + q; k++) {
                    vec3 m = (a + b) * 0.5;
                    if (-m.z > lin(texture(Sampler1, toScreen(m)).r)) b = m; else a = m;
                }
                hitUv = toScreen(b);
                break;
            }
            stepLen *= grow;
        }
    }
    vec3 h = vec3(0.0);
    float f = 0.0;
    if (hitUv.x >= 0.0) {
        // мягкое отражение: на сырой земле сильнее размыто, в лужах почти чёткое
        vec2 o = px * mix(3.5, 1.0, puddle);
        if (q == 0) h = (texture(Sampler0, hitUv + o * 0.6).rgb + texture(Sampler0, hitUv - o * 0.6).rgb) * 0.5;
        else h = texture(Sampler0, hitUv).rgb * 0.4
               + (texture(Sampler0, hitUv + vec2(o.x, o.y)).rgb + texture(Sampler0, hitUv + vec2(-o.x, o.y)).rgb
               +  texture(Sampler0, hitUv + vec2(o.x, -o.y)).rgb + texture(Sampler0, hitUv + vec2(-o.x, -o.y)).rgb) * 0.15;
        // у краёв экрана и на дальних попаданиях плавно уходим в небо - без резких обрывов
        vec2 e = abs(hitUv - 0.5) * 2.0;
        f = (1.0 - smoothstep(0.75, 1.0, max(e.x, e.y))) * (1.0 - smoothstep(18.0 + float(q) * 6.0, 40.0 + float(q) * 12.0, travel));
    }
    // лучи, ушедшие вверх, видят небо: цвет приходит из игры, работает и когда смотришь под ноги
    vec3 refl = h;
    if (f < 0.99) refl = mix(reflectedSky(toWorld(r), wp, puddle > 0.05 ? clouds : 0.0, q), h, f);
    float conf = mix(0.6, 1.0, f);
    // Френель воды
    float fres = 0.04 + 0.96 * pow(1.0 - max(dot(-v, nn), 0.0), 5.0);
    float k = wet * strength * mix(0.55, 1.0, puddle) * (0.25 + 0.75 * fres) * conf * smoothstep(90.0, 55.0, dist) * 1.35;
    // сверху (под ногами) Френель почти ноль - но лужа всё равно видна как тёмная гладь с небом
    k = max(k, puddle * flatK * strength * 0.5 * smoothstep(90.0, 55.0, dist));
    // сам игрок и мобы рядом: готовая перевёрнутая копия, лежит ровно под настоящими
    if (G4.y > 0.001) {
        float same = 1.0 - smoothstep(0.12, 0.3, abs(wp.y - G4.x));
        if (same > 0.001) {
            vec2 muv = uv + vec2(g.x, g.y) * 1.6 / max(dist, 1.0);
            vec4 m = texture(Sampler2, muv);
            if (q > 0) {
                vec2 o = px * mix(3.0, 1.0, puddle);
                m = m * 0.4 + (texture(Sampler2, muv + o) + texture(Sampler2, muv - o)
                   + texture(Sampler2, muv + vec2(o.x, -o.y)) + texture(Sampler2, muv + vec2(-o.x, o.y))) * 0.15;
            }
            float a = clamp(m.a, 0.0, 1.0) * same;
            refl = mix(refl, m.rgb / max(m.a, 0.001), a);
            k = max(k, a * flatK * G4.y * mix(0.55, 0.88, puddle));
        }
    }
    k = clamp(k, 0.0, 0.9);
    // мокрое чуть темнее, в лужах лёгкий холодный оттенок
    vec3 damp = col * mix(1.0, 0.8, wet * strength) * mix(1.0, 0.82, puddle * strength);
    damp = mix(damp, damp * vec3(0.93, 0.97, 1.03), puddle * strength);
    damp *= 1.0 - rimK * 0.25 * strength;
    vec3 outc = mix(damp, refl, k);
    // блики колец от капель
    return outc + vec3(0.9, 0.95, 1.0) * ring * 0.18 * strength;
}

// солнечный свет: грани к солнцу теплее и светлее, а луч до солнца, упёршийся в блок или моба, даёт тень
vec3 sunlight(vec2 uv, float d, vec2 px) {
    vec3 vp = viewPos(uv, d);
    float dist = -vp.z, k = S1.w * smoothstep(170.0, 90.0, dist);
    if (k < 0.001) return vec3(1.0);
    vec3 n = viewNormal(uv, vp, px);
    if (dot(n, -vp) < 0.0) n = -n;
    vec3 l = toView(S1.xyz);
    float ndl = max(dot(n, l), 0.0), sh = 1.0;
    if (ndl > 0.02 && dist < 60.0) {
        int steps = 8 + int(G4.w) * 8;
        float st = 0.07 + dist * 0.006;
        vec3 p = vp + n * (0.03 + dist * 0.004) + l * st * hash(uv * InSize * 0.01);
        for (int i = 0; i < 24; i++) {
            if (i >= steps) break;
            p += l * st;
            st *= 1.16;
            if (p.z > -0.1) break;
            vec2 s = toScreen(p);
            if (s.x < 0.0 || s.y < 0.0 || s.x > 1.0 || s.y > 1.0) break;
            float dz = -p.z - lin(texture(Sampler1, s).r);
            if (dz > 0.02 + dist * 0.003 && dz < 0.35 + st) {
                sh = smoothstep(0.7, 1.0, float(i) / float(steps));
                break;
            }
        }
        sh = mix(sh, 1.0, smoothstep(40.0, 60.0, dist));
    }
    vec3 lit = vec3(0.74, 0.79, 0.88) + sunTint() * sqrt(ndl) * sh * 0.46;
    return mix(vec3(1.0), lit, k);
}

void main() {
    vec2 uv = texCoord0;
    vec2 px = 1.0 / InSize;
    float bloom = P1.x, rays = P1.y, ao = P1.z, dof = P1.w;
    float vib = P2.x, contrast = P2.y, sharp = P2.z, vig = P2.w;
    float chroma = P3.x, grain = P3.y, warm = P3.z, time = P3.w;

    if (G4.z > 0.5) uv = clamp(uv + vec2(sin(uv.y * 22.0 + time * 1.9), cos(uv.x * 18.0 + time * 1.5)) * 0.0022, 0.001, 0.999); // под водой всё колышется

    vec3 col;
    if (chroma > 0.001) {
        vec2 dir = (uv - 0.5) * chroma * 0.008;
        col = vec3(texture(Sampler0, uv + dir).r, texture(Sampler0, uv).g, texture(Sampler0, uv - dir).b);
    } else col = texture(Sampler0, uv).rgb;

    float d = texture(Sampler1, uv).r;
    bool sky = d >= 0.99999;
    float ld = lin(d);
    vec3 raw = chroma > 0.001 ? texture(Sampler0, uv).rgb : col;
    col = ground(uv, col, S1.w > 0.001 && !sky ? sunlight(uv, d, px) : vec3(1.0), d, px);

    // резкость (до остальных эффектов)
    if (sharp > 0.001) {
        vec3 n = texture(Sampler0, uv + vec2(px.x, 0)).rgb + texture(Sampler0, uv - vec2(px.x, 0)).rgb
               + texture(Sampler0, uv + vec2(0, px.y)).rgb + texture(Sampler0, uv - vec2(0, px.y)).rgb;
        col = clamp(col + (raw * 4.0 - n) * 0.22 * sharp, 0.0, 1.0);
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

    // дымка вдали: у солнца тёплая, в стороне - цвета неба; на закате горит горизонт
    if (S2.y > 0.001) {
        vec3 vw = normalize(toWorld(viewPos(uv, 0.5)));
        float s = max(dot(vw, S1.xyz), 0.0);
        vec3 hz = mix(skyColor() * 1.05, sunTint(), clamp(pow(s, 5.0) * (0.35 + 0.65 * S2.x), 0.0, 1.0));
        if (sky) col = mix(col, hz, exp(-abs(vw.y) * 7.0) * (0.12 + 0.2 * S2.x * (0.3 + 0.7 * s)) * S2.y);
        else col = mix(col, hz, (1.0 - exp(-max(ld - 20.0, 0.0) * 0.0042)) * 0.6 * S2.y);
    }

    // под водой: солнечная сетка на дне и глубина
    if (G4.z > 0.5 && !sky) {
        vec3 wp = toWorld(viewPos(uv, d)) + G3.xyz;
        vec2 q = wp.xz * 1.3 + wp.y * 0.4;
        float a = gnoise(q + vec2(time * 0.5, time * 0.3)), b = gnoise(q * 1.4 - vec2(time * 0.4, -time * 0.45) + 7.0);
        float net = pow(1.0 - abs(a - b), 9.0);
        col += col * net * 0.32 * exp(-ld * 0.05);
        col = mix(col, col * vec3(0.72, 0.95, 1.08), 0.5);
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
        int rs0 = 24 + int(G4.w) * 12;
        vec2 asp = vec2(InSize.x / InSize.y, 1.0);
        vec2 delta = (uv - Sun.xy) / float(rs0);
        vec2 c = uv - delta * hash(uv * InSize + time * 13.0);
        float illum = 0.0, decay = 1.0;
        for (int i = 0; i < 48; i++) {
            if (i >= rs0) break;
            c -= delta;
            vec2 cc = clamp(c, vec2(0.001), vec2(0.999));
            if (texture(Sampler1, cc).r >= 0.99999) {
                float r = length((c - Sun.xy) * asp);
                illum += (exp(-r * 4.5) * 1.5 + max(luma(texture(Sampler0, cc).rgb) - 0.55, 0.0) * 0.5) * decay;
            }
            decay *= pow(0.968, 48.0 / float(rs0));
        }
        illum /= float(rs0);
        vec3 tint = Sun.w > 0.5 ? vec3(0.55, 0.65, 1.0) : vec3(1.0, 0.80, 0.52);
        float rs = length((uv - Sun.xy) * asp);
        col += tint * illum * rays * Sun.z * mix(2.8, 1.7, S2.x);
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
