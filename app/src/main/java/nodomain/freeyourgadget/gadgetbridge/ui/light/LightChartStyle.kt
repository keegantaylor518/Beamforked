package nodomain.freeyourgadget.gadgetbridge.ui.light

import android.graphics.Typeface
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.graphics.fonts.SystemFonts
import android.os.Build
import com.github.mikephil.charting.charts.BarLineChartBase
import com.github.mikephil.charting.charts.Chart
import com.github.mikephil.charting.charts.PieChart

/**
 * Applies the Light frontend's type to MPAndroidChart charts.
 *
 * Chart colors live in res/values(-night)/colors.xml as light_chart_* tokens; this object
 * covers what resources cannot: the Akkurat typeface LightOS ships as a system font.
 */
object LightChartStyle {
    private var cachedFamily: FontFamily? = null
    private var resolved = false

    /** Akkurat at [weight] (100..900) when the system has it, otherwise the default sans serif. */
    @JvmStatic
    @JvmOverloads
    fun typeface(weight: Int = FontStyle.FONT_WEIGHT_NORMAL): Typeface {
        val family = akkuratFamily() ?: return if (weight >= FontStyle.FONT_WEIGHT_MEDIUM) {
            Typeface.create("sans-serif-medium", Typeface.NORMAL)
        } else {
            Typeface.DEFAULT
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return Typeface.DEFAULT
        return runCatching {
            Typeface.CustomFallbackBuilder(family)
                .setStyle(FontStyle(weight, FontStyle.FONT_SLANT_UPRIGHT))
                .setSystemFallback("sans-serif")
                .build()
        }.getOrDefault(Typeface.DEFAULT)
    }

    /** Sets the Light typeface on every text element of [chart]. */
    @JvmStatic
    fun apply(chart: Chart<*>) {
        val regular = typeface()
        chart.xAxis.typeface = regular
        chart.legend.typeface = regular
        chart.description.typeface = regular
        chart.setNoDataTextTypeface(regular)
        if (chart is BarLineChartBase<*>) {
            chart.axisLeft.typeface = regular
            chart.axisRight.typeface = regular
        }
        if (chart is PieChart) {
            chart.setCenterTextTypeface(typeface(FontStyle.FONT_WEIGHT_LIGHT))
            chart.setEntryLabelTypeface(regular)
        }
    }

    @Synchronized
    private fun akkuratFamily(): FontFamily? {
        if (resolved) return cachedFamily
        resolved = true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        cachedFamily = runCatching {
            val fonts = SystemFonts.getAvailableFonts()
                .filter { it.file?.name?.startsWith("Akkurat", ignoreCase = true) == true }
                .filter { it.style.slant == FontStyle.FONT_SLANT_UPRIGHT }
                .distinctBy { it.style.weight }
            if (fonts.isEmpty()) return@runCatching null
            val builder = FontFamily.Builder(fonts.first())
            fonts.drop(1).forEach { font -> runCatching { builder.addFont(font) } }
            builder.build()
        }.getOrNull()
        return cachedFamily
    }
}
