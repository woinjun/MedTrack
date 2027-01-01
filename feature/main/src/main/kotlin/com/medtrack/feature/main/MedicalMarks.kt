package com.medtrack.feature.main

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.unit.dp

private fun symbol(name:String,draw:PathBuilder.()->Unit)=
    ImageVector.Builder(name,24.dp,24.dp,24f,24f).apply {
        path(stroke=SolidColor(Color.Black),strokeLineWidth=1.75f,strokeLineCap=StrokeCap.Round,
            strokeLineJoin=StrokeJoin.Round){draw()}
    }.build()

internal val HospitalMark=symbol("Hospital"){
    moveTo(2f,21f);lineTo(22f,21f)
    moveTo(6f,21f);lineTo(6f,3f);lineTo(18f,3f);lineTo(18f,21f)
    moveTo(3f,21f);lineTo(3f,10f);lineTo(6f,10f)
    moveTo(18f,10f);lineTo(21f,10f);lineTo(21f,21f)
    moveTo(12f,6f);lineTo(12f,11f);moveTo(9.5f,8.5f);lineTo(14.5f,8.5f)
    moveTo(10f,21f);lineTo(10f,15f);lineTo(14f,15f);lineTo(14f,21f)
}

internal val PharmacyMark=symbol("Pharmacy"){
    moveTo(4f,11f);lineTo(4f,21f);lineTo(20f,21f);lineTo(20f,11f)
    moveTo(2f,9f);lineTo(4.5f,3f);lineTo(19.5f,3f);lineTo(22f,9f)
    curveTo(22f,12f,18f,12.5f,17f,10f)
    curveTo(16f,12f,13f,12f,12f,10f)
    curveTo(11f,12f,8f,12f,7f,10f)
    curveTo(6f,12.5f,2f,12f,2f,9f)
    moveTo(3f,7.5f);lineTo(21f,7.5f)
    moveTo(9.5f,16f);lineTo(14.5f,16f);moveTo(12f,13.5f);lineTo(12f,18.5f)
}

internal val DoctorMark=symbol("Doctor"){
    moveTo(16f,6f);curveTo(16f,11.5f,8f,11.5f,8f,6f)
    curveTo(8f,.7f,16f,.7f,16f,6f);close()
    moveTo(3f,21f);lineTo(3f,18f);curveTo(3f,14f,6f,12f,9f,12f)
    lineTo(12f,16f);lineTo(15f,12f);curveTo(18f,12f,21f,14f,21f,18f);lineTo(21f,21f)
    moveTo(12f,16f);lineTo(12f,21f)
    moveTo(7f,13f);lineTo(7f,16f);curveTo(4f,16f,4.5f,20f,5.5f,20f)
    moveTo(7f,16f);curveTo(10f,16f,9.5f,20f,8.5f,20f)
    moveTo(17f,13f);lineTo(17f,16.5f)
    curveTo(14.6f,16.5f,14.6f,20f,17f,20f);curveTo(19.4f,20f,19.4f,16.5f,17f,16.5f)
}

internal val DepartmentMark=symbol("Department"){
    moveTo(4f,21f);lineTo(4f,3f);lineTo(16f,3f);lineTo(16f,21f)
    moveTo(2f,21f);lineTo(22f,21f)
    moveTo(9f,9f);lineTo(21f,9f);lineTo(21f,15f);lineTo(9f,15f);close()
    moveTo(13f,12f);lineTo(17f,12f)
}

@Composable
internal fun markTint(icon:ImageVector):Color{
    val dark=MaterialTheme.colorScheme.surface.luminance()<.45f
    return when(icon){
        HospitalMark->MaterialTheme.colorScheme.primary
        PharmacyMark->if(dark)Color(0xFF6EE0CE) else Color(0xFF007D73)
        DoctorMark->if(dark)Color(0xFFB6B7FF) else Color(0xFF5353BA)
        DepartmentMark->if(dark)Color(0xFFD1B7FF) else Color(0xFF8053B1)
        else->MaterialTheme.colorScheme.primary
    }
}
