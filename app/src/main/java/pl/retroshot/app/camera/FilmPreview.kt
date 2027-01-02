package pl.retroshot.app.camera

import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.View
import pl.retroshot.app.film.Film

/** Same maths as Film.curve and the grain of Film.render, on the GPU. */
private const val SHADER = """
uniform shader content;
uniform float3 mr, mg, mb, off, shadow, high;
uniform float contrast, lift, white, amount, grain;
half4 main(float2 p) {
    half4 source = content.eval(p);
    float3 c = float3(source.rgb);
    float3 v = max(float3(dot(mr, c), dot(mg, c), dot(mb, c)) + off, 0.0);
    float3 t = mix(v, 0.8 + 0.2 * (1.0 - exp(-(v - 0.8) / 0.2)), step(0.8, v));
    t += (t * t * (3.0 - 2.0 * t) - t) * contrast;
    float3 toned = lift + t * (white - lift) + shadow * (1.0 - t) * (1.0 - t) + high * t * t;
    float3 o = mix(min(v, 1.0), toned, amount);
    float n = fract(sin(dot(floor(p / 1.5), float2(12.9898, 78.233))) * 43758.5453) - 0.5;
    float l = clamp(dot(o, float3(0.3, 0.59, 0.11)), 0.0, 1.0);
    o += n * grain * 0.13 * (0.35 + 2.6 * l * (1.0 - l));
    return half4(half3(clamp(o, 0.0, 1.0)), source.a);
}
"""

/** Shows the film's colours on the viewfinder. Android 13+ gets the full curves, older versions the colour matrix. */
fun applyPreview(view: View, film: Film) {
    val m = film.matrix
    if (Build.VERSION.SDK_INT >= 33) {
        view.setRenderEffect(if (film.amount == 0f) null else runCatching {
            val shader = RuntimeShader(SHADER)
            shader.setFloatUniform("mr", m[0], m[1], m[2])
            shader.setFloatUniform("mg", m[5], m[6], m[7])
            shader.setFloatUniform("mb", m[10], m[11], m[12])
            shader.setFloatUniform("off", m[4] / 255f, m[9] / 255f, m[14] / 255f)
            shader.setFloatUniform("shadow", film.shadow[0] / 255f, film.shadow[1] / 255f, film.shadow[2] / 255f)
            shader.setFloatUniform("high", film.high[0] / 255f, film.high[1] / 255f, film.high[2] / 255f)
            shader.setFloatUniform("contrast", film.contrast)
            shader.setFloatUniform("lift", film.lift)
            shader.setFloatUniform("white", film.white)
            shader.setFloatUniform("amount", film.amount)
            shader.setFloatUniform("grain", film.grain)
            RenderEffect.createRuntimeShaderEffect(shader, "content")
        }.getOrNull())
    } else {
        val paint = if (film.amount == 0f) null else Paint().apply { colorFilter = ColorMatrixColorFilter(m) }
        view.setLayerType(if (paint != null) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE, paint)
    }
}
