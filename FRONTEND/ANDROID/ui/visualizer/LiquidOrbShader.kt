package com.alone.ui.visualizer

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build

/**
 * LiquidOrbShader — Native Android GPU shader runtime using AGSL (Android Graphics Shading Language).
 *
 * Implements the exact ray-marched SDF sphere, layered Simplex/FBM noise surface displacement,
 * Fresnel glass brightening, and audio-reactive inner glow defined in liquid_orb.frag.
 */
class LiquidOrbShader {

    companion object {
        val AGSL_SOURCE = """
            uniform float2 uResolution;
            uniform float uTime;
            uniform float uAudioAmp;
            uniform float uState;
            uniform float uDismissT;

            float3 hash3(float3 p) {
                p = float3(dot(p, float3(127.1, 311.7, 74.7)),
                           dot(p, float3(269.5, 183.3, 246.1)),
                           dot(p, float3(113.5, 271.9, 124.6)));
                return -1.0 + 2.0 * fract(sin(p) * 43758.5453123);
            }

            float simplex3(float3 p) {
                const float K1 = 0.333333333;
                const float K2 = 0.166666667;
                float3 i = floor(p + (p.x + p.y + p.z) * K1);
                float3 d0 = p - i + (i.x + i.y + i.z) * K2;
                float3 e = step(float3(0.0), d0 - d0.yzx);
                float3 i1 = e * (1.0 - e.zxy);
                float3 i2 = 1.0 - e.zxy * (1.0 - e);
                float3 d1 = d0 - (i1 - 1.0 * K2);
                float3 d2 = d0 - (i2 - 2.0 * K2);
                float3 d3 = d0 - (1.0 - 3.0 * K2);
                float4 h = max(0.6 - float4(dot(d0, d0), dot(d1, d1), dot(d2, d2), dot(d3, d3)), 0.0);
                float4 n = h * h * h * h * float4(
                    dot(d0, hash3(i)),
                    dot(d1, hash3(i + i1)),
                    dot(d2, hash3(i + i2)),
                    dot(d3, hash3(i + 1.0)));
                return dot(float4(31.316), n);
            }

            float fbm(float3 p, int octaves) {
                float sum = 0.0;
                float amp = 0.5;
                for (int i = 0; i < 4; i++) {
                    if (i >= octaves) break;
                    sum += simplex3(p) * amp;
                    p *= 2.02;
                    amp *= 0.5;
                }
                return sum;
            }

            float4 stateParams(float state) {
                if (state < 0.5)       return float4(0.04, 0.05, 2.0, 0.15); // idle: calm float
                else if (state < 5.5)  return float4(0.10, 0.40, 3.0, 0.60); // wake/emerging/impact/forming/listening
                else if (state < 6.5)  return float4(0.06, 0.15, 3.0, 0.25); // thinking: slow, gentle rotation
                else if (state < 7.5)  return float4(0.22, 0.80, 4.0, 1.20); // responding: strong audio-driven
                else                   return float4(0.03, 0.10, 2.0, 0.10); // dismissing: settling
            }

            float sdSphereDisplaced(float3 p, float t, float amp, float4 params) {
                float r = 1.0;
                float baseDist = length(p) - r;
                float3 n = normalize(p);
                float speed = params.w;
                float noiseVal = fbm(n * 3.0 + float3(0.0, 0.0, t * speed), int(params.z));
                float audioBoost = 1.0 + amp * 2.5;
                float displacement = noiseVal * params.x * audioBoost;
                return baseDist - displacement;
            }

            float3 estimateNormal(float3 p, float t, float amp, float4 params) {
                float eps = 0.002;
                float2 e = float2(eps, 0.0);
                return normalize(float3(
                    sdSphereDisplaced(p + e.xyy, t, amp, params) - sdSphereDisplaced(p - e.xyy, t, amp, params),
                    sdSphereDisplaced(p + e.yxy, t, amp, params) - sdSphereDisplaced(p - e.yxy, t, amp, params),
                    sdSphereDisplaced(p + e.yyx, t, amp, params) - sdSphereDisplaced(p - e.yyx, t, amp, params)
                ));
            }

            float rayMarch(float3 ro, float3 rd, float t, float amp, float4 params, out float3 hitPos) {
                float d = 0.0;
                for (int i = 0; i < 48; i++) {
                    float3 p = ro + rd * d;
                    float dist = sdSphereDisplaced(p, t, amp, params);
                    if (dist < 0.002) { hitPos = p; return d; }
                    d += dist * 0.75;
                    if (d > 5.5) break;
                }
                hitPos = ro + rd * d;
                return -1.0;
            }

            half4 main(float2 fragCoord) {
                float2 uv = (fragCoord - 0.5 * uResolution) / min(uResolution.x, uResolution.y);

                float squeeze = mix(1.0, 0.15, uDismissT);
                uv.y /= squeeze;

                float4 params = stateParams(uState);
                float rot = uTime * params.y;

                float3 ro = float3(0.0, 0.0, 3.0);
                float3 rd = normalize(float3(uv, -1.6));

                float c = cos(rot), s = sin(rot);
                float2x2 rotM = float2x2(c, -s, s, c);
                ro.xz = rotM * ro.xz;
                rd.xz = rotM * rd.xz;

                float3 hitPos;
                float dist = rayMarch(ro, rd, uTime, uAudioAmp, params, hitPos);

                if (dist < 0.0) {
                    return half4(0.0);
                }

                float3 normal = estimateNormal(hitPos, uTime, uAudioAmp, params);
                float3 viewDir = normalize(ro - hitPos);

                float fresnel = pow(1.0 - max(dot(normal, viewDir), 0.0), 2.5);

                float3 deep   = float3(0.05, 0.20, 0.45);
                float3 mid    = float3(0.25, 0.55, 0.95);
                float3 rim    = float3(0.75, 0.92, 1.00);

                float3 baseColor = mix(deep, mid, 0.5 + 0.5 * normal.y);
                float3 color = mix(baseColor, rim, fresnel);

                float3 lightDir = normalize(float3(0.4, 0.6, 0.8));
                float spec = pow(max(dot(reflect(-lightDir, normal), viewDir), 0.0), 24.0);
                color += float3(1.0) * spec * 0.8;

                color += mid * uAudioAmp * 0.35;

                float alpha = mix(0.55, 0.92, fresnel) * (1.0 - uDismissT * 0.3);
                return half4(color * alpha, alpha);
            }
        """.trimIndent()
    }

    private var runtimeShader: Any? = null
    private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var isSupported = false

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                runtimeShader = android.graphics.RuntimeShader(AGSL_SOURCE)
                isSupported = true
            } catch (e: Throwable) {
                isSupported = false
                runtimeShader = null
            }
        }
    }

    fun isGpuShaderActive(): Boolean = isSupported && runtimeShader != null

    fun drawGpuOrb(
        canvas: Canvas,
        rect: RectF,
        timeSeconds: Float,
        audioAmp: Float,
        stateIndex: Float,
        dismissT: Float
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shader = runtimeShader as? android.graphics.RuntimeShader ?: return
            shader.setFloatUniform("uResolution", rect.width(), rect.height())
            shader.setFloatUniform("uTime", timeSeconds)
            shader.setFloatUniform("uAudioAmp", audioAmp.coerceIn(0f, 1f))
            shader.setFloatUniform("uState", stateIndex)
            shader.setFloatUniform("uDismissT", dismissT.coerceIn(0f, 1f))

            shaderPaint.shader = shader
            canvas.save()
            canvas.translate(rect.left, rect.top)
            canvas.drawRect(0f, 0f, rect.width(), rect.height(), shaderPaint)
            canvas.restore()
        }
    }
}
