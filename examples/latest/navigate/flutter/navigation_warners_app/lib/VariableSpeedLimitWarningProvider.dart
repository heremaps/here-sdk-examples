/*
 * Copyright (C) 2019-2026 HERE Europe B.V.
 *
 * Licensed under the Apache License, Version 2.0 (the "License")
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

import 'package:here_sdk/core.dart';
import 'package:here_sdk/mapdata.dart';
import 'package:here_sdk/warner.dart';

// This example shows how to add custom warning types for variable speed limits.
// Variable speed limits are speed restrictions that change dynamically based on traffic, weather, or time.
// The provider scans SegmentData for variable speed limit positions and reports them via startOffsetInMeters.
// The WarnerEngine handles distance computation and AHEAD/PASSED delivery based on vehicle position.
class VariableSpeedLimitWarningProvider {
  // Custom warning type ID for variable speed limits.
  // Avoid using 0: choose a distinct custom warning type ID to not conflict with SDK internals.
  static const int variableSpeedLimitWarningId = 1001;

  static const String _payloadSegmentReference = "segmentReference";
  static const String _payloadDistanceMeters = "distanceToVariableSpeedLimitInMeters";

  int getCustomWarningType() => variableSpeedLimitWarningId;

  // Called by the WarnerEngine for EVERY segment the vehicle passes through.
  // The WarnerEngine uses startOffsetInMeters to compute distance and determine AHEAD/PASSED.
  List<CustomWarning> getWarnings(SegmentData currentSegment, SegmentData? previousSegment) {
    List<CustomWarning> result = [];

    for (SegmentSpanData span in currentSegment.spans) {
      // Check for variable speed limits in the current direction.
      bool? hasVariableSpeedLimit = span.isPositiveDirectionVariableSpeedLimit;
      if (hasVariableSpeedLimit != true) {
        continue;
      }

      // The position of the variable speed limit comes directly from SegmentData.
      int startOffset = span.startOffsetInMeters;

      Metadata payload = Metadata();
      payload.setString(_payloadSegmentReference, currentSegment.segmentReference.toString());
      payload.setDouble(_payloadDistanceMeters, startOffset.toDouble());

      CustomWarning customWarning = CustomWarning();
      customWarning.customWarningType = variableSpeedLimitWarningId;
      // startOffsetInMeters tells the WarnerEngine where in the segment the variable speed limit is.
      customWarning.startOffsetInMeters = startOffset.toDouble();
      customWarning.endOffsetInMeters = null;
      customWarning.payload = payload;
      result.add(customWarning);
    }
    return result;
  }

  // Helper for decoding payload in the warning handler.
  String? getSegmentReference(CustomWarning customWarning) {
    return customWarning.payload?.getString(_payloadSegmentReference);
  }

  // Helper for getting distance in meters.
  double? getDistanceInMeters(CustomWarning customWarning) {
    return customWarning.payload?.getDouble(_payloadDistanceMeters);
  }
}
