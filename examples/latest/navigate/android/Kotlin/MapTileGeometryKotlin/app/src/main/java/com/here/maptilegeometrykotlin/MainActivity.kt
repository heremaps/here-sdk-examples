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

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.here.maptilegeometrykotlin.ui.theme.GeometryDemoTheme
import com.here.sdk.core.engine.AuthenticationMode
import com.here.sdk.core.engine.SDKNativeEngine
import com.here.sdk.core.engine.SDKOptions
import com.here.sdk.core.errors.InstantiationErrorException
import com.here.sdk.mapview.MapError
import com.here.sdk.mapview.MapScheme
import com.here.sdk.mapview.MapView
import com.here.sdk.units.core.utils.EnvironmentLogger
import com.here.sdk.units.core.utils.PermissionsRequestor

class MainActivity : ComponentActivity() {

	private val environmentLogger = EnvironmentLogger()
	private lateinit var permissionsRequestor: PermissionsRequestor
	private var mapView: MapView? = null
	private var mapTileGeometryExample: MapTileGeometryExample? = null

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		environmentLogger.logEnvironment("Kotlin")
		permissionsRequestor = PermissionsRequestor(this)
		initializeHERESDK()

		enableEdgeToEdge()

		setContent {
			GeometryDemoTheme {
				Box(modifier = Modifier.fillMaxSize()) {
					HereMapView(savedInstanceState)
					TapHintBox(modifier = Modifier.align(Alignment.TopCenter))
				}
			}
		}
	}

	@Composable
	private fun HereMapView(savedInstanceState: Bundle?) {
		AndroidView(
			modifier = Modifier.fillMaxSize(),
			factory = { context ->
				MapView(context).apply {
					mapView = this
					onCreate(savedInstanceState)
					handleAndroidPermissions()
				}
			}
		)
	}

	@Composable
	private fun TapHintBox(modifier: Modifier = Modifier) {
		Box(
			modifier = modifier
				.statusBarsPadding()
				.padding(top = 16.dp, start = 16.dp, end = 16.dp)
				.clip(RoundedCornerShape(14.dp))
				.background(Color(0xCC111111))
				.padding(horizontal = 16.dp, vertical = 12.dp)
		) {
			Text(
				text = "Tap the map to load and draw geometry for the selected tile.",
				color = Color.White,
				fontWeight = FontWeight.Medium
			)
		}
	}

	private fun initializeHERESDK() {
		// Set your credentials for the HERE SDK.
		val accessKeyID = "YOUR_ACCESS_KEY_ID"
		val accessKeySecret = "YOUR_ACCESS_KEY_SECRET"

		val authenticationMode = AuthenticationMode.withKeySecret(accessKeyID, accessKeySecret)
		val options = SDKOptions(authenticationMode)
		try {
			SDKNativeEngine.makeSharedInstance(this, options)
		} catch (e: InstantiationErrorException) {
			throw RuntimeException("Initialization of HERE SDK failed: ${e.error.name}")
		}
	}

	private fun handleAndroidPermissions() {
		permissionsRequestor.request(object : PermissionsRequestor.ResultListener {
			override fun permissionsGranted() {
				loadMapScene()
			}

			override fun permissionsDenied() {
				Log.e(TAG, "Permissions denied by user.")
			}
		})
	}

	@Suppress("DEPRECATION")
	@Deprecated("This method has been deprecated and will be updated in a future release.")
	override fun onRequestPermissionsResult(
		requestCode: Int,
		permissions: Array<String>,
		grantResults: IntArray
	) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults)
		permissionsRequestor.onRequestPermissionsResult(requestCode, permissions, grantResults)
	}

	private fun loadMapScene() {
		val mapViewNonNull = mapView ?: run {
			Log.e(TAG, "mapView is null. Cannot load map scene.")
			return
		}

		mapViewNonNull.mapScene.loadScene(MapScheme.NORMAL_DAY) { mapError ->
			if (mapError == MapError.OPERATION_CANCELLED) {
				return@loadScene
			}
			if (mapError == null) {
				mapTileGeometryExample = MapTileGeometryExample(this@MainActivity, mapViewNonNull)
			} else {
				Log.d(TAG, "Loading of map failed: mapError: ${mapError.name}")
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

	override fun onDestroy() {
		mapView?.onDestroy()
		disposeHERESDK()
		super.onDestroy()
	}

	override fun onSaveInstanceState(outState: Bundle) {
		mapView?.onSaveInstanceState(outState)
		super.onSaveInstanceState(outState)
	}

	private fun disposeHERESDK() {
		mapTileGeometryExample?.dispose()
		SDKNativeEngine.getSharedInstance()?.dispose()
		SDKNativeEngine.setSharedInstance(null)
	}

	private companion object {
		private val TAG = MainActivity::class.java.simpleName
	}
}
