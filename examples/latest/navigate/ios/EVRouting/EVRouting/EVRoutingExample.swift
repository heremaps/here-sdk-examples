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

// This example shows how to calculate routes for electric vehicles that contain necessary charging stations
// (indicated with red charging icon). In addition, all existing charging stations are searched along the route
// (indicated with green charging icon). You can also visualize the reachable area from your starting point
// (isoline routing).
class EVRoutingExample: TapDelegate {
    
    private let mapView: MapView
    private let camera: MapCamera
    private let searchEngine: SearchEngine
    private var mapMarkers = [MapMarker]()
    private var mapPolylineList = [MapPolyline]()
    private var mapPolygonList = [MapPolygon]()
    private let routingEngine: RoutingEngine
    private let isolineRoutingEngine: IsolineRoutingEngine
    private var startGeoCoordinates: GeoCoordinates?
    private var destinationGeoCoordinates: GeoCoordinates?
    private var chargingStationsIDs = [String]()
    private var disableOptimization = true
    private var waypoints = [Waypoint]()
    private var currentRouteCalculationTask: TaskHandle?
    private var lastPlannedChargingStopWaypoint: Waypoint?
    
    // Metadata keys used when picking a charging station on the map.
    private let supplierNameMetadataKey = "supplierName"
    private let connectorCountMetadataKey = "connectorCount"
    private let availableConnectorsMetadataKey = "availableConnectors"
    private let occupiedConnectorsMetadataKey = "occupiedConnectors"
    private let outOfServiceConnectorsMetadataKey = "outOfServiceConnectors"
    private let reservedConnectorsMetadataKey = "reservedConnectors"
    private let lastUpdatedMetadataKey = "lastUpdated"
    private let requiredChargingMetadataKey = "requiredCharging"

    // Metadata keys for EVCP 3.0 data (used when isEVCP3 is true).
    private let nameMetadataKey = "name"
    private let cpoIdMetadataKey = "cpo_id"
    private let subOperatorNameMetadataKey = "sub_operator_name"
    private let emspNamesMetadataKey = "emsp_names"
    private let facilityTypesMetadataKey = "facility_types"
    private let parkingTypeMetadataKey = "parking_type"
    private let energyMixMetadataKey = "energy_mix"
    private let evseCountMetadataKey = "evse_count"
    private let tariffCountMetadataKey = "tariff_count"
    private let connectorGroupCountMetadataKey = "connector_group_count"
    private let supportedVehicleCountMetadataKey = "supported_vehicle_count"
    private let truckRestrictionsMetadataKey = "truck_restrictions"
    private let restrictionCountMetadataKey = "restriction_count"
    private let supportPhoneNumberMetadataKey = "support_phone_number"
    private let timeZoneMetadataKey = "time_zone"
    private let openingHoursMetadataKey = "opening_hours"
    private let placeCoordinatesMetadataKey = "place_coordinates"

    private var evSearchExample: EVSearchExample?

    // This flag enables EVCP3-specific charging metadata.
    // The EVSearchEngine uses the Electric Vehicle Charging Point (EVCP) 3.0 backend.
    // Find more info here: https://www.here.com/docs/bundle/ev-charge-points-api-v3-developer-guide/page/README.html
    // This API requires a separate license. Find more information in the linked document.
    private var isEVCP3 :Bool = false
    
    init(_ mapView: MapView) {
        self.mapView = mapView
        camera = mapView.camera

        do {
            try routingEngine = RoutingEngine()
        } catch let engineInstantiationError {
            fatalError("Failed to initialize routing engine. Cause: \(engineInstantiationError)")
        }
        
        do {
            // Use the IsolineRoutingEngine to calculate a reachable area from a center point.
            // The calculation is done asynchronously and requires an online connection.
            try isolineRoutingEngine = IsolineRoutingEngine()
        } catch let engineInstantiationError {
            fatalError("Failed to initialize isoline routing engine. Cause: \(engineInstantiationError)")
        }

        do {
            // Add search engine to search for places along a route.
            try searchEngine = SearchEngine()
        } catch let engineInstantiationError {
            fatalError("Failed to initialize search engine. Cause: \(engineInstantiationError)")
        }

        // Create an instance of EVSearchExample to enable EVSearchEngine for enriching search results with EVCP 3.0 data.
        evSearchExample = EVSearchExample()
        if isEVCP3 {
            // Attach EVSearchEngine to SearchEngine for basic EVCP3 enrichment on Place details.
            // A direct EVSearchEngine lookup is still used later for fields gated by EVSearchOptions.
            if let evSearchEngine = evSearchExample?.getSearchEngine() {
                searchEngine.setEVInterface(evcpInterface: evSearchEngine)
            } else {
                print("Failed to set EV interface: evSearchEngine is nil")
            }
        }
        // Setting a tap delegate to pick markers from map.
        mapView.gestures.tapDelegate = self
        
        // Configure the map.
        let distanceInMeters = MapMeasure(kind: .distanceInMeters, value: 1000 * 10)
        camera.lookAt(point: GeoCoordinates(latitude: 52.520798, longitude: 13.409408),
                      zoom: distanceInMeters)
        
        // Load the map scene using a map scheme to render the map with.
        mapView.mapScene.loadScene(mapScheme: MapScheme.normalDay, completion: onLoadScene)
    }
    
    // Completion handler for loadScene().
    private func onLoadScene(mapError: MapError?) {
        if mapError == .operationCancelled {
            return
        }
        guard mapError == nil else {
            print("Error: Map scene not loaded, \(String(describing: mapError))")
            return
        }

        mapView.mapScene.enableFeatures([MapFeatures.lowSpeedZones : MapFeatureModes.lowSpeedZonesAll]);
    }

    // Calculates an EV car route based on random start / destination coordinates near viewport center.
    // Includes a user waypoint to add an intermediate charging stop along the route,
    // in addition to charging stops that are added by the engine.
    func addRoute() {
        if isRouteCalculationRunning {
            print("Previous route calculation still in progress.");
            return;
        }

        chargingStationsIDs.removeAll()

        startGeoCoordinates = createRandomGeoCoordinatesInViewport()
        destinationGeoCoordinates = createRandomGeoCoordinatesInViewport()
        let plannedChargingStopWaypoint = createUserPlannedChargingStopWaypoint()
        // Store the user-defined charging stop to verify whether it was included or modified in the route.
        lastPlannedChargingStopWaypoint = plannedChargingStopWaypoint

        currentRouteCalculationTask = routingEngine.calculateRoute(with: [Waypoint(coordinates: startGeoCoordinates!),
                                            plannedChargingStopWaypoint,
                                            Waypoint(coordinates: destinationGeoCoordinates!)],
                                     options: getEVRoutingOptions()) { (routingError, routes) in

            if let error = routingError {
                self.showDialog(title: "Error while calculating a route:", message: "\(error)")
                return
            }

            // When routingError is nil, routes is guaranteed to contain at least one route.
            let route = routes!.first
            self.showRouteOnMap(route: route!)
            self.logRouteViolations(route: route!)
            self.logEVDetails(route: route!)
            // Logs estimated energy consumption by EV vehicle per span.
            self.logSpanConsumption(route: route!)
            self.logSectionArrivalCharge(route: route!)
            self.verifyAndLogPlannedStopOutcome(route: route!)
            
            self.searchAlongARoute(route: route!)
        }
    }
    
    private var isRouteCalculationRunning: Bool {
        currentRouteCalculationTask?.isFinished == false
    }
    
    // Simulate a user planned stop based on random coordinates.
    private func createUserPlannedChargingStopWaypoint() -> Waypoint {
        // The rated power of the connector, in kilowatts (kW).
        let powerInKilowatts: Double = 350.0

        // The rated current of the connector, in amperes (A).
        let currentInAmperes: Double = 350.0

        // The rated voltage of the connector, in volts (V).
        let voltageInVolts: Double = 1000.0

        // The minimum duration (in seconds) the user plans to charge at the station.
        let minimumDuration = TimeInterval(3000)

        // The maximum duration (in seconds) the user plans to charge at the station.
        let maximumDuration = TimeInterval(4000)

        // Add a user-defined charging stop.
        //
        // Note: To specify a ChargingStop, you must also set totalCapacityInKilowattHours,
        // initialChargeInKilowattHours, and chargingCurve using BatterySpecifications in ElectricVehicleOptions.
        // If any of these values are missing, the route calculation will fail with an invalid parameter error.
        let plannedChargingStop = ChargingStop(
            powerInKilowatts: powerInKilowatts,
            currentInAmperes: currentInAmperes,
            voltageInVolts: voltageInVolts,
            supplyType: .dc,
            minDuration: minimumDuration,
            maxDuration: maximumDuration
        )
        
        var plannedChargingStopWaypoint = Waypoint(coordinates: createRandomGeoCoordinatesInViewport())
        plannedChargingStopWaypoint.chargingStop = plannedChargingStop
        return plannedChargingStopWaypoint
    }
    
    private func applyEMSPPreferences(evOptions: inout ElectricVehicleOptions) {
        // You can get a list of all E-Mobility Service Providers and their partner IDs by using the request described here:
        // https://www.here.com/docs/bundle/ev-charge-points-api-developer-guide/page/topics/example-charging-station.html.
        // No more than 10 E-Mobility Service Providers should be specified.
        // The RoutingEngine will follow the priority order you specify when calculating routes, so try to specify at least most preferred providers.
        // Note that this may impact the route geometry.

        // Most preferred provider for route calculation: As an example, we use "Jaguar Charging" referenced by the partner ID taken from above link.
        let preferredProviders: [String] = ["3379b852-cca5-11ed-8856-42010aa40002"]

        // Example code for a least preferred provider.
        let leastPreferredProviders: [String] = ["12345678-abcd-0000-0000-000000000000"]

        // Alternative provider for route calculation to be used only when no better options are available.
        // Example code for an alternative provider.
        let alternativeProviders: [String] = ["12345678-0000-abcd-0000-000123456789"]

        evOptions.evMobilityServiceProviderPreferences = EVMobilityServiceProviderPreferences()
        evOptions.evMobilityServiceProviderPreferences.high = preferredProviders;
        evOptions.evMobilityServiceProviderPreferences.low = leastPreferredProviders;
        evOptions.evMobilityServiceProviderPreferences.medium = alternativeProviders;
    }
    
    private func getEVRoutingOptions() -> RoutingOptions {
        var routingOptions = RoutingOptions()

        // Configure a data-driven EV energy consumption model that combines empirically
        // derived vehicle parameters with speed and elevation characteristics.
        var empiricalConsumptionModel = EmpiricalConsumptionModel()
        // The below three options are the minimum you must specify or routing will result in an error.
        empiricalConsumptionModel.ascentConsumptionInWattHoursPerMeter = 9
        empiricalConsumptionModel.descentRecoveryInWattHoursPerMeter = 4.3
        empiricalConsumptionModel.freeFlowSpeedTable = [0: 0.239,
                                                            27: 0.239,
                                                            60: 0.196,
                                                            90: 0.238]

        var evOptions = ElectricVehicleOptions()

        // Set the empirical consumption model so the EV routing
        // can estimate energy usage based on speed and elevation.
        evOptions.empiricalConsumptionModel = empiricalConsumptionModel

        // Must be 0 for isoline calculation.
        routingOptions.routeOptions.alternatives = 0

        // Ensure that the vehicle does not run out of energy along the way
        // and charging stations are added as additional waypoints.
        evOptions.ensureReachability = true

        // The below options are required when setting the ensureReachability option to true
        // (AvoidanceOptions need to be empty).
        routingOptions.avoidanceOptions = AvoidanceOptions()
        routingOptions.routeOptions.speedCapInMetersPerSecond = nil
        routingOptions.routeOptions.optimizationMode = .fastest

        var batterySpecifications = BatterySpecifications()
        batterySpecifications.connectorTypes = [.tesla, .iec62196Type1Combo, .iec62196Type2Combo]
        batterySpecifications.totalCapacityInKilowattHours = 80.0
        batterySpecifications.initialChargeInKilowattHours = 10.0
        batterySpecifications.targetChargeInKilowattHours = 72.0
        batterySpecifications.chargingCurve = [0: 239.0,
                                                            64: 111.0,
                                                            72: 1.0]
        evOptions.batterySpecifications = batterySpecifications

        // Apply EV mobility service provider preferences (eMSP).
        applyEMSPPreferences(evOptions: &evOptions)

        routingOptions.evOptions = evOptions

        // Note: More EV options are available, the above shows only the minimum viable options.

        return routingOptions
    }

    private func logEVDetails(route: Route) {
        // Find inserted charging stations that are required for this route.
        // Note that this example assumes only one start waypoint and one destination waypoint.
        // By default, each route has one section.
        let additionalSectionCount = route.sections.count - 1
        if (additionalSectionCount > 0) {
            // Each additional waypoint splits the route into two sections.
            print("Number of required stops at charging stations: \(additionalSectionCount)")
        } else {
            print("Based on the provided options, the destination can be reached without a stop at a charging station.")
        }

        var sectionIndex = 0
        let sections = route.sections
        for section in sections {
            print("Estimated net energy consumption in kWh for this section: \(String(describing: section.consumptionInKilowattHours))")
            for postAction in section.postActions {
                switch postAction.action {
                    case .chargingSetup:
                    print("At the end of this section you need to setup charging for \(postAction.duration) s.")
                    break
                    case .charging:
                        print("At the end of this section you need to charge for \(postAction.duration) s.")
                    break
                    case .wait:
                        print("At the end of this section you need to wait for \(postAction.duration) s.")
                    break
                    default: fatalError("Unknown post action type.")
                }
            }

            print("Section \(sectionIndex): Estimated battery charge in kWh when leaving the departure place: \(String(describing: section.departurePlace.chargeInKilowattHours))")
            print("Section \(sectionIndex): Estimated battery charge in kWh when leaving the arrival place: \(String(describing: section.arrivalPlace.chargeInKilowattHours))")

            // Only charging stations that are needed to reach the destination are listed below.
            let depStation = section.departurePlace.chargingStation
            if depStation != nil  && !chargingStationsIDs.contains(depStation?.id ?? "-1") {
                print("Section \(sectionIndex), name of charging station: \(String(describing: depStation?.name))")
                chargingStationsIDs.append(depStation?.id ?? "-1")
                let metadata = Metadata()
                metadata.setString(key: requiredChargingMetadataKey, value: (depStation?.id ?? "-1"))
                metadata.setString(key: supplierNameMetadataKey, value: (depStation?.name ?? "NA"))
                addMapMarker(geoCoordinates: section.departurePlace.mapMatchedCoordinates, imageName: "required_charging.png", metadata: metadata)
            }

            let arrStation = section.departurePlace.chargingStation
            if arrStation != nil && !chargingStationsIDs.contains(arrStation?.id ?? "-1") {
                print("Section \(sectionIndex), name of charging station: \(String(describing: arrStation?.name))")
                chargingStationsIDs.append(arrStation?.id ?? "-1")
                let metadata = Metadata()
                metadata.setString(key: requiredChargingMetadataKey, value: (arrStation?.id ?? "-1"))
                metadata.setString(key: supplierNameMetadataKey, value: (arrStation?.name ?? "NA"))
                addMapMarker(geoCoordinates: section.arrivalPlace.mapMatchedCoordinates, imageName: "required_charging.png", metadata: metadata)
            }

            sectionIndex += 1
        }
    }

    // A route may contain several warnings, for example, when a certain route option could not be fulfilled.
    // An implementation may decide to reject a route if one or more violations are detected.
    private func logRouteViolations(route: Route) {
        let sections = route.sections
        for section in sections {
            for notice in section.sectionNotices {
                print("This route contains the following warning: \(notice.code)")
            }
        }
    }

    private func showRouteOnMap(route: Route) {
        clearMap()

        // Show route as polyline.
        let routeGeoPolyline = route.geometry
        let widthInPixels = 20.0
        let polylineColor = UIColor(red: 0, green: 0.56, blue: 0.54, alpha: 0.63)
        do {
            let routeMapPolyline =  try MapPolyline(geometry: routeGeoPolyline,
                                                    representation: MapPolyline.SolidRepresentation(
                                                        lineWidth: MapMeasureDependentRenderSize(
                                                            sizeUnit: RenderSize.Unit.pixels,
                                                            size: widthInPixels),
                                                        color: polylineColor,
                                                        capShape: LineCap.round))

            mapView.mapScene.addMapPolyline(routeMapPolyline)
            mapPolylineList.append(routeMapPolyline)
        } catch let error {
            fatalError("Failed to render MapPolyline. Cause: \(error)")
        }

        let startPoint = route.sections.first!.departurePlace.mapMatchedCoordinates
        let destination = route.sections.last!.arrivalPlace.mapMatchedCoordinates

        // Draw a circle to indicate starting point and destination.
        addCircleMapMarker(geoCoordinates: startPoint, imageName: "poi_start.png")
        addCircleMapMarker(geoCoordinates: destination, imageName: "poi_destination.png")
    }

    // Perform a search for charging stations along the found route.
    private func searchAlongARoute(route: Route) {
        let routeCorridor = GeoCorridor(polyline: route.geometry.vertices,
                                        halfWidthInMeters: Int32(200))
        let queryArea = CategoryQuery.Area(inCorridor: routeCorridor, near: mapView.camera.state.targetCoordinates)
        let placeCategory = PlaceCategory(id: PlaceCategory.businessAndServicesEvChargingStation)
        let categoryQuery = CategoryQuery(placeCategory, area: queryArea)
        let searchOptions = SearchOptions(languageCode: LanguageCode.enUs, maxItems: 30)
        if !isEVCP3 {
            enableEVChargingStationDetails()
        }
        searchEngine.searchByCategory(categoryQuery, options: searchOptions) { [weak self] searchError, items in
            guard let self = self else { return }
            if let searchError = searchError {
                print("No charging stations found along the route. Error: \(searchError)")
                return
            }
            guard let items = items else { return }
            print("Search along route found \(items.count) charging stations:")
            if self.isEVCP3 {
                self.enrichChargingStationsWithEVCP3(items)
            } else {
                self.addChargingStationsToMap(items, evLocationsByPlaceId: nil)
            }
        }
    }
    
    private func enrichChargingStationsWithEVCP3(_ items: [Place]) {
        let placeIds = items.map { $0.id }
        if placeIds.isEmpty {
            print("Skipping direct EVCP3 lookup because no HERE Place IDs are available.")
            addChargingStationsToMap(items, evLocationsByPlaceId: nil)
            return
        }

        evSearchExample?.runSearchExample(placeIds: placeIds) { [weak self] error, results in
            guard let self = self else { return }
            if let error = error, error != .noResultsFound {
                print("Direct EVCP3 lookup failed. Falling back to Place details: \(error)")
                self.addChargingStationsToMap(items, evLocationsByPlaceId: nil)
                return
            }

            var evLocationsByPlaceId = [String: EVChargingLocation]()
            for location in results ?? [] {
                evLocationsByPlaceId[location.id] = location
            }
            self.addChargingStationsToMap(items, evLocationsByPlaceId: evLocationsByPlaceId)
        }
    }

    private func addChargingStationsToMap(_ items: [Place],
                                          evLocationsByPlaceId: [String: EVChargingLocation]?) {
        for place in items {
            let details = place.details
            let metadata: Metadata
            if isEVCP3 {
                let evChargingLocation = evLocationsByPlaceId?[place.id] ?? details.evChargingLocation
                metadata = getMetadataForEVChargingLocation(place, evChargingLocation)
                if let evChargingLocation = evChargingLocation {
                    logEVCP3ChargingSpot(place, evChargingLocation)
                }
            } else {
                metadata = getMetadataForEVChargingPools(details)
            }
            var foundExistingChargingStation = false
            for mapMarker in mapMarkers {
                if let markerMetadata = mapMarker.metadata,
                   let id = markerMetadata.getString(key: requiredChargingMetadataKey),
                   id.caseInsensitiveCompare(place.id) == .orderedSame {
                    print("Insert metadata into existing charging station: This charging station was already required to reach the destination (see red charging icon).")
                    mapMarker.metadata = metadata
                    foundExistingChargingStation = true
                    break
                }
            }
            if !foundExistingChargingStation, let geoCoordinates = place.geoCoordinates {
                addMapMarker(geoCoordinates: geoCoordinates, imageName: "charging.png", metadata: metadata)
            }
        }
    }
    
    // Enable legacy Search/Browse EV charging pool details such as availability counts.
    // This custom option is independent from EVCP3 and is used only for the non-EVCP3 path.
    private func enableEVChargingStationDetails() {
        // Fetching additional charging station pool details requires a custom option call.
        if let error = searchEngine.setCustomOption(name: "browse.show", value: "ev") {
        showDialog(
            title: "Charging Station",
            message: "Failed to enableEVChargingStationDetails. ")
        } else {
            print("EV charging station availability enabled successfully.")
        }
    }

    // Completion handler to receive results for found charging stations along the route.
    func onSearchCompleted(error: SearchError?, items: [Place]?) {
        if let searchError = error {
            print("No charging stations found along the route. Error: \(searchError)")
            return
        }

        // If error is nil, it is guaranteed that the items will not be nil.
        print("Search along route found \(items!.count) charging stations:")

        for place in items ?? [] {
            let details = place.details
            let metadata = getMetadataForEVChargingPools(details)
            var foundExistingChargingStation = false

            for mapMarker in mapMarkers {
                if let markerMetadata = mapMarker.metadata,
                   let id = markerMetadata.getString(key: requiredChargingMetadataKey),
                   id.lowercased() == place.id.lowercased() {
                    print("Skipping: This charging station was already required to reach the destination (see red charging icon).")
                    mapMarker.metadata = metadata
                    foundExistingChargingStation = true
                    break
                }
            }
            if !foundExistingChargingStation {
                self.addMapMarker(geoCoordinates: place.geoCoordinates!, imageName: "charging.png", metadata: metadata)
            }
        }
    }
    
    // Conform to the TapDelegate protocol.
    func onTap(origin: Point2D) {
        let originInPixels = Point2D(x:origin.x,y:origin.y);
        let sizeInPixels = Size2D(width:1,height:1);
        let rectangle = Rectangle2D(origin: originInPixels, size: sizeInPixels);
        
        // If you do not want to specify any filter you can pass filter as NULL and all of the pickable contents will be picked.
        var filter: MapScene.MapPickFilter? = nil
        mapView.pick(filter: filter, inside: rectangle, completion:onMapItemsPicked);
    }
    
    // Completion handler to receive picked map items.
    // This method is used to pick a map marker when a user taps on a charging station icon on the map.
    // When performing a search for charging stations along the route, clicking on a charging station icon
    // will display its details, including the supplier name, connector count, availability status, last update time, etc.
    func onMapItemsPicked(mapPickResults: MapPickResult?) {
        if let mapPickResult = mapPickResults {
            // Retrieve picked map items.
            let pickMapItemsResult = mapPickResult.mapItems
            
            let mapMarkerList = pickMapItemsResult?.markers
            let listSize = mapMarkerList?.count
            
            if listSize == 0 {
                return
            }
            
            let topmostMapMarker = (mapMarkerList?[0])!
            showPickedChargingStationResults(topmostMapMarker)
        }
    }

    private func appendMetadataValue(_ details: inout [String], label: String, value: String?) {
        if let value = value, !value.isEmpty {
            details.append("\(label): \(value)")
        }
    }

    func showPickedChargingStationResults(_ mapMarker: MapMarker) {
        guard let metadata = mapMarker.metadata else {
            print("No metadata found for the picked marker.")
            return
        }
        var details: [String] = []
        if isEVCP3 {
            appendMetadataValue(&details, label: "Name", value: metadata.getString(key: nameMetadataKey))
            appendMetadataValue(&details, label: "CPO ID", value: metadata.getString(key: cpoIdMetadataKey))
            appendMetadataValue(&details, label: "Operator", value: metadata.getString(key: supplierNameMetadataKey))
            appendMetadataValue(&details, label: "Sub-Operator", value: metadata.getString(key: subOperatorNameMetadataKey))
            appendMetadataValue(&details, label: "eMSPs", value: metadata.getString(key: emspNamesMetadataKey))
            appendMetadataValue(&details, label: "Facility Types", value: metadata.getString(key: facilityTypesMetadataKey))
            appendMetadataValue(&details, label: "Parking Type", value: metadata.getString(key: parkingTypeMetadataKey))
            appendMetadataValue(&details, label: "Energy Mix", value: metadata.getString(key: energyMixMetadataKey))
            appendMetadataValue(&details, label: "Place Coordinates", value: metadata.getString(key: placeCoordinatesMetadataKey))
            appendMetadataValue(&details, label: "EVSE Count", value: metadata.getString(key: evseCountMetadataKey))
            appendMetadataValue(&details, label: "Connector Count", value: metadata.getString(key: connectorCountMetadataKey))
            appendMetadataValue(&details, label: "Tariff Count", value: metadata.getString(key: tariffCountMetadataKey))
            appendMetadataValue(&details, label: "Connector Group Count", value: metadata.getString(key: connectorGroupCountMetadataKey))
            appendMetadataValue(&details, label: "Supported Vehicle Count", value: metadata.getString(key: supportedVehicleCountMetadataKey))
            appendMetadataValue(&details, label: "Truck Restrictions", value: metadata.getString(key: truckRestrictionsMetadataKey))
            appendMetadataValue(&details, label: "Opening Hours", value: metadata.getString(key: openingHoursMetadataKey))
            appendMetadataValue(&details, label: "Last Updated", value: metadata.getString(key: lastUpdatedMetadataKey))
            appendMetadataValue(&details, label: "Restriction Count", value: metadata.getString(key: restrictionCountMetadataKey))
            appendMetadataValue(&details, label: "Support Phone Number", value: metadata.getString(key: supportPhoneNumberMetadataKey))
            appendMetadataValue(&details, label: "Time Zone", value: metadata.getString(key: timeZoneMetadataKey))
        } else {
            appendMetadataValue(&details, label: "Electronic Charging Pool Name", value: metadata.getString(key: supplierNameMetadataKey))
            appendMetadataValue(&details, label: "Connector Count", value: metadata.getString(key: connectorCountMetadataKey))
            appendMetadataValue(&details, label: "Available Connectors", value: metadata.getString(key: availableConnectorsMetadataKey))
            appendMetadataValue(&details, label: "Occupied Connectors", value: metadata.getString(key: occupiedConnectorsMetadataKey))
            appendMetadataValue(&details, label: "Out of Service Connectors", value: metadata.getString(key: outOfServiceConnectorsMetadataKey))
            appendMetadataValue(&details, label: "Reserved Connectors", value: metadata.getString(key: reservedConnectorsMetadataKey))
            appendMetadataValue(&details, label: "Last Updated", value: metadata.getString(key: lastUpdatedMetadataKey))
        }

        if !details.isEmpty {
            details.append("\n\nFor a full list of attributes please refer to the API Reference.")
            showDialog(title: "Charging station details", message: details.joined(separator: "\n"))
        } else {
            print("No relevant metadata available for charging station.")
        }
    }
    
    func getMetadataForEVChargingPools(_ placeDetails: Details) -> Metadata {
        let metadata = Metadata()
        
        if let chargingPool = placeDetails.evChargingPool {
            for station in chargingPool.chargingStations {
                if let supplierName = station.supplierName {
                    metadata.setString(key: supplierNameMetadataKey, value: supplierName)
                }
                if let connectorCount = station.connectorCount {
                    metadata.setString(key: connectorCountMetadataKey, value: "\(connectorCount)")
                }
                if let availableConnectorCount = station.availableConnectorCount {
                    metadata.setString(key: availableConnectorsMetadataKey, value: "\(availableConnectorCount)")
                }
                if let occupiedConnectorCount = station.occupiedConnectorCount {
                    metadata.setString(key: occupiedConnectorsMetadataKey, value: "\(occupiedConnectorCount)")
                }
                if let outOfServiceConnectorCount = station.outOfServiceConnectorCount {
                    metadata.setString(key: outOfServiceConnectorsMetadataKey, value: "\(outOfServiceConnectorCount)")
                }
                if let reservedConnectorCount = station.reservedConnectorCount {
                    metadata.setString(key: reservedConnectorsMetadataKey, value: "\(reservedConnectorCount)")
                }
                if let lastUpdated = station.lastUpdated {
                    metadata.setString(key: lastUpdatedMetadataKey, value: "\(lastUpdated)")
                }
            }
        }
        return metadata
    }

    // Returns metadata for EVCP3 details.
    private func getMetadataForEVChargingLocation(_ place: Place?,
                                                  _ evChargingLocation: EVChargingLocation?) -> Metadata {
        let metadata = Metadata()
        if let geoCoordinates = place?.geoCoordinates {
            metadata.setString(key: placeCoordinatesMetadataKey,
                               value: formatGeoCoordinates(geoCoordinates))
        }
        guard let evChargingLocation = evChargingLocation else {
            return metadata
        }
        var connectorCount = 0

        if let name = evChargingLocation.name {
            metadata.setString(key: nameMetadataKey, value: name)
        }
        if let cpoId = evChargingLocation.cpoID {
            metadata.setString(key: cpoIdMetadataKey, value: cpoId)
        }
        if let operatorName = evChargingLocation.evChargingOperator?.name {
            metadata.setString(key: supplierNameMetadataKey, value: operatorName)
        }
        if let subOperatorName = evChargingLocation.evChargingSubOperator?.name {
            metadata.setString(key: subOperatorNameMetadataKey, value: subOperatorName)
        }
        let emsps = evChargingLocation.eMobilityServiceProviders
        if !emsps.isEmpty {
            let emspNames = emsps.compactMap { $0.name }.joined(separator: ", ")
            metadata.setString(key: emspNamesMetadataKey, value: emspNames)
        }
        let facilityTypes = evChargingLocation.facilityTypes
        if !facilityTypes.isEmpty {
            metadata.setString(key: facilityTypesMetadataKey, value: String(describing: facilityTypes))
        }
        if let parkingType = evChargingLocation.parkingType {
            metadata.setString(key: parkingTypeMetadataKey, value: String(describing: parkingType))
        }
        if let energyMix = evChargingLocation.energyMix {
            metadata.setString(key: energyMixMetadataKey, value: String(describing: energyMix))
        }

        metadata.setString(key: evseCountMetadataKey, value: String(evChargingLocation.evses.count))
        for evse in evChargingLocation.evses {
            connectorCount += evse.connectors.count
        }
        metadata.setString(key: connectorCountMetadataKey, value: String(connectorCount))

        // Tariffs require tariffs and either evses or connectorGroups in EVSearchOptions.
        let tariffs = evChargingLocation.tariffs
        metadata.setString(key: tariffCountMetadataKey, value: String(tariffs.count))

        let connectorGroups = evChargingLocation.connectorGroups
        metadata.setString(key: connectorGroupCountMetadataKey, value: String(connectorGroups.count))

        let supportedVehicles = evChargingLocation.supportedVehicles
        metadata.setString(key: supportedVehicleCountMetadataKey, value: String(supportedVehicles.count))

        if let truckRestrictions = evChargingLocation.truckRestrictions {
            metadata.setString(key: truckRestrictionsMetadataKey, value: String(describing: truckRestrictions))
        }

        if let openingHours = evChargingLocation.openingHours {
            metadata.setString(key: openingHoursMetadataKey, value: String(describing: openingHours))
        }

        let restrictions = evChargingLocation.restrictions
        metadata.setString(key: restrictionCountMetadataKey, value: String(restrictions.count))

        if let supportPhoneNumber = evChargingLocation.supportPhoneNumber {
            metadata.setString(key: supportPhoneNumberMetadataKey, value: supportPhoneNumber)
        }

        if let timeZone = evChargingLocation.timeZone {
            metadata.setString(key: timeZoneMetadataKey, value: timeZone)
        }
        return metadata
    }

    private func logEVCP3ChargingSpot(_ place: Place, _ evChargingLocation: EVChargingLocation) {
        let coordinates = place.geoCoordinates.map(formatGeoCoordinates) ?? "unavailable"
        print("EVCP3: Charging spot placeId=\(place.id), coordinates(from Place)=\(coordinates), locationId=\(evChargingLocation.id), evses=\(evChargingLocation.evses.count), tariffs=\(evChargingLocation.tariffs.count)")
    }

    private func formatGeoCoordinates(_ geoCoordinates: GeoCoordinates) -> String {
        String(format: "%.6f, %.6f", geoCoordinates.latitude, geoCoordinates.longitude)
    }

    // Shows the reachable area for this electric vehicle from the current start coordinates and EV car options when the goal is
    // to consume 400 Wh or less (see options below).
    func showReachableArea() {
        guard
            let startGeoCoordinates = startGeoCoordinates else {
                showDialog(title: "Error", message: "Please add at least one route first.")
                return
        }

        // Clear previously added polygon area, if any.
        clearIsolines()

        // This finds the area that an electric vehicle can reach by consuming 400 Wh or less,
        // while trying to take the fastest possible route into any possible straight direction from start.
        // Note: We have specified routingOptions.evOptions.ensureReachability and routingOptions.routeOptions.optimizationMode = .fastest for EV options above.
        let calculationOptions = IsolineOptions.Calculation(rangeType: .consumptionInWattHours, rangeValues: [400])
        let isolineOptions = IsolineOptions(calculationOptions: calculationOptions,
                                            routingOptions: getEVRoutingOptions())

        isolineRoutingEngine.calculateIsoline(center: Waypoint(coordinates: startGeoCoordinates),
                                       isolineOptions: isolineOptions) { (routingError, isolines) in

            if let error = routingError {
                self.showDialog(title: "Error while calculating reachable area:", message: "\(error)")
                return
            }

            // When routingError is nil, the isolines list is guaranteed to contain at least one isoline.
            // The number of isolines matches the number of requested range values. Here we have used one range value,
            // so only one isoline object is expected.
            let isoline = isolines!.first!

            // If there is more than one polygon, the other polygons indicate separate areas, for example, islands, that
            // can only be reached by a ferry.
            for geoPolygon in isoline.polygons {
                // Show polygon on map.
                let fillColor = UIColor(red: 0, green: 0.56, blue: 0.54, alpha: 0.5)
                let mapPolygon = MapPolygon(geometry: geoPolygon, color: fillColor)
                self.mapView.mapScene.addMapPolygon(mapPolygon)
                self.mapPolygonList.append(mapPolygon)
            }
        }
    }

    func clearMap() {
        clearWaypointMapMarker()
        clearRoute()
        clearIsolines()
    }

    private func clearWaypointMapMarker() {
        for mapMarker in mapMarkers {
            mapView.mapScene.removeMapMarker(mapMarker)
        }
        mapMarkers.removeAll()
    }

    private func clearRoute() {
        for mapPolyline in mapPolylineList {
            mapView.mapScene.removeMapPolyline(mapPolyline)
        }
        mapPolylineList.removeAll()
    }

    private func clearIsolines() {
        for mapPolygon in mapPolygonList {
            mapView.mapScene.removeMapPolygon(mapPolygon)
        }
        mapPolygonList.removeAll()
    }

    private func createRandomGeoCoordinatesInViewport() -> GeoCoordinates {
        let geoBox = getMapViewGeoBox()
        let northEast = geoBox.northEastCorner
        let southWest = geoBox.southWestCorner

        let minLat = southWest.latitude
        let maxLat = northEast.latitude
        let lat = getRandom(min: minLat, max: maxLat)

        let minLon = southWest.longitude
        let maxLon = northEast.longitude
        let lon = getRandom(min: minLon, max: maxLon)

        return GeoCoordinates(latitude: lat, longitude: lon)
    }

    private func getMapViewGeoBox() -> GeoBox {
        if let cameraBoundingBox = camera.boundingBox {
            return cameraBoundingBox
        }

        // Happens when map does not fully cover the viewport, e.g. due to tilt.
        let center = getMapViewCenter()
        let delta = 0.08
        let southWestCorner = GeoCoordinates(latitude: center.latitude - delta, longitude: center.longitude - delta)
        let northEastCorner = GeoCoordinates(latitude: center.latitude + delta, longitude: center.longitude + delta)
        return GeoBox(southWestCorner: southWestCorner, northEastCorner: northEastCorner)
    }

    private func getMapViewCenter() -> GeoCoordinates {
        return mapView.camera.state.targetCoordinates
    }

    private func getRandom(min: Double, max: Double) -> Double {
        return Double.random(in: min ... max)
    }

    private func addMapMarker(geoCoordinates: GeoCoordinates, imageName: String, metadata: Metadata) {
        guard
            let image = UIImage(named: imageName),
            let imageData = image.pngData() else {
                return
        }
        let mapMarker = MapMarker(at: geoCoordinates,
                                  image: MapImage(pixelData: imageData,
                                                  imageFormat: ImageFormat.png))
        mapView.mapScene.addMapMarker(mapMarker)
        mapMarker.metadata = metadata
        mapMarkers.append(mapMarker)
    }
    
    private func addCircleMapMarker(geoCoordinates: GeoCoordinates, imageName: String) {
        guard
            let image = UIImage(named: imageName),
            let imageData = image.pngData() else {
                return
        }
        let mapMarker = MapMarker(at: geoCoordinates,
                                  image: MapImage(pixelData: imageData,
                                                  imageFormat: ImageFormat.png))
        mapView.mapScene.addMapMarker(mapMarker)
        mapMarkers.append(mapMarker)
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
    
    // Logs estimated energy consumption by EV vehicle per span.
    private func logSpanConsumption(route: Route) {
        var sectionIndex = 0
        for section in route.sections {
            var spanIndex = 0
            for span in section.spans {
                if let kWh = span.consumptionInKilowattHours {
                    print("EVSpan: Section \(sectionIndex) span \(spanIndex) consumption: \(String(format: "%.3f", kWh)) kWh")
                } else {
                    print("EVSpan: Section \(sectionIndex) span \(spanIndex) consumption: n/a")
                }
                spanIndex += 1
            }
            sectionIndex += 1
        }
    }

    // Logs remaining EV battery charge at the end of each route's section
    // and verifies the vehicle reachability to the destination.
    private func logSectionArrivalCharge(route: Route) {
        var sectionIndex = 0
        var lastSectionArrivalChargeKWh: Double?

        for routeSection in route.sections {
            let remainingChargeAtArrivalKWh = routeSection.arrivalPlace.chargeInKilowattHours

            if let charge = remainingChargeAtArrivalKWh {
                print("EVArrival: Section \(sectionIndex): remaining charge upon arrival = \(String(format: "%.2f", charge)) kWh")
                lastSectionArrivalChargeKWh = charge
            } else {
                print("EVArrival: Section \(sectionIndex): remaining charge upon arrival not available")
            }
            sectionIndex += 1
        }

        if let finalCharge = lastSectionArrivalChargeKWh {
            print("EVArrival: Final destination arrival charge = \(String(format: "%.2f", finalCharge)) kWh")
            if finalCharge < 0.0 {
                print("EVArrival: Destination not reachable with the current battery configuration.")
            }
        } else {
            print("EVArrival: No arrival charge data available for any section in this route.")
        }
    }

    // Verify and log whether the user-defined charging stop was included, adjusted,
    // or omitted in the calculated route based on reachability and optimization.
    private func verifyAndLogPlannedStopOutcome(route: Route) {
        if lastPlannedChargingStopWaypoint == nil {
            print("EVChargingStop: No user-planned charging stop to verify.")
            return
        }

        let coordinateMatchRadiusMeters = 200.0
        var isStopIncludedInRoute = false
        var matchedChargingStationName: String?

        let plannedStopCoordinates = lastPlannedChargingStopWaypoint!.coordinates

        for routeSection in route.sections {
            if let departureStation = routeSection.departurePlace.chargingStation {
                let departureStationCoordinates = routeSection.departurePlace.mapMatchedCoordinates
                if departureStationCoordinates.distance(to: plannedStopCoordinates) <= coordinateMatchRadiusMeters {
                    isStopIncludedInRoute = true
                    matchedChargingStationName = departureStation.name
                    break
                }
            }

            if let arrivalStation = routeSection.arrivalPlace.chargingStation {
                let arrivalStationCoordinates = routeSection.arrivalPlace.mapMatchedCoordinates
                if arrivalStationCoordinates.distance(to: plannedStopCoordinates) <= coordinateMatchRadiusMeters {
                    isStopIncludedInRoute = true
                    matchedChargingStationName = arrivalStation.name
                    break
                }
            }
        }

        if isStopIncludedInRoute {
            let suffix = matchedChargingStationName != nil ? " (≈ \(matchedChargingStationName!))." : "."
            print("EVChargingStop: User-defined charging stop was included in the calculated route\(suffix)")
            print("EVChargingStop: Verification result: Stop successfully matched within \(coordinateMatchRadiusMeters) meters.")
        } else {
            print("EVChargingStop: User-defined charging stop was adjusted or replaced during route optimization.")
            print("EVChargingStop: Verification result: Planned stop coordinates did not match any charging station within \(coordinateMatchRadiusMeters) meters.")
        }
    }
}
