package com.example.wallpaper

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.WallpaperManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.text.TextPaint
import android.text.TextUtils
import android.view.SurfaceHolder
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.PrayerCalculator
import com.example.data.PrayerRepository
import com.example.data.PreferencesRepository
import com.example.model.AsrSchool
import com.example.model.PrayerId
import com.example.model.PrayerTimetable
import com.example.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Real-time Android Live Wallpaper rendering the exact Namaz timetable board:
 * 7-segment live clock ticking every second, Gregorian/Hijri dates, location, masjid name,
 * all 6 prayer cards with live active-prayer olive highlight, and next-prayer countdown.
 */
class NamazLiveWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = NamazWallpaperEngine()

    private inner class NamazWallpaperEngine : Engine() {

        private val handler = Handler(Looper.getMainLooper())
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val prefsRepo by lazy { PreferencesRepository(applicationContext) }
        private val prayerRepo by lazy { PrayerRepository() }

        @Volatile
        private var prefs: UserPreferences = UserPreferences()

        @Volatile
        private var cachedTimetable: PrayerTimetable? = null

        @Volatile
        private var cachedDayKey: String = ""

        @Volatile
        private var cachedPrefSignature: String = ""

        @Volatile
        private var apiSyncedDayKey: String = ""

        private var isVisible = false
        private var surfaceWidth = 0
        private var surfaceHeight = 0

        private val baseTypeface: Typeface by lazy {
            ResourcesCompat.getFont(applicationContext, R.font.plus_jakarta_sans)
                ?: Typeface.SANS_SERIF
        }

        private val boldTypeface: Typeface by lazy {
            Typeface.create(baseTypeface, Typeface.BOLD)
        }

        private val mediumTypeface: Typeface by lazy {
            Typeface.create(baseTypeface, Typeface.NORMAL)
        }

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = baseTypeface }
        private val cardRect = RectF()
        private val path = Path()

        private val drawRunnable = object : Runnable {
            override fun run() {
                if (!isVisible) return
                drawFrame()
                scheduleNextTick()
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            scope.launch {
                prefsRepo.preferencesFlow.collectLatest { latest ->
                    prefs = latest
                    ensureTimetableFresh(Calendar.getInstance(), forceLocal = true)
                    if (isVisible) {
                        handler.post { drawFrame() }
                    }
                }
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceWidth = width
            surfaceHeight = height
            drawFrame()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            isVisible = visible
            handler.removeCallbacks(drawRunnable)
            if (visible) {
                ensureTimetableFresh(Calendar.getInstance(), forceLocal = false)
                drawFrame()
                scheduleNextTick()
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            isVisible = false
            handler.removeCallbacks(drawRunnable)
        }

        override fun onDestroy() {
            handler.removeCallbacks(drawRunnable)
            scope.cancel()
            super.onDestroy()
        }

        private fun scheduleNextTick() {
            handler.removeCallbacks(drawRunnable)
            val delayMs = (1000L - (System.currentTimeMillis() % 1000L)).coerceIn(80L, 1000L)
            handler.postDelayed(drawRunnable, delayMs)
        }

        private fun ensureTimetableFresh(now: Calendar, forceLocal: Boolean) {
            val currentPrefs = prefs
            val loc = currentPrefs.location ?: run {
                cachedTimetable = null
                cachedDayKey = ""
                return
            }
            val dayKey = "${now.get(Calendar.YEAR)}-${now.get(Calendar.DAY_OF_YEAR)}"
            val sig = "${loc.latitude},${loc.longitude}|${currentPrefs.method.name}|${currentPrefs.adjustments}"
            val needCalc = forceLocal || cachedTimetable == null || cachedDayKey != dayKey || cachedPrefSignature != sig
            if (needCalc) {
                cachedDayKey = dayKey
                cachedPrefSignature = sig
                cachedTimetable = prayerRepo.computeLocal(loc, now, currentPrefs.method, currentPrefs.adjustments)
            }
            val syncKey = "$dayKey|$sig"
            if (apiSyncedDayKey != syncKey) {
                apiSyncedDayKey = syncKey
                scope.launch {
                    val remote = prayerRepo.fetchFromApi(loc, now, currentPrefs.method, currentPrefs.adjustments)
                    if (remote != null && cachedPrefSignature == sig) {
                        cachedTimetable = remote
                        if (isVisible) handler.post { drawFrame() }
                    }
                }
            }
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    renderTimetable(canvas)
                }
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (_: IllegalArgumentException) {
                        // Surface released mid-draw
                    }
                }
            }
        }

        private fun renderTimetable(canvas: Canvas) {
            val w = canvas.width.toFloat()
            val h = canvas.height.toFloat()
            if (w <= 0f || h <= 0f) return

            val density = resources.displayMetrics.density
            val dp = { v: Float -> v * density }

            val currentPrefs = prefs
            val now = Calendar.getInstance()
            ensureTimetableFresh(now, forceLocal = false)
            val table = cachedTimetable
            val useHanafi = currentPrefs.primaryAsrSchool == AsrSchool.HANAFI
            val use24 = currentPrefs.use24HourFormat
            val active = table?.let { PrayerCalculator.resolveActivePrayer(it, now, useHanafi) }

            val dark = currentPrefs.darkMode
            val bgColor = if (dark) 0xFF14180E.toInt() else 0xFFECF0D6.toInt()
            val cardBg = if (dark) 0xFF1E2416.toInt() else 0xFFFFFFFF.toInt()
            val activeBg = 0xFF7D8B34.toInt()
            val onActive = 0xFFFFFFFF.toInt()
            val inkPrimary = if (dark) 0xFFF2F5E6.toInt() else 0xFF1A1D12.toInt()
            val inkSecondary = if (dark) 0xFFB7BE9C.toInt() else 0xFF4C5338.toInt()
            val dividerColor = if (dark) 0xFF313926.toInt() else 0xFFDDE1CA.toInt()
            val activeDivider = 0xFFA0AF54.toInt()
            val ghostColor = if (dark) 0xFF22281A.toInt() else 0xFFDFE4C6.toInt()
            val barBg = if (dark) 0xE81E2416.toInt() else 0xE8FFFFFF.toInt()

            // Fill canvas background
            canvas.drawColor(bgColor)

            // Responsive max width & horizontal margins (keeps tablets & tall phones balanced)
            val maxContentW = dp(640f)
            val contentW = (w - dp(20f)).coerceAtMost(maxContentW)
            val startX = (w - contentW) / 2f
            val endX = startX + contentW

            val topMargin = dp(currentPrefs.wallpaperTopOffsetDp.toFloat()).coerceIn(dp(8f), h * 0.25f)
            val bottomMargin = dp(20f)
            var y = topMargin

            // 1. Live 7-Segment Clock (left) + Gregorian & Hijri Dates (right)
            val digitH = (contentW * 0.082f).coerceIn(dp(26f), dp(42f))
            val hourNum = if (use24) {
                now.get(Calendar.HOUR_OF_DAY)
            } else {
                val hr = now.get(Calendar.HOUR)
                if (hr == 0) 12 else hr
            }
            val hh = "%02d".format(hourNum)
            val mm = "%02d".format(now.get(Calendar.MINUTE))
            val ss = "%02d".format(now.get(Calendar.SECOND))
            val amPm = if (use24) null else if (now.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"

            drawSevenSegmentClock(
                canvas = canvas,
                left = startX + dp(2f),
                top = y,
                digitHeight = digitH,
                hours = hh,
                minutes = mm,
                seconds = ss,
                amPm = amPm,
                activeColor = inkPrimary,
                ghostColor = ghostColor
            )

            // Right-aligned dates
            val gregStr = SimpleDateFormat("d MMMM, EEE yyyy", Locale.ENGLISH).format(now.time)
            val hijriStr = table?.hijriLabel ?: PrayerCalculator.computeHijriDate(now, currentPrefs.adjustments.hijriDays)

            textPaint.typeface = mediumTypeface
            textPaint.color = inkPrimary
            textPaint.textSize = (contentW * 0.032f).coerceIn(dp(11.5f), dp(15f))
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(gregStr, endX - dp(2f), y + digitH * 0.44f, textPaint)

            textPaint.typeface = baseTypeface
            textPaint.color = inkSecondary
            textPaint.textSize = (contentW * 0.029f).coerceIn(dp(10.5f), dp(13.5f))
            val hijriEllip = TextUtils.ellipsize(hijriStr, textPaint, contentW * 0.44f, TextUtils.TruncateAt.END).toString()
            canvas.drawText(hijriEllip, endX - dp(2f), y + digitH * 0.94f, textPaint)

            y += digitH + dp(12f)

            // 2. Location pin + city name
            val locText = currentPrefs.location?.displayName ?: "OPEN NAMAZ TIME APP TO SET LOCATION"
            drawLocationPinIcon(canvas, startX + dp(8f), y + dp(6f), dp(7f), inkPrimary)
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.typeface = mediumTypeface
            textPaint.color = inkPrimary
            textPaint.textSize = (contentW * 0.031f).coerceIn(dp(11f), dp(14f))
            val locEllip = TextUtils.ellipsize(locText, textPaint, contentW - dp(28f), TextUtils.TruncateAt.END).toString()
            canvas.drawText(locEllip, startX + dp(22f), y + dp(11f), textPaint)
            y += dp(20f)

            // 3. Masjid dome icon + Masjid name + source tag
            drawMosqueIcon(canvas, startX + dp(8f), y + dp(6.5f), dp(7f), inkPrimary)
            textPaint.typeface = baseTypeface
            textPaint.color = inkPrimary
            textPaint.textSize = (contentW * 0.029f).coerceIn(dp(10.5f), dp(13f))
            val masjidEllip = TextUtils.ellipsize(currentPrefs.masjidName, textPaint, contentW * 0.65f, TextUtils.TruncateAt.END).toString()
            canvas.drawText(masjidEllip, startX + dp(22f), y + dp(11f), textPaint)

            val srcText = table?.sourceLabel ?: currentPrefs.method.shortName
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.color = inkSecondary
            textPaint.textSize = (contentW * 0.024f).coerceIn(dp(9f), dp(11f))
            canvas.drawText(srcText, endX - dp(2f), y + dp(11f), textPaint)
            y += dp(20f)

            // Reserve space for bottom countdown pill
            val barH = dp(44f)
            val gap = dp(8f)
            val gridTop = y + dp(2f)
            val gridBottom = h - bottomMargin - barH - gap
            val gridH = (gridBottom - gridTop).coerceAtLeast(dp(240f))

            val colW = (contentW - gap) / 2f
            val rowH = (gridH - gap * 2f) / 3f

            val fmt: (Int?) -> String = { m ->
                if (m == null) "--:--" else PrayerCalculator.formatMinutes(m, use24)
            }
            val jam = currentPrefs.jamaatTimes
            val currentPrayer = active?.currentPrayer
            val asrPrimary = if (useHanafi) table?.asrHanafi else table?.asrShafai

            data class CardSpec(
                val id: PrayerId,
                val title: String,
                val primaryLabel: String,
                val primaryTime: String,
                val rows: List<Pair<String, String>>
            )

            val cards = listOf(
                CardSpec(
                    id = PrayerId.FAJR,
                    title = "Fajr",
                    primaryLabel = "Start",
                    primaryTime = fmt(table?.fajrStart),
                    rows = listOf(
                        "Jamaat" to jam.fajr.ifBlank { "--:--" },
                        "Qaza/Sunrise" to fmt(table?.sunrise),
                        "Ishraaq" to fmt(table?.ishraaq),
                        "Chaasht" to fmt(table?.chaasht)
                    )
                ),
                CardSpec(
                    id = PrayerId.ZOHAR,
                    title = "Zohar",
                    primaryLabel = "Start",
                    primaryTime = fmt(table?.zoharStart),
                    rows = listOf(
                        "Jamaat" to jam.zohar.ifBlank { "--:--" },
                        "Zawaal" to fmt(table?.zawaal),
                        "Qaza (Hanafi)" to fmt(table?.asrHanafi),
                        "Qaza (Shafai)" to fmt(table?.asrShafai)
                    )
                ),
                CardSpec(
                    id = PrayerId.ASR,
                    title = "Asr",
                    primaryLabel = "Start",
                    primaryTime = fmt(asrPrimary),
                    rows = listOf(
                        "Jamaat" to jam.asr.ifBlank { "--:--" },
                        "Start (Hanafi)" to fmt(table?.asrHanafi),
                        "Start (Shafai)" to fmt(table?.asrShafai),
                        "Qaza" to fmt(table?.sunset)
                    )
                ),
                CardSpec(
                    id = PrayerId.MAGHRIB,
                    title = "Maghrib",
                    primaryLabel = "Start",
                    primaryTime = fmt(table?.maghribStart),
                    rows = listOf(
                        "Jamaat" to if (jam.maghribAuto) fmt(table?.maghribStart) else jam.maghrib.ifBlank { "--:--" },
                        "Sunset" to fmt(table?.sunset),
                        "Iftaar" to fmt(table?.maghribStart),
                        "Qaza" to fmt(table?.ishaStart)
                    )
                ),
                CardSpec(
                    id = PrayerId.ISHA,
                    title = "Isha",
                    primaryLabel = "Start",
                    primaryTime = fmt(table?.ishaStart),
                    rows = listOf(
                        "Jamaat" to jam.isha.ifBlank { "--:--" },
                        "Qaza" to fmt(table?.fajrStart),
                        "Tahajjud" to fmt(table?.tahajjud),
                        "Sahoor End" to fmt(table?.sahoorEnd)
                    )
                ),
                CardSpec(
                    id = PrayerId.JUMA,
                    title = "Juma",
                    primaryLabel = "Khutba",
                    primaryTime = jam.jumaMain.ifBlank { "--:--" },
                    rows = listOf(
                        "Khutba 1" to jam.khutba1.ifBlank { "--:--" },
                        "Khutba 2" to jam.khutba2.ifBlank { "--:--" },
                        "Khutba 3" to jam.khutba3.ifBlank { "--:--" },
                        "Khutba 4" to jam.khutba4.ifBlank { "--:--" }
                    )
                )
            )

            cards.forEachIndexed { index, spec ->
                val rowIdx = index / 2
                val colIdx = index % 2
                val cx = startX + colIdx * (colW + gap)
                val cy = gridTop + rowIdx * (rowH + gap)
                val isActive = spec.id == currentPrayer

                drawPrayerCard(
                    canvas = canvas,
                    left = cx,
                    top = cy,
                    width = colW,
                    height = rowH,
                    title = spec.title,
                    primaryLabel = spec.primaryLabel,
                    primaryTime = spec.primaryTime,
                    rows = spec.rows,
                    bg = if (isActive) activeBg else cardBg,
                    fg = if (isActive) onActive else inkPrimary,
                    sec = if (isActive) 0xEBFFFFFF.toInt() else inkSecondary,
                    div = if (isActive) activeDivider else dividerColor,
                    headerDiv = if (isActive) 0xAAFFFFFF.toInt() else (inkPrimary and 0x00FFFFFF) or 0xB8000000.toInt(),
                    dp = dp
                )
            }

            // 4. Bottom live Next Prayer countdown bar
            val barTop = gridBottom + gap
            cardRect.set(startX, barTop, endX, barTop + barH)
            fillPaint.color = barBg
            canvas.drawRoundRect(cardRect, dp(8f), dp(8f), fillPaint)

            val nextLine = if (active != null) {
                val amPmSuffix = if (use24) "" else " ${PrayerCalculator.formatAmPm(active.nextPrayerTimeMinutes)}"
                "Next: ${active.nextPrayer.title} at ${PrayerCalculator.formatMinutes(active.nextPrayerTimeMinutes, use24)}$amPmSuffix"
            } else {
                "Open Namaz Time to enable GPS location"
            }
            val countLine = if (active != null) {
                "In ${PrayerCalculator.formatCountdown(active.secondsUntilNext)}"
            } else {
                "Real-time Namaz Wallpaper"
            }

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.typeface = boldTypeface
            textPaint.color = inkPrimary
            textPaint.textSize = dp(13f)
            canvas.drawText(nextLine, startX + dp(14f), barTop + barH * 0.61f, textPaint)

            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.typeface = mediumTypeface
            textPaint.color = activeBg
            textPaint.textSize = dp(13f)
            canvas.drawText(countLine, endX - dp(14f), barTop + barH * 0.61f, textPaint)
        }

        private fun drawPrayerCard(
            canvas: Canvas,
            left: Float,
            top: Float,
            width: Float,
            height: Float,
            title: String,
            primaryLabel: String,
            primaryTime: String,
            rows: List<Pair<String, String>>,
            bg: Int,
            fg: Int,
            sec: Int,
            div: Int,
            headerDiv: Int,
            dp: (Float) -> Float
        ) {
            cardRect.set(left, top, left + width, top + height)
            fillPaint.color = bg
            canvas.drawRoundRect(cardRect, dp(4f), dp(4f), fillPaint)

            val padX = dp(10f)
            val padY = dp(8f)
            val innerL = left + padX
            val innerR = left + width - padX
            val innerW = width - padX * 2f

            // Header section (~31% of card height)
            val headerH = height * 0.30f
            val titleSize = (width * 0.115f).coerceIn(dp(16f), dp(22f))
            val subSize = (width * 0.07f).coerceIn(dp(10.5f), dp(13f))
            val mainTimeSize = (width * 0.14f).coerceIn(dp(18f), dp(26f))

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.typeface = baseTypeface
            textPaint.color = fg
            textPaint.textSize = titleSize
            canvas.drawText(title, innerL, top + padY + titleSize * 0.85f, textPaint)

            textPaint.color = sec
            textPaint.textSize = subSize
            canvas.drawText(primaryLabel, innerL, top + headerH - dp(4f), textPaint)

            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.typeface = mediumTypeface
            textPaint.color = fg
            textPaint.textSize = mainTimeSize
            canvas.drawText(primaryTime, innerR, top + headerH - dp(6f), textPaint)

            // Header rule
            val hRuleY = top + headerH
            strokePaint.color = headerDiv
            strokePaint.strokeWidth = dp(0.9f)
            canvas.drawLine(innerL, hRuleY, innerR, hRuleY, strokePaint)

            // 4 sub-rows
            val rowsTop = hRuleY
            val rowsBottom = top + height - padY * 0.5f
            val eachH = (rowsBottom - rowsTop) / rows.size.toFloat()
            val labelSize = (width * 0.071f).coerceIn(dp(10f), dp(13f))
            val valSize = (width * 0.083f).coerceIn(dp(11.5f), dp(15.5f))

            rows.forEachIndexed { idx, (label, value) ->
                val ry = rowsTop + idx * eachH
                val baseline = ry + eachH * 0.64f

                textPaint.textAlign = Paint.Align.LEFT
                textPaint.typeface = baseTypeface
                textPaint.color = sec
                textPaint.textSize = labelSize
                val maxLabelW = innerW * 0.62f
                val ellipLabel = TextUtils.ellipsize(label, textPaint, maxLabelW, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ellipLabel, innerL, baseline, textPaint)

                textPaint.textAlign = Paint.Align.RIGHT
                textPaint.typeface = mediumTypeface
                textPaint.color = fg
                textPaint.textSize = valSize
                canvas.drawText(value, innerR, baseline, textPaint)

                if (idx < rows.lastIndex) {
                    strokePaint.color = div
                    strokePaint.strokeWidth = dp(0.75f)
                    val lineY = ry + eachH
                    canvas.drawLine(innerL, lineY, innerR, lineY, strokePaint)
                }
            }
        }

        private fun drawSevenSegmentClock(
            canvas: Canvas,
            left: Float,
            top: Float,
            digitHeight: Float,
            hours: String,
            minutes: String,
            seconds: String,
            amPm: String?,
            activeColor: Int,
            ghostColor: Int
        ) {
            val digitW = digitHeight * 0.56f
            val colonW = digitHeight * 0.22f
            val gap = digitHeight * 0.10f
            var x = left

            val drawPair = { s: String ->
                s.forEach { ch ->
                    drawSevenSegmentDigit(canvas, x, top, digitW, digitHeight, ch, activeColor, ghostColor)
                    x += digitW + gap
                }
            }
            val drawColon = {
                val r = (colonW * 0.34f).coerceAtLeast(2.2f)
                val cx = x + colonW / 2f
                fillPaint.color = activeColor
                canvas.drawCircle(cx, top + digitHeight * 0.3f, r, fillPaint)
                canvas.drawCircle(cx, top + digitHeight * 0.7f, r, fillPaint)
                x += colonW + gap
            }

            drawPair(hours)
            drawColon()
            drawPair(minutes)
            drawColon()
            drawPair(seconds)

            if (!amPm.isNullOrEmpty()) {
                textPaint.textAlign = Paint.Align.LEFT
                textPaint.typeface = mediumTypeface
                textPaint.color = activeColor
                textPaint.textSize = digitHeight * 0.36f
                canvas.drawText(amPm, x, top + digitHeight * 0.98f, textPaint)
            }
        }

        private fun drawSevenSegmentDigit(
            canvas: Canvas,
            left: Float,
            top: Float,
            w: Float,
            h: Float,
            ch: Char,
            activeColor: Int,
            ghostColor: Int
        ) {
            val segs = SEGMENT_MAP[ch] ?: BooleanArray(7)
            val t = (w * 0.2f).coerceAtLeast(3f)
            val g = t * 0.28f
            val midY = top + h / 2f

            drawHSeg(canvas, left + g, left + w - g, top, t, if (segs[0]) activeColor else ghostColor)
            drawVSeg(canvas, left + w - t, top + g, midY - g * 0.6f, t, if (segs[1]) activeColor else ghostColor)
            drawVSeg(canvas, left + w - t, midY + g * 0.6f, top + h - g, t, if (segs[2]) activeColor else ghostColor)
            drawHSeg(canvas, left + g, left + w - g, top + h - t, t, if (segs[3]) activeColor else ghostColor)
            drawVSeg(canvas, left, midY + g * 0.6f, top + h - g, t, if (segs[4]) activeColor else ghostColor)
            drawVSeg(canvas, left, top + g, midY - g * 0.6f, t, if (segs[5]) activeColor else ghostColor)
            drawHSeg(canvas, left + g, left + w - g, midY - t / 2f, t, if (segs[6]) activeColor else ghostColor)
        }

        private fun drawHSeg(canvas: Canvas, l: Float, r: Float, top: Float, t: Float, color: Int) {
            val bev = t / 2f
            path.reset()
            path.moveTo(l, top + bev)
            path.lineTo(l + bev, top)
            path.lineTo(r - bev, top)
            path.lineTo(r, top + bev)
            path.lineTo(r - bev, top + t)
            path.lineTo(l + bev, top + t)
            path.close()
            fillPaint.color = color
            canvas.drawPath(path, fillPaint)
        }

        private fun drawVSeg(canvas: Canvas, x: Float, top: Float, bottom: Float, t: Float, color: Int) {
            val bev = t / 2f
            path.reset()
            path.moveTo(x + bev, top)
            path.lineTo(x + t, top + bev)
            path.lineTo(x + t, bottom - bev)
            path.lineTo(x + bev, bottom)
            path.lineTo(x, bottom - bev)
            path.lineTo(x, top + bev)
            path.close()
            fillPaint.color = color
            canvas.drawPath(path, fillPaint)
        }

        private fun drawLocationPinIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
            strokePaint.color = color
            strokePaint.strokeWidth = r * 0.24f
            canvas.drawCircle(cx, cy - r * 0.2f, r * 0.62f, strokePaint)
            path.reset()
            path.moveTo(cx - r * 0.45f, cy + r * 0.22f)
            path.lineTo(cx, cy + r * 0.92f)
            path.lineTo(cx + r * 0.45f, cy + r * 0.22f)
            canvas.drawPath(path, strokePaint)
        }

        private fun drawMosqueIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
            strokePaint.color = color
            strokePaint.strokeWidth = r * 0.22f
            val baseBottom = cy + r * 0.72f
            // Base line
            canvas.drawLine(cx - r, baseBottom, cx + r, baseBottom, strokePaint)
            // Dome arc
            cardRect.set(cx - r * 0.58f, cy - r * 0.48f, cx + r * 0.58f, cy + r * 0.65f)
            canvas.drawArc(cardRect, 180f, 180f, false, strokePaint)
            // Spire
            canvas.drawLine(cx, cy - r * 0.48f, cx, cy - r * 0.85f, strokePaint)
            // Left minaret
            canvas.drawLine(cx - r * 0.78f, baseBottom, cx - r * 0.78f, cy - r * 0.55f, strokePaint)
            // Right minaret
            canvas.drawLine(cx + r * 0.78f, baseBottom, cx + r * 0.78f, cy - r * 0.55f, strokePaint)
        }
    }

    companion object {
        private val SEGMENT_MAP = mapOf(
            '0' to booleanArrayOf(true, true, true, true, true, true, false),
            '1' to booleanArrayOf(false, true, true, false, false, false, false),
            '2' to booleanArrayOf(true, true, false, true, true, false, true),
            '3' to booleanArrayOf(true, true, true, true, false, false, true),
            '4' to booleanArrayOf(false, true, true, false, false, true, true),
            '5' to booleanArrayOf(true, false, true, true, false, true, true),
            '6' to booleanArrayOf(true, false, true, true, true, true, true),
            '7' to booleanArrayOf(true, true, true, false, false, false, false),
            '8' to booleanArrayOf(true, true, true, true, true, true, true),
            '9' to booleanArrayOf(true, true, true, true, false, true, true)
        )

        fun launchLiveWallpaperPicker(context: Context) {
            val component = ComponentName(context, NamazLiveWallpaperService::class.java)
            val directIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(directIntent)
            } catch (_: Exception) {
                val fallbackIntent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(fallbackIntent) }
            }
        }
    }
}
