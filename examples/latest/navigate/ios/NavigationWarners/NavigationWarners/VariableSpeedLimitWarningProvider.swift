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

import heresdk
import Foundation

// This example shows how to add custom warning types for variable speed limits.
// Variable speed limits are speed restrictions that change dynamically based on traffic, weather, or time.
// The provider scans SegmentData for variable speed limit positions and reports them via startOffsetInMeters.
// The WarnerEngine handles distance computation and AHEAD/PASSED delivery based on vehicle position.
class VariableSpeedLimitWarningProvider: CustomWarningProvider {

    // Custom warning type ID for variable speed limits.
    // Avoid using 0: choose a distinct custom warning type ID to not conflict with SDK internals.
    static let variableSpeedLimitWarningID: Int32 = 1001

    private let payloadSegmentReference = "segmentReference"
    private let payloadDistanceMeters = "distanceToVariableSpeedLimitInMeters"

    func getCustomWarningType() -> Int32 {
        return VariableSpeedLimitWarningProvider.variableSpeedLimitWarningID
    }

    // Called by the WarnerEngine for EVERY segment the vehicle passes through.
    // The WarnerEngine uses startOffsetInMeters to compute distance and determine AHEAD/PASSED.
    func getWarnings(currentSegment: SegmentData, previousSegment: SegmentData?) -> [CustomWarning] {
        var result: [CustomWarning] = []

        for span in currentSegment.spans {
            // Check for variable speed limits in the current direction.
            guard span.isPositiveDirectionVariableSpeedLimit == true else { continue }

            // The position of the variable speed limit comes directly from SegmentData.
            let startOffset = span.startOffsetInMeters

            let payload = Metadata()
            payload.setString(key: payloadSegmentReference,
                              value: "\(currentSegment.segmentReference)")
            payload.setDouble(key: payloadDistanceMeters,
                              value: Double(startOffset))

            let customWarning = CustomWarning(
                customWarningType: VariableSpeedLimitWarningProvider.variableSpeedLimitWarningID,
                // startOffsetInMeters tells the WarnerEngine where in the segment the variable speed limit is.
                startOffsetInMeters: Double(startOffset),
                endOffsetInMeters: nil,
                payload: payload
            )
            result.append(customWarning)
        }
        return result
    }

    // Helper for decoding payload in the warning handler.
    func getSegmentReference(_ customWarning: CustomWarning) -> String? {
        return customWarning.payload?.getString(key: payloadSegmentReference)
    }

    // Helper for getting distance in meters.
    func getDistanceInMeters(_ customWarning: CustomWarning) -> Double? {
        return customWarning.payload?.getDouble(key: payloadDistanceMeters)
    }
}
