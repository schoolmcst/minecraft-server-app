#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

// The colors of the finished picture: a look, and what was set by hand on top of it.

uniform sampler2D InSampler;

layout(std140) uniform Colors {
    vec4 Basic;  // light, contrast, colors, warmth
    vec4 Mood;   // faded, dark edges, grain
    vec4 Dark;   // what dark places lean to, and how much
    vec4 Bright; // what bright places lean to, and how much
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const vec3 EYE = vec3(0.2126, 0.7152, 0.0722);

float noise(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

void main() {
    vec3 c = clamp(texture(InSampler, texCoord).rgb, 0.0, 1.0);
    c = pow(c, vec3(1.0 / Basic.x));
    c *= vec3(1.0 + 0.17 * Basic.w, 1.0 + 0.035 * Basic.w, 1.0 - 0.17 * Basic.w);

    // Quiet colors gain more than loud ones, so that nothing turns into one flat spot.
    float loud = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    float much = Basic.z > 1.0 ? 1.0 + (Basic.z - 1.0) * (1.0 - 0.55 * loud) : Basic.z;
    c = clamp(mix(vec3(dot(c, EYE)), c, much), 0.0, 1.0);

    // Contrast is a curve: black stays black and white stays white.
    c = Basic.y > 1.0 ? mix(c, c * c * (3.0 - 2.0 * c), Basic.y - 1.0) : mix(vec3(0.5), c, Basic.y);

    float l = clamp(dot(c, EYE), 0.0, 1.0);
    c = mix(c, c * 0.45 + Dark.rgb * 0.55, Dark.a * (1.0 - l) * (1.0 - l));
    c = mix(c, c * 0.5 + c * Bright.rgb * 0.7, Bright.a * l);
    c = c * (1.0 - 0.17 * Mood.x) + 0.085 * Mood.x;

    vec2 m = (texCoord - 0.5) * vec2(1.25, 1.1);
    c *= 1.0 - Mood.y * 0.85 * smoothstep(0.32, 0.92, length(m));
    c += (noise(gl_FragCoord.xy + fract(floor(GameTime * 16000.0) * 0.37) * 911.0) - 0.5) * 0.16 * Mood.z;
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
