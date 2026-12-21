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
package com.here.maptilegeometry;

import android.util.Log;

import androidx.annotation.Nullable;

import com.here.sdk.core.Color;
import com.here.sdk.core.GeoCoordinates;
import com.here.sdk.core.GeoPolyline;
import com.here.sdk.core.engine.SDKNativeEngine;
import com.here.sdk.core.errors.InstantiationErrorException;
import com.here.sdk.mapview.LineCap;
import com.here.sdk.mapview.MapMeasure;
import com.here.sdk.mapview.MapMeasureDependentRenderSize;
import com.here.sdk.mapview.MapPolyline;
import com.here.sdk.mapview.MapView;
import com.here.sdk.mapview.RenderSize;
import com.here.sdk.mapview.datasource.MapOcmTileDataSourceFactory;
import com.here.sdk.mapview.datasource.MapTileDataLayer;
import com.here.sdk.mapview.datasource.MapTileDataSource;
import com.here.sdk.mapview.datasource.MapTileGeometryData;
import com.here.sdk.mapview.datasource.TileKey;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Demonstrates how to use the HERE SDK Geometry API to load and visualize raw vector tile
 * geometry on top of the map. When the user taps the map, this class resolves the tap location
 * to a TileKey, loads geometry for each configured MapTileDataLayer, and renders the returned
 * features as MapPolyline objects. A separate TileVisualizer is created per layer so that
 * different geometry types can be compared side by side for the same tile.
 */
public class MapTileGeometryExample {

    private static final String TAG = MapTileGeometryExample.class.getSimpleName();

    private final MapView mapView;
    private final MapOcmTileDataSourceFactory mapTileDataSourceFactory;

    // The map data layers we want to load and visualize for the tapped tile.
    private final List<MapTileDataLayer> dataLayers = new ArrayList<>();
    private List<TileVisualizer> activeVisualizers = new ArrayList<>();

    public MapTileGeometryExample(MapView mapView) {
        this.mapView = mapView;

        SDKNativeEngine sdkNativeEngine = SDKNativeEngine.getSharedInstance();
        if (sdkNativeEngine == null) {
            throw new IllegalStateException("HERE SDK must be initialized before using MapTileGeometryExample.");
        }
        mapTileDataSourceFactory = new MapOcmTileDataSourceFactory(sdkNativeEngine);

        dataLayers.add(MapTileDataLayer.BUILDING_FOOTPRINTS);
        dataLayers.add(MapTileDataLayer.HD_ROADS);
        dataLayers.add(MapTileDataLayer.HD_ROAD_LANE_MARKINGS);
        dataLayers.add(MapTileDataLayer.ROAD_SURFACE_MARKING_STOPLINES);
        dataLayers.add(MapTileDataLayer.ROAD_SURFACE_MARKING_CROSSWALKS);

        MapMeasure mapMeasureZoom = new MapMeasure(MapMeasure.Kind.ZOOM_LEVEL, 15.0);
        mapView.getCamera().lookAt(new GeoCoordinates(52.530932, 13.384915), mapMeasureZoom);

        // Load and draw the tile geometry wherever the user taps on the map.
        mapView.getGestures().setTapListener(touchPoint -> {
            GeoCoordinates geoCoordinates = mapView.viewToGeoCoordinates(touchPoint);
            if (geoCoordinates != null) {
                onTap(geoCoordinates);
            }
        });

        activeVisualizers = createVisualizers();
    }

    public void clearMap() {
        mapView.getMapScene().removeAllMapPolylines();
        for (TileVisualizer tileVisualizer : activeVisualizers) {
            tileVisualizer.displayedKeys.clear();
            tileVisualizer.lastStorageLevel = 0;
        }
    }

    public void dispose() {
        mapView.getGestures().setTapListener(null);
        clearMap();
    }

    private void onTap(GeoCoordinates coordinates) {
        // When the required storage level changes, clear the map before drawing again.
        boolean shouldClear = false;
        for (TileVisualizer tileVisualizer : activeVisualizers) {
            if (tileVisualizer.needsClear()) {
                shouldClear = true;
                break;
            }
        }

        if (shouldClear) {
            clearMap();
        }

        for (TileVisualizer tileVisualizer : activeVisualizers) {
            tileVisualizer.loadAndShowTile(coordinates);
        }
    }

    private List<TileVisualizer> createVisualizers() {
        double lineWidthInPixels = 7.0;
        List<TileVisualizer> visualizers = new ArrayList<>();

        for (MapTileDataLayer layer : dataLayers) {
            MapPolyline.SolidRepresentation lineStyle = createLineStyle(lineWidthInPixels);
            if (lineStyle == null) {
                throw new IllegalStateException("Failed to create line style for " + layer.name() + ".");
            }

            visualizers.add(new TileVisualizer(
                    layer,
                    mapTileDataSourceFactory.createMapTileDataSource(layer),
                    lineStyle
            ));
            lineWidthInPixels -= 1.0;
        }

        return visualizers;
    }

    @Nullable
    private MapPolyline.SolidRepresentation createLineStyle(double lineWidthInPixels) {
        try {
            return new MapPolyline.SolidRepresentation(
                    new MapMeasureDependentRenderSize(RenderSize.Unit.PIXELS, lineWidthInPixels),
                    new Color(1.0f, 0.0f, 0.0f, 1.0f),
                    LineCap.ROUND
            );
        } catch (MapPolyline.Representation.InstantiationException e) {
            Log.e(TAG, "Failed to create line style: " + e.error.name());
            return null;
        } catch (MapMeasureDependentRenderSize.InstantiationException e) {
            Log.e(TAG, "Failed to create render size: " + e.error.name());
            return null;
        }
    }

    private int findClosestStorageLevel(int zoomLevel, List<Integer> storageLevels) {
        int closestLevel = zoomLevel;
        int smallestDistance = Integer.MAX_VALUE;

        for (int storageLevel : storageLevels) {
            int distance = Math.abs(storageLevel - zoomLevel);
            if (distance < smallestDistance) {
                smallestDistance = distance;
                closestLevel = storageLevel;
            }
        }

        return closestLevel;
    }

    /**
     * Loads and draws the geometry of a single MapTileDataSource for the tile that contains a
     * given location. Keeps track of which tiles are already displayed to avoid redrawing them.
     */
    private class TileVisualizer {

        private final MapTileDataLayer layer;
        private final MapTileDataSource dataSource;
        private final MapPolyline.SolidRepresentation lineStyle;
        private final Set<TileKey> displayedKeys = new HashSet<>();
        private int lastStorageLevel = 0;

        TileVisualizer(
                MapTileDataLayer layer,
                MapTileDataSource dataSource,
                MapPolyline.SolidRepresentation lineStyle
        ) {
            this.layer = layer;
            this.dataSource = dataSource;
            this.lineStyle = lineStyle;
        }

        int calculateTargetLevel(int zoomLevel) {
            // A data source can provide data at several storage levels. We pick the level that is
            // closest to the current zoom level of the camera.
            return findClosestStorageLevel(zoomLevel, dataSource.getStorageLevels());
        }

        boolean needsClear() {
            int zoomLevel = (int) mapView.getCamera().getState().zoomLevel;
            return calculateTargetLevel(zoomLevel) != lastStorageLevel;
        }

        void loadAndShowTile(GeoCoordinates coordinates) {
            int zoomLevel = (int) mapView.getCamera().getState().zoomLevel;
            int targetLevel = calculateTargetLevel(zoomLevel);
            TileKey targetTileKey = TileKey.fromGeoCoordinates(
                    coordinates,
                    targetLevel,
                    dataSource.getTilingScheme()
            );

            // Reset the cache of drawn tiles when the storage level changed.
            if (!displayedKeys.isEmpty()) {
                TileKey firstDisplayedKey = displayedKeys.iterator().next();
                if (firstDisplayedKey.level != targetLevel) {
                    displayedKeys.clear();
                }
            }

            // Skip tiles that are already displayed.
            if (displayedKeys.contains(targetTileKey)) {
                return;
            }

            displayedKeys.add(targetTileKey);
            lastStorageLevel = targetLevel;

            // Load the tile and render each geometry feature as a polyline.
            dataSource.loadTile(targetTileKey, (tileKey, mapFeatureData) -> drawGeometry(mapFeatureData));
        }

        private void drawGeometry(@Nullable MapTileGeometryData mapFeatureData) {
            // The callback returns null when loading the tile failed.
            if (mapFeatureData == null) {
                Log.d(TAG, layer.name() + ": tile load returned null (no data / not entitled).");
                return;
            }

            Log.d(TAG, layer.name() + ": loaded " + mapFeatureData.getCount() + " features.");

            // A tile can contain many map features. Each feature exposes its own geometry.
            for (int index = 0; index < mapFeatureData.getCount(); index++) {
                List<GeoCoordinates> vertices = mapFeatureData.getGeometry(index);
                if (vertices == null) {
                    continue;
                }

                try {
                    GeoPolyline geoPolyline = new GeoPolyline(vertices);
                    MapPolyline mapPolyline = new MapPolyline(geoPolyline, lineStyle);
                    mapView.getMapScene().addMapPolyline(mapPolyline);
                } catch (InstantiationErrorException ignored) {
                    // Skip geometry entries with not enough vertices to build a polyline.
                }
            }
        }
    }
}
