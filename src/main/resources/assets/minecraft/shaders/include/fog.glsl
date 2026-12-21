#version 150

// Only the encoded Smart fractured atmosphere uses this curve.
// All ordinary fog, including fluids and other dimensions, keeps vanilla behavior.
float smart_fog_curve(float distance) {
    if (distance <= 1.0) return mix(0.19, 0.20, clamp(distance, 0.0, 1.0));
    if (distance <= 10.0) return mix(0.20, 0.30, (distance - 1.0) / 9.0);
    if (distance <= 25.0) return mix(0.30, 0.40, (distance - 10.0) / 15.0);
    if (distance <= 44.0) return mix(0.40, 0.59, (distance - 25.0) / 19.0);
    if (distance <= 64.0) return mix(0.59, 0.75, (distance - 44.0) / 20.0);
    return mix(0.75, 0.90, clamp((distance - 64.0) / 24.0, 0.0, 1.0));
}

float smart_fog_amount(float distance, float fogStart, float fogEnd) {
    if (fogStart < -1000.0 && fogStart >= -1001.0) {
        float blend = clamp(-fogStart - 1000.0, 0.0, 1.0);
        float forest = smoothstep(12.0, fogEnd, distance);
        return mix(forest, smart_fog_curve(distance), blend);
    }
    if (distance <= fogStart) return 0.0;
    return distance < fogEnd ? smoothstep(fogStart, fogEnd, distance) : 1.0;
}

vec4 linear_fog(vec4 inColor, float vertexDistance, float fogStart, float fogEnd, vec4 fogColor) {
    float fogValue = smart_fog_amount(vertexDistance, fogStart, fogEnd);
    return vec4(mix(inColor.rgb, fogColor.rgb, fogValue * fogColor.a), inColor.a);
}

float linear_fog_fade(float vertexDistance, float fogStart, float fogEnd) {
    return 1.0 - smart_fog_amount(vertexDistance, fogStart, fogEnd);
}

float fog_distance(mat4 modelViewMat, vec3 pos, int shape) {
    if (shape == 0) {
        return length((modelViewMat * vec4(pos, 1.0)).xyz);
    } else {
        float distXZ = length((modelViewMat * vec4(pos.x, 0.0, pos.z, 1.0)).xyz);
        float distY = length((modelViewMat * vec4(0.0, pos.y, 0.0, 1.0)).xyz);
        return max(distXZ, distY);
    }
}
