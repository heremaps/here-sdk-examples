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
import 'package:here_sdk/animation.dart' as here;
import 'package:here_sdk/core.dart';
import 'package:here_sdk/core.errors.dart';
import 'package:here_sdk/core.threading.dart';
import 'package:here_sdk/mapview.dart';
import 'package:here_sdk/routing.dart';
import 'package:here_sdk/routing.dart' as here;
import 'package:here_sdk/transport.dart';
import 'package:intl/intl.dart';
import 'package:routing_app/time_utils.dart';

// A callback to notify the hosting widget.
typedef ShowDialogFunction = void Function(String title, String message);

class RoutingExample {
  final HereMapController _hereMapController;
  List<MapMarker> _mapMarkers = [];
  final List<MapPolyline> _mapPolylines = [];
  late RoutingEngine _routingEngine;
  bool _trafficOptimization = true;
  final ShowDialogFunction _showDialog;
  List<Waypoint> waypoints = [];
  final _timeUtils = TimeUtils();
  here.Route? _currentRoute;
  final offroadDistanceThresholdMeters = 500.0;
  TaskHandle? _currentRouteCalculationTask;
  GeoCoordinates? _startGeoCoordinates;
  GeoCoordinates? _destinationGeoCoordinates;

  RoutingExample(ShowDialogFunction showDialogCallback, HereMapController hereMapController)
    : _showDialog = showDialogCallback,
      _hereMapController = hereMapController {
    double distanceToEarthInMeters = 10000;
    MapMeasure mapMeasureZoom = MapMeasure(MapMeasureKind.distanceInMeters, distanceToEarthInMeters);
    _hereMapController.camera.lookAtPointWithMeasure(GeoCoordinates(52.520798, 13.409408), mapMeasureZoom);

    try {
      _routingEngine = RoutingEngine();
    } on InstantiationException {
      throw ("Initialization of RoutingEngine failed.");
    }
  }

  Future<void> addRoute() async {
    if (isRouteCalculationRunning()) {
      print("Previous route calculation still in progress.");
      return;
    }

    // Optionally, clear any previous route.
    clearMap();

    _startGeoCoordinates = _createRandomGeoCoordinatesAroundMapCenter();
    _destinationGeoCoordinates = _createRandomGeoCoordinatesAroundMapCenter();
    var startWaypoint = Waypoint.withDefaults(_startGeoCoordinates!);
    var destinationWaypoint = Waypoint.withDefaults(_destinationGeoCoordinates!);

    waypoints = [startWaypoint, destinationWaypoint];

    _calculateRoute(waypoints);
  }

  bool isRouteCalculationRunning() {
    return _currentRouteCalculationTask != null && !_currentRouteCalculationTask!.isFinished;
  }

  void onUpdateTrafficOnRouteButtonClick() {
    if (_currentRoute != null) {
      updateTrafficOnRoute(_currentRoute!);
    } else {
      _showDialog("Error", "Add a route first to get traffic information on route.");
    }
  }

  void updateTrafficOnRoute(here.Route route) {
    if (!_trafficOptimization) {
      _showDialog("Traffic", "Disabled traffic optimization.");
      return;
    }

    // Since traffic is being calculated for the entire route,
    // lastTraveledSectionIndex and traveledDistanceOnLastSectionInMeters are set to 0.
    int lastTraveledSectionIndex = 0;
    int traveledDistanceOnLastSectionInMeters = 0;

    _routingEngine.calculateTrafficOnRoute(route, lastTraveledSectionIndex, traveledDistanceOnLastSectionInMeters, (
      RoutingError? routingError,
      TrafficOnRoute? trafficOnRoute,
    ) {
      if (routingError != null) {
        print("CalculateTrafficOnRoute error: ${routingError.name}");
      } else {
        showUpdatedETA(trafficOnRoute!);
      }
    });
  }

  void showUpdatedETA(TrafficOnRoute trafficOnRoute) {
    for (var section in trafficOnRoute.trafficSections) {
      List<TrafficOnSpan> spans = section.trafficSpans;

      int updatedETAInSeconds = spans.fold(0, (sum, span) => sum + span.duration.inSeconds);
      int updatedTrafficDelayInSeconds = spans.fold(0, (sum, span) => sum + span.trafficDelay.inSeconds);

      String updatedETAString =
          "Updated travel duration ${_timeUtils.formatTime(updatedETAInSeconds)}\n"
          "Updated traffic delay ${_timeUtils.formatTime(updatedTrafficDelayInSeconds)}";

      _showDialog("Updated traffic", updatedETAString);
    }
  }

  void toggleTrafficOptimization() {
    _trafficOptimization = !_trafficOptimization;
    if (waypoints.isNotEmpty) {
      _calculateRoute(waypoints);
    }
  }

  void _calculateRoute(List<Waypoint> waypoints) {
    RoutingOptions routingOptions = RoutingOptions();
    routingOptions.routeOptions.enableTolls = true;
    // This is needed when e.g. requesting TrafficOnRoute data.
    routingOptions.routeOptions.enableRouteHandle = true;

    // Enable usage of HOV and HOT lanes.
    // Note: These lanes will only be used if they are available in the selected country.
    routingOptions.allowOptions.allowHov = true;
    routingOptions.allowOptions.allowHot = true;

    // Set vehicle-specific options via VehicleSpecification.
    // By default, the transport mode is already set to CAR.
    VehicleSpecification vehicleSpecification = VehicleSpecification();

    // In some cities (e.g., Bogotá, Mexico City, Jakarta), the last digit of the
    // license plate is used intentionally to control traffic in low-emission zones.
    // When you calculate a route, the HERE SDK may avoid roads or areas where entry
    // would be restricted based on your individual license plate's last character,
    // for example, on certain week days.
    // Make sure to update this value to the actual last character of your license
    // attached to your vehicle!
    vehicleSpecification.lastCharacterOfLicensePlate = "7";

    // When occupancy is greater than 1, it enables the vehicle to use HOV/HOT lanes.
    vehicleSpecification.occupancy = 4;

    routingOptions.transportSpecification.vehicleSpecification = vehicleSpecification;

    // Disabled - Traffic optimization is completely disabled, including long-term road closures. It helps in producing stable routes.
    // Time dependent - Traffic optimization is enabled, the shape of the route will be adjusted according to the traffic situation which depends on departure time and arrival time.
    routingOptions.routeOptions.trafficOptimizationMode = _trafficOptimization
        ? TrafficOptimizationMode.timeDependent
        : TrafficOptimizationMode.disabled;

    _currentRouteCalculationTask = _routingEngine.calculateRouteWithRoutingOptionsResult(waypoints, routingOptions, (
      result,
    ) {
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
        _showDialog('Error', 'Error while calculating a route: ${error.routingError}');
        return;
      }
      if (result.routes.isEmpty) {
        _showDialog('Error', 'Error while calculating a route: No routes returned.');
        return;
      }

      final route = result.routes.first;
      _currentRoute = route;
      _showRouteDetails(route);
      _showRouteOnMap(route);
      _logRouteRailwayCrossingDetails(route);
      _logRouteSectionDetails(route);
      _logRouteViolations(route);
      _logTollDetails(route);
      _animateToRoute(route);
      _showWaypointsOnMap(waypoints);
    });
  }

  // A route may contain several warnings, for example, when a certain route option could not be fulfilled.
  // An implementation may decide to reject a route if one or more violations are detected.
  void _logRouteViolations(here.Route route) {
    for (var section in route.sections) {
      for (var span in section.spans) {
        List<GeoCoordinates> spanGeometryVertices = span.geometry.vertices;
        // This route violation spreads across the whole span geometry.
        GeoCoordinates violationStartPoint = spanGeometryVertices[0];
        GeoCoordinates violationEndPoint = spanGeometryVertices[spanGeometryVertices.length - 1];
        for (var index in span.noticeIndexes) {
          SectionNotice spanSectionNotice = section.sectionNotices[index];
          // The violation code such as "violatedVehicleRestriction".
          var violationCode = spanSectionNotice.code.toString();
          print(
            "The violation $violationCode starts at "
            "${_toString(violationStartPoint)} and ends at ${_toString(violationEndPoint)} .",
          );
        }
      }
    }
  }

  String _toString(GeoCoordinates geoCoordinates) {
    return "${geoCoordinates.latitude},  ${geoCoordinates.longitude}";
  }

  void _logTollDetails(here.Route route) {
    for (Section section in route.sections) {
      // The spans that make up the polyline along which tolls are required or
      // where toll booths are located.
      List<Span> spans = section.spans;
      List<Toll> tolls = section.tolls;
      if (tolls.isNotEmpty) {
        print("Attention: This route may require tolls to be paid.");
      }
      for (Toll toll in tolls) {
        print("Toll information valid for this list of spans:");
        print("Toll systems: ${toll.tollSystems.join(', ')}");
        print("Toll country code (ISO-3166-1 alpha-3): ${toll.countryCode}");
        print("Toll fare information: ");
        for (TollFare tollFare in toll.fares) {
          // A list of possible toll fares which may depend on time of day, payment method and
          // vehicle characteristics. For further details please consult the local
          // authorities.
          print("Toll price: ${tollFare.price} ${tollFare.currency}");
          for (PaymentMethod paymentMethod in tollFare.paymentMethods) {
            print("Accepted payment methods for this price: $paymentMethod");
          }
        }
      }
    }
  }

  void clearMap() {
    _clearWaypointMapMarker();
    _clearRoute();
  }

  void _clearWaypointMapMarker() {
    for (MapMarker mapMarker in _mapMarkers) {
      _hereMapController.mapScene.removeMapMarker(mapMarker);
    }
    _mapMarkers.clear();
  }

  void _clearRoute() {
    _currentRoute = null;
    for (var mapPolyline in _mapPolylines) {
      _hereMapController.mapScene.removeMapPolyline(mapPolyline);
    }
    _mapPolylines.clear();
  }

  void _logRouteSectionDetails(here.Route route) {
    DateFormat dateFormat = DateFormat().add_Hm();

    for (int i = 0; i < route.sections.length; i++) {
      Section section = route.sections.elementAt(i);

      print("Route Section : ${i + 1}");
      print("Route Section Departure Time: ${dateFormat.format(section.departureLocationTime!.localTime)}");
      print("Route Section Arrival Time: ${dateFormat.format(section.arrivalLocationTime!.localTime)}");
      print("Route Section length: ${section.lengthInMeters} m");
      print("Route Section duration: ${section.duration.inSeconds} s");
    }
  }

  void _logRouteRailwayCrossingDetails(here.Route route) {
    for (var routeRailwayCrossing in route.railwayCrossings) {
      // Coordinates of the route offset.
      var routeOffsetCoordinates = routeRailwayCrossing.coordinates;
      // Index of the corresponding route section. The start of the section indicates the start of the offset.
      var routeOffsetSectionIndex = routeRailwayCrossing.routeOffset.sectionIndex;
      // Offset from the start of the specified section to the specified location along the route.
      var routeOffsetInMeters = routeRailwayCrossing.routeOffset.offsetInMeters;

      print(
        'A railway crossing of type ${routeRailwayCrossing.type.name} '
        'is situated $routeOffsetInMeters '
        'meters away from start of section: $routeOffsetSectionIndex',
      );
    }
  }

  Future<void> addWaypoints() async {
    // Optionally, clear any previous route.
    clearMap();

    if (_startGeoCoordinates == null || _destinationGeoCoordinates == null) {
      _showDialog("Error", "Please add a route first.");
      return;
    }

    var waypoint1GeoCoordinates = _createRandomGeoCoordinatesAroundMapCenter();
    var waypoint2GeoCoordinates = _createRandomGeoCoordinatesAroundMapCenter();

    var waypoint1 = Waypoint.withDefaults(waypoint1GeoCoordinates);
    var waypoint2 = Waypoint.withDefaults(waypoint2GeoCoordinates);
    waypoints = [
      Waypoint.withDefaults(_startGeoCoordinates!),
      waypoint1,
      waypoint2,
      Waypoint.withDefaults(_destinationGeoCoordinates!),
    ];

    _calculateRoute(waypoints);
  }

  // A waypoint is considered off-road if its original coordinates (as specified by the user)
  // are more than offroadDistanceThresholdMeters away from the location map-matched to the road network during route calculation.
  // This function ensures that only waypoints explicitly added by the user are evaluated.
  // Automatically generated waypoints are skipped.
  // Returns true if at least one user-defined waypoint is off-road, false otherwise.
  bool _checkIfWaypointsAreOffRoad(here.Route route) {
    List<Section> sections = route.sections;

    for (final section in sections) {
      // Check departure waypoint.
      RoutePlace departure = section.departurePlace;
      if (_isWaypointOffRoad(departure)) {
        return true;
      }

      // Check arrival waypoint.
      RoutePlace arrival = section.arrivalPlace;
      if (_isWaypointOffRoad(arrival)) {
        return true;
      }
    }

    return false; // All user-defined waypoints are close to the road network
  }

  // Helper method to check if a waypoint is off-road.
  // Compares the original (user-specified) coordinates with the map-matched coordinates.
  // If originalCoordinates is null (e.g., the waypoint was added automatically during routing), it is skipped.
  // Returns true if the waypoint is off-road (more than offroadDistanceThresholdMeters meters away), false otherwise.
  bool _isWaypointOffRoad(RoutePlace place) {
    final originalCoordinates = place.originalCoordinates;
    final matchedCoordinates = place.mapMatchedCoordinates;

    if (originalCoordinates == null) {
      // Skip waypoints that were not explicitly defined by the user.
      return false;
    }

    final distance = originalCoordinates.distanceTo(matchedCoordinates);

    return distance > offroadDistanceThresholdMeters;
  }

  void _showRouteDetails(here.Route route) {
    // estimatedTravelTimeInSeconds includes traffic delay.
    int estimatedTravelTimeInSeconds = route.duration.inSeconds;
    int estimatedTrafficDelayInSeconds = route.trafficDelay.inSeconds;
    int lengthInMeters = route.lengthInMeters;

    // Timezones can vary depending on the device's geographic location.
    // For instance, when calculating a route, the device's current timezone may differ from that of the destination.
    // Consider a scenario where a user calculates a route from Berlin to London — each city operates in a different timezone.
    // To address this, you can display the Estimated Time of Arrival (ETA) in multiple timezones:
    // the device's current timezone (Berlin), the destination's timezone (London),
    // and UTC (Coordinated Universal Time), which serves as a global reference.
    String routeDetails =
        'Travel Time: ${_timeUtils.formatTime(estimatedTravelTimeInSeconds)}, '
        'Traffic Delay: ${_timeUtils.formatTime(estimatedTrafficDelayInSeconds)}, '
        'Length: ${_timeUtils.formatLength(lengthInMeters)}'
        '\nETA in device timezone: ${_timeUtils.getETAinDeviceTimeZone(route)}'
        '\nETA in destination timezone: ${_timeUtils.getETAinDestinationTimeZone(route)}'
        '\nETA in UTC: ${_timeUtils.getEstimatedTimeOfArrivalInUTC(route)}';

    // Add off-road warning if applicable.
    if (_checkIfWaypointsAreOffRoad(route)) {
      routeDetails +=
          '\n\nNote: At least one waypoint is off-road by more than '
          '${offroadDistanceThresholdMeters} meters.';
    }

    _showDialog('Route Details', routeDetails);
  }

  _showRouteOnMap(here.Route route) {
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
      _hereMapController.mapScene.addMapPolyline(routeMapPolyline);
      _mapPolylines.add(routeMapPolyline);
    } on MapPolylineRepresentationInstantiationException catch (e) {
      print("MapPolylineRepresentation Exception: ${e.error.name}");
      return;
    } on MapMeasureDependentRenderSizeInstantiationException catch (e) {
      print("MapMeasureDependentRenderSize Exception: ${e.error.name}");
      return;
    }

    // Optionally, render traffic on route.
    _showTrafficOnRoute(route);
  }

  // This renders the traffic jam factor on top of the route as multiple MapPolylines per span.
  _showTrafficOnRoute(here.Route route) {
    if (route.lengthInMeters / 1000 > 5000) {
      print("Skip showing traffic-on-route for longer routes.");
      return;
    }

    for (var section in route.sections) {
      for (var span in section.spans) {
        DynamicSpeedInfo? dynamicSpeed = span.dynamicSpeedInfo;
        Color? lineColor = _getTrafficColor(dynamicSpeed?.calculateJamFactor());
        if (lineColor == null) {
          // We skip rendering low traffic.
          continue;
        }
        double widthInPixels = 10;
        MapPolyline trafficSpanMapPolyline;
        try {
          trafficSpanMapPolyline = MapPolyline.withRepresentation(
            span.geometry,
            MapPolylineSolidRepresentation(
              MapMeasureDependentRenderSize.withSingleSize(RenderSizeUnit.pixels, widthInPixels),
              lineColor,
              LineCap.round,
            ),
          );
          _hereMapController.mapScene.addMapPolyline(trafficSpanMapPolyline);
          _mapPolylines.add(trafficSpanMapPolyline);
        } on MapPolylineRepresentationInstantiationException catch (e) {
          print("MapPolylineRepresentation Exception: ${e.error.name}");
          return;
        } on MapMeasureDependentRenderSizeInstantiationException catch (e) {
          print("MapMeasureDependentRenderSize Exception: ${e.error.name}");
          return;
        }
      }
    }
  }

  // Define a traffic color scheme based on the route's jam factor.
  // 0 <= jamFactor < 4: No or light traffic.
  // 4 <= jamFactor < 8: Moderate or slow traffic.
  // 8 <= jamFactor < 10: Severe traffic.
  // jamFactor = 10: No traffic, ie. the road is blocked.
  // Returns null in case of no or light traffic.
  Color? _getTrafficColor(double? jamFactor) {
    if (jamFactor == null || jamFactor < 4) {
      return null;
    } else if (jamFactor >= 4 && jamFactor < 8) {
      return const Color.fromARGB(160, 255, 255, 0); // Yellow
    } else if (jamFactor >= 8 && jamFactor < 10) {
      return const Color.fromARGB(160, 255, 0, 0); // Red
    }
    return const Color.fromARGB(160, 0, 0, 0); // Black
  }

  GeoCoordinates _createRandomGeoCoordinatesAroundMapCenter() {
    GeoCoordinates? centerGeoCoordinates = _hereMapController.viewToGeoCoordinates(
      Point2D(_hereMapController.viewportSize.width / 2, _hereMapController.viewportSize.height / 2),
    );

    if (centerGeoCoordinates == null) {
      // View points cannot be converted to geographic coordinates on the horizon. 
      // Should never happen for center coordinates as the horizon is
      // farther away than _hereMapController.viewportSize.height / 2.
      throw Exception("CenterGeoCoordinates are null");
    }

    double lat = centerGeoCoordinates.latitude;
    double lon = centerGeoCoordinates.longitude;

    return GeoCoordinates(
      _getRandom(lat - 0.02, lat + 0.02),
      _getRandom(lon - 0.02, lon + 0.02),
    );
  }

  double _getRandom(double min, double max) {
    return min + Random().nextDouble() * (max - min);
  }

  void _animateToRoute(here.Route route) {
    // The animation results in an untilted and unrotated map.
    double bearing = 0;
    double tilt = 0;
    // We want to show the route fitting in the map view with an additional padding of 50 pixels.
    Point2D origin = Point2D(50, 50);
    Size2D sizeInPixels = Size2D(
      _hereMapController.viewportSize.width - 100,
      _hereMapController.viewportSize.height - 100,
    );
    Rectangle2D mapViewport = Rectangle2D(origin, sizeInPixels);

    // Animate to the route within a duration of 3 seconds.
    MapCameraUpdate update = MapCameraUpdateFactory.lookAtAreaWithGeoOrientationAndViewRectangle(
      route.boundingBox,
      GeoOrientationUpdate(bearing, tilt),
      mapViewport,
    );
    MapCameraAnimation animation = MapCameraAnimationFactory.createAnimationFromUpdateWithEasing(
      update,
      const Duration(milliseconds: 3000),
      here.Easing(here.EasingFunction.inCubic),
    );
    _hereMapController.camera.startAnimation(animation);
  }

  void _showWaypointsOnMap(List<Waypoint> waypoints) {
    int n = waypoints.length;
    for (int i = 0; i < n; i++) {
      GeoCoordinates geoCoordinates = waypoints[i].coordinates;
      if (i == 0) {
        _addMapMarker(geoCoordinates, "assets/poi_start.png");
      } else if (i == n - 1) {
        _addMapMarker(geoCoordinates, "assets/poi_destination.png");
      } else if (i == 1) {
        _addMapMarker(geoCoordinates, "assets/waypoint_one.png");
      } else if (i == 2) {
        _addMapMarker(geoCoordinates, "assets/waypoint_two.png");
      }
    }
  }

  void _addMapMarker(GeoCoordinates geoCoordinates, String imageName) {
    // For this app, we only add images of size 100x100 pixels.
    int imageWidth = 100;
    int imageHeight = 100;
    // Note that you can optionally optimize by reusing the mapImage instance for other MapMarker instance.
    MapImage mapImage = MapImage.withFilePathAndWidthAndHeight(imageName, imageWidth, imageHeight);
    MapMarker mapMarker = MapMarker(geoCoordinates, mapImage);
    _hereMapController.mapScene.addMapMarker(mapMarker);
    _mapMarkers.add(mapMarker);
  }
}
