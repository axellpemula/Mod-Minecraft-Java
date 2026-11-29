#version 330

// Core pipeline fragment shader for Chrono Time Stop monochrome screen composite (1.21.11)
layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 tex = texture(Sampler0, texCoord0);

    // Rec. 709 luminance with crisp contrast S-curve + cool silver-slate undertone
    float luma = dot(tex.rgb, vec3(0.2126, 0.7152, 0.0722));
    float curved = clamp((luma - 0.5) * 1.12 + 0.5, 0.0, 1.0);
    vec3 mono = vec3(curved * 0.96, curved * 0.97, min(1.0, curved * 1.03));

    // vertexColor.rgb encodes desaturation blend strength (0.0 = live color, 1.0 = pure monochrome)
    float desat = clamp(vertexColor.r, 0.0, 1.0);
    vec3 mixed = mix(tex.rgb, mono, desat);

    // Subtle cinema vignette toward screen corners during freeze
    vec2 centered = texCoord0 - vec2(0.5);
    float vig = 1.0 - dot(centered, centered) * (0.28 * desat);

    fragColor = vec4(mixed * clamp(vig, 0.72, 1.0), tex.a * vertexColor.a) * ColorModulator;
}
