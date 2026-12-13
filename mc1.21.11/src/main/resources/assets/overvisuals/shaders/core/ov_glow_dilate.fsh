#version 330

// Расширение маски силуэта (dilation): максимум покрытия в круге радиуса Radius.
// Результат пишется в буфер меньшего размера - заодно это уменьшение разрешения.
uniform sampler2D Sampler0;

layout(std140) uniform OvGlow {
    vec4 ParamA;
    vec4 ParamB;
};
#define TexelSize ParamA.xy
#define Radius ParamA.z

in vec2 texCoord0;
out vec4 fragColor;

void main() {
    float m = texture(Sampler0, texCoord0).a;
    // плотная сетка точек внутри круга: шаг не больше пикселя, без пропусков
    float r = max(Radius, 1.0);
    for (int y = -4; y <= 4; y++) {
        for (int x = -4; x <= 4; x++) {
            vec2 o = vec2(float(x), float(y)) / 4.0;
            if (dot(o, o) > 1.0) continue;
            m = max(m, texture(Sampler0, texCoord0 + o * r * TexelSize).a);
        }
    }
    fragColor = vec4(m);
}
