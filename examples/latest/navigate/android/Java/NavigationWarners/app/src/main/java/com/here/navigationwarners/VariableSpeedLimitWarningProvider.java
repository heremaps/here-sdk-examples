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

package com.here.navigationwarners;

import android.util.Log;

import androidx.annotation.NonNull;

import com.here.sdk.core.Metadata;
import com.here.sdk.mapdata.SegmentData;
import com.here.sdk.mapdata.SegmentSpanData;
import com.here.sdk.warner.CustomWarning;
import com.here.sdk.warner.CustomWarningProvider;

import java.util.ArrayList;
import java.util.List;

/**
 * This example shows how to add custom warning types for variable speed limits.
 * The provider scans SegmentData for variable speed limit positions and reports them via startOffsetInMeters.
 * Variable speed limits are speed restrictions that change dynamically based on traffic, weather, or time.
 * The WarnerEngine handles distance computation and AHEAD/PASSED delivery based on vehicle position.
 */
public class VariableSpeedLimitWarningProvider implements CustomWarningProvider {
    // Custom warning type ID for variable speed limits.
    // Avoid using 0: choose a distinct custom warning type id to not conflict with SDK internals.
    public static final int VARIABLE_SPEED_LIMIT_WARNING_ID = 1001;
    private static final String PAYLOAD_SEGMENT_REFERENCE = "segmentReference";
    private static final String PAYLOAD_DISTANCE_METERS = "distanceToVariableSpeedLimitInMeters";

    @Override
    public int getCustomWarningType() {
        return VARIABLE_SPEED_LIMIT_WARNING_ID;
    }

    // Called by the WarnerEngine for EVERY segment the vehicle passes through.
    // The WarnerEngine uses startOffsetInMeters to compute distance and determine AHEAD/PASSED.
    @Override
    public List<CustomWarning> getWarnings(@NonNull SegmentData currentSegment, SegmentData previousSegment) {
        List<CustomWarning> result = new ArrayList<>();
        List<SegmentSpanData> spans = currentSegment.getSpans();

        for (SegmentSpanData span : spans) {
            // Check for variable speed limits in the current direction.
            boolean hasVariableSpeedLimit = Boolean.TRUE.equals(span.isPositiveDirectionVariableSpeedLimit());
            if (!hasVariableSpeedLimit) {
                continue;
            }

            Log.d("VariableSpeedLimitProvider", "Variable speed limit detected in segment: " + currentSegment.getSegmentReference());

            int spanStartOffsetMeters = span.getStartOffsetInMeters();

            Metadata payload = new Metadata();
            payload.setString(PAYLOAD_SEGMENT_REFERENCE, currentSegment.getSegmentReference().toString());
            payload.setDouble(PAYLOAD_DISTANCE_METERS, spanStartOffsetMeters);

            CustomWarning customWarning = new CustomWarning();
            customWarning.customWarningType = VARIABLE_SPEED_LIMIT_WARNING_ID;
            // startOffsetInMeters tells the WarnerEngine where in the segment the variable speed limit is.
            customWarning.startOffsetInMeters = spanStartOffsetMeters;
            customWarning.endOffsetInMeters = null;
            customWarning.payload = payload;
            result.add(customWarning);
        }
        return result;
    }

    // Helper for decoding payload in warning handler
    public String getSegmentReference(CustomWarning customWarning) {
        if (customWarning.payload != null) {
            return customWarning.payload.getString(PAYLOAD_SEGMENT_REFERENCE);
        }
        return null;
    }

    // Helper for getting distance in meters
    public Double getDistanceInMeters(CustomWarning customWarning) {
        if (customWarning.payload != null) {
            return customWarning.payload.getDouble(PAYLOAD_DISTANCE_METERS);
        }
        return null;
    }
}
