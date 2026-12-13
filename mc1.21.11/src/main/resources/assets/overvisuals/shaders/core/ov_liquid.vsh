#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// Данные панели приходят в атрибутах вершин (у элементов интерфейса нет своих uniform):
// Color - подкраска, UV0 - точка относительно центра панели в пикселях (ось Y вверх),
// UV2 - половина размера панели, UV1 - радиус скругления и матовость, Normal.xy - прозрачность и масштаб/4.
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

out vec4 tint;
out vec2 localPos;
flat out vec4 box;
flat out vec2 extra;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    tint = Color;
    localPos = UV0;
    box = vec4(vec2(UV2), vec2(UV1));
    extra = Normal.xy;
}
