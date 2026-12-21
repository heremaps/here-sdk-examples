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

import heresdk
import SwiftUI

class MapTileGeometryExample: TapDelegate {

    private let mapView: MapView
    private var mapTileDataSourceFactory: MapOcmTileDataSourceFactory?
    private let dataLayers: [MapTileDataLayer] = [
        .buildingFootprints,
        .hdRoads,
        .hdRoadLaneMarkings,
        .roadSurfaceMarkingStoplines,
        .roadSurfaceMarkingCrosswalks
    ]

    private var mapPolylines = [MapPolyline]()
    private var tileVisualizers = [TileVisualizer]()
    private var didInitializeVisualizers = false

    init(_ mapView: MapView) {
        self.mapView = mapView

        setupMap()
    }

    private func setupMap() {
        configureCamera()
        mapView.mapScene.loadScene(mapScheme: .normalDay, completion: onLoadScene)
    }

    private func configureCamera() {
        let zoomLevel = MapMeasure(kind: .zoomLevel, value: 15)
        mapView.camera.lookAt(point: GeoCoordinates(latitude: 52.530932, longitude: 13.384915),
                              zoom: zoomLevel)
    }

    private func onLoadScene(mapError: MapError?) {
        if mapError == .operationCancelled {
            return
        }
        guard mapError == nil else {
            print("Error: Map scene not loaded, \(String(describing: mapError))")
            return
        }

        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            self.mapView.gestures.tapDelegate = self
            self.initializeVisualizersWhenMapReady()
        }
    }

    func onTap(origin: Point2D) {
        if !didInitializeVisualizers {
            initializeVisualizersWhenMapReady()
            return
        }

        guard let coordinates = mapView.viewToGeoCoordinates(viewCoordinates: origin) else {
            return
        }

        if tileVisualizers.contains(where: { $0.needsClear() }) {
            clearMap()
        }

        for tileVisualizer in tileVisualizers {
            tileVisualizer.loadAndShowTile(coordinates)
        }
    }

    func clearMap() {
        for mapPolyline in mapPolylines {
            mapView.mapScene.removeMapPolyline(mapPolyline)
        }
        mapPolylines.removeAll()

        for tileVisualizer in tileVisualizers {
            tileVisualizer.displayedKeyIds.removeAll()
            tileVisualizer.lastStorageLevel = 0
        }
    }

    func dispose() {
        mapView.gestures.tapDelegate = nil
        clearMap()
        mapTileDataSourceFactory = nil
    }

    private func initializeVisualizersWhenMapReady() {
        if didInitializeVisualizers {
            return
        }

        let isAttached = mapView.window != nil
        let hasValidSize = mapView.bounds.width > 0 && mapView.bounds.height > 0

        guard isAttached && hasValidSize else {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) { [weak self] in
                self?.initializeVisualizersWhenMapReady()
            }
            return
        }

        let visualizers = createVisualizers()
        guard !visualizers.isEmpty else {
            print("MapTileGeometryExample: No tile visualizers were initialized.")
            return
        }

        tileVisualizers = visualizers
        didInitializeVisualizers = true
        print("MapTileGeometryExample: map is ready, initialized \(tileVisualizers.count) tile visualizer(s).")
    }

    private func createVisualizers() -> [TileVisualizer] {
     
        guard let sdkEngine = SDKNativeEngine.sharedInstance else {
            print("MapTileGeometryExample: SDKNativeEngine is not initialized.")
            return []
        }

        // Keep the factory alive for as long as data sources are used.
        mapTileDataSourceFactory = MapOcmTileDataSourceFactory(sdkEngine: sdkEngine)
        guard let dataSourceFactory = mapTileDataSourceFactory else {
            print("MapTileGeometryExample: Failed to create MapOcmTileDataSourceFactory.")
            return []
        }

        var visualizers = [TileVisualizer]()
        var lineWidthInPixels: Double = 7

        for layer in dataLayers {
            guard let lineStyle = createLineStyle(lineWidthInPixels) else {
                print("MapTileGeometryExample: Failed to create line style for layer \(layer).")
                continue
            }

            let visualizer = TileVisualizer(
                mapView: mapView,
                layer: layer,
                createDataSource: {
                    dataSourceFactory.createMapTileDataSource(mapLayer: layer)
                },
                lineStyle: lineStyle,
                addPolyline: { [weak self] mapPolyline in
                    self?.mapView.mapScene.addMapPolyline(mapPolyline)
                    self?.mapPolylines.append(mapPolyline)
                },
                findClosestStorageLevel: findClosestStorageLevel
            )

            visualizers.append(visualizer)
            lineWidthInPixels -= 1
        }

        return visualizers
    }

    private func createLineStyle(_ lineWidthInPixels: Double) -> MapPolyline.SolidRepresentation? {
        do {
            return try MapPolyline.SolidRepresentation(
                lineWidth: MapMeasureDependentRenderSize(sizeUnit: .pixels, size: lineWidthInPixels),
                color: UIColor.red,
                capShape: .round
            )
        } catch {
            print("MapTileGeometryExample: Failed to create line style: \(error)")
            return nil
        }
    }

    private func findClosestStorageLevel(zoomLevel: Int32, storageLevels: [Int32]) -> Int32 {
        var closestLevel = zoomLevel
        var smallestDistance = Int32.max

        for storageLevel in storageLevels {
            let distance = abs(storageLevel - zoomLevel)
            if distance < smallestDistance {
                smallestDistance = distance
                closestLevel = storageLevel
            }
        }

        return closestLevel
    }
}

private class TileVisualizer {

    let mapView: MapView
    let layer: MapTileDataLayer
    let createDataSource: () -> MapTileDataSource
    let lineStyle: MapPolyline.SolidRepresentation
    let addPolyline: (MapPolyline) -> Void
    let findClosestStorageLevel: (_ zoomLevel: Int32, _ storageLevels: [Int32]) -> Int32

    var dataSource: MapTileDataSource?
    var displayedKeyIds = Set<String>()
    var lastStorageLevel: Int32 = 0

    init(
        mapView: MapView,
        layer: MapTileDataLayer,
        createDataSource: @escaping () -> MapTileDataSource,
        lineStyle: MapPolyline.SolidRepresentation,
        addPolyline: @escaping (MapPolyline) -> Void,
        findClosestStorageLevel: @escaping (_ zoomLevel: Int32, _ storageLevels: [Int32]) -> Int32
    ) {
        self.mapView = mapView
        self.layer = layer
        self.createDataSource = createDataSource
        self.lineStyle = lineStyle
        self.addPolyline = addPolyline
        self.findClosestStorageLevel = findClosestStorageLevel
    }

    func needsClear() -> Bool {
        guard let dataSource = dataSource else {
            return false
        }
        let zoomLevel = Int32(mapView.camera.state.zoomLevel)
        return calculateTargetLevel(zoomLevel: zoomLevel, dataSource: dataSource) != lastStorageLevel
    }

    func loadAndShowTile(_ coordinates: GeoCoordinates) {
        if dataSource == nil {
            print("MapTileGeometryExample: Creating data source for layer \(layer).")
            dataSource = createDataSource()
        }

        guard let dataSource = dataSource else {
            return
        }

        let zoomLevel = Int32(mapView.camera.state.zoomLevel)
        let targetLevel = calculateTargetLevel(zoomLevel: zoomLevel, dataSource: dataSource)
        let targetTileKey = TileKey.fromGeoCoordinates(coordinates, storageLevel: targetLevel, tilingScheme: dataSource.tilingScheme)

        if let keyId = displayedKeyIds.first,
           Int32(keyId.split(separator: "/").last ?? "0") != targetTileKey.level {
            displayedKeyIds.removeAll()
        }

        let targetKeyId = toTileKeyId(targetTileKey)
        if displayedKeyIds.contains(targetKeyId) {
            return
        }

        displayedKeyIds.insert(targetKeyId)
        lastStorageLevel = targetLevel

        dataSource.loadTile(tileKey: targetTileKey, completion: { [weak self] _, mapFeatureData in
            self?.drawGeometry(mapFeatureData)
        })
    }

    private func calculateTargetLevel(zoomLevel: Int32, dataSource: MapTileDataSource) -> Int32 {
        return findClosestStorageLevel(zoomLevel, dataSource.storageLevels)
    }

    private func drawGeometry(_ mapFeatureData: MapTileGeometryData?) {
        guard let mapFeatureData = mapFeatureData else {
            print("MapTileGeometryExample: \(layer): tile load returned nil.")
            return
        }

        let featureCount = Int(mapFeatureData.count)
        print("MapTileGeometryExample: \(layer): loaded \(featureCount) features.")

        for index in 0..<featureCount {
            guard let vertices = mapFeatureData.getGeometry(index: Int32(index)) else {
                continue
            }

            do {
                let geoPolyline = try GeoPolyline(vertices: vertices)
                let mapPolyline = try MapPolyline(geometry: geoPolyline, representation: lineStyle)
                addPolyline(mapPolyline)
            } catch {
                // Skip features that cannot be represented as a line.
                continue
            }
        }
    }

    private func toTileKeyId(_ tileKey: TileKey) -> String {
        return "\(tileKey.x)/\(tileKey.y)/\(tileKey.level)"
    }
}
