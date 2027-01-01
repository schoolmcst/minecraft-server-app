#version 330
#extension GL_ARB_separate_shader_objects : require

// Motion blur: a part of the last picture stays in this one.

uniform sampler2D InSampler;
uniform sampler2D BeforeSampler;

layout(std140) uniform Motion {
    vec4 Much; // x: how large that part is
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 now = texture(InSampler, texCoord).rgb;
    vec4 before = texture(BeforeSampler, texCoord);
    if (before.a < 0.5) { // there is no last picture yet
        fragColor = vec4(now, 1.0);
        return;
    }
    vec3 way = now - before.rgb, far = abs(way);
    // At least one step of 255 each time, or a faint trail would never go away.
    fragColor = vec4(before.rgb + sign(way) * min(far, max(far * (1.0 - Much.x), vec3(1.0 / 255.0))), 1.0);
}
