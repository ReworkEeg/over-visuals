#version 150

#moj_import <minecraft:fog.glsl>

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
in float ovWater;
in vec3 ovNormal;
in vec3 ovPos;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
#ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
#endif
    if (ovWater > 0.5) {
        // блики и отражение неба на волнах
        vec3 view = normalize(-ovPos);
        vec3 n = normalize(ovNormal);
        float fres = pow(1.0 - max(dot(view, n), 0.0), 4.0);
        float lightK = clamp(dot(vertexColor.rgb, vec3(0.333)) * 1.6, 0.15, 1.0);
        vec3 hv = normalize(view + normalize(vec3(0.35, 0.8, 0.45)));
        float spec = pow(max(dot(n, hv), 0.0), 90.0);
        color.rgb *= 0.82 + 0.36 * clamp(dot(n, normalize(vec3(0.35, 0.8, 0.45))) * 1.6 - 0.6, 0.0, 1.0);
        color.rgb = mix(color.rgb, vec3(0.62, 0.78, 1.0) * lightK, fres * 0.6);
        color.rgb += vec3(1.0, 0.96, 0.88) * spec * 0.8 * lightK;
        color.a = clamp(color.a + fres * 0.3 + spec * 0.4, 0.0, 1.0);
    }
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
