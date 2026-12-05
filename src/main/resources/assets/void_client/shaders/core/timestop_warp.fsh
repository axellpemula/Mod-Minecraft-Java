#version 330

// Core pipeline fragment shader for Chrono Time Stop:
// - Dual UV Lens Shockwave Refraction + RGB Chromatic Aberration Split
// - Expanding Negative Time-Rift Inversion Band -> Crisp Silver-Slate Monochrome Lock
// - Zero distortion once warpStrength (vertexColor.b) settles to 0.0 for clean combat!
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
    vec2 fbSize = vec2(textureSize(Sampler0, 0));
    float aspect = fbSize.x / max(1.0, fbSize.y);

    vec2 delta = texCoord0 - vec2(0.5);
    vec2 metric = vec2(delta.x * aspect, delta.y);
    float maxMetric = length(vec2(0.5 * aspect, 0.5));
    float normR = length(metric) / max(0.0001, maxMetric);

    float metricLen = length(metric);
    vec2 metricDir = (metricLen > 0.0001) ? (metric / metricLen) : vec2(0.0);
    vec2 uvRadialDir = vec2(metricDir.x / aspect, metricDir.y);

    // Packed real-time animation channels from vertexColor:
    // r = primary negative shockwave front (0..1 -> 0..1.30 normR)
    // g = trailing monochrome lock front   (0..1 -> 0..1.30 normR)
    // b = shockwave & chromatic warp strength (1.0 during transition -> 0.0 in steady frozen combat)
    // a = master composite alpha
    float waveFront = vertexColor.r * 1.30;
    float monoFront = vertexColor.g * 1.30;
    float warpAmt   = clamp(vertexColor.b, 0.0, 1.0);
    float masterA   = clamp(vertexColor.a, 0.0, 1.0);

    float dLead = normR - waveFront;
    float dMono = normR - monoFront;
    float ringLead = exp(-(dLead * dLead) / 0.0030) * step(0.015, waveFront);
    float ringMono = exp(-(dMono * dMono) / 0.0022) * step(0.015, monoFront);

    // 1. 3D World UV Shockwave Lens Refraction along both moving temporal fronts
    float lensOffset = ((-dLead * 13.5 * ringLead) + (-dMono * 10.5 * ringMono)) * 0.028 * warpAmt;
    vec2 baseUv = clamp(texCoord0 + uvRadialDir * lensOffset, vec2(0.001), vec2(0.999));

    // 2. RGB Chromatic Split across the shockwaves & negative rift band
    float inRiftBand = smoothstep(monoFront - 0.03, monoFront + 0.03, normR)
                     * (1.0 - smoothstep(waveFront - 0.03, waveFront + 0.03, normR));
    float caShift = (ringLead * 0.015 + ringMono * 0.011 + inRiftBand * 0.0065) * warpAmt;

    vec3 liveRaw = texture(Sampler0, baseUv).rgb;
    vec3 scene;
    if (caShift > 0.0002) {
        float chR = texture(Sampler0, clamp(baseUv + uvRadialDir * caShift, vec2(0.001), vec2(0.999))).r;
        float chB = texture(Sampler0, clamp(baseUv - uvRadialDir * caShift, vec2(0.001), vec2(0.999))).b;
        scene = vec3(chR, liveRaw.g, chB);
    } else {
        scene = liveRaw;
    }

    // 3. Negative Time-Rift Color Inversion (inside leading shockwave before monochrome locks in)
    vec3 inv = vec3(1.0) - scene;
    float invLuma = dot(inv, vec3(0.2126, 0.7152, 0.0722));
    vec3 negCol = mix(inv, vec3(invLuma * 0.84, invLuma * 0.93, min(1.0, invLuma * 1.24)), 0.30);
    negCol = clamp((negCol - 0.5) * 1.24 + 0.5, 0.0, 1.0);

    // 4. Crisp Rec.709 Silver-Slate Monochrome (clean frozen world state)
    float luma = dot(scene, vec3(0.2126, 0.7152, 0.0722));
    float curved = clamp((luma - 0.5) * 1.12 + 0.5, 0.0, 1.0);
    vec3 monoCol = vec3(curved * 0.96, curved * 0.97, min(1.0, curved * 1.03));

    float waveMask = (waveFront <= 0.002) ? 0.0 : (1.0 - smoothstep(waveFront - 0.026, waveFront + 0.026, normR));
    float monoMask = (monoFront <= 0.002) ? 0.0 : (1.0 - smoothstep(monoFront - 0.028, monoFront + 0.028, normR));

    vec3 afterWave = mix(scene, negCol, waveMask * warpAmt);
    vec3 finalRgb  = mix(afterWave, monoCol, monoMask);

    // 5. Luminous Shockwave Rim Highlights (leading astral violet-cyan + trailing chrono gold-white)
    vec3 rimGlow = (ringLead * vec3(0.58, 0.80, 1.00) * 0.48
                  + ringMono * vec3(1.00, 0.90, 0.62) * 0.52) * warpAmt;
    finalRgb = clamp(finalRgb + rimGlow, 0.0, 1.0);

    // Gentle peripheral framing that leaves center combat vision 100% clear
    float vig = 1.0 - dot(delta, delta) * (0.22 * monoMask);
    finalRgb *= clamp(vig, 0.78, 1.0);

    fragColor = vec4(finalRgb, masterA) * ColorModulator;
}
