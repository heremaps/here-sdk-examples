/*
 * Copyright (C) 2025-2026 HERE Europe B.V.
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

import heresdk

// Owns the camera behaviors used by the example and switches between them on demand.
// TransitionCameraBehavior enables automatic switching between HD and SD camera behavior during guidance.
// AutomotiveCameraBehavior uses automotive-style tracking settings and starts from the
// recommended portrait JSON configuration provided by CameraBehaviorConfigurator.
// Note: Both TransitionCameraBehavior and AutomotiveCameraBehavior are beta features.
// Related APIs are subject to change without a deprecation process.
class CameraBehaviors {
    private let visualNavigator: VisualNavigator
    private var lastCameraConfigJson: String
    private var lastScreenOrientation: CameraBehaviorConfigurator.ScreenOrientation
    private(set) var transitionCameraBehavior: TransitionCameraBehavior
    private(set) var automotiveCameraBehavior: AutomotiveCameraBehavior
    private(set) var activeCameraBehavior: CameraBehavior?

    init(visualNavigator: VisualNavigator) {
        self.visualNavigator = visualNavigator
        self.transitionCameraBehavior = TransitionCameraBehavior.init()

        let configJson = CameraBehaviorConfigurator.getDefaultCameraConfiguration(
            screenOrientation: .portrait
        )
        print("Retrieved automotive camera JSON: \(configJson)")
        self.lastCameraConfigJson = configJson
        self.lastScreenOrientation = .portrait
        self.automotiveCameraBehavior = try! AutomotiveCameraBehavior(configJson: configJson)
        self.automotiveCameraBehavior.activeCameraType = .tracking

        self.activeCameraBehavior = self.automotiveCameraBehavior
        self.visualNavigator.cameraBehavior = self.activeCameraBehavior
    }

    // Activates TransitionCameraBehavior for automatic switching between lane-level
    // visualization and the standard navigation view.
    // Note: TransitionCameraBehavior is a beta feature and related APIs are subject to change.
    func useTransitionCameraBehavior() {
        activeCameraBehavior = transitionCameraBehavior
        visualNavigator.cameraBehavior = activeCameraBehavior
    }

    // Activates AutomotiveCameraBehavior with tracking mode from the loaded JSON configuration.
    // Note: AutomotiveCameraBehavior is a beta feature and related APIs are subject to change.
    func useAutomotiveCameraBehavior() {
        automotiveCameraBehavior.activeCameraType = .tracking
        activeCameraBehavior = automotiveCameraBehavior
        visualNavigator.cameraBehavior = activeCameraBehavior
    }

    // Callback entry point to apply runtime camera config updates when the app receives new events.
    func onLiveCameraConfigUpdate(screenOrientation: CameraBehaviorConfigurator.ScreenOrientation) {
        refreshAutomotiveCameraBehaviorIfNeeded(screenOrientation: screenOrientation)
    }

    func isAutomotiveCameraSelected() -> Bool {
        return activeCameraBehavior === automotiveCameraBehavior
    }

    // Returns the currently selected camera behavior label for UI status.
    func getCameraBehaviorStatus() -> String {
        if activeCameraBehavior === automotiveCameraBehavior {
            return "AutomotiveCameraBehavior"
        }
        return "TransitionCameraBehavior"
    }

    private func refreshAutomotiveCameraBehaviorIfNeeded(
        screenOrientation: CameraBehaviorConfigurator.ScreenOrientation
    ) {
        let latestConfigJson = CameraBehaviorConfigurator.getDefaultCameraConfiguration(
            screenOrientation: screenOrientation
        )

        let orientationChanged = screenOrientation != lastScreenOrientation
        if !orientationChanged && latestConfigJson == lastCameraConfigJson {
            return
        }

        let orientationLabel = screenOrientation == .landscape ? "LANDSCAPE" : "PORTRAIT"

        print("Detected live camera config update. Applying orientation: \(orientationLabel).")

        do {
            let updatedCameraBehavior = try AutomotiveCameraBehavior(configJson: latestConfigJson)
            updatedCameraBehavior.activeCameraType = .tracking

            let automotiveWasActive = activeCameraBehavior === automotiveCameraBehavior
            automotiveCameraBehavior = updatedCameraBehavior
            lastCameraConfigJson = latestConfigJson
            lastScreenOrientation = screenOrientation

            if automotiveWasActive {
                activeCameraBehavior = automotiveCameraBehavior
                visualNavigator.cameraBehavior = activeCameraBehavior
            }
        } catch {
            print("Failed to apply updated automotive camera config: \(error)")
        }
    }
}
