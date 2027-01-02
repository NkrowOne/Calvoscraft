#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 6) in vec3 Normal;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec4 lightMapColor;
layout(location = 4) out vec4 overlayColor;

layout(location = 5) out vec2 texCoord0;

void main() {
    // Lo mismo que core/item.vsh, pero la escultura está guardada: aquí se gira (TextureMat) y se mueve (ModelOffset) antes de calcular la niebla y la luz.
    vec3 sitio = (TextureMat * vec4(Position, 1.0)).xyz + ModelOffset;
    // Una pieza que se encoge o se estira lleva ahí también su tamaño, que no debe cambiar la luz.
    vec3 rumbo = mat3(TextureMat) * Normal / length(TextureMat[0].xyz);
    gl_Position = ProjMat * ModelViewMat * vec4(sitio, 1.0);

    sphericalVertexDistance = fog_spherical_distance(sitio);
    cylindricalVertexDistance = fog_cylindrical_distance(sitio);
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, rumbo, Color);
    lightMapColor = sample_lightmap(Sampler2, UV2);
    overlayColor = texelFetch(Sampler1, UV1, 0);

    texCoord0 = UV0;
}
