/*
 * Copyright (C) 2026 HERE Europe B.V.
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

package com.here.visuallaneguidancekotlin

import android.util.Log
import com.here.sdk.core.errors.InstantiationErrorException
import com.here.sdk.navigation.AutomotiveCameraBehavior
import com.here.sdk.navigation.CameraBehavior
import com.here.sdk.navigation.CameraBehaviorConfigurator
import com.here.sdk.navigation.TransitionCameraBehavior
import com.here.sdk.navigation.VisualNavigator

// Owns the camera behaviors used by the example and switches between them on demand.
// TransitionCameraBehavior enables automatic switching between HD and SD camera behavior during guidance.
// AutomotiveCameraBehavior uses automotive-style tracking settings and starts from the
// recommended portrait JSON configuration provided by CameraBehaviorConfigurator.
// Note: Both TransitionCameraBehavior and AutomotiveCameraBehavior are beta features.
// Related APIs are subject to change without a deprecation process.
class CameraBehaviors(private val visualNavigator: VisualNavigator) {

    companion object {
        private const val TAG = "CameraBehaviors"
    }

    private val transitionCameraBehavior: TransitionCameraBehavior = createTransitionCameraBehavior()
    private var automotiveCameraBehavior: AutomotiveCameraBehavior = createAutomotiveCameraBehavior()
    private var lastCameraConfigJson: String? = null
    private var lastScreenOrientation: CameraBehaviorConfigurator.ScreenOrientation? = null
    private var activeCameraBehavior: CameraBehavior = automotiveCameraBehavior

    init {
        visualNavigator.cameraBehavior = activeCameraBehavior
    }

    fun useTransitionCameraBehavior() {
        activeCameraBehavior = transitionCameraBehavior
        visualNavigator.cameraBehavior = activeCameraBehavior
    }

    fun useAutomotiveCameraBehavior() {
        automotiveCameraBehavior.activeCameraType = AutomotiveCameraBehavior.ActiveCameraType.TRACKING
        activeCameraBehavior = automotiveCameraBehavior
        visualNavigator.cameraBehavior = activeCameraBehavior
    }

    // Callback entry point to apply runtime camera config updates when the app receives new events.
    fun onLiveCameraConfigUpdate() {
        onLiveCameraConfigUpdate(isLandscape = false)
    }

    // Callback entry point that updates camera configuration for the current screen orientation.
    fun onLiveCameraConfigUpdate(isLandscape: Boolean) {
        val orientation = if (isLandscape) {
            CameraBehaviorConfigurator.ScreenOrientation.LANDSCAPE
        } else {
            CameraBehaviorConfigurator.ScreenOrientation.PORTRAIT
        }
        refreshAutomotiveCameraBehaviorIfNeeded(orientation)
    }

    // Returns the currently selected camera behavior label for UI status.
    fun getCameraBehaviorStatus(): String {
        if (activeCameraBehavior == automotiveCameraBehavior) {
            return "AutomotiveCameraBehavior"
        }

        return "TransitionCameraBehavior"
    }

    // Creates the transition camera behavior instance used by this example.
    // Note: TransitionCameraBehavior is a beta feature.
    // Related APIs are subject to change without a deprecation process.
    private fun createTransitionCameraBehavior(): TransitionCameraBehavior {
        return TransitionCameraBehavior()
    }

    // AutomotiveCameraBehavior can be created from the recommended JSON config returned by
    // CameraBehaviorConfigurator. The configuration can be customized if needed.
    // Note: AutomotiveCameraBehavior is a beta feature.
    // Related APIs are subject to change without a deprecation process.
    private fun createAutomotiveCameraBehavior(): AutomotiveCameraBehavior {
        return createAutomotiveCameraBehavior(CameraBehaviorConfigurator.ScreenOrientation.PORTRAIT)
    }

    private fun createAutomotiveCameraBehavior(
        orientation: CameraBehaviorConfigurator.ScreenOrientation
    ): AutomotiveCameraBehavior {
        val configJson = CameraBehaviorConfigurator.getDefaultCameraConfiguration(orientation)
        Log.d(TAG, "Retrieved automotive camera JSON: $configJson")
        lastCameraConfigJson = configJson
        lastScreenOrientation = orientation

        try {
            val cameraBehavior = AutomotiveCameraBehavior(configJson)
            cameraBehavior.activeCameraType = AutomotiveCameraBehavior.ActiveCameraType.TRACKING
            return cameraBehavior
        } catch (e: InstantiationErrorException) {
            throw RuntimeException("Failed to create AutomotiveCameraBehavior from config", e)
        }
    }

    private fun refreshAutomotiveCameraBehaviorIfNeeded(
        orientation: CameraBehaviorConfigurator.ScreenOrientation
    ) {
        val latestConfigJson = CameraBehaviorConfigurator.getDefaultCameraConfiguration(orientation)

        val orientationChanged = lastScreenOrientation != orientation
        if (!orientationChanged && latestConfigJson == lastCameraConfigJson) {
            return
        }

        val orientationLabel = if (orientation == CameraBehaviorConfigurator.ScreenOrientation.LANDSCAPE) {
            "LANDSCAPE"
        } else {
            "PORTRAIT"
        }

        Log.d(TAG, "Detected live camera config update. Applying orientation: $orientationLabel.")

        try {
            val updatedCameraBehavior = AutomotiveCameraBehavior(latestConfigJson)
            updatedCameraBehavior.activeCameraType = AutomotiveCameraBehavior.ActiveCameraType.TRACKING

            val automotiveWasActive = activeCameraBehavior == automotiveCameraBehavior
            automotiveCameraBehavior = updatedCameraBehavior
            lastCameraConfigJson = latestConfigJson
            lastScreenOrientation = orientation

            if (automotiveWasActive) {
                activeCameraBehavior = automotiveCameraBehavior
                visualNavigator.cameraBehavior = activeCameraBehavior
            }
        } catch (e: InstantiationErrorException) {
            Log.e(TAG, "Failed to apply updated automotive camera config.", e)
        }
    }
}
