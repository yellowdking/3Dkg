package com.yellowdking.threedkg.render

/**
 * GLSL ES 3.0 shaders for Pass 1 (Instanced MRT voxels + grid lines) and
 * Pass 2 (Screen-space Euclidean ID-jump silhouette outline composite).
 */
internal object VoxelShaders {
    const val VOXEL_INSTANCED_VERT = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

layout(location = 3) in vec3 iPieceOffset;
layout(location = 4) in vec4 iPieceQuat;
layout(location = 5) in vec3 iLocalPos;
layout(location = 6) in vec3 iEdgeColor;
layout(location = 7) in vec4 iMeta;

uniform mat4 uViewProj;

out vec2 vUv;
out vec3 vWorldNormal;
out vec3 vEdgeColor;
out float vIsDark;
out float vPieceSlotNorm;
out float vColorSlotNorm;
out float vSelectedFlag;

vec3 quatRotate(vec4 q, vec3 v) {
    vec3 t = 2.0 * cross(q.xyz, v);
    return v + q.w * t + cross(q.xyz, t);
}

void main() {
    vec3 worldPos = iPieceOffset + quatRotate(iPieceQuat, iLocalPos + aPos);
    vWorldNormal = normalize(quatRotate(iPieceQuat, aNormal));
    vUv = aUv;
    vEdgeColor = iEdgeColor;
    vIsDark = iMeta.x;
    vPieceSlotNorm = iMeta.y;
    vColorSlotNorm = iMeta.z;
    vSelectedFlag = iMeta.w;
    gl_Position = uViewProj * vec4(worldPos, 1.0);
}
"""

    const val VOXEL_INSTANCED_FRAG = """#version 300 es
precision highp float;

in vec2 vUv;
in vec3 vWorldNormal;
in vec3 vEdgeColor;
in float vIsDark;
in float vPieceSlotNorm;
in float vColorSlotNorm;
in float vSelectedFlag;

uniform int uSubtleTint;
uniform float uEdgeWidthPx;
uniform float uAlpha;

layout(location = 0) out vec4 outColor;
layout(location = 1) out vec4 outId;

void main() {
    vec3 n = normalize(vWorldNormal);
    float topW = max(n.y, 0.0);
    float botW = max(-n.y, 0.0);
    float sunSide = max(dot(n, normalize(vec3(0.55, 0.0, 0.83))), 0.0);

    vec3 shaded;
    if (vIsDark < 0.5) {
        // White block (#F8F9FA): optional 14% origin option tint, strict [0.86, 1.00] lighting clamp.
        vec3 base = vec3(0.9725, 0.9765, 0.9804);
        if (uSubtleTint == 1) {
            base = mix(base, vEdgeColor, 0.14);
        }
        float light = clamp(0.90 + 0.10 * topW + 0.05 * sunSide - 0.035 * botW, 0.86, 1.00);
        vec3 warmBias = vec3(0.005, 0.002, -0.003) * sunSide;
        shaded = clamp(base * light + warmBias, base * 0.86, vec3(1.0));
    } else {
        // Dark block (#2D3138): never tinted, [0.78, 1.00] lighting + inner bevel + micro diagonal sheen.
        vec3 base = vec3(0.1765, 0.1922, 0.2196);
        float light = clamp(0.84 + 0.16 * topW + 0.07 * sunSide - 0.05 * botW, 0.78, 1.00);
        float uvEdge = min(min(vUv.x, 1.0 - vUv.x), min(vUv.y, 1.0 - vUv.y));
        float bevel = smoothstep(0.02, 0.06, uvEdge) * (1.0 - smoothstep(0.06, 0.13, uvEdge));
        float diagFade = 1.0 - smoothstep(0.025, 0.075, max(fwidth(vUv.x), fwidth(vUv.y)));
        float hatch = 0.014 * diagFade * sin((vUv.x + vUv.y) * 62.831853);
        shaded = clamp(base * light + vec3(0.055 * bevel + hatch), vec3(0.0), vec3(1.0));
    }

    // Screen-pixel UV-SDF procedural edge line (independent of glLineWidth).
    float fwU = max(fwidth(vUv.x), 1e-5);
    float fwV = max(fwidth(vUv.y), 1e-5);
    float pxDist = min(min(vUv.x, 1.0 - vUv.x) / fwU, min(vUv.y, 1.0 - vUv.y) / fwV);
    float edgeMask = 1.0 - smoothstep(uEdgeWidthPx - 0.65, uEdgeWidthPx + 0.65, pxDist);

    vec3 finalRgb = mix(shaded, vEdgeColor, edgeMask * 0.92);
    outColor = vec4(finalRgb, uAlpha);
    outId = vec4(vPieceSlotNorm, vColorSlotNorm, vSelectedFlag, 1.0);
}
"""

    const val LINE_VERT = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;

uniform mat4 uViewProj;

out vec4 vColor;

void main() {
    vColor = aColor;
    gl_Position = uViewProj * vec4(aPos, 1.0);
}
"""

    const val LINE_FRAG = """#version 300 es
precision highp float;

in vec4 vColor;

layout(location = 0) out vec4 outColor;

void main() {
    outColor = vColor;
}
"""

    const val OUTLINE_COMPOSITE_VERT = """#version 300 es
precision highp float;

void main() {
    float x = float((gl_VertexID << 1) & 2);
    float y = float(gl_VertexID & 2);
    gl_Position = vec4(x * 2.0 - 1.0, y * 2.0 - 1.0, 0.0, 1.0);
}
"""

    const val OUTLINE_COMPOSITE_FRAG = """#version 300 es
precision highp float;
precision highp int;

uniform sampler2D uColorTex;
uniform sampler2D uIdTex;
uniform ivec2 uTexSize;
uniform vec3 uOptionColors[16];
uniform float uOuterPx;
uniform float uSelectedOuterPx;
uniform float uInnerPx;
uniform float uGlowPx;

out vec4 fragColor;

int decodeSlot(float normVal) {
    return int(normVal * 255.0 + 0.5);
}

vec3 lookupOptionColor(int slot) {
    int idx = clamp(slot - 1, 0, 15);
    return uOptionColors[idx];
}

void main() {
    ivec2 ip = ivec2(gl_FragCoord.xy);
    ivec2 maxCoord = max(uTexSize - ivec2(1), ivec2(0));
    ip = clamp(ip, ivec2(0), maxCoord);

    vec4 baseColor = texelFetch(uColorTex, ip, 0);
    vec4 centerId = texelFetch(uIdTex, ip, 0);

    int centerPiece = decodeSlot(centerId.r);
    int centerColorSlot = decodeSlot(centerId.g);
    bool centerSelected = centerId.b > 0.5;

    if (centerPiece == 0) {
        int maxR = min(int(ceil(uSelectedOuterPx + uGlowPx)) + 1, 10);

        // Coarse probe guard so open background skips the disk loop.
        int rHalf = max(maxR / 2, 1);
        bool nearAny = false;
        ivec2 probes[12] = ivec2[12](
            ivec2(2, 0), ivec2(-2, 0), ivec2(0, 2), ivec2(0, -2),
            ivec2(rHalf, 0), ivec2(-rHalf, 0), ivec2(0, rHalf), ivec2(0, -rHalf),
            ivec2(maxR, 0), ivec2(-maxR, 0), ivec2(0, maxR), ivec2(0, -maxR)
        );
        for (int i = 0; i < 12; i++) {
            ivec2 sp = clamp(ip + probes[i], ivec2(0), maxCoord);
            if (decodeSlot(texelFetch(uIdTex, sp, 0).r) > 0) {
                nearAny = true;
                break;
            }
        }
        if (!nearAny) {
            ivec2 diag[4] = ivec2[4](
                ivec2(rHalf, rHalf), ivec2(-rHalf, rHalf),
                ivec2(rHalf, -rHalf), ivec2(-rHalf, -rHalf)
            );
            for (int i = 0; i < 4; i++) {
                ivec2 sp = clamp(ip + diag[i], ivec2(0), maxCoord);
                if (decodeSlot(texelFetch(uIdTex, sp, 0).r) > 0) {
                    nearAny = true;
                    break;
                }
            }
        }

        if (!nearAny) {
            fragColor = baseColor;
            return;
        }

        float minSolidDist = 1e6;
        float activeOuterRadius = uOuterPx;
        int nearestColorSlot = 0;

        float minSelectedDist = 1e6;
        int selectedColorSlot = 0;

        int maxR2 = maxR * maxR;
        for (int dy = -10; dy <= 10; dy++) {
            if (abs(dy) > maxR) continue;
            for (int dx = -10; dx <= 10; dx++) {
                if (abs(dx) > maxR) continue;
                int d2 = dx * dx + dy * dy;
                if (d2 == 0 || d2 > maxR2) continue;
                ivec2 sp = clamp(ip + ivec2(dx, dy), ivec2(0), maxCoord);
                vec4 nid = texelFetch(uIdTex, sp, 0);
                int np = decodeSlot(nid.r);
                if (np > 0) {
                    float dist = sqrt(float(d2));
                    bool nSel = nid.b > 0.5;
                    int nCol = decodeSlot(nid.g);
                    if (dist < minSolidDist) {
                        minSolidDist = dist;
                        nearestColorSlot = nCol;
                        activeOuterRadius = nSel ? uSelectedOuterPx : uOuterPx;
                    }
                    if (nSel && dist < minSelectedDist) {
                        minSelectedDist = dist;
                        selectedColorSlot = nCol;
                    }
                }
            }
        }

        vec3 outRgb = baseColor.rgb;
        if (selectedColorSlot > 0) {
            float glowAlpha = 0.28 * (1.0 - smoothstep(uSelectedOuterPx, uSelectedOuterPx + uGlowPx, minSelectedDist));
            outRgb = mix(outRgb, lookupOptionColor(selectedColorSlot), glowAlpha);
        }
        if (nearestColorSlot > 0) {
            float outlineAlpha = 1.0 - smoothstep(activeOuterRadius - 0.65, activeOuterRadius + 0.65, minSolidDist);
            outRgb = mix(outRgb, lookupOptionColor(nearestColorSlot), outlineAlpha);
        }
        fragColor = vec4(outRgb, 1.0);
    } else {
        float innerR = centerSelected ? (uInnerPx * 1.35) : uInnerPx;
        int maxIR = min(int(ceil(innerR)) + 1, 4);
        int maxIR2 = maxIR * maxIR;
        float minJumpDist = 1e6;

        for (int dy = -4; dy <= 4; dy++) {
            if (abs(dy) > maxIR) continue;
            for (int dx = -4; dx <= 4; dx++) {
                if (abs(dx) > maxIR) continue;
                int d2 = dx * dx + dy * dy;
                if (d2 == 0 || d2 > maxIR2) continue;
                ivec2 sp = clamp(ip + ivec2(dx, dy), ivec2(0), maxCoord);
                int np = decodeSlot(texelFetch(uIdTex, sp, 0).r);
                if (np != centerPiece) {
                    float dist = sqrt(float(d2));
                    if (dist < minJumpDist) {
                        minJumpDist = dist;
                    }
                }
            }
        }

        float innerAlpha = 1.0 - smoothstep(innerR - 0.65, innerR + 0.65, minJumpDist);
        vec3 borderColor = lookupOptionColor(centerColorSlot);
        vec3 outRgb = mix(baseColor.rgb, borderColor, innerAlpha);
        fragColor = vec4(outRgb, 1.0);
    }
}
"""
}
