// Lucide 0.468.0, ISC / MIT. See assets/Lucide-LICENSE.txt.
package com.medtrack.feature.main

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.unit.dp

internal object Lucide {
    private fun vector(name: String, vararg parts: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        parts.forEach { data -> addPath(pathData = addPathNodes(data), stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
    }.build()
    val ArrowBack by lazy { vector("arrow-left", "m12 19-7-7 7-7", "M19 12H5") }
    val FactCheck by lazy { vector("clipboard-check", "M9 2h6q1 0 1 1v2q0 1 -1 1h-6q-1 0 -1 -1v-2q0 -1 1 -1Z", "M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2", "m9 14 2 2 4-4") }
    val KeyboardArrowLeft by lazy { vector("chevron-left", "m15 18-6-6 6-6") }
    val KeyboardArrowRight by lazy { vector("chevron-right", "m9 18 6-6-6-6") }
    val OpenInNew by lazy { vector("external-link", "M15 3h6v6", "M10 14 21 3", "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6") }
    val AccountBalanceWallet by lazy { vector("wallet", "M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3a2 2 0 0 0 0 4h3a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1", "M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4") }
    val Add by lazy { vector("plus", "M5 12h14", "M12 5v14") }
    val BarChart by lazy { vector("chart-no-axes-column", "M18 20L18 10", "M12 20L12 4", "M6 20L6 14") }
    val Check by lazy { vector("check", "M20 6 9 17l-5-5") }
    val CheckCircle by lazy { vector("circle-check", "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z", "m9 12 2 2 4-4") }
    val ChevronRight by lazy { vector("chevron-right", "m9 18 6-6-6-6") }
    val Close by lazy { vector("x", "M18 6 6 18", "m6 6 12 12") }
    val CloudQueue by lazy { vector("cloud", "M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9Z") }
    val Code by lazy { vector("code-xml", "m18 16 4-4-4-4", "m6 8-4 4 4 4", "m14.5 4-5 16") }
    val Dashboard by lazy { vector("layout-dashboard", "M4 3h5q1 0 1 1v7q0 1 -1 1h-5q-1 0 -1 -1v-7q0 -1 1 -1Z", "M15 3h5q1 0 1 1v3q0 1 -1 1h-5q-1 0 -1 -1v-3q0 -1 1 -1Z", "M15 12h5q1 0 1 1v7q0 1 -1 1h-5q-1 0 -1 -1v-7q0 -1 1 -1Z", "M4 16h5q1 0 1 1v3q0 1 -1 1h-5q-1 0 -1 -1v-3q0 -1 1 -1Z") }
    val DateRange by lazy { vector("calendar-range", "M5 4h14q2 0 2 2v14q0 2 -2 2h-14q-2 0 -2 -2v-14q0 -2 2 -2Z", "M16 2v4", "M3 10h18", "M8 2v4", "M17 14h-6", "M13 18H7", "M7 14h.01", "M17 18h.01") }
    val Description by lazy { vector("file-text", "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z", "M14 2v4a2 2 0 0 0 2 2h4", "M10 9H8", "M16 13H8", "M16 17H8") }
    val Edit by lazy { vector("pencil", "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z", "m15 5 4 4") }
    val Event by lazy { vector("calendar-days", "M8 2v4", "M16 2v4", "M5 4h14q2 0 2 2v14q0 2 -2 2h-14q-2 0 -2 -2v-14q0 -2 2 -2Z", "M3 10h18", "M8 14h.01", "M12 14h.01", "M16 14h.01", "M8 18h.01", "M12 18h.01", "M16 18h.01") }
    val ExpandLess by lazy { vector("chevron-up", "m18 15-6-6-6 6") }
    val FilterList by lazy { vector("list-filter", "M3 6h18", "M7 12h10", "M10 18h4") }
    val Flag by lazy { vector("flag", "M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z", "M4 22L4 15") }
    val History by lazy { vector("history", "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5", "M12 7v5l4 2") }
    val Info by lazy { vector("info", "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z", "M12 16v-4", "M12 8h.01") }
    val Inventory2 by lazy { vector("package", "M11 21.73a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73z", "M12 22V12", "m3.3 7 7.703 4.734a2 2 0 0 0 1.994 0L20.7 7", "m7.5 4.27 9 5.15") }
    val KeyboardArrowDown by lazy { vector("chevron-down", "m6 9 6 6 6-6") }
    val Lock by lazy { vector("lock-keyhole", "M11 16a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z", "M5 10h14q2 0 2 2v8q0 2 -2 2h-14q-2 0 -2 -2v-8q0 -2 2 -2Z", "M7 10V7a5 5 0 0 1 10 0v3") }
    val Medication by lazy { vector("pill-bottle", "M18 11h-4a1 1 0 0 0-1 1v5a1 1 0 0 0 1 1h4", "M6 7v13a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7", "M5 2h14q1 0 1 1v3q0 1 -1 1h-14q-1 0 -1 -1v-3q0 -1 1 -1Z") }
    val MoreHoriz by lazy { vector("ellipsis", "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z", "M18 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z", "M4 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z") }
    val MoveToInbox by lazy { vector("inbox", "M22 12 16 12 14 15 10 15 8 12 2 12", "M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z") }
    val NorthEast by lazy { vector("arrow-up-right", "M7 7h10v10", "M7 17 17 7") }
    val Payments by lazy { vector("banknote", "M4 6h16q2 0 2 2v8q0 2 -2 2h-16q-2 0 -2 -2v-8q0 -2 2 -2Z", "M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0Z", "M6 12h.01M18 12h.01") }
    val RadioButtonUnchecked by lazy { vector("circle", "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z") }
    val Remove by lazy { vector("minus", "M5 12h14") }
    val Save by lazy { vector("save", "M15.2 3a2 2 0 0 1 1.4.6l3.8 3.8a2 2 0 0 1 .6 1.4V19a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", "M17 21v-7a1 1 0 0 0-1-1H8a1 1 0 0 0-1 1v7", "M7 3v4a1 1 0 0 0 1 1h7") }
    val Search by lazy { vector("search", "M3 11a8 8 0 1 0 16 0a8 8 0 1 0 -16 0Z", "m21 21-4.3-4.3") }
    val Settings by lazy { vector("settings", "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z") }
    val Share by lazy { vector("share-2", "M15 5a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z", "M3 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z", "M15 19a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z", "M8.59 13.51L15.42 17.49", "M15.41 6.51L8.59 10.49") }
    val Shield by lazy { vector("shield", "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z") }
    val SouthWest by lazy { vector("arrow-down-left", "M17 7 7 17", "M17 17H7V7") }
    val Storage by lazy { vector("database", "M3 5a9 3 0 1 0 18 0a9 3 0 1 0 -18 0Z", "M3 5V19A9 3 0 0 0 21 19V5", "M3 12A9 3 0 0 0 21 12") }
    val Store by lazy { vector("store", "m2 7 4.41-4.41A2 2 0 0 1 7.83 2h8.34a2 2 0 0 1 1.42.59L22 7", "M4 12v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8", "M15 22v-4a2 2 0 0 0-2-2h-2a2 2 0 0 0-2 2v4", "M2 7h20", "M22 7v3a2 2 0 0 1-2 2a2.7 2.7 0 0 1-1.59-.63.7.7 0 0 0-.82 0A2.7 2.7 0 0 1 16 12a2.7 2.7 0 0 1-1.59-.63.7.7 0 0 0-.82 0A2.7 2.7 0 0 1 12 12a2.7 2.7 0 0 1-1.59-.63.7.7 0 0 0-.82 0A2.7 2.7 0 0 1 8 12a2.7 2.7 0 0 1-1.59-.63.7.7 0 0 0-.82 0A2.7 2.7 0 0 1 4 12a2 2 0 0 1-2-2V7") }
    val SwapHoriz by lazy { vector("arrow-left-right", "M8 3 4 7l4 4", "M4 7h16", "m16 21 4-4-4-4", "M20 17H4") }
    val SwapVert by lazy { vector("arrow-up-down", "m21 16-4 4-4-4", "M17 20V4", "m3 8 4-4 4 4", "M7 4v16") }
    val SystemUpdate by lazy { vector("download", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M7 10 12 15 17 10", "M12 15L12 3") }
    val Tune by lazy { vector("sliders-horizontal", "M21 4L14 4", "M10 4L3 4", "M21 12L12 12", "M8 12L3 12", "M21 20L16 20", "M12 20L3 20", "M14 2L14 6", "M8 10L8 14", "M16 18L16 22") }
    val Vaccines by lazy { vector("syringe", "m18 2 4 4", "m17 7 3-3", "M19 9 8.7 19.3c-1 1-2.5 1-3.4 0l-.6-.6c-1-1-1-2.5 0-3.4L15 5", "m9 11 4 4", "m5 19-3 3", "m14 4 6 6") }
    val VerifiedUser by lazy { vector("shield-check", "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z", "m9 12 2 2 4-4") }
    val Warehouse by lazy { vector("warehouse", "M22 8.35V20a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8.35A2 2 0 0 1 3.26 6.5l8-3.2a2 2 0 0 1 1.48 0l8 3.2A2 2 0 0 1 22 8.35Z", "M6 18h12", "M6 14h12", "M6 10h12q0 0 0 0v12q0 0 0 0h-12q0 0 0 0v-12q0 0 0 0Z") }
    val WaterDrop by lazy { vector("droplet", "M12 22a7 7 0 0 0 7-7c0-2-1-3.9-3-5.5s-3.5-4-4-6.5c-.5 2.5-2 4.9-4 6.5C6 11.1 5 13 5 15a7 7 0 0 0 7 7z") }
    val Hospital by lazy { vector("hospital", "M12 6v4", "M14 14h-4", "M14 18h-4", "M14 8h-4", "M18 12h2a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2h2", "M18 22V4a2 2 0 0 0-2-2H8a2 2 0 0 0-2 2v18") }
    val Pharmacy by lazy { vector("store", "m2 7 4.41-4.41A2 2 0 0 1 7.83 2h8.34a2 2 0 0 1 1.42.59L22 7", "M4 12v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8", "M15 22v-4a2 2 0 0 0-2-2h-2a2 2 0 0 0-2 2v4", "M2 7h20", "M22 7v3a2 2 0 0 1-2 2a2.7 2.7 0 0 1-1.59-.63.7.7 0 0 0-.82 0A2.7 2.7 0 0 1 16 12a2.7 2.7 0 0 1-1.59-.63.7.7 0 0 0-.82 0A2.7 2.7 0 0 1 12 12a2.7 2.7 0 0 1-1.59-.63.7.7 0 0 0-.82 0A2.7 2.7 0 0 1 8 12a2.7 2.7 0 0 1-1.59-.63.7.7 0 0 0-.82 0A2.7 2.7 0 0 1 4 12a2 2 0 0 1-2-2V7") }
    val Doctor by lazy { vector("stethoscope", "M11 2v2", "M5 2v2", "M5 3H4a2 2 0 0 0-2 2v4a6 6 0 0 0 12 0V5a2 2 0 0 0-2-2h-1", "M8 15a6 6 0 0 0 12 0v-3", "M18 10a2 2 0 1 0 4 0a2 2 0 1 0 -4 0Z") }
    val Department by lazy { vector("building-2", "M6 22V4a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v18Z", "M6 12H4a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2h2", "M18 9h2a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-2", "M10 6h4", "M10 10h4", "M10 14h4", "M10 18h4") }
    val Capsule by lazy { vector("pill", "m10.5 20.5 10-10a4.95 4.95 0 1 0-7-7l-10 10a4.95 4.95 0 1 0 7 7Z", "m8.5 8.5 7 7") }
    val Tablet by lazy { vector("tablets", "M2 7a5 5 0 1 0 10 0a5 5 0 1 0 -10 0Z", "M12 17a5 5 0 1 0 10 0a5 5 0 1 0 -10 0Z", "M12 17h10", "m3.46 10.54 7.08-7.08") }
    val Trend by lazy { vector("chart-no-axes-combined", "M12 16v5", "M16 14v7", "M20 10v11", "m22 3-8.646 8.646a.5.5 0 0 1-.708 0L9.354 8.354a.5.5 0 0 0-.707 0L2 15", "M4 18v3", "M8 14v7") }
}
