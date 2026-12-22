package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class BoreholeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val wellName: String = "",
    val ownerName: String = "",
    val permitNumber: String = "",
    val locationName: String = "",
    val wellCoordinates: String = "",
    val wellCoordSystem: String = "",
    val landCoordinates: String = "",
    val flowRate: String = "",
    val area: String = "",
    val depth: String = "",
    val waterLevel: String = "",
    val casingDiameter: String = "",
    val pumpDetails: String = "",
    val waterUse: String = "",
    val aquiferType: String = "",
    val drillingDate: String = "",
    val status: String = "",
    val extraDetails: String = "",
    val sourceType: String = SOURCE_AI_SCAN,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun sanitized(): BoreholeRecord = copy(
        wellName = wellName.trim().take(MAX_WELL_NAME),
        ownerName = ownerName.trim().take(MAX_OWNER_NAME),
        permitNumber = permitNumber.trim().take(MAX_PERMIT_NUMBER),
        locationName = locationName.trim().take(MAX_LOCATION_NAME),
        wellCoordinates = wellCoordinates.trim().take(MAX_WELL_COORDS),
        wellCoordSystem = wellCoordSystem.trim().take(MAX_COORD_SYSTEM),
        landCoordinates = landCoordinates.trim().take(MAX_LAND_COORDS),
        flowRate = flowRate.trim().take(MAX_FLOW_RATE),
        area = area.trim().take(MAX_AREA),
        depth = depth.trim().take(MAX_DEPTH),
        waterLevel = waterLevel.trim().take(MAX_WATER_LEVEL),
        casingDiameter = casingDiameter.trim().take(MAX_CASING_DIAMETER),
        pumpDetails = pumpDetails.trim().take(MAX_PUMP_DETAILS),
        waterUse = waterUse.trim().take(MAX_WATER_USE),
        aquiferType = aquiferType.trim().take(MAX_AQUIFER_TYPE),
        drillingDate = drillingDate.trim().take(MAX_DRILLING_DATE),
        status = status.trim().take(MAX_STATUS),
        extraDetails = extraDetails.trim().take(MAX_EXTRA_DETAILS),
        sourceType = if (sourceType == SOURCE_MANUAL) SOURCE_MANUAL else SOURCE_AI_SCAN
    )

    fun toCreateMap(uid: String): Map<String, Any> {
        val clean = sanitized()
        return mapOf(
            "userId" to uid,
            "wellName" to clean.wellName,
            "ownerName" to clean.ownerName,
            "permitNumber" to clean.permitNumber,
            "locationName" to clean.locationName,
            "wellCoordinates" to clean.wellCoordinates,
            "wellCoordSystem" to clean.wellCoordSystem,
            "landCoordinates" to clean.landCoordinates,
            "flowRate" to clean.flowRate,
            "area" to clean.area,
            "depth" to clean.depth,
            "waterLevel" to clean.waterLevel,
            "casingDiameter" to clean.casingDiameter,
            "pumpDetails" to clean.pumpDetails,
            "waterUse" to clean.waterUse,
            "aquiferType" to clean.aquiferType,
            "drillingDate" to clean.drillingDate,
            "status" to clean.status,
            "extraDetails" to clean.extraDetails,
            "sourceType" to clean.sourceType,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun toUpdateMap(): Map<String, Any> {
        val clean = sanitized()
        return mapOf(
            "wellName" to clean.wellName,
            "ownerName" to clean.ownerName,
            "permitNumber" to clean.permitNumber,
            "locationName" to clean.locationName,
            "wellCoordinates" to clean.wellCoordinates,
            "wellCoordSystem" to clean.wellCoordSystem,
            "landCoordinates" to clean.landCoordinates,
            "flowRate" to clean.flowRate,
            "area" to clean.area,
            "depth" to clean.depth,
            "waterLevel" to clean.waterLevel,
            "casingDiameter" to clean.casingDiameter,
            "pumpDetails" to clean.pumpDetails,
            "waterUse" to clean.waterUse,
            "aquiferType" to clean.aquiferType,
            "drillingDate" to clean.drillingDate,
            "status" to clean.status,
            "extraDetails" to clean.extraDetails,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun displayTitle(): String =
        wellName.ifBlank {
            ownerName.ifBlank {
                permitNumber.ifBlank { "منقب بدون اسم" }
            }
        }

    fun hasCoordinates(): Boolean = wellCoordinates.isNotBlank() || landCoordinates.isNotBlank()
    fun hasFlow(): Boolean = flowRate.isNotBlank()
    fun hasArea(): Boolean = area.isNotBlank()

    fun matchesQuery(query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase()
        return listOf(
            wellName, ownerName, permitNumber, locationName,
            wellCoordinates, landCoordinates, flowRate, area,
            depth, waterUse, status, aquiferType, extraDetails
        ).any { it.lowercase().contains(q) }
    }

    fun formatAsTextSummary(): String = buildString {
        appendLine("بطاقة منقب: ${displayTitle()}")
        if (ownerName.isNotBlank()) appendLine("المالك / المستثمر: $ownerName")
        if (permitNumber.isNotBlank()) appendLine("رقم الرخصة: $permitNumber")
        if (locationName.isNotBlank()) appendLine("الموقع: $locationName")
        if (wellCoordinates.isNotBlank()) {
            val sys = if (wellCoordSystem.isNotBlank()) " ($wellCoordSystem)" else ""
            appendLine("إحداثيات المنقب$sys: $wellCoordinates")
        }
        if (landCoordinates.isNotBlank()) appendLine("إحداثيات الأرض: $landCoordinates")
        if (depth.isNotBlank()) appendLine("العمق: $depth")
        if (flowRate.isNotBlank()) appendLine("التدفق: $flowRate")
        if (area.isNotBlank()) appendLine("المساحة: $area")
        if (waterLevel.isNotBlank()) appendLine("منسوب الماء: $waterLevel")
        if (casingDiameter.isNotBlank()) appendLine("قطر التغليف: $casingDiameter")
        if (pumpDetails.isNotBlank()) appendLine("المضخة: $pumpDetails")
        if (waterUse.isNotBlank()) appendLine("الاستعمال: $waterUse")
        if (aquiferType.isNotBlank()) appendLine("الطبقة المائية: $aquiferType")
        if (drillingDate.isNotBlank()) appendLine("تاريخ الحفر: $drillingDate")
        if (status.isNotBlank()) appendLine("الحالة: $status")
        if (extraDetails.isNotBlank()) appendLine("ملاحظات إضافية: $extraDetails")
    }.trim()

    companion object {
        const val SOURCE_AI_SCAN = "ai_scan"
        const val SOURCE_MANUAL = "manual"

        const val MAX_WELL_NAME = 200
        const val MAX_OWNER_NAME = 200
        const val MAX_PERMIT_NUMBER = 120
        const val MAX_LOCATION_NAME = 300
        const val MAX_WELL_COORDS = 400
        const val MAX_COORD_SYSTEM = 80
        const val MAX_LAND_COORDS = 1500
        const val MAX_FLOW_RATE = 120
        const val MAX_AREA = 120
        const val MAX_DEPTH = 120
        const val MAX_WATER_LEVEL = 120
        const val MAX_CASING_DIAMETER = 120
        const val MAX_PUMP_DETAILS = 300
        const val MAX_WATER_USE = 200
        const val MAX_AQUIFER_TYPE = 200
        const val MAX_DRILLING_DATE = 80
        const val MAX_STATUS = 100
        const val MAX_EXTRA_DETAILS = 3000
    }
}
