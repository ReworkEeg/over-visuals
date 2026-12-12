#version 150

// Свечение вокруг силуэта: белая кайма у края и мягкий цветной ореол, затухающий с расстоянием.
uniform sampler2D Sampler0;
uniform vec4 GlowColor;
uniform vec2 TexelSize;
uniform float Radius;
uniform float Strength;

in vec2 texCoord0;
out vec4 fragColor;

void main() {
    float center = texture(Sampler0, texCoord0).a;
    // Для каждого кольца - доля силуэта на нём; ближнее к краю кольцо даёт самый яркий ореол.
    float glow = 0.0;
    float soft = 0.0;
    for (int k = 1; k <= 8; k++) {
        float t = float(k) / 8.0;
        float r = Radius * t;
        float f = 0.0;
        for (int i = 0; i < 16; i++) {
            float ang = float(i) * 0.392699 + float(k) * 0.7;
            f += texture(Sampler0, texCoord0 + vec2(cos(ang), sin(ang)) * r * TexelSize).a;
        }
        f /= 16.0;
        float fall = clamp(1.15 - t, 0.0, 1.0);
        glow = max(glow, smoothstep(0.02, 0.22, f) * fall);
        soft += f;
    }
    soft /= 8.0;
    float near = 0.0;
    for (int i = 0; i < 8; i++) {
        float ang = float(i) * 0.785398;
        near += texture(Sampler0, texCoord0 + vec2(cos(ang), sin(ang)) * TexelSize * max(1.5, Radius * 0.12)).a;
    }
    near /= 8.0;
    float outside = 1.0 - center;
    float halo = clamp((glow * 0.95 + soft * 0.5) * Strength, 0.0, 1.0) * outside;
    float rim = clamp(near * 2.5, 0.0, 1.0) * outside;
    float inner = center * clamp((1.0 - near) * 3.0, 0.0, 1.0) * 0.35;
    vec3 col = mix(GlowColor.rgb, vec3(1.0), clamp(rim * 0.85 + inner, 0.0, 1.0));
    float alpha = max(max(halo, rim * 0.95), inner);
    if (alpha < 0.004) discard;
    fragColor = vec4(col, alpha * GlowColor.a);
}
