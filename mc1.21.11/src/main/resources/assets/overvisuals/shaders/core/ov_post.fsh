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

vec3 ground(vec2 uv, vec3 col, float d, vec3 vp, vec3 n) {
    float strength = G1.x, puddles = G1.y;
    if (strength < 0.001 || d >= 0.99999) return col;
    float dist = -vp.z;
    if (dist > 96.0) return col;
    if (dot(n, -vp) < 0.0) n = -n;
    float cp = cos(G2.x), sp = sin(G2.x);
    vec3 upv = vec3(0.0, cp, sp);
    float flatK = smoothstep(0.92, 0.985, dot(n, upv));
    if (flatK < 0.01) return col;
    // точка в мире (для луж и ряби, привязанных к блокам)
    float wy = cp * vp.y + sp * vp.z, wz0 = -sp * vp.y + cp * vp.z;
    float cy = cos(G2.y), sy = sin(G2.y);
    vec3 wp = vec3(-cy * vp.x + sy * wz0, wy, -sy * vp.x - cy * wz0) + G3.xyz;
    // лужи: пятна по шуму, между ними просто влажно
    float nz = gnoise(wp.xz * 0.23) * 0.65 + gnoise(wp.xz * 0.71 + 13.0) * 0.35;
    float puddle = smoothstep(1.0 - puddles * 0.75 - 0.05, 1.0 - puddles * 0.75 + 0.12, nz);
    float wet = mix(0.28, 1.0, puddle) * flatK;
    // рябь от капель в дождь
    vec3 rn = upv;
    if (G2.z > 0.001) {
        vec2 cell = floor(wp.xz * 2.0), f = fract(wp.xz * 2.0) - 0.5;
        float ph = hash(cell) * 6.2831, t = fract(G2.w * 0.9 + hash(cell + 3.1));
        float r = length(f - (vec2(hash(cell + 1.7), hash(cell + 5.3)) - 0.5) * 0.5);
        float ring = sin((r - t * 0.6) * 40.0) * smoothstep(0.0, 0.1, t * 0.6 - r + 0.08) * smoothstep(0.35, 0.0, r) * (1.0 - t);
        vec2 g = normalize(f + 0.0001) * ring * 0.08 * G2.z;
        rn = normalize(upv + vec3(g.x, 0.0, g.y));
    }
    vec3 nn = normalize(mix(n, rn, 0.85));
    vec3 v = normalize(vp);
    vec3 r = reflect(v, nn);
    // марш луча по экрану
    vec3 p = vp + nn * 0.02;
    float stepLen = 0.18 + dist * 0.01;
    vec3 hit = vec3(-1.0);
    for (int i = 0; i < 40; i++) {
        p += r * stepLen;
        stepLen *= 1.09;
        if (p.z > -0.05) break;
        vec2 s = toScreen(p);
        if (s.x < 0.0 || s.y < 0.0 || s.x > 1.0 || s.y > 1.0) break;
        float sd = texture(Sampler1, s).r;
        float sz = lin(sd);
        float dz = -p.z - sz;
        if (dz > 0.0 && dz < stepLen * 2.5 + 0.3) {
            // уточняем пересечение
            vec3 a = p - r * stepLen, b = p;
            for (int k = 0; k < 5; k++) {
                vec3 m = (a + b) * 0.5;
                vec2 ms = toScreen(m);
                if (-m.z > lin(texture(Sampler1, ms).r)) b = m; else a = m;
            }
            hit = vec3(toScreen(b), sd >= 0.99999 ? 1.0 : 0.0);
            break;
        }
    }
    vec3 refl;
    float conf;
    if (hit.x >= 0.0) {
        refl = texture(Sampler0, hit.xy).rgb;
        vec2 e = abs(hit.xy - 0.5) * 2.0;
        conf = 1.0 - smoothstep(0.82, 1.0, max(e.x, e.y));
    } else {
        // луч ушёл в небо/за экран: цвет неба у верхнего края
        vec2 s = clamp(toScreen(vp + r * 40.0), vec2(0.0), vec2(1.0));
        refl = texture(Sampler0, vec2(s.x, max(s.y, 0.9))).rgb;
        conf = 0.55;
    }
    float fres = 0.08 + 0.92 * pow(1.0 - max(dot(-v, nn), 0.0), 4.0);
    float k = clamp(wet * strength * (0.25 + 0.75 * fres) * conf * smoothstep(96.0, 60.0, dist), 0.0, 0.95);
    vec3 damp = col * mix(1.0, 0.72, wet * strength); // мокрые поверхности темнее
    return mix(damp, refl, k);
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
    if (G1.x > 0.001) {
        // нормаль по глубине считаем для всех пикселей (производные - вне ветвлений)
        vec3 gvp = viewPos(uv, d);
        vec3 gn = normalize(cross(dFdx(gvp), dFdy(gvp)) + vec3(0.0, 0.0, 1e-6));
        col = ground(uv, col, d, gvp, gn);
    }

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

    // лучи солнца/луны (god rays): радиальное размытие неба к светилу
    if (rays > 0.001 && Sun.z > 0.001) {
        vec2 delta = (uv - Sun.xy) / 32.0;
        vec2 c = uv;
        float illum = 0.0, decay = 1.0;
        for (int i = 0; i < 32; i++) {
            c -= delta;
            if (c.x < 0.0 || c.y < 0.0 || c.x > 1.0 || c.y > 1.0) break;
            float sd = texture(Sampler1, c).r;
            float s = sd >= 0.99999 ? max(luma(texture(Sampler0, c).rgb) - 0.35, 0.0) : 0.0;
            illum += s * decay;
            decay *= 0.955;
        }
        vec3 tint = Sun.w > 0.5 ? vec3(0.55, 0.65, 1.0) : vec3(1.0, 0.82, 0.55);
        col += tint * illum / 32.0 * rays * Sun.z * 3.0;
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
