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

import 'dart:math';

import 'package:flutter/material.dart';
import 'package:here_sdk/core.dart';
import 'package:here_sdk/gestures.dart';
import 'package:here_sdk/mapview.dart';
import 'package:here_sdk/routing.dart' as HERE;
import 'package:navigation_app/RouteCalculator.dart';
import 'package:navigation_app/time_utils.dart';

import 'NavigationExample.dart';

// An app that allows to calculate a car route and start navigation using simulated or real locations.
class AppLogic {
  MapPolyline? _calculatedRouteMapPolyline;
  final HereMapController _hereMapController;
  late final NavigationExample _navigationExample;
  final RouteCalculator _routeCalculator;
  final ValueChanged<String> _updateMessageState;
  final Function _showDialogCallback;
  final List<MapMarker> _mapMarkerList = [];
  final List<MapPolyline> _mapPolylines = [];
  final _timeUtils = TimeUtils();
  MapMarker? _startMapMarker;
  MapMarker? _destinationMapMarker;

  HERE.Waypoint? _startWaypoint;
  HERE.Waypoint? _destinationWaypoint;
  bool _setLongPressDestination = false;

  AppLogic(HereMapController hereMapController, ValueChanged<String> updateMessageState, Function showDialogCallback)
    : _hereMapController = hereMapController,
      _updateMessageState = updateMessageState,
      _showDialogCallback = showDialogCallback,
      _routeCalculator = RouteCalculator() {
    _navigationExample = NavigationExample(hereMapController, updateMessageState, _routeCalculator);
    _setLongPressGestureHandler();
    _updateMessageState("Long press to set start/destination or use random ones.");

    // Enable traffic flow, low speed zones and 3D landmarks, by default.
    hereMapController.mapScene.enableFeatures({MapFeatures.trafficFlow: MapFeatureModes.trafficFlowWithFreeFlow});
    hereMapController.mapScene.enableFeatures({MapFeatures.lowSpeedZones: MapFeatureModes.lowSpeedZonesAll});
    hereMapController.mapScene.enableFeatures({MapFeatures.landmarks: MapFeatureModes.landmarksTextured});
  }

  _setLongPressGestureHandler() {
    _hereMapController.gestures.longPressListener = LongPressListener((gestureState, touchPoint) {
      GeoCoordinates? geoCoordinates = _hereMapController.viewToGeoCoordinates(touchPoint);
      if (geoCoordinates == null) {
        return;
      }

      if (gestureState == GestureState.begin) {
        if (_setLongPressDestination) {
          _destinationWaypoint = HERE.Waypoint(geoCoordinates);
          _destinationMapMarker = _addOrReplaceWaypointMarker(
            _destinationMapMarker,
            _destinationWaypoint!.coordinates,
            "assets/poi_destination.png",
          );
          _updateMessageState("New long press destination set.");
        } else {
          _startWaypoint = HERE.Waypoint(geoCoordinates);
          _startMapMarker = _addOrReplaceWaypointMarker(
            _startMapMarker,
            _startWaypoint!.coordinates,
            "assets/poi_start.png",
          );
          _updateMessageState("New long press starting point set.");
        }
        _setLongPressDestination = !_setLongPressDestination;
      }
    });
  }

  // Calculate a route and start navigation using a location simulator.
  // Start is map center and destination location is set random within viewport,
  // unless a destination is set via long press.
  // Shows navigation simulation along a route.
  void startNavigationSimulation() {
    // Once route is calculated navigation is started.
    bool isSimulated = true;
    _calculateRoute(isSimulated);
  }

  // Calculate a route and start navigation using locations from device.
  // Start is current location and destination is set random within viewport,
  // unless a destination is set via long press.
  // Shows navigation with real location data.
  void startNavigation() {
    // Once route is calculated navigation is started.
    bool isSimulated = false;
    _calculateRoute(isSimulated);
  }

  void setTracking(bool isTracking) {
    _navigationExample.followCurrentCarPosition(isTracking);
  }

  void stopNavigation() {
    _clearMap();
  }

  void detach() {
    _navigationExample.detach();
  }

  void toggleEHVisualization(bool enabled) {
    _navigationExample.toggleEHVisualization(enabled);
  }

  Future<void> _calculateRoute(bool isSimulated) async {
    _clearMap();
    var currentLocation = _navigationExample.getLastKnownLocation();
    if (currentLocation == null) {
      _updateMessageState("Error: No current location found.");
      return;
    }

    if (!_determineRouteWaypoints(isSimulated)) {
      return;
    }

    _routeCalculator.calculateRoute(_startWaypoint!, _destinationWaypoint!, (result) {
      for (final notice in result.notices) {
        print("Routing notice: ${notice.code}, severity: ${notice.severity}");
      }
      final error = result.error;
      if (error != null) {
        final responseError = error.responseError;
        if (responseError != null) {
          print(
            "Routing response error: ${responseError.code}, action: ${responseError.action}, "
            "correlation ID: ${responseError.correlationId}",
          );
        }
        _updateMessageState("Error while calculating a route: ${error.routingError}");
        return;
      }
      if (result.routes.isEmpty) {
        _updateMessageState("Error while calculating a route: No routes returned.");
        return;
      }

      final calculatedRoute = result.routes.first;
      _showRouteOnMap(calculatedRoute);
      _showRouteDetails(calculatedRoute, isSimulated);
    });
  }

  void _showRouteDetails(HERE.Route route, bool isSimulated) {
    var estimatedTravelTimeInSeconds = route.duration.inSeconds;
    int lengthInMeters = route.lengthInMeters;

    String routeDetails =
        "Travel Time: " +
        _timeUtils.formatTime(estimatedTravelTimeInSeconds) +
        ", Length: " +
        _timeUtils.formatLength(lengthInMeters);

    _showDialogCallback("Route Details", routeDetails);
    _startNavigationOnRoute(isSimulated, route);
  }

  void _startNavigationOnRoute(bool isSimulated, HERE.Route route) {
    if (isSimulated) {
      // Starts simulated navigation from current location to a random destination.
      _updateMessageState("Starting simulated navigation.");
      _navigationExample.startNavigationSimulation(route);
    } else {
      // Starts real navigation from current location to a random destination.
      _updateMessageState("Starting navigation.");
      _navigationExample.startNavigation(route);
    }
  }

  void _showRouteOnMap(HERE.Route route) {
    // Remove previous route, if any.
    if (_calculatedRouteMapPolyline != null) {
      _hereMapController.mapScene.removeMapPolyline(_calculatedRouteMapPolyline!);
    }

    // Show route as polyline.
    GeoPolyline routeGeoPolyline = route.geometry;
    double widthInPixels = 20;
    Color polylineColor = const Color.fromARGB(160, 0, 144, 138);
    MapPolyline routeMapPolyline;
    try {
      routeMapPolyline = MapPolyline.withRepresentation(
        routeGeoPolyline,
        MapPolylineSolidRepresentation(
          MapMeasureDependentRenderSize.withSingleSize(RenderSizeUnit.pixels, widthInPixels),
          polylineColor,
          LineCap.round,
        ),
      );
      _calculatedRouteMapPolyline = routeMapPolyline;
      _hereMapController.mapScene.addMapPolyline(_calculatedRouteMapPolyline!);
    } on MapPolylineRepresentationInstantiationException catch (e) {
      print("MapPolylineRepresentation Exception:" + e.error.name);
      return;
    } on MapMeasureDependentRenderSizeInstantiationException catch (e) {
      print("MapMeasureDependentRenderSize Exception:" + e.error.name);
      return;
    }
  }

  bool _determineRouteWaypoints(bool isSimulated) {
    // When using real GPS locations, we always start from the current location of user.
    if (!isSimulated) {
      Location? location = _navigationExample.getLastKnownLocation();
      if (location == null) {
        _showDialogCallback("Error", "No GPS location found.");
        return false;
      }

      _startWaypoint = HERE.Waypoint(location!.coordinates);
      // If a driver is moving, the bearing value can help to improve the route calculation.
      _startWaypoint!.headingInDegrees = location!.bearingInDegrees;
      _hereMapController.camera.lookAtPoint(location!.coordinates);
    }

    if (_startWaypoint == null) {
      _startWaypoint = HERE.Waypoint(_createRandomGeoCoordinatesAroundMapCenter());
    }

    if (_destinationWaypoint == null) {
      _destinationWaypoint = HERE.Waypoint(_createRandomGeoCoordinatesAroundMapCenter());
    }

    return true;
  }

  void _clearMap() {
    _clearWaypointMapMarker();
    _clearRoute();

    _navigationExample.stopNavigation();
  }

  void _clearWaypointMapMarker() {
    for (MapMarker mapMarker in _mapMarkerList) {
      _hereMapController.mapScene.removeMapMarker(mapMarker);
    }
    _mapMarkerList.clear();
    _startMapMarker = null;
    _destinationMapMarker = null;
  }

  void _clearRoute() {
    for (MapPolyline mapPolyline in _mapPolylines) {
      _hereMapController.mapScene.removeMapPolyline(mapPolyline);
    }
    _mapPolylines.clear();

    if (_calculatedRouteMapPolyline != null) {
      _hereMapController.mapScene.removeMapPolyline(_calculatedRouteMapPolyline!);
    }
  }

  MapMarker _addOrReplaceWaypointMarker(
    MapMarker? markerToReplace,
    GeoCoordinates geoCoordinates,
    String imageName,
  ) {
    if (markerToReplace != null) {
      _hereMapController.mapScene.removeMapMarker(markerToReplace);
      _mapMarkerList.remove(markerToReplace);
    }

    // For this app, we only add images of size 60x60 pixels.
    int imageWidth = 60;
    int imageHeight = 60;
    // Note that you can reuse the same mapImage instance for other MapMarker instances
    // to save resources.
    MapImage mapImage = MapImage.withFilePathAndWidthAndHeight(imageName, imageWidth, imageHeight);
    MapMarker mapMarker = MapMarker(geoCoordinates, mapImage);
    _hereMapController.mapScene.addMapMarker(mapMarker);
    _mapMarkerList.add(mapMarker);
    return mapMarker;
  }

  GeoCoordinates _createRandomGeoCoordinatesAroundMapCenter() {
    GeoCoordinates centerGeoCoordinates = _hereMapController.camera.state.targetCoordinates;
    double lat = centerGeoCoordinates.latitude;
    double lon = centerGeoCoordinates.longitude;
    return GeoCoordinates(_getRandom(lat - 0.02, lat + 0.02), _getRandom(lon - 0.02, lon + 0.02));
  }

  double _getRandom(double min, double max) {
    return min + Random().nextDouble() * (max - min);
  }
}
