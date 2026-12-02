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

package com.here.visuallaneguidancekotlin

import android.content.Context
import android.content.res.Configuration
import android.util.Log
import android.widget.Toast
import com.here.sdk.animation.Easing
import com.here.sdk.animation.EasingFunction
import com.here.sdk.core.Color
import com.here.sdk.core.GeoCoordinates
import com.here.sdk.core.GeoOrientationUpdate
import com.here.sdk.core.GeoPolyline
import com.here.sdk.core.LocationListener
import com.here.sdk.core.Point2D
import com.here.sdk.core.Rectangle2D
import com.here.sdk.core.Size2D
import com.here.sdk.core.errors.InstantiationErrorException
import com.here.sdk.mapview.LineCap
import com.here.sdk.mapview.MapCameraAnimation
import com.here.sdk.mapview.MapCameraAnimationFactory
import com.here.sdk.mapview.MapCameraUpdate
import com.here.sdk.mapview.MapCameraUpdateFactory
import com.here.sdk.mapview.MapImage
import com.here.sdk.mapview.MapImageFactory
import com.here.sdk.mapview.MapMarker
import com.here.sdk.mapview.MapMeasureDependentRenderSize
import com.here.sdk.mapview.MapPolyline
import com.here.sdk.mapview.MapView
import com.here.sdk.mapview.RenderSize
import com.here.sdk.navigation.EventText
import com.here.sdk.navigation.EventTextListener
import com.here.sdk.navigation.LocationSimulator
import com.here.sdk.navigation.LocationSimulatorOptions
import com.here.sdk.navigation.VisualNavigator
import com.here.sdk.routing.Route
import com.here.sdk.routing.RoutingEngine
import com.here.sdk.routing.RoutingOptions
import com.here.sdk.routing.Waypoint
import com.here.time.Duration

// Handles route calculation, guidance, and camera behavior switching for visual lane guidance.
// Note: Visual lane guidance is a beta feature and requires a Visual Lane Guidance license.
// Talk to your HERE representative for more information.
class VisualLaneGuidanceExample(private val context: Context, private val mapView: MapView) {

    enum class RouteSelection {
        NONE,
        CHICAGO,
        BERLIN
    }

    companion object {
        private val TAG: String = VisualLaneGuidanceExample::class.java.simpleName

        private val CHICAGO_ROUTE = listOf(
            GeoCoordinates(41.8756, -87.6622),
            GeoCoordinates(41.8924, -87.6485)
        )

        private val BERLIN_ROUTE = listOf(
            GeoCoordinates(52.5012, 13.2753),
            GeoCoordinates(52.3839, 13.1509)
        )
    }

    private val routingEngine: RoutingEngine = try {
        RoutingEngine()
    } catch (e: InstantiationErrorException) {
        throw RuntimeException("Initialization of RoutingEngine failed: ${e.error.name}")
    }

    private val visualNavigator: VisualNavigator = try {
        VisualNavigator()
    } catch (e: InstantiationErrorException) {
        throw RuntimeException("Initialization of VisualNavigator failed: ${e.error.name}")
    }

    private val cameraBehaviors = CameraBehaviors(visualNavigator)
    private var locationSimulator: LocationSimulator? = null
    private var route: Route? = null
    private var selectedRoute: RouteSelection = RouteSelection.NONE
    private var routeMapPolyline: MapPolyline? = null
    private val mapMarkerList: MutableList<MapMarker> = mutableListOf()
    private var isLandscapeOrientation: Boolean = false

    fun useTransitionCameraBehavior() {
        cameraBehaviors.useTransitionCameraBehavior()
    }

    fun useAutomotiveCameraBehavior() {
        cameraBehaviors.onLiveCameraConfigUpdate(isLandscapeOrientation)
        cameraBehaviors.useAutomotiveCameraBehavior()
    }

    fun onScreenOrientationChanged(orientation: Int) {
        isLandscapeOrientation = orientation == Configuration.ORIENTATION_LANDSCAPE
        cameraBehaviors.onLiveCameraConfigUpdate(isLandscapeOrientation)
    }

    fun getCameraBehaviorStatus(): String {
        return cameraBehaviors.getCameraBehaviorStatus()
    }

    fun isGuidanceRunning(): Boolean {
        return locationSimulator != null
    }

    fun getSelectedRoute(): RouteSelection {
        return selectedRoute
    }

    fun calculateRoute(routeSelection: RouteSelection, geoCoordinatesList: List<GeoCoordinates>) {
        if (isGuidanceRunning()) {
            Toast.makeText(context, "Guidance is active. Stop guidance before calculating a new route.", Toast.LENGTH_LONG).show()
            return
        }

        selectedRoute = routeSelection

        clearMap()
        addStartAndDestinationMarkers(geoCoordinatesList)
        val waypoints = geoCoordinatesList.map { Waypoint(it) }

        routingEngine.calculateRoute(
            waypoints,
            RoutingOptions()
        ) { routingError, routes ->
            if (routingError == null && routes != null && routes.isNotEmpty()) {
                route = routes[0]
                showRoute(routes[0])
                animateToRoute(routes[0])
            } else {
                Toast.makeText(context, "Route calculation error: $routingError", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Adds only start and destination markers for a route.
    private fun addStartAndDestinationMarkers(geoCoordinatesList: List<GeoCoordinates>) {
        val start = geoCoordinatesList.first()
        val destination = geoCoordinatesList.last()

        addMapMarker(start, R.drawable.poi_start)
        addMapMarker(destination, R.drawable.poi_destination)
    }

    // Calculates the Chicago route.
    fun calculateChicagoRoute() {
        calculateRoute(RouteSelection.CHICAGO, CHICAGO_ROUTE)
    }

    // Calculates the Berlin route.
    fun calculateBerlinRoute() {
        calculateRoute(RouteSelection.BERLIN, BERLIN_ROUTE)
    }

    // Adds a map marker at the given coordinates with the specified resource.
    private fun addMapMarker(geoCoordinates: GeoCoordinates, resourceId: Int) {
        val mapImage: MapImage = MapImageFactory.fromResource(context.resources, resourceId)
        val mapMarker = MapMarker(geoCoordinates, mapImage)
        mapView.mapScene.addMapMarker(mapMarker)
        mapMarkerList.add(mapMarker)
    }

    // Displays the given route as a polyline on the map.
    private fun showRoute(route: Route) {
        val routeGeoPolyline: GeoPolyline = route.geometry
        val widthInPixels = 20.0
        val polylineColor = Color.valueOf(0f, 0.56f, 0.54f, 0.63f)

        try {
            routeMapPolyline = MapPolyline(
                routeGeoPolyline,
                MapPolyline.SolidRepresentation(
                    MapMeasureDependentRenderSize(RenderSize.Unit.PIXELS, widthInPixels),
                    polylineColor,
                    LineCap.ROUND
                )
            )
        } catch (e: MapPolyline.Representation.InstantiationException) {
            Log.e(TAG, "MapPolyline representation error: ${e.error.name}")
            return
        } catch (e: MapMeasureDependentRenderSize.InstantiationException) {
            Log.e(TAG, "MapMeasureDependentRenderSize error: ${e.error.name}")
            return
        }

        mapView.mapScene.addMapPolyline(routeMapPolyline!!)
    }

    // Animates the camera to fit the given route and applies lighting at the given coordinate.
    private fun animateToRoute(route: Route) {
        val bearing = 0.0
        val tilt = 0.0
        // We want to show the route fitting in the map view with an additional padding of 300 pixels
        val origin = Point2D(300.0, 300.0)
        val sizeInPixels = Size2D((mapView.width - 600).toDouble(), (mapView.height - 600).toDouble())
        val mapViewport = Rectangle2D(origin, sizeInPixels)

        // Animate to the route within a duration of 3 seconds.
        val update: MapCameraUpdate = MapCameraUpdateFactory.lookAt(
            route.boundingBox,
            GeoOrientationUpdate(bearing, tilt),
            mapViewport
        )
        val animation: MapCameraAnimation = MapCameraAnimationFactory.createAnimation(
            update,
            Duration.ofMillis(3000),
            Easing(EasingFunction.IN_CUBIC)
        )
        mapView.camera.startAnimation(animation)
    }

    // Starts guidance for the current route.
    fun startGuidance() {
        val currentRoute = route
        if (currentRoute == null) {
            Toast.makeText(context, "Calculate a route first.", Toast.LENGTH_LONG).show()
            return
        }

        stopGuidanceInternal(false)
        removeRoutePolyline()

        // Optionally, deactivate halo visualization for better visualization of the route carpet.
        visualNavigator.isLocationAccuracyVisualized=false

        // This enables a navigation view including a rendered navigation arrow.
        visualNavigator.startRendering(mapView)

        // Hook in one of the many listeners. Here we set up a listener to get instructions on the maneuvers to take while driving.
        // For more details, please check the "Navigation" example app and the Developer's Guide.
        visualNavigator.eventTextListener =
            EventTextListener { eventText: EventText ->
                Log.d("Maneuver text", eventText.text)
            }

        // Set a route to follow. This leaves tracking mode.
        visualNavigator.route = currentRoute

        // HD lanes are rendered only while guidance is actively running.
        // Outside guidance, the map remains in the standard navigation view.

        // VisualNavigator acts as LocationListener to receive location updates directly from a location provider.
        // Any progress along the route is a result of getting a new location fed into the VisualNavigator.
        setupLocationSource(currentRoute)
    }

    // Stops guidance and clears the map.
    fun stopGuidance() {
        stopGuidanceInternal(true)
    }

    private fun stopGuidanceInternal(clearMapContents: Boolean) {
        val wasGuidanceRunning = locationSimulator != null
        visualNavigator.route = null
        visualNavigator.stopRendering()

        if (locationSimulator != null) {
            locationSimulator?.stop()
            locationSimulator = null
        }

        val currentRoute = route ?: return

        if (wasGuidanceRunning) {
            removeRoutePolyline()
            showRoute(currentRoute)
            animateToRoute(currentRoute)
            return
        }

        if (clearMapContents) {
            animateToRoute(currentRoute)
            clearMap()
        }
    }

    // Removes all map markers and polylines from the map.
    private fun clearMap() {
        // Clear all map markers from the map.
        mapMarkerList.forEach { mapMarker ->
            mapView.mapScene.removeMapMarker(mapMarker)
        }
        mapMarkerList.clear()

        // Clear the route polyline from the map.
        removeRoutePolyline()
    }

    private fun removeRoutePolyline() {
        if (routeMapPolyline != null) {
            mapView.mapScene.removeMapPolyline(routeMapPolyline!!)
            routeMapPolyline = null
        }
    }

    // Sets up the location simulator for the given route.
    private fun setupLocationSource(route: Route) {
        val simulator = try {
            val locationSimulatorOptions = LocationSimulatorOptions()
            // Simulate with speedFactor x speed-on-current-segment.
            locationSimulatorOptions.speedFactor = 2.0
            // Provides fake GPS signals based on the route geometry.
            LocationSimulator(route, locationSimulatorOptions)
        } catch (e: InstantiationErrorException) {
            throw RuntimeException("Initialization of LocationSimulator failed: ${e.error.name}")
        }

        simulator.listener = object : LocationListener {
            override fun onLocationUpdated(location: com.here.sdk.core.Location) {
                // Feed location data into the VisualNavigator.
                visualNavigator.onLocationUpdated(location)
                // Re-check automotive camera config on live location callbacks.
                cameraBehaviors.onLiveCameraConfigUpdate(isLandscapeOrientation)
            }
        }
        simulator.start()
        locationSimulator = simulator
    }

}
