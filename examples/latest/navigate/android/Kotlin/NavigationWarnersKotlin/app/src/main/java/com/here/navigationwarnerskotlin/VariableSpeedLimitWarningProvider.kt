package com.here.navigationwarnerskotlin

import android.util.Log
import com.here.sdk.core.Metadata
import com.here.sdk.mapdata.SegmentData
import com.here.sdk.warner.CustomWarning
import com.here.sdk.warner.CustomWarningProvider


/**
 * Provides custom variable speed limit warnings for WarnerEngine.
 * Variable speed limits are speed restrictions that change dynamically based on traffic, weather, or time.
 * The provider scans SegmentData for variable speed limit positions and reports them via startOffsetInMeters.
 * The WarnerEngine handles distance computation and AHEAD/PASSED delivery based on vehicle position.
 */
class VariableSpeedLimitWarningProvider : CustomWarningProvider {

    override fun getCustomWarningType(): Int {
        return VARIABLE_SPEED_LIMIT_WARNING_ID
    }

    // Called by the WarnerEngine for EVERY segment the vehicle passes through.
    // The WarnerEngine uses startOffsetInMeters to compute distance and determine AHEAD/PASSED.
    override fun getWarnings(
        currentSegment: SegmentData,
        previousSegment: SegmentData?
    ): List<CustomWarning> {
        val result: MutableList<CustomWarning> = ArrayList()
        val spans = currentSegment.spans

        for (span in spans) {
            // Check for variable speed limits in the current direction.
            if (span.isPositiveDirectionVariableSpeedLimit != true) {
                continue
            }

            Log.d("VariableSpeedLimitProvider", "Variable speed limit detected in segment: " + currentSegment.segmentReference)

            // The position of the variable speed limit comes directly from SegmentData.
            val spanStartOffsetMeters = span.startOffsetInMeters

            val payload = Metadata()
            payload.setString(PAYLOAD_SEGMENT_REFERENCE, currentSegment.segmentReference.toString())
            payload.setDouble(PAYLOAD_DISTANCE_METERS, spanStartOffsetMeters.toDouble())

            val customWarning = CustomWarning()
            customWarning.customWarningType = VARIABLE_SPEED_LIMIT_WARNING_ID
            // startOffsetInMeters tells the WarnerEngine where in the segment the variable speed limit is.
            customWarning.startOffsetInMeters = spanStartOffsetMeters.toDouble()
            customWarning.endOffsetInMeters = null
            customWarning.payload = payload
            result.add(customWarning)
        }
        return result
    }

    // Helper for decoding payload in warning handler
    fun getSegmentReference(customWarning: CustomWarning): String? {
        return customWarning.payload?.getString(PAYLOAD_SEGMENT_REFERENCE)
    }

    // Helper for getting distance in meters
    fun getDistanceInMeters(customWarning: CustomWarning): Double? {
        return customWarning.payload?.getDouble(PAYLOAD_DISTANCE_METERS)
    }

    companion object {
        // Custom warning type ID for variable speed limits.
        // Avoid using 0: choose a distinct custom warning type id to not conflict with SDK internals.
        const val VARIABLE_SPEED_LIMIT_WARNING_ID: Int = 1001
        private const val PAYLOAD_SEGMENT_REFERENCE = "segmentReference"
        private const val PAYLOAD_DISTANCE_METERS = "distanceToVariableSpeedLimitInMeters"
    }
}
