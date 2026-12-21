/*
 * Copyright (C) 2019-2026 HERE Europe B.V.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * SPDX-License-Identifier: Apache-2.0
 * License-Filename: LICENSE
 */

package com.here.navigationwarnerskotlin

import android.util.Log
import com.here.sdk.mapdata.SegmentDataLoaderOptions
import com.here.sdk.navigation.AspectRatio
import com.here.sdk.navigation.BorderCrossingWarningOptions
import com.here.sdk.navigation.RealisticViewWarningOptions
import com.here.sdk.navigation.RoadSignVehicleType
import com.here.sdk.navigation.RoadSignWarningOptions
import com.here.sdk.navigation.SafetyCameraWarningOptions
import com.here.sdk.navigation.SchoolZoneWarningOptions
import com.here.sdk.navigation.VisualNavigator
import com.here.sdk.navigation.WarningType
import com.here.sdk.warner.CurvatureWarningOptions
import com.here.sdk.warner.SlopeWarningOptions
import com.here.sdk.warner.WarnerEngine
import com.here.sdk.warner.WarningListener
import com.here.sdk.warner.WarningOptions
import com.here.sdk.warner.WarningStatus
import com.here.sdk.warner.WarningUpdate
import com.here.sdk.warner.WarningsRegistry
import java.util.Date

// This class shows how to use the unified WarnerEngine to receive all navigation warnings
// through a single WarningListener. The WarnerEngine is obtained from the VisualNavigator and
// provides a centralized way to configure warning options, set notification distances, and
// handle all warning events.
class WarnerEngineExample {

    private lateinit var warnerEngine: WarnerEngine
    private val speedBumpWarningProvider: SpeedBumpWarningProvider = SpeedBumpWarningProvider()
    private val variableSpeedLimitWarningProvider: VariableSpeedLimitWarningProvider = VariableSpeedLimitWarningProvider()

    // Sets up the WarnerEngine obtained from the given VisualNavigator.
    // The WarnerEngine provides a unified approach to handle navigation warnings:
    // Instead of registering individual listeners for each warning type on the VisualNavigator,
    // you register a single WarningListener on the WarnerEngine and use the WarningsRegistry
    // to look up detailed warning information by the Warning's id and type.
    fun setupWarnerEngine(visualNavigator: VisualNavigator) {
        // Get the WarnerEngine from the VisualNavigator.
        // The engine is already pre-configured and internally connected to the navigator.
        warnerEngine = visualNavigator.warnerEngine

        // Configure all warning options in one place.
        configureWarningOptions()

        // Configure notification distances for specific warning types.
        configureNotificationDistances()

        // Register custom warning providers before enabling warnings.
        registerCustomProvider()

        // Required: setEnabledWarnings() must be called to receive any warnings at all.
        // Without this call, no warnings will be delivered to the WarningListener.
        // Pass the list of WarningType values you want to receive.
        configureEnabledWarnings()

        // Register a single WarningListener to receive all warning events.
        warnerEngine.addWarningListener(WarningListener { warnings, warningsRegistry ->
            // Each WarningUpdate contains a warning (with warningType and id), a warningStatus, and optional distances.
            // Use the WarningsRegistry to look up the detailed typed warning object.
            for (warningUpdate in warnings) {
                handleWarning(warningUpdate, warningsRegistry)
            }
        })

        Log.d(TAG, "WarnerEngine setup complete. Listening for unified warning events.")
    }

    // Registers custom warning providers with the WarnerEngine before enabling warnings.
    private fun registerCustomProvider() {
        // Register speed bump warning provider.
        val speedBumpOptions = SegmentDataLoaderOptions()
        // Load per-segment "special speed situations" (e.g. speed-bump presence and offsets) so the provider can detect and compute distances.
        speedBumpOptions.loadSpecialSpeedSituations = true
        warnerEngine.addCustomWarningProvider(speedBumpWarningProvider, speedBumpOptions)

        // Configure notification distances for custom speed bump warnings.
        // These determine how far ahead (in meters) the AHEAD warning fires, based on current speed.
        val speedBumpDistances = warnerEngine.getCustomWarningNotificationDistances(
                SpeedBumpWarningProvider.SPEED_BUMP_WARNING_ID)
        speedBumpDistances.slowSpeedDistanceInMeters = 500
        speedBumpDistances.regularSpeedDistanceInMeters = 750
        speedBumpDistances.fastSpeedDistanceInMeters = 1500
        warnerEngine.setCustomWarningNotificationDistances(
                SpeedBumpWarningProvider.SPEED_BUMP_WARNING_ID, speedBumpDistances)

        // Register variable speed limit warning provider.
        val variableSpeedLimitOptions = SegmentDataLoaderOptions()
        // Load variable speed limit attributes for detecting dynamic speed limit changes.
        variableSpeedLimitOptions.loadVariableSpeedLimit = true
        warnerEngine.addCustomWarningProvider(variableSpeedLimitWarningProvider, variableSpeedLimitOptions)

        // Configure notification distances for variable speed limit warnings.
        val variableSpeedLimitDistances = warnerEngine.getCustomWarningNotificationDistances(
                VariableSpeedLimitWarningProvider.VARIABLE_SPEED_LIMIT_WARNING_ID)
        variableSpeedLimitDistances.slowSpeedDistanceInMeters = 200
        variableSpeedLimitDistances.regularSpeedDistanceInMeters = 500
        variableSpeedLimitDistances.fastSpeedDistanceInMeters = 1000
        warnerEngine.setCustomWarningNotificationDistances(
                VariableSpeedLimitWarningProvider.VARIABLE_SPEED_LIMIT_WARNING_ID, variableSpeedLimitDistances)
    }

    // Configures all warning options through the WarnerEngine's WarningOptions.
    // This replaces the individual set...Options() calls on the VisualNavigator.
    private fun configureWarningOptions() {
        // Get the current warning options from the WarnerEngine.
        val warningOptions: WarningOptions = warnerEngine.warningOptions

        // Configure safety camera warning options.
        val safetyCameraWarningOptions = SafetyCameraWarningOptions()
        // Enable text notifications for safety camera warnings, that can be used with TTS engines.
        safetyCameraWarningOptions.enableTextNotification = true
        warningOptions.safetyCameraWarningOptions = safetyCameraWarningOptions

        // Configure road sign warning options.
        val roadSignWarningOptions = RoadSignWarningOptions()
        // Set a filter to get only road signs relevant for TRUCKS and HEAVY_TRUCKS.
        roadSignWarningOptions.vehicleTypesFilter = listOf(RoadSignVehicleType.TRUCKS, RoadSignVehicleType.HEAVY_TRUCKS)
        warningOptions.roadSignWarningOptions = roadSignWarningOptions

        // Configure school zone warning options.
        val schoolZoneWarningOptions = SchoolZoneWarningOptions()
        schoolZoneWarningOptions.filterOutInactiveTimeDependentWarnings = true
        schoolZoneWarningOptions.warningDistanceInMeters = 150
        warningOptions.schoolZoneWarningOptions = schoolZoneWarningOptions

        // Configure border crossing warning options.
        val borderCrossingWarningOptions = BorderCrossingWarningOptions()
        // If set to true, all the state border crossing notifications will not be given.
        borderCrossingWarningOptions.filterOutStateBorderWarnings = true
        warningOptions.borderCrossingWarningOptions = borderCrossingWarningOptions

        // Configure realistic view warning options.
        val realisticViewWarningOptions = RealisticViewWarningOptions()
        realisticViewWarningOptions.aspectRatio = AspectRatio.ASPECT_RATIO_3_X_4
        realisticViewWarningOptions.darkTheme = false
        warningOptions.realisticViewWarningOptions = realisticViewWarningOptions

        // Configure slope warning options.
        val slopeWarningOptions = SlopeWarningOptions()
        slopeWarningOptions.minAbsoluteSlopeInDegree = 10.0
        warningOptions.slopeWarningOptions = slopeWarningOptions

        // Configure curvature warning options.
        val curvatureWarningOptions = CurvatureWarningOptions()
        curvatureWarningOptions.minRadiusInMeters = 500.0
        warningOptions.curvatureWarningOptions = curvatureWarningOptions

        // Apply all warning options at once.
        warnerEngine.warningOptions = warningOptions
    }

    // Configures notification distances for specific warning types through the WarnerEngine.
    private fun configureNotificationDistances() {
        // Configure custom notification distances for road sign warnings.
        val roadSignDistances = warnerEngine.getWarningNotificationDistances(WarningType.ROAD_SIGN)
        // The distance in meters for emitting warnings when the speed limit or current speed is fast. Defaults to 1500.
        roadSignDistances.fastSpeedDistanceInMeters = 1600
        // The distance in meters for emitting warnings when the speed limit or current speed is regular. Defaults to 750.
        roadSignDistances.regularSpeedDistanceInMeters = 800
        // The distance in meters for emitting warnings when the speed limit or current speed is slow. Defaults to 500.
        roadSignDistances.slowSpeedDistanceInMeters = 600
        warnerEngine.setWarningNotificationDistances(WarningType.ROAD_SIGN, roadSignDistances)
    }

    // Required: setEnabledWarnings() must be called to receive any warnings at all.
    // Without this call, no warnings will be delivered, regardless of a registered WarningListener.
    // Only the warning types in the list below will be delivered. Remove a type to suppress it.
    private fun configureEnabledWarnings() {
        val enabledWarnings = listOf(
            WarningType.SAFETY_CAMERA,
            WarningType.TRUCK_RESTRICTION,
            WarningType.ROAD_SIGN,
            WarningType.SCHOOL_ZONE,
            WarningType.REALISTIC_VIEW,
            WarningType.BORDER_CROSSING,
            WarningType.DANGER_ZONE,
            WarningType.RAILWAY_CROSSING,
            WarningType.LOW_SPEED_ZONE,
            WarningType.TRAFFIC_MERGE,
            WarningType.TOLL_STOP,
            WarningType.LANE_DECREASE,
            WarningType.SLOPE,
            WarningType.CURVATURE,
            WarningType.CUSTOM
        )
        warnerEngine.setEnabledWarnings(enabledWarnings)
    }

    // Dispatches each WarningUpdate to the appropriate handler based on its warningType.
    // The WarningUpdate carries the Warning (with id and warningType) and the warningStatus.
    // Use the WarningsRegistry to retrieve the full typed warning with all details.
    private fun handleWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        when (warningUpdate.warning.warningType) {
            WarningType.SAFETY_CAMERA -> handleSafetyCameraWarning(warningUpdate, warningsRegistry)
            WarningType.TRUCK_RESTRICTION -> handleTruckRestrictionWarning(warningUpdate, warningsRegistry)
            WarningType.ROAD_SIGN -> handleRoadSignWarning(warningUpdate, warningsRegistry)
            WarningType.SCHOOL_ZONE -> handleSchoolZoneWarning(warningUpdate, warningsRegistry)
            WarningType.BORDER_CROSSING -> handleBorderCrossingWarning(warningUpdate, warningsRegistry)
            WarningType.DANGER_ZONE -> handleDangerZoneWarning(warningUpdate, warningsRegistry)
            WarningType.LOW_SPEED_ZONE -> handleLowSpeedZoneWarning(warningUpdate, warningsRegistry)
            WarningType.REALISTIC_VIEW -> handleRealisticViewWarning(warningUpdate, warningsRegistry)
            WarningType.TOLL_STOP -> handleTollStopWarning(warningUpdate, warningsRegistry)
            WarningType.TRAFFIC_MERGE -> handleTrafficMergeWarning(warningUpdate, warningsRegistry)
            WarningType.SLOPE -> handleSlopeWarning(warningUpdate, warningsRegistry)
            WarningType.CURVATURE -> handleCurvatureWarning(warningUpdate, warningsRegistry)
            WarningType.CUSTOM -> handleCustomWarning(warningUpdate, warningsRegistry)
            else -> Log.d(TAG, "Unhandled warning type: ${warningUpdate.warning.warningType.name}, warning status: ${warningUpdate.warningStatus.name}")
        }
    }

    // Handles custom warnings delivered by the WarnerEngine.
    private fun handleCustomWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val customWarning = warningsRegistry.getCustomWarning(warningUpdate.warning)
        if (customWarning == null) {
            Log.d(TAG, "CustomWarning: No detailed data available.")
            return
        }
        if (customWarning.customWarningType == SpeedBumpWarningProvider.SPEED_BUMP_WARNING_ID) {
            val segRef = speedBumpWarningProvider.getSegmentReference(customWarning)
            Log.d(TAG, "Speed bump " + (if (warningUpdate.warningStatus == WarningStatus.AHEAD) "ahead" else "passed")
                    + ". segmentRef=" + segRef)
        } else if (customWarning.customWarningType == VariableSpeedLimitWarningProvider.VARIABLE_SPEED_LIMIT_WARNING_ID) {
            val segRef = variableSpeedLimitWarningProvider.getSegmentReference(customWarning)
            val distance = variableSpeedLimitWarningProvider.getDistanceInMeters(customWarning)
            Log.d(TAG, "Variable speed limit " + (if (warningUpdate.warningStatus == WarningStatus.AHEAD) "ahead" else "passed")
                    + " in: " + distance + " meters. segmentRef=" + segRef)
        } else {
            Log.d(TAG, "Unsupported custom warning type: " + customWarning.customWarningType)
        }
    }

    // Handles safety camera warnings.
    // Safety cameras include speed cameras, red light cameras, and similar monitoring installations.
    private fun handleSafetyCameraWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val safetyCameraWarning = warningsRegistry.getSafetyCameraWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "SafetyCameraWarning: No detailed data available.")
            return
        }

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> Log.d(TAG,
            // The start indicates the SafetyCamera spot.
                "SafetyCameraWarning ${safetyCameraWarning.type.name} ahead in: " +
                        "${warningUpdate.distanceTillStartInMeters} meters" +
                        ", speed limit = ${safetyCameraWarning.speedLimitInMetersPerSecond} m/s.")
            WarningStatus.PASSED -> Log.d(TAG,
                "SafetyCameraWarning ${safetyCameraWarning.type.name} passed.")
            WarningStatus.REACHED -> Log.d(TAG,
                "SafetyCameraWarning ${safetyCameraWarning.type.name} reached.")
            else -> {}
        }
    }

    // Handles truck restriction warnings.
    // These alert truck drivers to upcoming road restrictions such as bridges with limited height
    // or roads with weight limits that may prevent passage.
    private fun handleTruckRestrictionWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val truckRestrictionWarning = warningsRegistry.getTruckRestrictionWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "TruckRestrictionWarning: No detailed data available.")
            return
        }

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> {
                // The start indicates where the truck restriction becomes effective.
                Log.d(TAG, "TruckRestrictionWarning ahead in: ${warningUpdate.distanceTillStartInMeters} meters.")
                if (truckRestrictionWarning.timeRule != null && !truckRestrictionWarning.timeRule!!.appliesTo(Date())) {
                    Log.d(TAG, "Note that this truck restriction warning currently does not apply.")
                }
            }
            WarningStatus.REACHED -> Log.d(TAG, "A truck restriction has been reached.")
            WarningStatus.PASSED -> Log.d(TAG, "A truck restriction just passed.")
            else -> {}
        }

        when {
            truckRestrictionWarning.weightRestriction != null -> {
                val type = truckRestrictionWarning.weightRestriction!!.type
                val value = truckRestrictionWarning.weightRestriction!!.valueInKilograms
                Log.d(TAG, "TruckRestriction for weight (kg): ${type.name}: $value")
            }
            truckRestrictionWarning.dimensionRestriction != null -> {
                val type = truckRestrictionWarning.dimensionRestriction!!.type
                val value = truckRestrictionWarning.dimensionRestriction!!.valueInCentimeters
                Log.d(TAG, "TruckRestriction for dimension: ${type.name}: $value")
            }
            else -> Log.d(TAG, "TruckRestriction: General restriction - no trucks allowed.")
        }
    }

    // Handles road sign warnings.
    // Notifies on road signs as they appear along the road, such as stop signs.
    private fun handleRoadSignWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val roadSignWarning = warningsRegistry.getRoadSignWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "RoadSignWarning: No detailed data available.")
            return
        }

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> Log.d(TAG,
                // The start indicates the RoadSign spot.
                "RoadSignWarning of type: ${roadSignWarning.type.name} ahead in (m): ${warningUpdate.distanceTillStartInMeters}")
            WarningStatus.PASSED -> Log.d(TAG,
                "RoadSignWarning of type: ${roadSignWarning.type.name} just passed.")
            else -> {}
        }

        roadSignWarning.signValue?.let {
            Log.d(TAG, "Road sign text: ${it.text}")
        }
    }

    // Handles school zone warnings.
    // School zones indicate areas near schools where speed limits are lower.
    private fun handleSchoolZoneWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val schoolZoneWarning = warningsRegistry.getSchoolZoneWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "SchoolZoneWarning: No detailed data available.")
            return
        }

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> {
                // The start indicates where the school zone begins.
                Log.d(TAG, "SchoolZoneWarning ahead in: ${warningUpdate.distanceTillStartInMeters} meters.")
                Log.d(TAG, "Speed limit for this school zone: ${schoolZoneWarning.speedLimitInMetersPerSecond} m/s.")
                if (schoolZoneWarning.timeRule != null && !schoolZoneWarning.timeRule!!.appliesTo(Date())) {
                    Log.d(TAG, "Note that this school zone warning currently does not apply.")
                }
            }
            WarningStatus.REACHED -> Log.d(TAG, "A school zone has been reached.")
            WarningStatus.PASSED -> Log.d(TAG, "A school zone has been passed.")
            else -> {}
        }
    }

    // Handles border crossing warnings.
    // Notifies when country or state borders are approached, along with general speed limits
    // that apply in the destination country or state.
    private fun handleBorderCrossingWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val borderCrossingWarning = warningsRegistry.getBorderCrossingWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "BorderCrossingWarning: No detailed data available.")
            return
        }

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> {
                // The start indicates the border crossing spot.
                Log.d(TAG, "BorderCrossing ahead in: ${warningUpdate.distanceTillStartInMeters} meters.")
                Log.d(TAG, "BorderCrossing type: ${borderCrossingWarning.type.name}")
                Log.d(TAG, "BorderCrossing country code: ${borderCrossingWarning.administrativeRules.countryCode.name}")

                borderCrossingWarning.administrativeRules.stateCode?.let {
                    Log.d(TAG, "BorderCrossing state code: $it")
                }

                val speedLimits = borderCrossingWarning.administrativeRules.speedLimits
                Log.d(TAG, "BorderCrossing: Speed limit in cities (m/s): ${speedLimits.maxSpeedUrbanInMetersPerSecond}")
                Log.d(TAG, "BorderCrossing: Speed limit outside cities (m/s): ${speedLimits.maxSpeedRuralInMetersPerSecond}")
                Log.d(TAG, "BorderCrossing: Speed limit on highways (m/s): ${speedLimits.maxSpeedHighwaysInMetersPerSecond}")
            }
            WarningStatus.PASSED -> Log.d(TAG, "A border crossing has been passed.")
            else -> {}
        }
    }

    // Handles danger zone warnings.
    // Danger zones refer to areas where there is an increased risk of traffic incidents.
    // Note that danger zones are only available in selected countries, such as France.
    private fun handleDangerZoneWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val dangerZoneWarning = warningsRegistry.getDangerZoneWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "DangerZoneWarning: No detailed data available.")
            return
        }

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> {
                // The start indicates where the danger zone begins.
                Log.d(TAG, "DangerZone ahead in: ${warningUpdate.distanceTillStartInMeters} meters.")
                Log.d(TAG, "isZoneStart: ${dangerZoneWarning.isZoneStart}")
            }
            WarningStatus.REACHED -> Log.d(TAG, "A danger zone has been reached. isZoneStart: ${dangerZoneWarning.isZoneStart}")
            WarningStatus.PASSED -> Log.d(TAG, "A danger zone has been passed.")
            else -> {}
        }
    }

    // Handles low speed zone warnings.
    // Low speed zones indicate areas where the speed limit is particularly low.
    private fun handleLowSpeedZoneWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val lowSpeedZoneWarning = warningsRegistry.getLowSpeedZoneWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "LowSpeedZoneWarning: No detailed data available.")
            return
        }

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> {
                // The start indicates where the low speed zone begins.
                Log.d(TAG, "LowSpeedZone ahead in: ${warningUpdate.distanceTillStartInMeters} meters.")
                Log.d(TAG, "Speed limit in low speed zone (m/s): ${lowSpeedZoneWarning.speedLimitInMetersPerSecond}")
            }
            WarningStatus.REACHED -> {
                Log.d(TAG, "A low speed zone has been reached.")
                Log.d(TAG, "Speed limit in low speed zone (m/s): ${lowSpeedZoneWarning.speedLimitInMetersPerSecond}")
            }
            WarningStatus.PASSED -> Log.d(TAG, "A low speed zone has been passed.")
            else -> {}
        }
    }

    // Handles realistic view warnings.
    // Realistic views provide 3D junction views and signpost images as SVG data to help
    // the driver orientate at complex junctions.
    private fun handleRealisticViewWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val realisticViewWarning = warningsRegistry.getRealisticViewWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "RealisticViewWarning: No detailed data available.")
            return
        }

        // The start indicates the RealisticView spot.
        val distance = warningUpdate.distanceTillStartInMeters

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> Log.d(TAG, "RealisticView ahead in: $distance meters.")
            WarningStatus.PASSED -> Log.d(TAG, "A RealisticView just passed.")
            else -> {}
        }

        val realisticView = realisticViewWarning.realisticViewVectorImage
        if (realisticView == null) {
            Log.d(TAG, "No SVG data delivered for this RealisticView.")
            return
        }

        // The resolution-independent SVG data can be used to visualize the junction.
        // Both SVGs contain the same dimensions. The signpost should be shown on top of
        // the junction view.
        Log.d(TAG, "signpostSvgImage: available")
        Log.d(TAG, "junctionViewSvgImage: available")
    }

    // Handles toll stop warnings.
    // Notifies on upcoming toll stops including lane details and supported payment methods.
    private fun handleTollStopWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val tollStop = warningsRegistry.getTollStopWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "TollStopWarning: No detailed data available.")
            return
        }

        tollStop.lanes.forEachIndexed { laneNumber, tollBoothLane ->
            val tollBooth = tollBoothLane.booth
            for (collectionMethod in tollBooth.tollCollectionMethods) {
                Log.d(TAG, "TollStop lane $laneNumber supports collection via: ${collectionMethod.name}")
            }
            for (paymentMethod in tollBooth.paymentMethods) {
                Log.d(TAG, "TollStop lane $laneNumber supports payment via: ${paymentMethod.name}")
            }
        }
    }

    // Handles traffic merge warnings.
    // Notifies about merging traffic from side roads or ramps to the current road.
    private fun handleTrafficMergeWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val trafficMergeWarning = warningsRegistry.getTrafficMergeWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "TrafficMergeWarning: No detailed data available.")
            return
        }

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> Log.d(TAG,
                // The start indicates the traffic merge spot.
                "TrafficMerge: ${trafficMergeWarning.roadType.name} ahead in: " +
                        "${warningUpdate.distanceTillStartInMeters} meters" +
                        ", merging from the ${trafficMergeWarning.side.name} side" +
                        ", with lanes = ${trafficMergeWarning.laneCount}")
            WarningStatus.PASSED -> Log.d(TAG,
                "TrafficMerge: ${trafficMergeWarning.roadType.name} passed.")
            else -> {}
        }
    }

    // Handles slope warnings.
    // Notifies about steep road slopes (uphill or downhill) that are ahead on the route.
    private fun handleSlopeWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val slopeWarning = warningsRegistry.getSlopeWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "SlopeWarning: No detailed data available.")
            return
        }

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> Log.d(TAG,
                "SlopeWarning ahead in: ${warningUpdate.distanceTillStartInMeters} meters" +
                        ", slope angle (degrees): ${slopeWarning.slopeInDegrees}")
            WarningStatus.REACHED -> Log.d(TAG,
                "SlopeWarning reached, slope angle (degrees): ${slopeWarning.slopeInDegrees}")
            WarningStatus.PASSED -> Log.d(TAG, "SlopeWarning passed.")
            else -> {}
        }
    }

    // Handles curvature warnings.
    // Notifies about tight curves ahead on the route with their radius information.
    private fun handleCurvatureWarning(warningUpdate: WarningUpdate, warningsRegistry: WarningsRegistry) {
        val curvatureWarning = warningsRegistry.getCurvatureWarning(warningUpdate.warning) ?: run {
            Log.d(TAG, "CurvatureWarning: No detailed data available.")
            return
        }

        when (warningUpdate.warningStatus) {
            WarningStatus.AHEAD -> Log.d(TAG,
                "CurvatureWarning ahead in: ${warningUpdate.distanceTillStartInMeters} meters" +
                        ", curve radius (meters): ${curvatureWarning.radiusInMeters}")
            WarningStatus.REACHED -> Log.d(TAG,
                "CurvatureWarning reached, curve radius (meters): ${curvatureWarning.radiusInMeters}")
            WarningStatus.PASSED -> Log.d(TAG, "CurvatureWarning passed.")
            else -> {}
        }
    }

    // Stops the WarnerEngine and cleans up.
    // Call this method when guidance is stopped. It finalizes all active warnings by marking
    // them as PASSED and notifies the WarningListener before clearing the internal state.
    fun stopWarnerEngine() {
        if (::warnerEngine.isInitialized) {
            warnerEngine.finalizeGivenWarnings()
            Log.d(TAG, "WarnerEngine finalized. All active warnings marked as passed.")
        }
    }

    companion object {
        private val TAG = WarnerEngineExample::class.java.name
    }
}
