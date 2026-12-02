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

package com.here.visuallaneguidance;

import android.util.Log;

import com.here.sdk.core.errors.InstantiationErrorException;
import com.here.sdk.navigation.AutomotiveCameraBehavior;
import com.here.sdk.navigation.CameraBehaviorConfigurator;
import com.here.sdk.navigation.CameraBehavior;
import com.here.sdk.navigation.TransitionCameraBehavior;
import com.here.sdk.navigation.VisualNavigator;

// Owns the camera behaviors used by the example and switches between them on demand.
// TransitionCameraBehavior enables automatic switching between HD and SD camera behavior during guidance.
// AutomotiveCameraBehavior uses automotive-style tracking settings and starts from the
// recommended portrait JSON configuration provided by CameraBehaviorConfigurator.
// Note: Both TransitionCameraBehavior and AutomotiveCameraBehavior are beta features.
// Related APIs are subject to change without a deprecation process.
public class CameraBehaviors {

    private static final String TAG = "CameraBehaviors";

    private final TransitionCameraBehavior transitionCameraBehavior;
    private AutomotiveCameraBehavior automotiveCameraBehavior;
    private final VisualNavigator visualNavigator;
    private String lastCameraConfigJson;
    private CameraBehaviorConfigurator.ScreenOrientation lastScreenOrientation;
    private CameraBehavior activeCameraBehavior;

    public CameraBehaviors(VisualNavigator visualNavigator) {
        this.visualNavigator = visualNavigator;
        transitionCameraBehavior = createTransitionCameraBehavior();
        automotiveCameraBehavior = createAutomotiveCameraBehavior();
        activeCameraBehavior = automotiveCameraBehavior;
        this.visualNavigator.setCameraBehavior(activeCameraBehavior);
    }

    public void useTransitionCameraBehavior() {
        activeCameraBehavior = transitionCameraBehavior;
        visualNavigator.setCameraBehavior(activeCameraBehavior);
    }

    public void useAutomotiveCameraBehavior() {
        automotiveCameraBehavior.setActiveCameraType(AutomotiveCameraBehavior.ActiveCameraType.TRACKING);
        activeCameraBehavior = automotiveCameraBehavior;
        visualNavigator.setCameraBehavior(activeCameraBehavior);
    }

    // Callback entry point to apply runtime camera config updates when the app receives new events.
    public void onLiveCameraConfigUpdate() {
        onLiveCameraConfigUpdate(false);
    }

    // Callback entry point that updates camera configuration for the current screen orientation.
    public void onLiveCameraConfigUpdate(boolean isLandscape) {
        CameraBehaviorConfigurator.ScreenOrientation orientation = isLandscape
                ? CameraBehaviorConfigurator.ScreenOrientation.LANDSCAPE
                : CameraBehaviorConfigurator.ScreenOrientation.PORTRAIT;
        refreshAutomotiveCameraBehaviorIfNeeded(orientation);
    }

    // Returns the currently selected camera behavior label for UI status.
    public String getCameraBehaviorStatus() {
        if (activeCameraBehavior == automotiveCameraBehavior) {
            return "AutomotiveCameraBehavior";
        }

        return "TransitionCameraBehavior";
    }

    // Creates the transition camera behavior instance used by this example.
    // Note: TransitionCameraBehavior is a beta feature.
    // Related APIs are subject to change without a deprecation process.
    private TransitionCameraBehavior createTransitionCameraBehavior() {
        TransitionCameraBehavior cameraBehavior = new TransitionCameraBehavior();
        return cameraBehavior;
    }

    // AutomotiveCameraBehavior can be created from the recommended JSON config returned by
    // CameraBehaviorConfigurator. The configuration can be customized if needed.
    // Note: AutomotiveCameraBehavior is a beta feature.
    // Related APIs are subject to change without a deprecation process.
    private AutomotiveCameraBehavior createAutomotiveCameraBehavior() {
        return createAutomotiveCameraBehavior(CameraBehaviorConfigurator.ScreenOrientation.PORTRAIT);
    }

    private AutomotiveCameraBehavior createAutomotiveCameraBehavior(
            CameraBehaviorConfigurator.ScreenOrientation orientation) {
        String configJson = CameraBehaviorConfigurator.getDefaultCameraConfiguration(orientation);
        Log.d(TAG, "Retrieved automotive camera JSON: " + configJson);

        lastCameraConfigJson = configJson;
        lastScreenOrientation = orientation;

        try {
            AutomotiveCameraBehavior cameraBehavior = new AutomotiveCameraBehavior(configJson);
            cameraBehavior.setActiveCameraType(AutomotiveCameraBehavior.ActiveCameraType.TRACKING);
            return cameraBehavior;
        } catch (InstantiationErrorException e) {
            throw new RuntimeException("Failed to create AutomotiveCameraBehavior from config", e);
        }
    }

    private void refreshAutomotiveCameraBehaviorIfNeeded(
            CameraBehaviorConfigurator.ScreenOrientation orientation) {
        String latestConfigJson = CameraBehaviorConfigurator.getDefaultCameraConfiguration(orientation);

        boolean orientationChanged = lastScreenOrientation != orientation;
        if (!orientationChanged && latestConfigJson.equals(lastCameraConfigJson)) {
            return;
        }

        String orientationLabel = orientation == CameraBehaviorConfigurator.ScreenOrientation.LANDSCAPE
                ? "LANDSCAPE"
                : "PORTRAIT";

        Log.d(TAG, "Detected live camera config update. Applying orientation: " + orientationLabel + ".");

        try {
            AutomotiveCameraBehavior updatedCameraBehavior = new AutomotiveCameraBehavior(latestConfigJson);
            updatedCameraBehavior.setActiveCameraType(AutomotiveCameraBehavior.ActiveCameraType.TRACKING);

            boolean automotiveWasActive = activeCameraBehavior == automotiveCameraBehavior;
            automotiveCameraBehavior = updatedCameraBehavior;
            lastCameraConfigJson = latestConfigJson;
            lastScreenOrientation = orientation;

            if (automotiveWasActive) {
                activeCameraBehavior = automotiveCameraBehavior;
                visualNavigator.setCameraBehavior(activeCameraBehavior);
            }
        } catch (InstantiationErrorException e) {
            Log.e(TAG, "Failed to apply updated automotive camera config.", e);
        }
    }
}
