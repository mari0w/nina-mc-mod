#version ${portraitGlslVersion}
${portraitInterfaceExtension}

uniform sampler2D Sampler0;

${portraitLocationZero}in vec2 texCoord0;
${portraitLocationOne}in vec4 vertexColor;
${portraitLocationZero}out vec4 fragColor;

void main() {
    float radius = length(texCoord0 - vec2(0.5));
    float edge = max(fwidth(radius) * 0.65, 0.004);
    float coverage = 1.0 - smoothstep(0.475 - edge, 0.475 + edge, radius);
    float center = 1.0 - smoothstep(0.385 - edge, 0.385 + edge, radius);
    vec2 texel = max(1.0 / vec2(textureSize(Sampler0, 0)), fwidth(texCoord0)) * 1.2;
    vec4 portrait = texture(Sampler0, texCoord0) * 0.4
        + (texture(Sampler0, texCoord0 + vec2(texel.x, 0.0))
        + texture(Sampler0, texCoord0 - vec2(texel.x, 0.0))
        + texture(Sampler0, texCoord0 + vec2(0.0, texel.y))
        + texture(Sampler0, texCoord0 - vec2(0.0, texel.y))) * 0.15;
    vec3 backdrop = mix(vec3(0.09, 0.15, 0.19), vec3(0.23, 0.35, 0.39), texCoord0.y);
    vec3 face = portrait.rgb + backdrop * (1.0 - portrait.a);
    fragColor = vec4(mix(vertexColor.rgb, face, center), coverage);
}
