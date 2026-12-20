#version 150

#moj_import <minecraft:light.glsl>
#moj_import <minecraft:fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 ModelOffset;
uniform int FogShape;
uniform float GameTime;
uniform vec3 OvCam;

out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;
out float ovWater;
out vec3 ovNormal;
out vec3 ovPos;

// ---- Over Visuals «Шейдеры»: ветер и волны. Вершины помечаются модом через альфу цвета:
// 254 - листва, 253 - поверхность воды, 230..250 - растения (вес сгиба = (250 - a) / 20).
// Пространственные частоты кратны 2pi/256, поэтому узор бесшовный при переносе координат по модулю 256.
#define OVK(m) (float(m) * 0.0245437)
vec3 ovWind(vec3 p, float ph) {
    float gust = 0.55 + 0.45 * sin(ph * 40.0 + p.x * OVK(2) + p.z * OVK(3));
    float a = sin(ph * 300.0 + p.x * OVK(22) + p.z * OVK(14));
    float b = sin(ph * 470.0 + p.x * OVK(37) - p.z * OVK(29) + p.y * OVK(18));
    float c = sin(ph * 360.0 + p.z * OVK(24) + p.x * OVK(10));
    return vec3(a * 0.65 + b * 0.25 + 0.35, b * 0.18, c * 0.5 + b * 0.2) * gust;
}
float ovWaveH(vec2 p, float ph) {
    return 0.045 * sin(ph * 240.0 + p.x * OVK(35) + p.y * OVK(16))
         + 0.030 * sin(ph * 330.0 - p.x * OVK(18) + p.y * OVK(43))
         + 0.018 * sin(ph * 510.0 + (p.x + p.y) * OVK(69))
         + 0.011 * sin(ph * 690.0 + p.x * OVK(106) - p.y * OVK(86));
}


void main() {
    vec3 pos = Position + ModelOffset;
    vec4 col = Color;
    ovWater = 0.0;
    ovNormal = vec3(0.0, 1.0, 0.0);
    float mk = floor(Color.a * 255.0 + 0.5);
    if (mk > 229.5 && mk < 254.5) {
        col.a = 1.0;
        vec3 wp = pos + OvCam;
        float ph = GameTime * 6.2831853;
        if (mk > 253.5) {
            // листва: всё дерево колышется целиком, без щелей между блоками
            vec3 w = ovWind(wp, ph);
            pos += w * vec3(0.05, 0.03, 0.05);
        } else if (mk > 252.5) {
            // вода: бегущие волны
            float h = ovWaveH(wp.xz, ph);
            float hx = ovWaveH(wp.xz + vec2(0.25, 0.0), ph), hz = ovWaveH(wp.xz + vec2(0.0, 0.25), ph);
            pos.y += h - 0.05;
            ovNormal = normalize(vec3((h - hx) * 7.0, 1.0, (h - hz) * 7.0));
            ovWater = 1.0;
        } else {
            // трава и цветы: гнутся сверху, корни на месте
            float k = (250.0 - mk) / 20.0;
            vec3 w = ovWind(wp, ph);
            pos += w * vec3(0.14, 0.035, 0.14) * k * k;
        }
    }
    ovPos = pos;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    vertexDistance = fog_distance(pos, FogShape);
    vertexColor = col * minecraft_sample_lightmap(Sampler2, UV2);
    texCoord0 = UV0;
}
