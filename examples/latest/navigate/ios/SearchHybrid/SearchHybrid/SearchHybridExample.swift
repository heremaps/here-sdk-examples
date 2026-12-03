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

import heresdk
import SwiftUI

class SearchHybridExample: TapDelegate,
                     LongPressDelegate {

    private let mapView: MapView
    private let searchEngine: SearchEngine
    private var mapMarkers = [MapMarker]()
    private var offlineSearchEngine: OfflineSearchEngine

    // An application may define a logic to determine whether a device is connected or not.
    // For this example app, the flag is set from UI.
    private var isDeviceConnected = true

    init(_ mapView: MapView) {
        self.mapView = mapView

        // Configure the map.
        let camera = mapView.camera
        let distanceInMeters = MapMeasure(kind: .distanceInMeters, value: 5000)
        camera.lookAt(point: GeoCoordinates(latitude: 52.520798, longitude: 13.409408),
                      zoom: distanceInMeters)

        do {
            try searchEngine = SearchEngine()
        } catch let engineInstantiationError {
            fatalError("Failed to initialize SearchEngine. Cause: \(engineInstantiationError)")
        }

        do {
            // Allows to search on already downloaded or cached map data.
            try offlineSearchEngine = OfflineSearchEngine()
        } catch let engineInstantiationError {
            fatalError("Failed to initialize OfflineSearchEngine. Cause: \(engineInstantiationError)")
        }

        mapView.gestures.tapDelegate = self
        mapView.gestures.longPressDelegate = self

        // Load the map scene using a map scheme to render the map with.
        mapView.mapScene.loadScene(mapScheme: MapScheme.normalDay, completion: onLoadScene)

        showDialog(title: "Note", message: "Long press on map to get the address for that position using reverse geocoding.")
    }

    // Completion handler for loadScene().
    private func onLoadScene(mapError: MapError?) {
        if mapError == .operationCancelled {
            return
        }
        if let mapError = mapError {
            print("Error: Map scene not loaded, \(String(describing: mapError))")
        }
    }

    func onSearchButtonClicked() {
        if !isDeviceConnected {
            showOfflineSearchOutOfScopeMessage()
            return
        }

        // Search for "Pizza" and show the results on the map.
        searchExample()

        // Search for auto suggestions and log the results to the console.
        autoSuggestExample()
    }

    func onGeoCodeButtonClicked() {
        if !isDeviceConnected {
            showOfflineSearchOutOfScopeMessage()
            return
        }

        // Search for the location that belongs to an address and show it on the map.
        geocodeAnAddress()
    }

    private func showOfflineSearchOutOfScopeMessage() {
        showDialog(
            title: "Offline Mode",
            message: "Map storage in this app relies solely on caching, so offline maps are not yet loaded. While offline map support could be implemented, offline search is outside the scope of this app. For implementation details, see the OfflineMaps example app."
        )
    }

    func onToggleOnlineButton() {
        isDeviceConnected = !isDeviceConnected
        
        if isDeviceConnected {
            showDialog(title: "Note", message: "The app uses now the SearchEngine.")
        } else {
            showDialog(title: "Note", message: "The app uses now the OfflineSearchEngine.")
        }
    }

    private func searchExample() {
        let searchTerm = "Pizza"
        searchInViewport(queryString: searchTerm)
    }

    private func searchInViewport(queryString: String) {
        clearMap()

        let queryArea = TextQuery.Area(inBox: getMapViewGeoBox())
        let textQuery = TextQuery(queryString, area: queryArea)
        let searchOptions = SearchOptions(languageCode: LanguageCode.enUs,
                                          maxItems: 30)

        if isDeviceConnected {
            _ = searchEngine.searchByText(textQuery,
                                    options: searchOptions,
                                    completion: onSearchCompleted)
        } else {
            _ = offlineSearchEngine.searchByText(textQuery,
                                           options: searchOptions,
                                           completion: onSearchCompleted)
        }
    }

    // Completion handler to receive search results.
    func onSearchCompleted(error: SearchError?, items: [Place]?) {
        if let searchError = error {
            // Note: When using the OfflineSearchEngine, the HERE SDK searches only on cached map data and
            // search results may not be available for all zoom levels.
            // Please also note that it may take time until the required map data is loaded.
            // Subsequently, the cache is filled when a user pans and zooms the map.
            //
            // For best results, it is recommended to permanently install offline region data and use the
            // OfflineSearchEngine for areas where region data has been installed.
            showDialog(title: "Search", message: "Error: \(searchError)")
            return
        }

        // If error is nil, it is guaranteed that the items will not be nil.
        showDialog(title: "Search in viewport for: 'Pizza'.",
                   message: "Found  \(items!.count) results.")

        // Add a new marker for each search result on map.
        for searchResult in items! {
            let metadata = Metadata()
            metadata.setCustomValue(key: "key_search_result", value: SearchResultMetadata(searchResult))
            // Note that geoCoordinates are always set, but can be nil for suggestions only.
            addPoiMapMarker(geoCoordinates: searchResult.geoCoordinates!, metadata: metadata)
        }
    }

    private class SearchResultMetadata : CustomMetadataValue {

        var searchResult: Place

        init(_ searchResult: Place) {
            self.searchResult = searchResult
        }

        func getTag() -> String {
            return "SearchResult Metadata"
        }
    }

    private func autoSuggestExample() {
        let centerGeoCoordinates = getMapViewCenter()
        let autosuggestOptions = SearchOptions(languageCode: LanguageCode.enUs,
                                               maxItems: 5)

        let queryArea = TextQuery.Area(areaCenter: centerGeoCoordinates)

        if isDeviceConnected {
            // Simulate a user typing a search term.
            _ = searchEngine.suggestByText(TextQuery("p", area: queryArea),
                                     options: autosuggestOptions,
                                     completion: onSearchCompleted)

            _ = searchEngine.suggestByText(TextQuery("pi", area: queryArea),
                                     options: autosuggestOptions,
                                     completion: onSearchCompleted)

            _ = searchEngine.suggestByText(TextQuery("piz", area: queryArea),
                                     options: autosuggestOptions,
                                     completion: onSearchCompleted)
        } else {
            // Simulate a user typing a search term.
            _ = offlineSearchEngine.suggestByText(TextQuery("p", area: queryArea),
                                     options: autosuggestOptions,
                                     completion: onSearchCompleted)

            _ = offlineSearchEngine.suggestByText(TextQuery("pi", area: queryArea),
                                     options: autosuggestOptions,
                                     completion: onSearchCompleted)

            _ = offlineSearchEngine.suggestByText(TextQuery("piz", area: queryArea),
                                     options: autosuggestOptions,
                                     completion: onSearchCompleted)
        }
    }

    // Completion handler to receive auto suggestion results.
    func onSearchCompleted(error: SearchError?, items: [Suggestion]?) {
        if let searchError = error {
            print("Autosuggest Error: \(searchError)")
            return
        }

        // If error is nil, it is guaranteed that the items will not be nil.
        print("Autosuggest: Found \(items!.count) result(s).")

        for autosuggestResult in items! {
            var addressText = "Not a place."
            if let place = autosuggestResult.place {
                addressText = place.address.addressText
            }
            print("Autosuggest result: \(autosuggestResult.title), addressText: \(addressText)")
        }
    }

    public func geocodeAnAddress() {
        // Set map to expected location.
        let geoCoordinates = GeoCoordinates(latitude: 52.53086, longitude: 13.38469)
        let distanceInMeters = MapMeasure(kind: .distanceInMeters, value: 1000 * 5)
        mapView.camera.lookAt(point: geoCoordinates, zoom: distanceInMeters)

        let streetName = "Invalidenstraße 116, Berlin"
        geocodeAddressAtLocation(queryString: streetName, geoCoordinates: geoCoordinates)
    }

    private func geocodeAddressAtLocation(queryString: String, geoCoordinates: GeoCoordinates) {
        clearMap()

        let query = AddressQuery(queryString, near: geoCoordinates)
        let geocodingOptions = SearchOptions(languageCode: LanguageCode.deDe,
                                             maxItems: 25)

        if isDeviceConnected {
            _ = searchEngine.searchByAddress(query,
                                    options: geocodingOptions,
                                    completion: onGeocodingCompleted)
        } else {
            _ = offlineSearchEngine.searchByAddress(query,
                                           options: geocodingOptions,
                                           completion: onGeocodingCompleted)
        }
    }

    // Completion handler to receive geocoding results.
    func onGeocodingCompleted(error: SearchError?, items: [Place]?) {
        if let searchError = error {
            showDialog(title: "Geocoding", message: "Error: \(searchError)")
            return
        }

        // If error is nil, it is guaranteed that the items will not be nil.
        for geocodingResult in items! {
            // Note that geoCoordinates are always set, but can be nil for suggestions only.
            let geoCoordinates = geocodingResult.geoCoordinates!
            let address = geocodingResult.address
            let locationDetails = address.addressText
                + ". Coordinates: \(geoCoordinates.latitude)"
                + ", \(geoCoordinates.longitude)"

            showDialog(title: "Geocoding - Locations in viewport for 'Invalidenstraße 116, Berlin':",
                       message: "Found: \(items!.count) result(s): \(locationDetails)")

            self.addPoiMapMarker(geoCoordinates: geoCoordinates)
        }
    }

    // Conforming to TapDelegate protocol.
    func onTap(origin: Point2D) {
        // You can also use a larger area to include multiple map icons.
        let rectangle2D = Rectangle2D(origin: origin,
                                      size: Size2D(width: 50, height: 50))
        // Creates a list of map content type from which the results will be picked.
        // The content type values can be mapContent, mapItems and customLayerData.
        var contentTypesToPickFrom = Array<MapScene.MapPickFilter.ContentType>();

        // mapContent is used when picking embedded carto POIs, traffic incidents, vehicle restriction etc.
        // mapItems is used when picking map items such as MapMarker, MapPolyline, MapPolygon etc.
        // Currently we need map markers so adding the mapItems filter.
        contentTypesToPickFrom.append(MapScene.MapPickFilter.ContentType.mapItems);
        let filter = MapScene.MapPickFilter(filter: contentTypesToPickFrom);
        mapView.pick(filter:filter,inside: rectangle2D, completion: onMapItemsPicked)
    }

    // Completion handler to receive picked map items.
    func onMapItemsPicked(mapPickResults: MapPickResult?) {
        guard let mapPickResults = mapPickResults else {
            print("Pick operation failed.")
            return
        }
        guard let pickedMapItems =  mapPickResults.mapItems else {
            print("Pick operation failed.")
            return
        }
        guard let topmostMapMarker = pickedMapItems.markers.first else {
            return
        }

        if let searchResultMetadata =
            topmostMapMarker.metadata?.getCustomValue(key: "key_search_result") as? SearchResultMetadata {

            let title = searchResultMetadata.searchResult.title
            let vicinity = searchResultMetadata.searchResult.address.addressText
            showDialog(title: "Picked Search Result",
                       message: "Title: \(title), Vicinity: \(vicinity)")
            return
        }

        showDialog(title: "Map Marker picked at: ",
                   message: "\(topmostMapMarker.coordinates.latitude), \(topmostMapMarker.coordinates.longitude)")
    }

    // Conforming to LongPressDelegate protocol.
    func onLongPress(state: heresdk.GestureState, origin: Point2D) {
        if (state == .begin) {
            let geoCoordinates = mapView.viewToGeoCoordinates(viewCoordinates: origin)
            addPoiMapMarker(geoCoordinates: geoCoordinates!)
            getAddressForCoordinates(geoCoordinates: geoCoordinates!)
        }
    }

    private func getAddressForCoordinates(geoCoordinates: GeoCoordinates) {
        // By default results are localized in EN_US.
        let reverseGeocodingOptions = SearchOptions(languageCode: LanguageCode.enGb,
                                                    maxItems: 1)
        if isDeviceConnected {
            _ = searchEngine.searchByCoordinates(geoCoordinates,
                                    options: reverseGeocodingOptions,
                                    completion: onReverseGeocodingCompleted)
        } else {
            _ = offlineSearchEngine.searchByCoordinates(geoCoordinates,
                                           options: reverseGeocodingOptions,
                                           completion: onReverseGeocodingCompleted)
        }
    }

    // Completion handler to receive reverse geocoding results.
    func onReverseGeocodingCompleted(error: SearchError?, items: [Place]?) {
        if let searchError = error {
            showDialog(title: "ReverseGeocodingError", message: "Error: \(searchError)")
            return
        }

        // If error is nil, it is guaranteed that the place list will not be empty.
        let addressText = items!.first!.address.addressText
        showDialog(title: "Reverse geocoded address:", message: addressText)
    }

    private func addPoiMapMarker(geoCoordinates: GeoCoordinates) {
        let mapMarker = createPoiMapMarker(geoCoordinates: geoCoordinates)
        mapView.mapScene.addMapMarker(mapMarker)
        mapMarkers.append(mapMarker)
    }

    private func addPoiMapMarker(geoCoordinates: GeoCoordinates, metadata: Metadata) {
        let mapMarker = createPoiMapMarker(geoCoordinates: geoCoordinates)
        mapMarker.metadata = metadata
        mapView.mapScene.addMapMarker(mapMarker)
        mapMarkers.append(mapMarker)
    }

    private func createPoiMapMarker(geoCoordinates: GeoCoordinates) -> MapMarker {
        guard
            let image = UIImage(named: "poi"),
            let imageData = image.pngData() else {
                fatalError("Error: Image not found.")
        }
        let mapMarker = MapMarker(at: geoCoordinates,
                                  image: MapImage(pixelData: imageData,
                                                  imageFormat: ImageFormat.png),
                                  anchor: Anchor2D(horizontal: 0.5, vertical: 1))
        return mapMarker
    }

    private func getMapViewCenter() -> GeoCoordinates {
        return mapView.camera.state.targetCoordinates
    }

    private func getMapViewGeoBox() -> GeoBox {
        if let cameraBoundingBox = mapView.camera.boundingBox {
            return cameraBoundingBox
        }

        // Happens when map does not fully cover the viewport, e.g. due to tilt.
        let center = getMapViewCenter()
        let delta = 0.08
        let southWestCorner = GeoCoordinates(latitude: center.latitude - delta, longitude: center.longitude - delta)
        let northEastCorner = GeoCoordinates(latitude: center.latitude + delta, longitude: center.longitude + delta)

        return GeoBox(southWestCorner: southWestCorner, northEastCorner: northEastCorner)
    }

    private func clearMap() {
        for mapMarker in mapMarkers {
            mapView.mapScene.removeMapMarker(mapMarker)
        }

        mapMarkers.removeAll()
    }

    private func showDialog(title: String, message: String) {
        if let windowScene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
           let rootViewController = windowScene.windows.first(where: { $0.isKeyWindow })?.rootViewController {

            let alert = UIAlertController(
                title: title,
                message: message,
                preferredStyle: .alert
            )

            alert.addAction(UIAlertAction(title: "OK", style: .default, handler: { _ in
                // Handle OK button action.
                alert.dismiss(animated: true, completion: nil)
            }))

            rootViewController.present(alert, animated: true, completion: nil)
        }
    }
}
