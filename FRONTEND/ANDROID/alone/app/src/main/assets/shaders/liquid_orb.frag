#version 460 core
#include <flutter/runtime_effect.glsl>

// ===== ALONE Liquid Orb — core shader =====
// Renders a transparent, fluid glass sphere whose surface is displaced by
// layered noise. Audio amplitude and orb "state" drive how much / how fast
// the surface moves. No waveforms, no dots — pure SDF + noise deformation.

uniform vec2  uResolution;
uniform float uTime;          // seconds, monotonic
uniform float uAudioAmp;      // 0..1, smoothed RMS (see controller)
uniform float uState;         // 0=idle 1=wake 2=emerging 3=impact
                               // 4=forming 5=listening 6=thinking 7=responding 8=dismissing
uniform float uDismissT;      // 0..1 progress of dismiss/compress animation

out vec4 fragColor;

// ---------- noise ----------
vec3 hash3(vec3 p) {
    p = vec3(dot(p, vec3(127.1, 311.7, 74.7)),
              dot(p, vec3(269.5, 183.3, 246.1)),
              dot(p, vec3(113.5, 271.9, 124.6)));
    return -1.0 + 2.0 * fract(sin(p) * 43758.5453123);
}

float simplex3(vec3 p) {
    const float K1 = 0.333333333;
    const float K2 = 0.166666667;
    vec3 i = floor(p + (p.x + p.y + p.z) * K1);
    vec3 d0 = p - i + (i.x + i.y + i.z) * K2;
    vec3 e = step(vec3(0.0), d0 - d0.yzx);
    vec3 i1 = e * (1.0 - e.zxy);
    vec3 i2 = 1.0 - e.zxy * (1.0 - e);
    vec3 d1 = d0 - (i1 - 1.0 * K2);
    vec3 d2 = d0 - (i2 - 2.0 * K2);
    vec3 d3 = d0 - (1.0 - 3.0 * K2);
    vec4 h = max(0.6 - vec4(dot(d0, d0), dot(d1, d1), dot(d2, d2), dot(d3, d3)), 0.0);
    vec4 n = h * h * h * h * vec4(
        dot(d0, hash3(i)),
        dot(d1, hash3(i + i1)),
        dot(d2, hash3(i + i2)),
        dot(d3, hash3(i + 1.0)));
    return dot(vec4(31.316), n);
}

float fbm(vec3 p, int octaves) {
    float sum = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 5; i++) {
        if (i >= octaves) break;
        sum += simplex3(p) * amp;
        p *= 2.02;
        amp *= 0.5;
    }
    return sum;
}

// ---------- state-driven parameters ----------
// Returns: x = deform strength, y = rotation speed, z = noise octaves(as float), w = surface speed
vec4 stateParams(float state) {
    if (state < 0.5)       return vec4(0.04, 0.05, 2.0, 0.15); // idle: calm float
    else if (state < 5.5)  return vec4(0.10, 0.40, 3.0, 0.60); // wake/emerging/impact/forming/listening
    else if (state < 6.5)  return vec4(0.06, 0.15, 3.0, 0.25); // thinking: slow, gentle rotation
    else if (state < 7.5)  return vec4(0.22, 0.80, 4.0, 1.20); // responding: strong audio-driven
    else                   return vec4(0.03, 0.10, 2.0, 0.10); // dismissing: settling
}

// ---------- SDF ----------
float sdSphereDisplaced(vec3 p, float t, float amp, vec4 params) {
    float r = 1.0;
    float baseDist = length(p) - r;
    vec3 n = normalize(p);
    float speed = params.w;
    float noiseVal = fbm(n * 3.0 + vec3(0.0, 0.0, t * speed), int(params.z));
    float audioBoost = 1.0 + amp * 2.5;
    float displacement = noiseVal * params.x * audioBoost;
    return baseDist - displacement;
}

vec3 estimateNormal(vec3 p, float t, float amp, vec4 params) {
    float eps = 0.001;
    vec2 e = vec2(eps, 0.0);
    return normalize(vec3(
        sdSphereDisplaced(p + e.xyy, t, amp, params) - sdSphereDisplaced(p - e.xyy, t, amp, params),
        sdSphereDisplaced(p + e.yxy, t, amp, params) - sdSphereDisplaced(p - e.yxy, t, amp, params),
        sdSphereDisplaced(p + e.yyx, t, amp, params) - sdSphereDisplaced(p - e.yyx, t, amp, params)
    ));
}

// ---------- ray march ----------
float rayMarch(vec3 ro, vec3 rd, float t, float amp, vec4 params, out vec3 hitPos) {
    float d = 0.0;
    for (int i = 0; i < 64; i++) {
        vec3 p = ro + rd * d;
        float dist = sdSphereDisplaced(p, t, amp, params);
        if (dist < 0.001) { hitPos = p; return d; }
        d += dist * 0.7; // under-relax for stability with noisy SDF
        if (d > 6.0) break;
    }
    hitPos = ro + rd * d;
    return -1.0;
}

void main() {
    vec2 uv = (FlutterFragCoord().xy - 0.5 * uResolution) / min(uResolution.x, uResolution.y);

    // Dismiss: compress vertically toward a droplet then fade
    float squeeze = mix(1.0, 0.15, uDismissT);
    uv.y /= squeeze;

    vec4 params = stateParams(uState);
    float rot = uTime * params.y;

    vec3 ro = vec3(0.0, 0.0, 3.0);
    vec3 rd = normalize(vec3(uv, -1.6));

    // slow camera-relative rotation for "thinking" gentle spin
    float c = cos(rot), s = sin(rot);
    mat2 rotM = mat2(c, -s, s, c);
    ro.xz = rotM * ro.xz;
    rd.xz = rotM * rd.xz;

    vec3 hitPos;
    float dist = rayMarch(ro, rd, uTime, uAudioAmp, params, hitPos);

    if (dist < 0.0) {
        fragColor = vec4(0.0); // fully transparent background — no waveform, no dots
        return;
    }

    vec3 normal = estimateNormal(hitPos, uTime, uAudioAmp, params);
    vec3 viewDir = normalize(ro - hitPos);

    // Fresnel term drives physical glass edge brightening
    float fresnel = pow(1.0 - max(dot(normal, viewDir), 0.0), 2.2);

    // Dual Chromatic Caustic Lighting matching stage1_raw.png
    // Left rim: Electric Sky Cyan caustic refraction
    vec3 cyanCaustic  = vec3(0.18, 0.65, 1.0);
    vec3 cyanHighlight = vec3(0.75, 0.94, 1.0);
    // Right/bottom rim: Warm Golden Amber sunlight caustic
    vec3 amberCaustic = vec3(1.00, 0.62, 0.18);
    vec3 amberHighlight = vec3(1.00, 0.85, 0.45);

    // Azimuthal chromatic distribution around sphere surface
    float azimuth = normal.x * 0.5 + 0.5; // 0 = left (cyan), 1 = right (amber)
    vec3 rimColor = mix(cyanCaustic, amberCaustic, smoothstep(0.35, 0.75, azimuth - normal.y * 0.25));

    // Internal curved water lens / bubble reflection near top
    float innerLens = smoothstep(0.20, 0.60, normal.y) * smoothstep(0.90, 0.45, length(hitPos.xy - vec2(0.0, 0.42)));
    vec3 lensHighlight = vec3(0.90, 0.95, 1.0) * innerLens * 0.75;

    // Deep crystal water base with subtle fluid density
    vec3 deepWater = vec3(0.02, 0.06, 0.14);
    vec3 color = mix(deepWater, rimColor, fresnel * 0.85) + lensHighlight;

    // Hot specular highlights
    vec3 lightDir1 = normalize(vec3(-0.6, 0.7, 0.6)); // Left light
    vec3 lightDir2 = normalize(vec3(0.7, -0.4, 0.5)); // Right warm bounce
    float spec1 = pow(max(dot(reflect(-lightDir1, normal), viewDir), 0.0), 32.0);
    float spec2 = pow(max(dot(reflect(-lightDir2, normal), viewDir), 0.0), 28.0);
    color += cyanHighlight * spec1 * 0.95;
    color += amberHighlight * spec2 * 0.75;

    // Audio-reactive fluid glow
    color += rimColor * uAudioAmp * 0.45;

    // Crystal glass transmission: center is transparent, edges and caustics are luminous
    float alpha = mix(0.15, 0.95, fresnel) * (1.0 - uDismissT * 0.35);
    alpha = clamp(alpha + innerLens * 0.4 + spec1 * 0.8, 0.0, 1.0);

    fragColor = vec4(color * alpha, alpha);
}
