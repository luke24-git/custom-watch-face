package it.luca.quadrantesportivo

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Wearable
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.request.DataType
import com.samsung.android.sdk.health.data.request.DataTypes
import com.samsung.android.sdk.health.data.request.LocalTimeFilter
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** Distanza e calorie di oggi, lette da Samsung Health e mandate all'orologio. */
object Salute {
    val PERMISSIONS = setOf(Permission.of(DataTypes.ACTIVITY_SUMMARY, AccessType.READ))
    private val scope = MainScope()

    fun send(context: Context) {
        scope.launch {
            try {
                val store = HealthDataService.getStore(context)
                val today = LocalDate.now()
                val filter = LocalTimeFilter.of(today.atStartOfDay(), LocalDateTime.now())
                val distance = DataType.ActivitySummaryType.TOTAL_DISTANCE.requestBuilder
                    .setLocalTimeFilter(filter).build()
                val calories = DataType.ActivitySummaryType.TOTAL_ACTIVE_CALORIES_BURNED.requestBuilder
                    .setLocalTimeFilter(filter).build()
                val meters: Float = store.aggregateData(distance).dataList.firstOrNull()?.value ?: 0f
                val kcal: Float = store.aggregateData(calories).dataList.firstOrNull()?.value ?: 0f
                Log.i("QuadranteSalute", "metri $meters, kcal $kcal")
                val data = "$meters\n$kcal\n${today.toEpochDay()}".toByteArray()
                Wearable.getNodeClient(context).connectedNodes.addOnSuccessListener { nodes ->
                    nodes.forEach { Wearable.getMessageClient(context).sendMessage(it.id, "/salute", data) }
                }
            } catch (error: Exception) {
                Log.w("QuadranteSalute", "lettura fallita: $error")
            }
        }
    }
}
