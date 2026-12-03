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

import 'package:here_sdk/navigation.dart';

// Owns and switches the camera behaviors used by the visual lane guidance example.
// AutomotiveCameraBehavior starts from the recommended portrait JSON configuration
// provided by CameraBehaviorConfigurator.
// TransitionCameraBehavior enables automatic switching between HD and SD camera behavior during guidance.
// Note: Both TransitionCameraBehavior and AutomotiveCameraBehavior are beta features,
// and related APIs are subject to change.
class CameraBehaviors {
  final VisualNavigator visualNavigator;
  late final TransitionCameraBehavior transitionCameraBehavior;
  late AutomotiveCameraBehavior automotiveCameraBehavior;
  bool _isInitialized = false;
  String? _lastCameraConfigJson;
  CameraBehaviorConfiguratorScreenOrientation? _lastScreenOrientation;
  CameraBehavior? activeCameraBehavior;

  CameraBehaviors(this.visualNavigator);

  Future<void> initialize() async {
    transitionCameraBehavior = TransitionCameraBehavior.withRecommendedConfiguration();
    final configJson = CameraBehaviorConfigurator.getDefaultCameraConfiguration(
      CameraBehaviorConfiguratorScreenOrientation.portrait,
    );
    print('Retrieved automotive camera JSON: $configJson');
    _lastCameraConfigJson = configJson;
    _lastScreenOrientation = CameraBehaviorConfiguratorScreenOrientation.portrait;
    automotiveCameraBehavior = AutomotiveCameraBehavior.fromJson(configJson);
    automotiveCameraBehavior.activeCameraType = AutomotiveCameraBehaviorActiveCameraType.tracking;
    activeCameraBehavior = automotiveCameraBehavior;
    visualNavigator.cameraBehavior = activeCameraBehavior;
    _isInitialized = true;
  }

  // Activates TransitionCameraBehavior for automatic switching between lane-level
  // visualization and the standard navigation view.
  // Note: TransitionCameraBehavior is a beta feature and related APIs are subject to change.
  void useTransitionCameraBehavior() {
    if (!_isInitialized) {
      return;
    }

    activeCameraBehavior = transitionCameraBehavior;
    visualNavigator.cameraBehavior = activeCameraBehavior;
  }

  // Activates AutomotiveCameraBehavior with tracking mode from the loaded JSON configuration.
  // Note: AutomotiveCameraBehavior is a beta feature and related APIs are subject to change.
  void useAutomotiveCameraBehavior() {
    if (!_isInitialized) {
      return;
    }

    automotiveCameraBehavior.activeCameraType = AutomotiveCameraBehaviorActiveCameraType.tracking;
    activeCameraBehavior = automotiveCameraBehavior;
    visualNavigator.cameraBehavior = activeCameraBehavior;
  }

  // Callback entry point to apply runtime camera config updates when the app receives new events.
  void onLiveCameraConfigUpdate(
    CameraBehaviorConfiguratorScreenOrientation screenOrientation,
  ) {
    if (!_isInitialized) {
      return;
    }

    final latestConfigJson = CameraBehaviorConfigurator.getDefaultCameraConfiguration(
      screenOrientation,
    );

    final orientationChanged = _lastScreenOrientation != screenOrientation;
    if (!orientationChanged && latestConfigJson == _lastCameraConfigJson) {
      return;
    }

    final orientationLabel = screenOrientation == CameraBehaviorConfiguratorScreenOrientation.landscape
        ? 'LANDSCAPE'
        : 'PORTRAIT';

    print('Detected live camera config update. Applying orientation: $orientationLabel.');

    final updatedCameraBehavior = AutomotiveCameraBehavior.fromJson(latestConfigJson);
    updatedCameraBehavior.activeCameraType = AutomotiveCameraBehaviorActiveCameraType.tracking;

    final automotiveWasActive = activeCameraBehavior == automotiveCameraBehavior;
    automotiveCameraBehavior = updatedCameraBehavior;
    _lastCameraConfigJson = latestConfigJson;
    _lastScreenOrientation = screenOrientation;

    if (automotiveWasActive) {
      activeCameraBehavior = automotiveCameraBehavior;
      visualNavigator.cameraBehavior = activeCameraBehavior;
    }
  }

  bool isAutomotiveCameraSelected() {
    return activeCameraBehavior == automotiveCameraBehavior;
  }

  // Returns the currently selected camera behavior label for UI status.
  String getCameraBehaviorStatus() {
    if (activeCameraBehavior == automotiveCameraBehavior) {
      return 'AutomotiveCameraBehavior';
    }
    return 'TransitionCameraBehavior';
  }
}
