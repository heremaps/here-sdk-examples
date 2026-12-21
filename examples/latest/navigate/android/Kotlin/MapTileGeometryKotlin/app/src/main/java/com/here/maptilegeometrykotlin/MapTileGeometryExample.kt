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
package com.here.maptilegeometrykotlin

import android.content.Context
import android.util.Log
import com.here.sdk.core.Color
import com.here.sdk.core.GeoCoordinates
import com.here.sdk.core.GeoPolyline
import com.here.sdk.core.engine.SDKNativeEngine
import com.here.sdk.core.errors.InstantiationErrorException
import com.here.sdk.gestures.TapListener
import com.here.sdk.mapview.LineCap
import com.here.sdk.mapview.MapMeasure
import com.here.sdk.mapview.MapMeasureDependentRenderSize
import com.here.sdk.mapview.MapPolyline
import com.here.sdk.mapview.MapView
import com.here.sdk.mapview.RenderSize
import com.here.sdk.mapview.datasource.MapOcmTileDataSourceFactory
import com.here.sdk.mapview.datasource.MapTileDataLayer
import com.here.sdk.mapview.datasource.MapTileDataSource
import com.here.sdk.mapview.datasource.MapTileGeometryData
import com.here.sdk.mapview.datasource.TileKey
import kotlin.math.abs

/**
 * Demonstrates how to use the HERE SDK Geometry API to load and visualize raw vector tile
 * geometry on top of the map. When the user taps the map, this class resolves the tap location
 * to a [TileKey], loads geometry for each configured [MapTileDataLayer] (building footprints,
 * HD roads, lane markings, and road-surface markings), and renders the returned features as
 * [MapPolyline] objects. A separate [TileVisualizer] is created per layer so that different
 * geometry types can be compared side by side for the same tile.
 */
class MapTileGeometryExample(
    private val context: Context,
    private val mapView: MapView
) {

    // Beta behavior: Uses beta mapview datasource APIs and HD_* /
    // ROAD_SURFACE_MARKING_* tile layers.
    // The map data layers we want to load and visualize for the tapped tile.
    private val dataLayers = listOf(
        MapTileDataLayer.BUILDING_FOOTPRINTS,
        MapTileDataLayer.HD_ROADS,
        MapTileDataLayer.HD_ROAD_LANE_MARKINGS,
        MapTileDataLayer.ROAD_SURFACE_MARKING_STOPLINES,
        MapTileDataLayer.ROAD_SURFACE_MARKING_CROSSWALKS
    )

    private val mapTileDataSourceFactory: MapOcmTileDataSourceFactory
    private var activeVisualizers = mutableListOf<TileVisualizer>()

    init {
        val sdkNativeEngine = SDKNativeEngine.getSharedInstance()
            ?: throw IllegalStateException("HERE SDK must be initialized before using MapTileGeometryExample.")
        // Beta behavior: Geometry tile availability depends on SDK data access.
        mapTileDataSourceFactory = MapOcmTileDataSourceFactory(sdkNativeEngine)

        val mapMeasureZoom = MapMeasure(MapMeasure.Kind.ZOOM_LEVEL, 15.0)
        mapView.camera.lookAt(GeoCoordinates(52.530932, 13.384915), mapMeasureZoom)

        // Load and draw the tile geometry wherever the user taps on the map.
        mapView.gestures.tapListener = TapListener { touchPoint ->
            val geoCoordinates = mapView.viewToGeoCoordinates(touchPoint) ?: return@TapListener
            onTap(geoCoordinates)
        }

        activeVisualizers = createVisualizers()
    }

    fun clearMap() {
        mapView.mapScene.removeAllMapPolylines()
        activeVisualizers.forEach {
            it.displayedKeys.clear()
            it.lastStorageLevel = 0
        }
    }

    fun dispose() {
        mapView.gestures.tapListener = null
        clearMap()
    }

    private fun onTap(coordinates: GeoCoordinates) {
        // When the required storage level changes, clear the map before drawing again.
        val shouldClear = activeVisualizers.any { it.needsClear() }
        if (shouldClear) {
            clearMap()
        }

        for (visualizer in activeVisualizers) {
            visualizer.loadAndShowTile(coordinates)
        }
    }

    private fun createVisualizers(): MutableList<TileVisualizer> {
        var lineWidthInPixels = 7.0
        return dataLayers.map { layer ->
            val visualizer = TileVisualizer(
                layer = layer,
                dataSource = mapTileDataSourceFactory.createMapTileDataSource(layer),
                lineStyle = createLineStyle(lineWidthInPixels)
                    ?: throw IllegalStateException("Failed to create line style for ${layer.name}.")
            )
            lineWidthInPixels -= 1.0
            visualizer
        }.toMutableList()
    }

    private fun createLineStyle(lineWidthInPixels: Double): MapPolyline.SolidRepresentation? {
        return try {
            MapPolyline.SolidRepresentation(
                MapMeasureDependentRenderSize(RenderSize.Unit.PIXELS, lineWidthInPixels),
                Color(1.0f, 0.0f, 0.0f, 1.0f),
                LineCap.ROUND
            )
        } catch (e: MapPolyline.Representation.InstantiationException) {
            Log.e(TAG, "Failed to create line style: ${e.error.name}")
            null
        } catch (e: MapMeasureDependentRenderSize.InstantiationException) {
            Log.e(TAG, "Failed to create render size: ${e.error.name}")
            null
        }
    }

    /**
     * Loads and draws the geometry of a single [MapTileDataSource] for the tile that contains a
     * given location. Keeps track of which tiles are already displayed to avoid redrawing them.
     */
    private inner class TileVisualizer(
        val layer: MapTileDataLayer,
        val dataSource: MapTileDataSource,
        val lineStyle: MapPolyline.SolidRepresentation
    ) {

        val displayedKeys = mutableSetOf<TileKey>()
        var lastStorageLevel = 0

        // A data source can provide data at several storage levels. We pick the level that is
        // closest to the current zoom level of the camera.
        fun calculateTargetLevel(zoomLevel: Int): Int {
            return dataSource.storageLevels.minByOrNull { abs(it - zoomLevel) } ?: zoomLevel
        }

        fun needsClear(): Boolean {
            return calculateTargetLevel(mapView.camera.state.zoomLevel.toInt()) != lastStorageLevel
        }

        fun loadAndShowTile(coordinates: GeoCoordinates) {
            val zoomLevel = mapView.camera.state.zoomLevel.toInt()
            val targetLevel = calculateTargetLevel(zoomLevel)
            val targetTileKey = TileKey.fromGeoCoordinates(
                coordinates,
                targetLevel,
                dataSource.tilingScheme
            )

            // Reset the cache of drawn tiles when the storage level changed.
            if (displayedKeys.firstOrNull()?.level != targetLevel) {
                displayedKeys.clear()
            }

            // Skip tiles that are already displayed.
            if (displayedKeys.contains(targetTileKey)) {
                return
            }
            displayedKeys.add(targetTileKey)
            lastStorageLevel = targetLevel

            // Load the tile and render each geometry feature as a polyline.
            dataSource.loadTile(targetTileKey) { _, mapFeatureData ->
                drawGeometry(mapFeatureData)
            }
        }

        private fun drawGeometry(mapFeatureData: MapTileGeometryData?) {
            // Beta behavior: Callback can return null when data is unavailable.
            val featureData = mapFeatureData ?: run {
                Log.d(TAG, "$layer: tile load returned null (no data available).")
                return
            }
            Log.d(TAG, "$layer: loaded ${featureData.count} features.")
            // A tile can contain many map features. Each feature exposes its own geometry.
            for (index in 0 until featureData.count) {
                val vertices = featureData.getGeometry(index) ?: continue
                try {
                    val geoPolyline = GeoPolyline(vertices)
                    val mapPolyline = MapPolyline(geoPolyline, lineStyle)
                    mapView.mapScene.addMapPolyline(mapPolyline)
                } catch (e: InstantiationErrorException) {
                    // Thrown when the geometry has less than two vertices.
                    continue
                }
            }
        }
    }

    companion object {
        private val TAG = MapTileGeometryExample::class.java.simpleName
    }
}
