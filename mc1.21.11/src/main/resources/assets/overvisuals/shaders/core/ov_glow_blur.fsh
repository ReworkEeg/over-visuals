#version 330

// Одномерное гауссово размытие (проход по X или по Y). Sigma - в пикселях источника.
// Шаг между выборками не больше полутора пикселя, поэтому ступенек и повторов контура нет.
uniform sampler2D Sampler0;

layout(std140) uniform OvGlow {
    vec4 ParamA;
    vec4 ParamB;
};
#define TexelSize ParamA.xy
#define Direction ParamA.zw
#define Sigma ParamB.x

in vec2 texCoord0;
out vec4 fragColor;

void main() {
    float sigma = max(Sigma, 0.5);
    float stepPx = max(1.0, sigma * 3.0 / 24.0);
    vec2 dir = Direction * TexelSize * stepPx;
    float sum = 0.0;
    float wsum = 0.0;
    for (int i = -24; i <= 24; i++) {
        float x = float(i) * stepPx;
        float w = exp(-x * x / (2.0 * sigma * sigma));
        sum += texture(Sampler0, texCoord0 + dir * float(i)).r * w;
        wsum += w;
    }
    fragColor = vec4(sum / wsum);
}
