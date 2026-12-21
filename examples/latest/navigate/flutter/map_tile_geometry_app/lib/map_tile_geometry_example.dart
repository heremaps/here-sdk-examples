/*
 * Copyright (C) 2026 HERE Europe B.V.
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

import 'dart:ui';

import 'package:here_sdk/core.dart';
import 'package:here_sdk/core.engine.dart';
import 'package:here_sdk/core.errors.dart';
import 'package:here_sdk/gestures.dart';
import 'package:here_sdk/mapview.dart';
import 'package:here_sdk/mapview.datasource.dart';

class MapTileGeometryExample {
  static const String _logTag = 'MapTileGeometryExample';

  final HereMapController _hereMapController;
  final MapOcmTileDataSourceFactory _mapTileDataSourceFactory;
  final List<MapTileDataLayer> _dataLayers = [
    MapTileDataLayer.buildingFootprints,
    MapTileDataLayer.hdRoads,
    MapTileDataLayer.hdRoadLaneMarkings,
    MapTileDataLayer.roadSurfaceMarkingStoplines,
    MapTileDataLayer.roadSurfaceMarkingCrosswalks,
  ];

  final List<MapPolyline> _mapPolylines = [];
  final List<_TileVisualizer> _activeVisualizers = [];

  MapTileGeometryExample(this._hereMapController)
    : _mapTileDataSourceFactory = MapOcmTileDataSourceFactory(
        SDKNativeEngine.sharedInstance!,
      ) {
    MapMeasure mapMeasureZoom = MapMeasure(MapMeasureKind.zoomLevel, 15.0);
    _hereMapController.camera.lookAtPointWithMeasure(
      GeoCoordinates(52.530932, 13.384915),
      mapMeasureZoom,
    );

    _hereMapController.gestures.tapListener = TapListener((Point2D touchPoint) {
      GeoCoordinates? coordinates = _hereMapController.viewToGeoCoordinates(
        touchPoint,
      );
      if (coordinates != null) {
        _onTap(coordinates);
      }
    });

    _activeVisualizers.addAll(_createVisualizers());
  }

  void clearMap() {
    for (final mapPolyline in _mapPolylines) {
      _hereMapController.mapScene.removeMapPolyline(mapPolyline);
    }
    _mapPolylines.clear();

    for (final tileVisualizer in _activeVisualizers) {
      tileVisualizer.displayedKeyIds.clear();
      tileVisualizer.lastStorageLevel = 0;
    }
  }

  void dispose() {
    _hereMapController.gestures.tapListener = null;
    clearMap();
  }

  void _onTap(GeoCoordinates coordinates) {
    bool shouldClear = _activeVisualizers.any(
      (visualizer) => visualizer.needsClear(),
    );
    if (shouldClear) {
      clearMap();
    }

    for (final visualizer in _activeVisualizers) {
      visualizer.loadAndShowTile(coordinates);
    }
  }

  List<_TileVisualizer> _createVisualizers() {
    double lineWidthInPixels = 7.0;
    final visualizers = <_TileVisualizer>[];

    for (MapTileDataLayer layer in _dataLayers) {
      final lineStyle = _createLineStyle(lineWidthInPixels);
      if (lineStyle == null) {
        print('$_logTag: Failed to create line style for layer ${layer.name}.');
        continue;
      }

      visualizers.add(
        _TileVisualizer(
          hereMapController: _hereMapController,
          layer: layer,
          dataSource: _mapTileDataSourceFactory.createMapTileDataSource(layer),
          lineStyle: lineStyle,
          mapPolylines: _mapPolylines,
          findClosestStorageLevel: _findClosestStorageLevel,
        ),
      );
      lineWidthInPixels -= 1.0;
    }

    return visualizers;
  }

  MapPolylineSolidRepresentation? _createLineStyle(double lineWidthInPixels) {
    try {
      return MapPolylineSolidRepresentation(
        MapMeasureDependentRenderSize.withSingleSize(
          RenderSizeUnit.pixels,
          lineWidthInPixels,
        ),
        const Color.fromARGB(255, 255, 0, 0),
        LineCap.round,
      );
    } on MapPolylineRepresentationInstantiationException catch (e) {
      print('$_logTag: Failed to create line style: ${e.error.name}');
      return null;
    } on MapMeasureDependentRenderSizeInstantiationException catch (e) {
      print('$_logTag: Failed to create render size: ${e.error.name}');
      return null;
    }
  }

  int _findClosestStorageLevel(int zoomLevel, List<int> storageLevels) {
    int closestLevel = zoomLevel;
    int smallestDistance = 1 << 30;

    for (final storageLevel in storageLevels) {
      int distance = (storageLevel - zoomLevel).abs();
      if (distance < smallestDistance) {
        smallestDistance = distance;
        closestLevel = storageLevel;
      }
    }

    return closestLevel;
  }
}

class _TileVisualizer {
  final HereMapController hereMapController;
  final MapTileDataLayer layer;
  final MapTileDataSource dataSource;
  final MapPolylineSolidRepresentation lineStyle;
  final List<MapPolyline> mapPolylines;
  final int Function(int zoomLevel, List<int> storageLevels)
  findClosestStorageLevel;

  final Set<String> displayedKeyIds = <String>{};
  int lastStorageLevel = 0;

  _TileVisualizer({
    required this.hereMapController,
    required this.layer,
    required this.dataSource,
    required this.lineStyle,
    required this.mapPolylines,
    required this.findClosestStorageLevel,
  });

  int _calculateTargetLevel(int zoomLevel) {
    return findClosestStorageLevel(zoomLevel, dataSource.storageLevels);
  }

  bool needsClear() {
    int zoomLevel = hereMapController.camera.state.zoomLevel.toInt();
    return _calculateTargetLevel(zoomLevel) != lastStorageLevel;
  }

  void loadAndShowTile(GeoCoordinates coordinates) {
    int zoomLevel = hereMapController.camera.state.zoomLevel.toInt();
    int targetLevel = _calculateTargetLevel(zoomLevel);
    TileKey targetTileKey = TileKey.fromGeoCoordinates(
      coordinates,
      targetLevel,
      dataSource.tilingScheme,
    );

    if (displayedKeyIds.isNotEmpty &&
        displayedKeyIds.first.split('/').last !=
            targetTileKey.level.toString()) {
      displayedKeyIds.clear();
    }

    final targetKeyId = _toTileKeyId(targetTileKey);
    if (displayedKeyIds.contains(targetKeyId)) {
      return;
    }

    displayedKeyIds.add(targetKeyId);
    lastStorageLevel = targetLevel;

    dataSource.loadTile(targetTileKey, (
      TileKey tileKey,
      MapTileGeometryData? mapFeatureData,
    ) {
      _drawGeometry(mapFeatureData);
    });
  }

  void _drawGeometry(MapTileGeometryData? mapFeatureData) {
    if (mapFeatureData == null) {
      print(
        'MapTileGeometryExample: ${layer.name}: tile load returned null (no data or not entitled).',
      );
      return;
    }

    print(
      'MapTileGeometryExample: ${layer.name}: loaded ${mapFeatureData.count} features.',
    );

    for (int index = 0; index < mapFeatureData.count; index++) {
      List<GeoCoordinates>? vertices = mapFeatureData.getGeometry(index);
      if (vertices == null) {
        continue;
      }

      try {
        GeoPolyline geoPolyline = GeoPolyline(vertices);
        MapPolyline mapPolyline = MapPolyline.withRepresentation(geoPolyline, lineStyle);
        hereMapController.mapScene.addMapPolyline(mapPolyline);
        mapPolylines.add(mapPolyline);
      } on InstantiationException {
        // Skip entries with not enough vertices to create a line.
      }
    }
  }

  String _toTileKeyId(TileKey tileKey) {
    return '${tileKey.x}/${tileKey.y}/${tileKey.level}';
  }
}
