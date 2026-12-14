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
