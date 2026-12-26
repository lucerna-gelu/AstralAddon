#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 TextSpace;

out vec4 vertexColor;
out vec2 glyphUv;
out vec2 titlePos;

void main() {
    vec4 position = vec4(Position, 1.0);
    gl_Position = ProjMat * ModelViewMat * position;
    vertexColor = Color * texelFetch(Sampler2, UV2 / 16, 0);
    glyphUv = UV0;
    titlePos = (TextSpace * position).xy;
}
