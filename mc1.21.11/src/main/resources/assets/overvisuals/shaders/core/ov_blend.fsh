#version 330

// Motion Blur: накопленная картинка прошлых кадров с постоянной прозрачностью.
uniform sampler2D Sampler0;

layout(std140) uniform OvBlend {
    vec4 Blend;
};

in vec2 texCoord0;
out vec4 fragColor;

void main() {
    fragColor = vec4(texture(Sampler0, texCoord0).rgb, Blend.x);
}
