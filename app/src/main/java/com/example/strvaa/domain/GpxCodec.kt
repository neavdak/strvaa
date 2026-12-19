package com.example.strvaa.domain

import com.example.strvaa.model.ActivityMode
import com.example.strvaa.model.PinType
import com.example.strvaa.model.RoutePin
import com.example.strvaa.model.RunSession
import com.example.strvaa.model.TrackPoint
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.xml.parsers.SAXParserFactory

object GpxCodec {

    fun encode(session: RunSession): String {
        val sb = StringBuilder(session.points.size * 110 + 512)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<gpx version=\"1.1\" creator=\"Strvaa\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        sb.append("  <metadata>\n")
        sb.append("    <name>").append(escapeXml(session.title)).append("</name>\n")
        sb.append("    <time>").append(formatIsoUtc(session.startedAtMs)).append("</time>\n")
        sb.append("  </metadata>\n")

        for (pin in session.pins) {
            sb.append("  <wpt lat=\"").append(formatCoord(pin.latitude))
                .append("\" lon=\"").append(formatCoord(pin.longitude)).append("\">\n")
            sb.append("    <name>").append(escapeXml(pin.label)).append("</name>\n")
            sb.append("    <type>").append(pin.type.name).append("</type>\n")
            sb.append("    <time>").append(formatIsoUtc(pin.timestampMs)).append("</time>\n")
            sb.append("  </wpt>\n")
        }

        sb.append("  <trk>\n")
        sb.append("    <name>").append(escapeXml(session.title)).append("</name>\n")
        sb.append("    <type>").append(if (session.mode == ActivityMode.WALK) "walking" else "running").append("</type>\n")
        if (session.notes.isNotBlank()) {
            sb.append("    <desc>").append(escapeXml(session.notes)).append("</desc>\n")
        }

        var openSeg = false
        var lastSegIndex = -1
        for (pt in session.points) {
            if (!openSeg || pt.segmentIndex != lastSegIndex) {
                if (openSeg) sb.append("    </trkseg>\n")
                sb.append("    <trkseg>\n")
                openSeg = true
                lastSegIndex = pt.segmentIndex
            }
            sb.append("      <trkpt lat=\"").append(formatCoord(pt.latitude))
                .append("\" lon=\"").append(formatCoord(pt.longitude)).append("\">\n")
            if (pt.altitudeMeters != 0.0) {
                sb.append("        <ele>").append(String.format(Locale.US, "%.2f", pt.altitudeMeters)).append("</ele>\n")
            }
            sb.append("        <time>").append(formatIsoUtc(pt.timestampMs)).append("</time>\n")
            sb.append("      </trkpt>\n")
        }
        if (openSeg) sb.append("    </trkseg>\n")

        sb.append("  </trk>\n")
        sb.append("</gpx>\n")
        return sb.toString()
    }

    fun decode(xml: String, fallbackTitle: String = "Imported Route"): RunSession? {
        if (xml.isBlank()) return null

        var title: String? = null
        var notes = ""
        var mode = ActivityMode.RUN
        val rawPoints = ArrayList<TrackPoint>()
        val rawPins = ArrayList<RoutePin>()

        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val parser = factory.newSAXParser()

        parser.parse(
            InputSource(StringReader(xml)),
            object : DefaultHandler() {
                private var inTrk = false
                private var inTrkPt = false
                private var inWpt = false
                private var segIndex = -1
                private var lat = 0.0
                private var lon = 0.0
                private var ele = 0.0
                private var timeMs = 0L
                private var wptName = ""
                private var wptType = PinType.CHECKPOINT
                private val textBuf = StringBuilder()

                override fun resolveEntity(publicId: String?, systemId: String?): InputSource {
                    return InputSource(StringReader(""))
                }

                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                    val tag = (qName ?: localName ?: "").substringAfterLast(':').lowercase(Locale.US)
                    textBuf.setLength(0)
                    when (tag) {
                        "trk" -> inTrk = true
                        "trkseg" -> segIndex++
                        "trkpt", "rtept" -> {
                            inTrkPt = true
                            lat = attributes?.getValue("lat")?.toDoubleOrNull() ?: Double.NaN
                            lon = attributes?.getValue("lon")?.toDoubleOrNull() ?: Double.NaN
                            ele = 0.0
                            timeMs = 0L
                        }
                        "wpt" -> {
                            inWpt = true
                            lat = attributes?.getValue("lat")?.toDoubleOrNull() ?: Double.NaN
                            lon = attributes?.getValue("lon")?.toDoubleOrNull() ?: Double.NaN
                            timeMs = System.currentTimeMillis()
                            wptName = ""
                            wptType = PinType.CHECKPOINT
                        }
                    }
                }

                override fun characters(ch: CharArray?, start: Int, length: Int) {
                    if (ch != null && length > 0) {
                        textBuf.appendRange(ch, start, start + length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String?) {
                    val tag = (qName ?: localName ?: "").substringAfterLast(':').lowercase(Locale.US)
                    val value = textBuf.toString().trim()
                    when {
                        inTrkPt -> when (tag) {
                            "ele" -> ele = value.toDoubleOrNull() ?: 0.0
                            "time" -> timeMs = parseIsoUtc(value) ?: 0L
                            "trkpt", "rtept" -> {
                                if (!lat.isNaN() && !lon.isNaN()) {
                                    val resolvedTime = if (timeMs > 0L) {
                                        timeMs
                                    } else {
                                        (rawPoints.lastOrNull()?.timestampMs ?: System.currentTimeMillis()) + 3_000L
                                    }
                                    rawPoints.add(
                                        TrackPoint(
                                            latitude = lat,
                                            longitude = lon,
                                            timestampMs = resolvedTime,
                                            altitudeMeters = ele,
                                            segmentIndex = segIndex.coerceAtLeast(0),
                                        )
                                    )
                                }
                                inTrkPt = false
                            }
                        }
                        inWpt -> when (tag) {
                            "name" -> wptName = value
                            "type" -> wptType = PinType.entries.firstOrNull { it.name.equals(value, true) } ?: PinType.CHECKPOINT
                            "time" -> timeMs = parseIsoUtc(value) ?: timeMs
                            "wpt" -> {
                                if (!lat.isNaN() && !lon.isNaN()) {
                                    rawPins.add(
                                        RoutePin(
                                            id = UUID.randomUUID().toString(),
                                            label = wptName.ifBlank { wptType.label },
                                            type = wptType,
                                            latitude = lat,
                                            longitude = lon,
                                            timestampMs = timeMs,
                                            distanceFromStartMeters = 0.0,
                                        )
                                    )
                                }
                                inWpt = false
                            }
                        }
                        else -> when (tag) {
                            "trk" -> inTrk = false
                            "name" -> if (value.isNotBlank() && (inTrk || title == null)) title = value
                            "desc" -> if (value.isNotBlank() && notes.isBlank()) notes = value
                            "type" -> if (inTrk && value.contains("walk", ignoreCase = true)) mode = ActivityMode.WALK
                        }
                    }
                    textBuf.setLength(0)
                }
            }
        )

        if (rawPoints.size < 2) return null
        val points = GeoMath.recomputeDistancesAndBearings(rawPoints)
        val startedAt = points.first().timestampMs
        val endedAt = points.last().timestampMs
        var durationMs = 0L
        for (i in 1 until points.size) {
            if (points[i].segmentIndex == points[i - 1].segmentIndex) {
                durationMs += (points[i].timestampMs - points[i - 1].timestampMs).coerceAtLeast(0L)
            }
        }
        if (durationMs <= 0L) durationMs = (endedAt - startedAt).coerceAtLeast(0L)
        val totalDist = points.last().distanceFromStartMeters
        val avgSpeed = if (durationMs > 0L) (totalDist / (durationMs / 1000.0)).toFloat() else 0f
        val maxSpeed = points.maxOfOrNull { it.speedMps } ?: avgSpeed

        val pins = rawPins.map { pin ->
            val nearest = points.minByOrNull { pt ->
                GeoMath.distanceMeters(pin.latitude, pin.longitude, pt.latitude, pt.longitude)
            }
            if (nearest != null) pin.copy(distanceFromStartMeters = nearest.distanceFromStartMeters) else pin
        }

        return RunSession(
            id = UUID.randomUUID().toString(),
            title = (title ?: fallbackTitle).take(60),
            mode = mode,
            startedAtMs = startedAt,
            endedAtMs = endedAt.coerceAtLeast(startedAt + durationMs),
            durationMs = durationMs,
            distanceMeters = totalDist,
            avgSpeedMps = avgSpeed,
            maxSpeedMps = maxSpeed,
            points = points,
            notes = notes,
            pins = pins,
            calories = GeoMath.estimateCalories(totalDist, mode),
        )
    }

    private fun formatCoord(v: Double): String = String.format(Locale.US, "%.7f", v)

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun formatIsoUtc(epochMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(epochMs))
    }

    private fun parseIsoUtc(raw: String): Long? {
        if (raw.isBlank()) return null
        val patterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        )
        for (pattern in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                val parsed = sdf.parse(raw)
                if (parsed != null) return parsed.time
            }
        }
        return null
    }
}
