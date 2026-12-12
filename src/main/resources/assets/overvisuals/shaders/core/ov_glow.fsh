#version 150

// Сборка ауры за один проход: чёткая маска силуэта + узкое и широкое размытие расширенной маски.
// Свечение рисуется только снаружи силуэта, поэтому сами руки и предметы остаются резкими.
uniform sampler2D Sampler0; // маска, полное разрешение
uniform sampler2D Sampler1; // узкое размытие (яркая зона у края)
uniform sampler2D Sampler2; // широкое размытие (мягкий ореол)
uniform vec4 GlowColor;
uniform float Strength;

in vec2 texCoord0;
out vec4 fragColor;

void main() {
    float mask = texture(Sampler0, texCoord0).a;
    float nearG = texture(Sampler1, texCoord0).r;
    float wideG = texture(Sampler2, texCoord0).r;
    // плавное насыщение: у края почти непрозрачно, дальше - мягкий экспоненциальный спад
    float energy = (nearG * 1.7 + wideG * 2.8) * Strength;
    float glow = 1.0 - exp(-energy * 1.5);
    float alpha = glow * (1.0 - mask);
    if (alpha < 0.003) discard;
    // у самого края свет горячее и светлее, дальше - чистый цвет
    float hot = smoothstep(0.35, 0.95, nearG);
    vec3 col = mix(GlowColor.rgb, vec3(1.0), hot * 0.55);
    fragColor = vec4(col, alpha * GlowColor.a);
}
