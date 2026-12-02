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

package com.here.visuallaneguidancekotlin

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Button
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.here.sdk.core.GeoCoordinates
import com.here.sdk.core.engine.AuthenticationMode
import com.here.sdk.core.engine.SDKNativeEngine
import com.here.sdk.core.engine.SDKOptions
import com.here.sdk.core.errors.InstantiationErrorException
import com.here.sdk.mapview.MapError
import com.here.sdk.mapview.MapMeasure
import com.here.sdk.mapview.MapSceneLoadOptions
import com.here.sdk.mapview.MapSceneLoadOptionsBuilder
import com.here.sdk.mapview.MapScheme
import com.here.sdk.mapview.MapView
import com.here.sdk.units.core.utils.EnvironmentLogger
import com.here.visuallaneguidancekotlin.ui.theme.VisualLaneGuidanceKotlinTheme

class MainActivity : ComponentActivity() {

    companion object {
        private val TAG: String = MainActivity::class.java.simpleName
    }

    private val environmentLogger = EnvironmentLogger()
    private var mapView: MapView? = null
    private var visualLaneGuidanceExample: VisualLaneGuidanceExample? = null
    private var currentMapScheme: MapScheme = MapScheme.CLUSTER_DAY

    private var statusText by mutableStateOf("Camera: not initialized | Map scheme: CLUSTER DAY | Route: not selected")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Log application and device details.
        // It expects a string parameter that describes the application source language.
        environmentLogger.logEnvironment("Kotlin")

        // Usually, you need to initialize the HERE SDK only once during the lifetime of an application.
        initializeHERESDK()

        showToast("Visual lane guidance example: automatic HD/SD transitions and automotive camera behavior during guidance.")

        setContent {
            VisualLaneGuidanceKotlinTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colors.background
                ) {
                    VisualLaneGuidanceScreen(savedInstanceState)
                }
            }
        }
    }

    @Composable
    private fun VisualLaneGuidanceScreen(savedInstanceState: Bundle?) {
        Box(modifier = Modifier.fillMaxSize()) {
            HereMapView(savedInstanceState)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(10.dp)
            ) {
                Text(
                    text = statusText,
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF01579B))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )

                ActionMenus()
            }
        }
    }

    @Composable
    private fun HereMapView(savedInstanceState: Bundle?) {
        AndroidView(factory = { context ->
            MapView(context).apply {
                setupMapView(savedInstanceState, this)
            }
        })
    }

    @Composable
    private fun ActionMenus() {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            DropdownActionMenu(
                title = "Menu",
                modifier = Modifier.width(180.dp),
                actions = listOf(
                    "Calculate route in Chicago" to { calculateChicagoRoute() },
                    "Calculate route in Berlin" to { calculateBerlinRoute() },
                    "Start guidance" to { visualLaneGuidanceExample?.startGuidance() },
                    "Stop guidance" to { visualLaneGuidanceExample?.stopGuidance() }
                )
            )

            Spacer(modifier = Modifier.width(12.dp))

            DropdownActionMenu(
                title = "Settings",
                modifier = Modifier.width(180.dp),
                actions = listOf(
                    "Use Transition camera behavior" to {
                        setCameraMode(
                            action = { visualLaneGuidanceExample?.useTransitionCameraBehavior() },
                            toastMessage = "Using TransitionCameraBehavior."
                        )
                    },
                    "Use Automotive camera behavior" to {
                        setCameraMode(
                            action = { visualLaneGuidanceExample?.useAutomotiveCameraBehavior() },
                            toastMessage = "Using AutomotiveCameraBehavior."
                        )
                    },
                    "Use NORMAL DAY map scheme" to {
                        setMapScheme(MapScheme.NORMAL_DAY, "Map scheme switched to NORMAL DAY.")
                    },
                    "Use CLUSTER_DAY map scheme" to {
                        setMapScheme(MapScheme.CLUSTER_DAY, "Map scheme switched to CLUSTER DAY.")
                    }
                )
            )
        }
    }

    @Composable
    private fun DropdownActionMenu(
        title: String,
        modifier: Modifier = Modifier,
        actions: List<Pair<String, () -> Unit>>
    ) {
        var expanded by remember { mutableStateOf(false) }

        Box {
            Button(
                modifier = modifier.height(44.dp),
                onClick = { expanded = true }
            ) {
                Text(title)
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                actions.forEach { (label, action) ->
                    DropdownMenuItem(onClick = {
                        expanded = false
                        action()
                    }) {
                        Text(label)
                    }
                }
            }
        }
    }

    private fun setupMapView(savedInstanceState: Bundle?, mapView: MapView) {
        this.mapView = mapView
        mapView.onCreate(savedInstanceState)
        mapView.onResume()
        loadMapScene()
    }

    private fun initializeHERESDK() {
        // Set your credentials for the HERE SDK. Note that this app requires the Navigate license and a separate license to enable visual lane guidance.
        val accessKeyID = "YOUR_ACCESS_KEY_ID"
        val accessKeySecret = "YOUR_ACCESS_KEY_SECRET"
        val authenticationMode = AuthenticationMode.withKeySecret(accessKeyID, accessKeySecret)
        val options = SDKOptions(authenticationMode)

        try {
            val context: Context = this
            SDKNativeEngine.makeSharedInstance(context, options)
        } catch (e: InstantiationErrorException) {
            throw RuntimeException("Initialization of HERE SDK failed: ${e.error.name}")
        }
    }

    private fun setMapScheme(mapScheme: MapScheme, toastMessage: String) {
        currentMapScheme = mapScheme
        loadMapScene()
        showToast(toastMessage)
    }

    private fun setCameraMode(action: () -> Unit, toastMessage: String) {
        action()
        updateStatusText()
        showToast(toastMessage)
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun updateStatusText() {
        val mapSchemeText = getMapSchemeLabel(currentMapScheme)
        val example = visualLaneGuidanceExample
        if (example == null) {
            statusText = "Camera: not initialized | Map scheme: $mapSchemeText | Route: not selected"
            return
        }

        val routeText = getRouteLabel(example.getSelectedRoute())
        statusText = "Camera: ${example.getCameraBehaviorStatus()} | Map scheme: $mapSchemeText | Route: $routeText"
    }

    private fun calculateChicagoRoute() {
        val example = visualLaneGuidanceExample ?: return
        example.calculateChicagoRoute()
        updateStatusText()
    }

    private fun calculateBerlinRoute() {
        val example = visualLaneGuidanceExample ?: return
        example.calculateBerlinRoute()
        updateStatusText()
    }

    private fun getMapSchemeLabel(mapScheme: MapScheme): String {
        return when (mapScheme) {
            MapScheme.NORMAL_DAY -> "NORMAL DAY"
            MapScheme.CLUSTER_DAY -> "CLUSTER DAY"
            else -> mapScheme.name
        }
    }

    private fun getRouteLabel(routeSelection: VisualLaneGuidanceExample.RouteSelection): String {
        return when (routeSelection) {
            VisualLaneGuidanceExample.RouteSelection.CHICAGO -> "Chicago"
            VisualLaneGuidanceExample.RouteSelection.BERLIN -> "Berlin"
            else -> "not selected"
        }
    }

    private fun loadMapScene() {
        val mapSceneLoadOptions: MapSceneLoadOptions = try {
            MapSceneLoadOptionsBuilder()
                .withMapScheme(currentMapScheme)
                .build()
        } catch (e: MapSceneLoadOptionsBuilder.InstantiationException) {
            throw RuntimeException(
                "Initialization of MapSceneLoadOptions failed: ${e.error.errorDescription}"
            )
        }

        // Load a scene from the HERE SDK to render the map with a map scheme and selected map features.
        mapView?.mapScene?.loadScene(mapSceneLoadOptions) { mapError ->
            if (mapError == MapError.OPERATION_CANCELLED) {
                return@loadScene
            }
            if (mapError == null) {
                if (visualLaneGuidanceExample == null && mapView != null) {
                    val distanceInMeters = 1000 * 10.0
                    val mapMeasureZoom = MapMeasure(MapMeasure.Kind.DISTANCE_IN_METERS, distanceInMeters)
                    mapView?.camera?.lookAt(
                        GeoCoordinates(37.53931, -122.05891),
                        mapMeasureZoom
                    )

                    visualLaneGuidanceExample = VisualLaneGuidanceExample(this, mapView!!)
                    visualLaneGuidanceExample?.onScreenOrientationChanged(resources.configuration.orientation)
                }
                updateStatusText()
            } else {
                Log.d(TAG, "Loading map failed: mapError: ${mapError.name}")
            }
        }
    }

    override fun onPause() {
        mapView?.onPause()
        super.onPause()
    }

    override fun onResume() {
        mapView?.onResume()
        super.onResume()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        when (newConfig.orientation) {
            Configuration.ORIENTATION_LANDSCAPE,
            Configuration.ORIENTATION_PORTRAIT -> {
                visualLaneGuidanceExample?.onScreenOrientationChanged(newConfig.orientation)
                updateStatusText()
            }
        }
    }

    override fun onDestroy() {
        mapView?.onDestroy()
        super.onDestroy()
        if (isFinishing) {
            disposeHERESDK()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        mapView?.onSaveInstanceState(outState)
        super.onSaveInstanceState(outState)
    }

    private fun disposeHERESDK() {
        // Free HERE SDK resources before the application shuts down.
        // Usually, this should be called only on application termination.
        // Afterwards, the HERE SDK is no longer usable unless it is initialized again.
        val sdkNativeEngine = SDKNativeEngine.getSharedInstance()
        if (sdkNativeEngine != null) {
            sdkNativeEngine.dispose()
            // For safety reasons, we explicitly set the shared instance to null to avoid situations,
            // where a disposed instance is accidentally reused.
            SDKNativeEngine.setSharedInstance(null)
        }
    }
}
