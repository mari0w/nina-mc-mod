#version ${portraitGlslVersion}
${portraitInterfaceExtension}

uniform sampler2D Sampler0;

${portraitLocationZero}in vec2 texCoord0;
${portraitLocationOne}in vec4 vertexColor;
${portraitLocationZero}out vec4 fragColor;

void main() {
    ivec2 extent = textureSize(Sampler0, 0);
    ivec2 pixel = clamp(ivec2(floor(texCoord0 * vec2(extent) - 0.5)), ivec2(0), extent - 2);
    vec4 color = (
        texelFetch(Sampler0, pixel, 0)
        + texelFetch(Sampler0, pixel + ivec2(1, 0), 0)
        + texelFetch(Sampler0, pixel + ivec2(0, 1), 0)
        + texelFetch(Sampler0, pixel + ivec2(1, 1), 0)
    ) * 0.25;
    fragColor = vec4(color.rgb / max(color.a, 0.001), color.a) * vertexColor;
}
