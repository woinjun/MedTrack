package com.medtrack.feature.main

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.unit.dp

internal val HospitalMark=Lucide.Hospital
internal val PharmacyMark=Lucide.Pharmacy
internal val DoctorMark=Lucide.Doctor
internal val DepartmentMark=Lucide.Department

@Composable
internal fun markTint(icon:ImageVector):Color{
    val dark=MaterialTheme.colorScheme.surface.luminance()<.45f
    return when(icon){
        HospitalMark->MaterialTheme.colorScheme.primary
        PharmacyMark->if(dark)Color(0xFF6EE0CE) else Color(0xFF007D73)
        DoctorMark->if(dark)Color(0xFFB6B7FF) else Color(0xFF59669E)
        DepartmentMark->if(dark)Color(0xFFD1B7FF) else Color(0xFF8053B1)
        else->MaterialTheme.colorScheme.primary
    }
}
