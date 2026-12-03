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

package com.here.sdk.examples.venues;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.ToggleButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.here.sdk.core.Anchor2D;
import com.here.sdk.core.GeoCoordinates;
import com.here.sdk.core.Point2D;
import com.here.sdk.core.engine.AuthenticationMode;
import com.here.sdk.core.engine.SDKNativeEngine;
import com.here.sdk.core.engine.SDKOptions;
import com.here.sdk.core.errors.InstantiationErrorException;
import com.here.sdk.gestures.TapListener;
import com.here.sdk.mapview.MapError;
import com.here.sdk.mapview.MapFeatures;
import com.here.sdk.mapview.MapMeasure;
import com.here.sdk.mapview.MapScheme;
import com.here.sdk.mapview.MapView;
import com.here.sdk.venue.VenueEngine;
import com.here.sdk.venue.control.Venue;
import com.here.sdk.venue.control.VenueErrorCode;
import com.here.sdk.venue.control.VenueInfoListListener;
import com.here.sdk.venue.control.VenueMap;
import com.here.sdk.venue.control.VenueSelectionListener;
import com.here.sdk.venue.data.VenueGeometry;
import com.here.sdk.venue.data.VenueInfo;
import com.here.sdk.venue.data.VenueModel;
import com.here.sdk.venue.service.VenueMapListener;
import com.here.sdk.venue.service.VenueService;
import com.here.sdk.venue.service.VenueServiceInitStatus;
import com.here.sdk.venue.service.VenueServiceListener;
import com.here.sdk.venue.style.VenueStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.here.sdk.units.core.utils.EnvironmentLogger;
import com.here.sdk.units.core.utils.PermissionsRequestor;

public class MainActivity extends AppCompatActivity {

    private EnvironmentLogger environmentLogger = new EnvironmentLogger();
    private static final String TAG = MainActivity.class.getSimpleName();
    private PermissionsRequestor permissionsRequestor;
    private MapView mapView;
    private VenueEngine venueEngine;
    private DrawingSwitcher drawingSwitcher;
    private LevelSwitcher levelSwitcher;
    private VenueTapController venueTapController;
    private Integer[] venueInfoListItems;
    private int selectedVenueId;

    private RecyclerView recyclerView;
    private LinearLayout bottomSheet;
    private BottomSheetBehavior sheetBehavior;

    private View dragHandle;
    private EditText venue_search;
    private List<VenueInfo> venueInfo = new ArrayList<>();
    private List<VenueGeometry> geometryList;
    private Boolean mapLoadDone = false;
    private ImageButton drawingButton;
    private ListView drawingList;
    private LinearLayout header;
    private ImageButton backButton;
    private ImageView cancle_text;
    private TextView venueName;
    private ProgressBar progressBar, progressBarBottom;
    private ToggleButton topologyButton;

    // Set value for hrn with your platform catalog HRN value if you want to load non default collection.
    private String HRN = "YOUR_CATALOG_HRN";

    //Label text preference as per user choice
    private final List<String> labelPref = Arrays.asList("OCCUPANT_NAMES", "SPACE_NAME", "INTERNAL_ADDRESS");

    private Insets[] lastInset = {Insets.NONE};

    private int initialPeekHeight;

    // Watermark positioning constants
    private static final double WATERMARK_HORIZONTAL_POS = 0.0;
    private static final double WATERMARK_INITIAL_VERTICAL_POS = 0.84;
    private static final double WATERMARK_MIN_VERTICAL = 0.5;
    private static final double WATERMARK_SHEET_GAP = 0.08;

    private IndoorRoutingUIController routingController;

    private void initializeHERESDK() {
        // Set your credentials for the HERE SDK.
        String accessKeyID = "VENUE_ACCESS_KEY_ID";
        String accessKeySecret = "VENUE_ACCESS_KEY_SECRET";
        AuthenticationMode authenticationMode = AuthenticationMode.withKeySecret(accessKeyID, accessKeySecret);
        SDKOptions options = new SDKOptions(authenticationMode);
        try {
            Context context = this;
            SDKNativeEngine.makeSharedInstance(context, options);
        } catch (InstantiationErrorException e) {
            throw new RuntimeException("Initialization of HERE SDK failed: " + e.error.name());
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Log application and device details.
        // It expects a string parameter that describes the application source language.
        environmentLogger.logEnvironment("Java");

        // Usually, you need to initialize the HERE SDK only once during the lifetime of an application.
        initializeHERESDK();

        setContentView(R.layout.activity_main);

        // Get a MapView instance from the layout.
        mapView = findViewById(R.id.map_view);
        mapView.onCreate(savedInstanceState);

        // Get UI elements for selection venue by id.
        progressBar = findViewById(R.id.progress_bar);
        progressBarBottom = findViewById(R.id.progress_bar_bottom);
        drawingButton = findViewById(R.id.drawing_switcher_button);
        drawingList = findViewById(R.id.drawingList);
        drawingSwitcher = new DrawingSwitcher(this, drawingButton, drawingList, mapView);

        // Get drawing and level UI switchers.
        levelSwitcher = findViewById(R.id.level_switcher);

        handleAndroidPermissions();

        recyclerView = findViewById(R.id.VenueListView);
        bottomSheet = findViewById(R.id.bottomSheet);
        View bottomSheetContainer = findViewById(R.id.bottomSheetUI);
        sheetBehavior = BottomSheetBehavior.from(bottomSheet);
        dragHandle = findViewById(R.id.dragHandle);
        venue_search = findViewById(R.id.SearchBar);
        cancle_text = findViewById(R.id.cancleText);

        // apply insets to bottomSheet and after that this inset should not go
        // to child UI. Also store the insets values, to be used when slide/state
        // changes for bottom sheet. Also returning WindowInsetsCompat.CONSUMED,
        // this means, now insets are applied, no need to apply to child UI.
        ViewCompat.setOnApplyWindowInsetsListener(bottomSheet, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            lastInset[0] = sys;
            v.setPadding(sys.left, 0, sys.right, sys.bottom);

            return WindowInsetsCompat.CONSUMED;
        });


        // apply insets to progressBar and after that this inset should not go
        // to child UI.
        ViewCompat.setOnApplyWindowInsetsListener(progressBar, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(sys.left, 0, sys.right, 0);
            return WindowInsetsCompat.CONSUMED;
        });

        //To calculate peek height of bottom sheet, once bottom sheet is
        // attached to main view then only calculate otherwise we may not
        // get the correct height. That's why we are doing it using new
        // Runnable inside post.
        bottomSheet.post(new Runnable() {
            @Override
            public void run() {
                ViewGroup.MarginLayoutParams dragHandleLp =
                        (ViewGroup.MarginLayoutParams) dragHandle.getLayoutParams();
                ViewGroup.MarginLayoutParams venueSearchLp =
                        (ViewGroup.MarginLayoutParams) venue_search.getLayoutParams();

                // As we need to show the search bar + hook initially
                // so to calculate the peekHeight, we need to include
                // dragHandle height, search bar height, top margin of
                // drag handle, top and bottom margin of search bar.
                // As insets are already applied to bottomSheet, so
                // adding the top and bottom padding. Any changes at
                // UI side, need to change here accordingly.
                initialPeekHeight = 0;
                initialPeekHeight += dragHandle.getMeasuredHeight();
                initialPeekHeight += venue_search.getMeasuredHeight();
                initialPeekHeight += dragHandleLp.topMargin;
                initialPeekHeight += venueSearchLp.topMargin;
                initialPeekHeight += venueSearchLp.bottomMargin;
                initialPeekHeight += bottomSheet.getPaddingTop();
                initialPeekHeight += bottomSheet.getPaddingBottom();
                sheetBehavior.setPeekHeight(initialPeekHeight, false);
                sheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
                recyclerView.setVisibility(View.GONE);

                Log.d(TAG, "Initial PeekHeight of BottomSheet=" + initialPeekHeight);
                // Save initial peek height, to be used after peekHeight is set to 0.
                initialPeekHeight = sheetBehavior.getPeekHeight();
            }
        });


        cancle_text.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                venue_search.setText("");
                cancle_text.setVisibility(View.GONE);
            }
        });
        venue_search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {

            }

            @Override
            public void onTextChanged(CharSequence c, int i, int i1, int i2) {
                if(sheetBehavior.getState() != BottomSheetBehavior.STATE_EXPANDED)
                    sheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                cancle_text.setVisibility(View.VISIBLE);
                String s = c != null? c.toString() : "";
                s = s.trim();
                if(s.isEmpty()) {
                    cancle_text.setVisibility(View.GONE);
                }
                if(mapLoadDone == false)
                    filterVenues(s);
                else
                    filterSpaces(s);
            }

            @Override
            public void afterTextChanged(Editable editable) {

            }
        });
        header = findViewById(R.id.header);
        backButton = findViewById(R.id.backButton);
        venueName = findViewById(R.id.VenueName);
        header.setVisibility(View.GONE);
        backButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if(mapLoadDone) {
                    routingController.onBackButtonClickOnVenue();
                    removeVenue();
                }
            }
        });
        recyclerView.setVisibility(View.GONE);
        progressBarBottom.setVisibility(View.VISIBLE);
        topologyButton = findViewById(R.id.topologyButton);
        topologyButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                    if (topologyButton.isChecked()) {
                        venueEngine.getVenueMap().getSelectedVenue().setTopologyVisible(true);
                    } else {
                        venueEngine.getVenueMap().getSelectedVenue().setTopologyVisible(false);
                        venueTapController.deselectTopolgy();
                    }
            }
        });

        sheetBehavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull View bottomSheet, int newState) {
                if (newState == BottomSheetBehavior.STATE_EXPANDED) {
                    // when sheet is expanded, no need of drag handle
                    dragHandle.setVisibility(View.GONE);
                    recyclerView.setAlpha(1f);
                    // show cursor in venue_search.
                    venue_search.setCursorVisible(true);
                } else {
                    // when sheet is collapsed, make drag handle visible
                    dragHandle.setVisibility(View.VISIBLE);
                    // hide cursor in venue_search.
                    venue_search.setCursorVisible(false);
                    // fade recycler view when sheet is collapsed in case of Venue list
                    if (recyclerView.getAdapter() instanceof VenueAdapter) {
                        recyclerView.setAlpha(0f);
                    } else {
                        recyclerView.setAlpha(1f);
                    }
                }
            }

            @Override
            public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                // fade handle as you slide
                dragHandle.setAlpha(1f - slideOffset);

                int top = (int) (lastInset[0].top * Math.max(0, slideOffset));
                // this make sure that when expanded, topInset is applied to
                // bottom sheet, so it should not go behind top bar.
                bottomSheetContainer.setPadding(
                        bottomSheetContainer.getPaddingLeft(),
                        top,
                        bottomSheetContainer.getPaddingRight(),
                        bottomSheetContainer.getPaddingBottom()
                );

                // fade recycler view as you slide in case of Venue list
                if ((recyclerView.getAdapter() instanceof VenueAdapter) ||
                        (recyclerView.getAdapter() == null)) {
                    recyclerView.setAlpha(Math.max(0f, Math.min(1f, slideOffset)));
                } else {
                    recyclerView.setAlpha(1f);
                }

                // Move watermark to stay just above the bottom sheet's top edge.
                // Use the actual pixel position of the sheet relative to the MapView.
                updateWatermarkPosition(bottomSheet);
            }
        });

        // Expand sheet when search bar is clicked
        venue_search.setOnClickListener(v -> {
            if (sheetBehavior.getState() != BottomSheetBehavior.STATE_EXPANDED) {
                sheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });

        // Expand sheet when search bar is focused
        venue_search.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && sheetBehavior.getState() != BottomSheetBehavior.STATE_EXPANDED) {
                sheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });
    }

    private void filterSpaces(String s) {
        recyclerView.setAdapter(null);
        List<VenueGeometry> list = new ArrayList<>();
        Log.d(TAG, "Geometries size: " + geometryList.size());
        for (VenueGeometry geometry : geometryList) {
            String spaceName = geometry.getName().isEmpty() ? geometry.getIdentifier() : geometry.getName();
            if (spaceName.toLowerCase().contains(s.toLowerCase()) || geometry.getLevel().getName().toLowerCase().contains(s.toLowerCase())
                    || (geometry.getInternalAddress() != null ? geometry.getInternalAddress().getAddress() : "").toLowerCase().contains(s.toLowerCase())) {
                list.add(geometry);
            }
        }
        if (!list.isEmpty()) {
            recyclerView.setAdapter(new SpaceAdapter(getApplicationContext(), list, this));
            // set fade to 1 in case of space list
            recyclerView.setAlpha(1f);
        }
    }

    private void filterVenues(String s) {
        recyclerView.setAdapter(null);
        List<VenueInfo> list = new ArrayList<>();
        for (VenueInfo venue : venueInfo) {
            if(venue.getVenueName().toLowerCase().contains(s.toLowerCase()) || (Integer.toString(venue.getVenueId())).contains(s)) {
                list.add(venue);
            }
        }
        if(!list.isEmpty()) {
            recyclerView.setAdapter(new VenueAdapter(getApplicationContext(), list, this));
            // set fade to 1 in case of Venue is filtered
            recyclerView.setAlpha(1f);
        }
    }

    private void handleAndroidPermissions() {
        permissionsRequestor = new PermissionsRequestor(this);
        permissionsRequestor.request(new PermissionsRequestor.ResultListener(){

            @Override
            public void permissionsGranted() {
                loadMapScene();
            }

            @Override
            public void permissionsDenied() {
                Log.e(TAG, "Permissions denied by user.");
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        permissionsRequestor.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    private void loadMapScene() {
        // Load a scene from the HERE SDK to render the map with a map scheme.
        mapView.getMapScene().loadScene(MapScheme.NORMAL_DAY, mapError -> {
            if (mapError == MapError.OPERATION_CANCELLED) {
                return;
            }
            if (mapError == null) {
                setWatermark();
                double distanceInMeters = 1000 * 10;
                MapMeasure mapMeasureZoom = new MapMeasure(MapMeasure.Kind.DISTANCE_IN_METERS, distanceInMeters);
                mapView.getCamera().lookAt(
                        new GeoCoordinates(52.530932, 13.384915), mapMeasureZoom);

                // Hide the extruded building layer, so that it does not overlap with the venues.
                List<String> mapFeatures = new ArrayList<>();
                mapFeatures.add(MapFeatures.EXTRUDED_BUILDINGS);
                mapFeatures.add(MapFeatures.LANDMARKS);
                mapView.getMapScene().disableFeatures(mapFeatures);

                // Create a venue engine object. Once the initialization is done, a callback
                // will be called.
                try {
                    venueEngine = new VenueEngine(this ::onVenueEngineInitCompleted);
                } catch (InstantiationErrorException e) {
                    Log.e(TAG, "SDK Engine instantiation failed");
                    e.printStackTrace();
                }
            } else {
                Log.d(TAG, "Loading map failed: mapError: " + mapError.name());
            }
        });
    }

    AdapterView.OnItemSelectedListener onVenueInfoListSelectedListener =
            new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    selectedVenueId = (int) parent.getItemAtPosition(position);
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                    Log.e(TAG, "Nothing Selected");
                }
            };

    private void onVenueEngineInitCompleted() {
        // Get VenueService and VenueMap objects.
        VenueService service = venueEngine.getVenueService();
        VenueMap venueMap = venueEngine.getVenueMap();

        // Add needed listeners.
        service.add(serviceListener);
        service.add(venueMapListener);
        venueMap.add(venueSelectionListener);
        venueMap.add(venueInfoListListener);

        routingController = new IndoorRoutingUIController(venueEngine, mapView, this);
        routingController.setVenueMap(venueMap);

        // Create a venue tap controller and connect VenueMap to it.
        venueTapController = new VenueTapController(venueEngine, mapView, this, sheetBehavior, recyclerView);
        venueTapController.setRoutingController(routingController);
        venueTapController.setVenueMap(venueMap);

        // Set a tap listener.
        mapView.getGestures().setTapListener(tapListener);

        // Connect VenueMap to switchers, to control selected drawing and level in the UI.
        drawingSwitcher.setVenueMap(venueMap);
        levelSwitcher.setVenueMap(venueMap);

        // Start VenueEngine. Once authentication is done, the authentication callback
        // will be triggered. Afterwards, VenueEngine will start VenueService. Once VenueService
        // is initialized, VenueServiceListener.onInitializationCompleted method will be called.
        venueEngine.start((authenticationError, authenticationData) -> {
            if (authenticationError != null) {
                String reason;
                switch (authenticationError) {
                case INVALID_PARAMETER:
                    reason = "Invalid parameter received";
                    break;
                case AUTHENTICATION_FAILED:
                    reason = "Authentication failed. Check your credentials.";
                    break;
                case NO_CONNECTION:
                    reason = "No network connection";
                    break;
                case OPERATION_AFTER_DISPOSE:
                    reason = "Operation invoked after SDK engine was disposed";
                    break;
                default:
                    reason = "Unknown authentication error";
                    break;
                }
                Log.e(TAG, "Failed to authenticate, reason: " + reason);
                runOnUiThread(() -> {
                    progressBarBottom.setVisibility(View.GONE);
                    AlertHandler alert = new AlertHandler(this, reason);
                    alert.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                    alert.getWindow().setGravity(Gravity.TOP);
                    alert.show();
                });
            }
        });

        if ((HRN != "") && (HRN != "YOUR_CATALOG_HRN")) {
            // Set platform catalog HRN
            service.setHrn(HRN);
        }

        // Set label text preference
        service.setLabeltextPreference(labelPref);
        service.loadTopologies();
    }

    // Listener for the VenueService event.
    private final VenueServiceListener serviceListener = new VenueServiceListener() {
        @Override
        public void onInitializationCompleted(@NonNull VenueServiceInitStatus result) {
            if (result == VenueServiceInitStatus.ONLINE_SUCCESS) {
                try{
                    venueEngine.getVenueMap().getVenueInfoListAsync(MainActivity.this ::onVenueLoadError);
                    progressBarBottom.setVisibility(View.VISIBLE);
                }
                catch (Exception e) {
                    Log.d(TAG, e.toString());
                }

                // Enable button for venue selection. From this moment the venue loading
                // is available.
            } else {
                Log.e(TAG, "Failed to initialize venue service.");
            }
        }

        @Override
        public void onVenueServiceStopped() {}
    };

    // Listener for the venue info list
    private final VenueInfoListListener venueInfoListListener = new VenueInfoListListener() {
        @Override
        public void onVenueInfoListLoad(@NonNull final List<VenueInfo> venueInfoList) {
            venueInfo = venueInfoList;
            recyclerView.setLayoutManager(new LinearLayoutManager(MainActivity.this));
            recyclerView.setAdapter(new VenueAdapter(MainActivity.this, venueInfo, MainActivity.this));
            recyclerView.setVisibility(View.VISIBLE);
            if(sheetBehavior.getState() == BottomSheetBehavior.STATE_COLLAPSED) {
                // set fade to 0 in case of venue list
                recyclerView.setAlpha(0f);
            }
            progressBarBottom.setVisibility(View.GONE);
        }
    };

    // Listener for the venue loading event.
    private final VenueMapListener venueMapListener = new VenueMapListener() {
        @Override
        public void onGetVenueCompleted(String venueIdentifier, @Nullable VenueModel venueModel, boolean b, @Nullable VenueStyle venueStyle) {
            progressBar.setVisibility(View.GONE);
            if (venueModel == null) {
                Log.e(TAG, "Failed to load the venue: " + venueIdentifier);
            } else {
                mapLoadDone = true;
                mapView.getCamera().zoomTo(18);
                setWatermark();
                geometryList = venueModel.getGeometries();
                venueTapController.setGeometries(geometryList);
                recyclerView.setAdapter(new SpaceAdapter(getApplicationContext(), geometryList, MainActivity.this));
                // set fade to 1 when new venue is loaded
                recyclerView.setAlpha(1f);
                venue_search.setHint("Search for Spaces");
                String venue_name = "";
                for(VenueInfo venue : venueInfo) {
                    if(venue.getVenueIdentifier().equals(venueIdentifier))
                        venue_name = venue.getVenueName();
                }
                venueName.setText(venue_name);
                header.setVisibility(View.VISIBLE);
            }
        }
    };

    // Listener for the venue selection event.
    private final VenueSelectionListener venueSelectionListener =
            (deselectedVenue, selectedVenue) -> {
                if (selectedVenue != null) {
                    VenueModel venueModel = selectedVenue.getVenueModel();
                    // Move camera to the selected venue.
                    GeoCoordinates venueCenter = venueModel.getCenter();
                    double distanceInMeters = 500;
                    MapMeasure mapMeasureZoom = new MapMeasure(MapMeasure.Kind.DISTANCE_IN_METERS, distanceInMeters);
                    mapView.getCamera().lookAt(
                            new GeoCoordinates(venueCenter.latitude, venueCenter.longitude),
                            mapMeasureZoom);
                    setWatermark();

                    // Venue selection is done, enable back the button for the venue selection
                    // to be able to select another venue.
                    progressBar.setVisibility(View.GONE);
                    mapLoadDone = true;
                    geometryList = venueModel.getGeometries();
                    venueTapController.setGeometries(geometryList);
                    recyclerView.setAdapter(new SpaceAdapter(getApplicationContext(), geometryList, MainActivity.this));
                    venue_search.setHint("Search for Spaces");
                    // set fade to 1 when space list is filled
                    recyclerView.setAlpha(1f);
                    String venue_name = "";
                    for(VenueInfo venue : venueInfo) {
                        if(venue.getVenueIdentifier().equals(venueModel.getIdentifier()))
                            venue_name = venue.getVenueName();
                    }
                    venueName.setText(venue_name);
                    header.setVisibility(View.VISIBLE);
                    if(!selectedVenue.getVenueModel().getTopologies().isEmpty())
                        topologyButton.setVisibility(View.VISIBLE);
                    else
                        topologyButton.setVisibility((View.GONE));
                }
            };

    public void onVenueLoadError(VenueErrorCode venueLoadError) {
        String errorMsg;
        switch (venueLoadError) {
            case NO_NETWORK:
                errorMsg = "The device has no internet connectivity";
                break;
            case NO_META_DATA_FOUND:
                errorMsg = "Meta data not present in platform collection catalog";
                break;
            case HRN_MISSING:
                errorMsg = "HRN not provided. Please insert HRN";
                break;
            case HRN_MISMATCH:
                errorMsg = "HRN does not match with Auth key & secret";
                break;
            case NO_DEFAULT_COLLECTION:
                errorMsg = "Default collection missing from platform collection catalog";
                break;
            case MAP_ID_NOT_FOUND:
                errorMsg = "Map ID requested is not part of the default collection";
                break;
            case MAP_DATA_INCORRECT:
                errorMsg = "Map data in collection is wrong";
                break;
            case INTERNAL_SERVER_ERROR:
                errorMsg = "Internal Server Error";
                break;
            case SERVICE_UNAVAILABLE:
                errorMsg = "Requested service is not available currently. Please try after some time";
                break;
            case NO_MAP_IN_COLLECTION:
                errorMsg = "No maps available in the collection";
                break;
            default:
                errorMsg = "Unknown Error encountered";
        }

        AlertHandler alert = new AlertHandler(this, errorMsg);
        alert.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        alert.getWindow().setGravity(Gravity.TOP);
        alert.show();
    }

    void setWatermark()
    {
        Anchor2D anchor = new Anchor2D(WATERMARK_HORIZONTAL_POS, WATERMARK_INITIAL_VERTICAL_POS);
        Point2D offset = new Point2D(0, 0);
        mapView.setWatermarkLocation(anchor, offset);
    }

    /**
     * Repositions the watermark above the venue bottom sheet's current top edge.
     * The bottom sheet's peek height can be changed programmatically (e.g. when a space is
     * selected). In that case the sheet grows without firing onSlide, so the watermark must be
     * repositioned explicitly. The update is posted so it runs after the sheet has been laid out
     * at its new height.
     */
    public void updateWatermarkForVenueSheet() {
        bottomSheet.post(() -> updateWatermarkPosition(bottomSheet));
    }

    /**
     * Repositions the watermark to stay just above the given overlay view's top edge.
     * Uses the actual pixel position of the view relative to the MapView for accuracy.
     */
    public void updateWatermarkPosition(View overlayView) {
        int mapViewHeight = mapView.getHeight();
        if (mapViewHeight <= 0) return;

        // Get the overlay view's top Y in the window coordinate space.
        int[] sheetLocation = new int[2];
        overlayView.getLocationInWindow(sheetLocation);
        int sheetTopY = sheetLocation[1];

        // Get the MapView's top Y in the window coordinate space.
        int[] mapLocation = new int[2];
        mapView.getLocationInWindow(mapLocation);
        int mapTopY = mapLocation[1];

        // Sheet's top position relative to the MapView (in pixels from MapView top).
        int sheetTopInMap = sheetTopY - mapTopY;

        // Convert to a normalized vertical position within the MapView [0, 1].
        // Subtract a gap in pixels (WATERMARK_SHEET_GAP * mapViewHeight) so the
        // watermark sits above the sheet edge rather than right at it.
        double gapPx = WATERMARK_SHEET_GAP * mapViewHeight;
        double watermarkYPx = sheetTopInMap - gapPx;
        double watermarkVertical = watermarkYPx / mapViewHeight;

        // Clamp: never above half screen (0.5), never below initial position (0.84).
        watermarkVertical = Math.max(WATERMARK_MIN_VERTICAL,
                Math.min(WATERMARK_INITIAL_VERTICAL_POS, watermarkVertical));

        mapView.setWatermarkLocation(
                new Anchor2D(WATERMARK_HORIZONTAL_POS, watermarkVertical),
                new Point2D(0, 0)
        );
    }

    // Hide a keyboard.
    public void hideKeyboard() {
        try {
            InputMethodManager imm =
                    (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            View focusView = getCurrentFocus();
            if (imm != null && focusView != null) {
                imm.hideSoftInputFromWindow(focusView.getWindowToken(), 0);
            }
        } catch (Exception e) {
            Log.d(TAG, e.toString());
        }
    }

    // Tap listener for MapView
    private final TapListener tapListener = origin -> {
        // If routing menu in bottom sheet is active, then redirect to it.
        if (routingController.isRoutingMenuActiveInBottomSheet()) {
            routingController.onTap(origin);
        } else {
            // Redirect the event to the venue tap controller.
            venueTapController.onTap(origin);
        }
    };

    @Override
    protected void onPause() {
        super.onPause();
        mapView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapView.onResume();
    }

    @Override
    protected void onDestroy() {
        if (mapView != null) {
            mapView.getGestures().setTapListener(null);
            mapView.getGestures().setLongPressListener(null);
        }
        if(venueEngine != null) {
            VenueService service = venueEngine.getVenueService();
            VenueMap venueMap = venueEngine.getVenueMap();
            // remove added listeners
            service.remove(serviceListener);
            service.remove(venueMapListener);
            venueMap.remove(venueSelectionListener);
            venueMap.remove(venueInfoListListener);
            venueEngine.destroy();
        }
        mapView.onDestroy();
        disposeHERESDK();
        mapLoadDone = false;
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        mapView.onSaveInstanceState(outState);
        super.onSaveInstanceState(outState);
    }

    private void disposeHERESDK() {
        // Free HERE SDK resources before the application shuts down.
        // Usually, this should be called only on application termination.
        // Afterwards, the HERE SDK is no longer usable unless it is initialized again.
        SDKNativeEngine sdkNativeEngine = SDKNativeEngine.getSharedInstance();
        if (sdkNativeEngine != null) {
            sdkNativeEngine.dispose();
            // For safety reasons, we explicitly set the shared instance to null to avoid situations,
            // where a disposed instance is accidentally reused.
            SDKNativeEngine.setSharedInstance(null);
        }
        mapLoadDone = false;
    }

    private void removeVenue() {
        venueTapController.setGeometries(null);
        recyclerView.setAdapter(null);
        recyclerView.setAdapter(new VenueAdapter(getApplicationContext(), venueInfo, this));
        // set fade to 0 in case of venue list
        recyclerView.setAlpha(0f);
        mapLoadDone = false;
        venue_search.setHint("Search for Venues");
        loadBaseMap();
        header.setVisibility(View.GONE);
        topologyButton.setVisibility(View.GONE);
        levelSwitcher.setVisible(false);
        drawingSwitcher.setVisible(false);
        VenueMap venueMap = venueEngine.getVenueMap();
        venueMap.removeVenue(venueMap.getSelectedVenue());
    }

    private void loadBaseMap() {
        // Load a scene from the HERE SDK to render the map with a map scheme.
        mapView.getMapScene().loadScene(MapScheme.NORMAL_DAY, mapError -> {
            if (mapError == MapError.OPERATION_CANCELLED) {
                return;
            }
            if (mapError == null) {
                setWatermark();
                double distanceInMeters = 1000 * 10;
                MapMeasure mapMeasureZoom = new MapMeasure(MapMeasure.Kind.DISTANCE_IN_METERS, distanceInMeters);
                mapView.getCamera().lookAt(
                        new GeoCoordinates(52.530932, 13.384915), mapMeasureZoom);

                // Hide the extruded building layer, so that it does not overlap with the venues.
                List<String> mapFeatures = new ArrayList<>();
                mapFeatures.add(MapFeatures.EXTRUDED_BUILDINGS);
                mapFeatures.add(MapFeatures.LANDMARKS);
                mapView.getMapScene().disableFeatures(mapFeatures);
            } else {
                Log.d(TAG, "Loading map failed: mapError: " + mapError.name());
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (routingController.handleBackPressed()) {
            return;
        }

        if (sheetBehavior.getState() == BottomSheetBehavior.STATE_EXPANDED) {
            sheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        } else if (mapLoadDone) {
            removeVenue();
        } else {
            super.onBackPressed();
        }
    }

    public void onVenueItemClicked(VenueInfo venueInfo) {
        progressBar.setVisibility(View.VISIBLE);
        try {
            // Try to parse a venue id.
            final String venueIdentifier = venueInfo.getVenueIdentifier();
            VenueMap venueMap = venueEngine.getVenueMap();
            Venue selectedVenue = venueMap.getSelectedVenue();
            hideKeyboard();
            if (selectedVenue == null || !selectedVenue.getVenueModel().getIdentifier().equals(venueIdentifier)) {
                // Select a venue by id.
                venueMap.selectVenueAsync(venueIdentifier, this::onVenueLoadError);
            }
            if(sheetBehavior.getState() != BottomSheetBehavior.STATE_COLLAPSED)
                sheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
            venue_search.setText("");
        } catch (Exception e) {
            Log.d(TAG, "No Maps Found. " + e.toString());
        }
    }

    public void onSpaceItemClicked(VenueGeometry venueGeometry) {
        venue_search.setText("");
        venueTapController.selectGeometry(venueGeometry, venueGeometry.getCenter(), true);
        if(sheetBehavior.getState() != BottomSheetBehavior.STATE_COLLAPSED)
            sheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
    }

    public int getInitialPeekHeight() {
        return initialPeekHeight;
    }

    public void setVenueBottomSheetToHide(boolean val) {
        sheetBehavior.setHideable(val);
        sheetBehavior.setState(val ? BottomSheetBehavior.STATE_HIDDEN : BottomSheetBehavior.STATE_COLLAPSED);
    }

    public void showProgressBarOnMap(boolean val) {
        progressBar.setVisibility(val ? View.VISIBLE : View.GONE);
    }

    public void hideTopologyButtonOnMap(boolean val) {
        if (topologyButton.isChecked() && val) {
            venueEngine.getVenueMap().getSelectedVenue().setTopologyVisible(false);
            venueTapController.deselectTopolgy();
            topologyButton.setChecked(false);
        }
        topologyButton.setVisibility(val ? View.GONE : View.VISIBLE);
    }
}
