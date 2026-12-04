#version 450
#extension GL_GOOGLE_include_directive : require

// SGSR+ (filter mode 3, formerly "FSR"): single-pass edge-aware spatial reconstruction.
// It deliberately follows the proven SGSR sampling/reconstruction path, but
// uses a lower edge threshold and stronger reconstruction limits, so it sits
// between SGSR and SGSR HQ as the sharper/aggressive alternative without an
// intermediate image or RCAS. The maths is unchanged from the former FSR mode.

precision highp float;
precision highp int;

layout(push_constant) uniform PC {
    float ndcX0;
    float ndcY0;
    float ndcX1;
    float ndcY1;
    int   useTexAlpha;
    float srcW;
    float srcH;
    float outW;
    float outH;
    int   effectId;
    float sharpness;
} pc;

layout(binding = 0) uniform sampler2D texSampler;
layout(location = 0) in highp vec2 fragTexCoord;
layout(location = 0) out vec4 outColor;

// Keep sampling coordinates and shared post-processing at full precision.
#include "postfx_common.glsl"

void applyPostFX(inout vec3 rgb, vec2 uv) {
    rgb = applyPostFXEffect(pc.effectId, rgb, uv, 1.0 / max(vec2(pc.srcW, pc.srcH), vec2(1.0)), pc.sharpness, false);
}

#ifdef BL_HALF
precision mediump float;
#endif

float fastLanczos2(float x) {
    float wA = x - 4.0;
    float wB = x * wA - wA;
    wA *= wA;
    return wB * wA;
}

vec2 weightY(float dx, float dy, float c, highp float contrastScale, float spatialFactor) {
    // The reciprocal can exceed FP16 range before clamping, even for zero colour difference.
    highp float contrast = clamp(abs(c) * contrastScale, 0.0, 1.0);
    float x = (dx * dx + dy * dy) * spatialFactor + contrast;
    float w = fastLanczos2(x);
    return vec2(w, w * c);
}

void main() {
    highp vec2 srcSize = max(vec2(pc.srcW, pc.srcH), vec2(1.0));
    highp vec2 step = 1.0 / srcSize;
    float userSharp = clamp(pc.sharpness, 0.0, 1.0);

    vec4 center = textureLod(texSampler, fragTexCoord, 0.0);

    highp vec2 imgCoord = fragTexCoord * srcSize + vec2(-0.5, 0.5);
    highp vec2 imgCoordFloor = floor(imgCoord);
    highp vec2 baseUV = imgCoordFloor * step;
    vec2 pl = imgCoord - imgCoordFloor;

    // Green is used as the inexpensive luminance proxy, matching the SGSR
    // path that already behaves well on the target mobile drivers.
    vec4 left = textureGather(texSampler, baseUV, 1);
    float centerG = center.g;
    float edgeVote = abs(left.z - left.y)
                   + abs(centerG - left.y)
                   + abs(centerG - left.z);

    // SGSR uses 12/255. FSR deliberately engages reconstruction earlier.
    const float EDGE_THRESHOLD = 8.0 / 255.0;
    if (edgeVote <= EDGE_THRESHOLD) {
        vec3 rgb = center.rgb;
        if (pc.effectId != 0) applyPostFX(rgb, fragTexCoord);
        outColor = vec4(rgb, (pc.useTexAlpha != 0) ? center.a : 1.0);
        return;
    }

    highp vec2 baseUV2 = baseUV + vec2(step.x, 0.0);
    vec4 right = textureGather(texSampler, baseUV2 + vec2(step.x, 0.0), 1);

    vec4 upDown;
    upDown.xy = textureGather(texSampler, baseUV + vec2(0.0, -step.y), 1).wz;
    upDown.zw = textureGather(texSampler, baseUV + vec2(0.0,  step.y), 1).yx;

    float mean = (left.y + left.z + right.x + right.w) * 0.25;
    left   -= vec4(mean);
    right  -= vec4(mean);
    upDown -= vec4(mean);

    highp float sum =
        abs(left.x)   + abs(left.y)   + abs(left.z)   + abs(left.w)   +
        abs(right.x)  + abs(right.y)  + abs(right.z)  + abs(right.w)  +
        abs(upDown.x) + abs(upDown.y) + abs(upDown.z) + abs(upDown.w);
    highp float contrastScale = 2.181818 / max(sum, 1.0e-6);

    // Narrower reconstruction kernel than SGSR (0.40..0.65), especially as
    // the shared sharpness slider rises.
    float spatialFactor = mix(0.52, 0.86, userSharp);

    vec2 aWY = weightY(pl.x,       pl.y + 1.0, upDown.x, contrastScale, spatialFactor);
    aWY += weightY(pl.x - 1.0, pl.y + 1.0, upDown.y, contrastScale, spatialFactor);
    aWY += weightY(pl.x - 1.0, pl.y - 2.0, upDown.z, contrastScale, spatialFactor);
    aWY += weightY(pl.x,       pl.y - 2.0, upDown.w, contrastScale, spatialFactor);
    aWY += weightY(pl.x + 1.0, pl.y - 1.0, left.x,   contrastScale, spatialFactor);
    aWY += weightY(pl.x,       pl.y - 1.0, left.y,   contrastScale, spatialFactor);
    aWY += weightY(pl.x,       pl.y,       left.z,   contrastScale, spatialFactor);
    aWY += weightY(pl.x + 1.0, pl.y,       left.w,   contrastScale, spatialFactor);
    aWY += weightY(pl.x - 1.0, pl.y - 1.0, right.x,  contrastScale, spatialFactor);
    aWY += weightY(pl.x - 2.0, pl.y - 1.0, right.y,  contrastScale, spatialFactor);
    aWY += weightY(pl.x - 2.0, pl.y,       right.z,  contrastScale, spatialFactor);
    aWY += weightY(pl.x - 1.0, pl.y,       right.w,  contrastScale, spatialFactor);

    highp float totalWeight = aWY.x;
    float finalY = aWY.y / max(totalWeight, 1.0e-6);

    // Clamp against the real local range before applying the stronger edge
    // response. This keeps the aggressive mode from producing RCAS-like halos.
    float maxY = max(max(left.y, left.z), max(right.x, right.w)) + mean;
    float minY = min(min(left.y, left.z), min(right.x, right.w)) + mean;

    float edgeSharpness = mix(1.35, 2.75, userSharp);
    finalY = clamp(edgeSharpness * finalY + mean, minY, maxY);

    // SGSR is 16..40/255. FSR gets more room for visible fine-detail recovery.
    float maxDelta = mix(28.0, 64.0, userSharp) / 255.0;
    float deltaY = clamp(finalY - centerG, -maxDelta, maxDelta);

    vec3 result = clamp(center.rgb + vec3(deltaY), 0.0, 1.0);
    if (pc.effectId != 0) applyPostFX(result, fragTexCoord);
    outColor = vec4(result, (pc.useTexAlpha != 0) ? center.a : 1.0);
}
