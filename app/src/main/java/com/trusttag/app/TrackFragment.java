package com.trusttag.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.SmsManager;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

/**
 * TrackFragment — shows current location, supports live updates and SOS SMS,
 * handles runtime permission flows (including "Don't ask again").
 *
 * Paste this file to: app/src/main/java/com/trusttag/app/TrackFragment.java
 * Make sure you have these in AndroidManifest.xml:
 *   <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
 *   <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
 *   <uses-permission android:name="android.permission.SEND_SMS" />
 *
 * Also ensure dependency:
 * implementation("com.google.android.gms:play-services-location:21.0.1")
 */
public class TrackFragment extends Fragment {

    private static final String PREFS_NAME = "trusttag_prefs";
    private static final String KEY_EMERGENCY = "emergency_number";

    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private LocationRequest locationRequest;

    private TextView tvLocation, tvStatus;
    private Button btnGetLocation, btnStartUpdates, btnStopUpdates, btnSOS;

    // Permission launchers using Activity Result API
    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fineGranted = result.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false);
                Boolean coarseGranted = result.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false);

                if (Boolean.TRUE.equals(fineGranted) || Boolean.TRUE.equals(coarseGranted)) {
                    // Permission granted
                    initLocationClient();
                    tvStatus.setText("Location permission granted.");
                    // Optionally show last location immediately
                    getLastLocationAndShow();
                } else {
                    // Permission denied
                    tvStatus.setText("Location permission denied.");
                    boolean showRationale =
                            shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
                                    || shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION);

                    if (!showRationale) {
                        // User selected "Don't ask again" or permission is blocked - guide to settings.
                        showPermissionSettingsDialog();
                    } else {
                        // Denied but can request again - show rationale dialog
                        showRationaleDialog();
                    }
                }
            });

    private final ActivityResultLauncher<String> smsPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    Toast.makeText(getActivity(), "SMS permission granted", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(getActivity(), "SMS permission denied", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState){
        View view = inflater.inflate(R.layout.fragment_track, container, false);

        tvLocation = view.findViewById(R.id.tv_location);
        tvStatus = view.findViewById(R.id.tv_status);
        btnGetLocation = view.findViewById(R.id.btn_get_location);
        btnStartUpdates = view.findViewById(R.id.btn_start_updates);
        btnStopUpdates = view.findViewById(R.id.btn_stop_updates);
        btnSOS = view.findViewById(R.id.btn_sos);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity());

        prepareLocationCallback();

        // Click handlers
        btnGetLocation.setOnClickListener(v -> checkLocationPermissionAndGet());
        btnStartUpdates.setOnClickListener(v -> checkLocationPermissionAndStartUpdates());
        btnStopUpdates.setOnClickListener(v -> stopLocationUpdates());
        btnSOS.setOnClickListener(v -> checkSmsPermissionAndSendSOS());

        return view;
    }

    private void prepareLocationCallback() {
        locationRequest = LocationRequest.create();
        // interval in milliseconds
        locationRequest.setInterval(10_000);      // 10 seconds
        locationRequest.setFastestInterval(5_000); // 5 seconds

        // Use Priority constant (requires play-services-location recent version)
        try {
            locationRequest.setPriority(Priority.PRIORITY_HIGH_ACCURACY);
        } catch (Throwable t) { // <-- CORRECTED LINE
            // fallback if Priority class isn't available in your version
            locationRequest.setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY);
        }

        locationCallback = new LocationCallback() {
            @SuppressLint("MissingPermission")
            @Override
            public void onLocationResult(LocationResult locationResult) {
                if (locationResult == null) return;
                android.location.Location loc = locationResult.getLastLocation();
                if (loc != null) {
                    updateLocationUI(loc.getLatitude(), loc.getLongitude());
                    tvStatus.setText("Live updates running...");
                }
            }
        };
    }

    private void initLocationClient() {
        // fusedLocationClient created in onCreateView; nothing else needed now
    }

    // Check current permission and get last known location
    @SuppressLint("MissingPermission")
    private void getLastLocationAndShow() {
        fusedLocationClient.getLastLocation().addOnSuccessListener(location -> {
            if (location != null) {
                updateLocationUI(location.getLatitude(), location.getLongitude());
                tvStatus.setText("Last known location shown.");
            } else {
                tvStatus.setText("Location not available. Try Start Live Updates.");
            }
        }).addOnFailureListener(e -> tvStatus.setText("Failed to get location: " + e.getMessage()));
    }

    @SuppressLint("MissingPermission")
    private void startLocationUpdates() {
        try {
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, requireActivity().getMainLooper());
            tvStatus.setText("Requested live location updates...");
        } catch (SecurityException e) {
            tvStatus.setText("Permission missing for location updates.");
        }
    }

    private void stopLocationUpdates() {
        try {
            fusedLocationClient.removeLocationUpdates(locationCallback);
            tvStatus.setText("Stopped live location updates.");
        } catch (Exception e) {
            // ignore
        }
    }

    private void updateLocationUI(double lat, double lon) {
        String text = "Lat: " + lat + " , Lon: " + lon + "\n" +
                "Open in maps: https://www.google.com/maps/search/?api=1&query=" + lat + "," + lon;
        tvLocation.setText(text);
    }

    // --- Permission helpers ---

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasSmsPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void checkLocationPermissionAndGet() {
        if (hasLocationPermission()) {
            getLastLocationAndShow();
        } else {
            if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
                    || shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                showRationaleDialog();
            } else {
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
            }
        }
    }

    private void checkLocationPermissionAndStartUpdates() {
        if (hasLocationPermission()) {
            startLocationUpdates();
        } else {
            if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
                    || shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                showRationaleDialog();
            } else {
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
            }
        }
    }

    private void checkSmsPermissionAndSendSOS() {
        if (hasSmsPermission()) {
            sendSosSms();
        } else {
            smsPermissionLauncher.launch(Manifest.permission.SEND_SMS);
        }
    }

    @SuppressLint("MissingPermission")
    private void sendSosSms() {
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String emergencyNumber = prefs.getString(KEY_EMERGENCY, null);

        if (TextUtils.isEmpty(emergencyNumber)) {
            Toast.makeText(requireContext(), "No emergency number set. Please set it in Profile.", Toast.LENGTH_LONG).show();
            return;
        }

        fusedLocationClient.getLastLocation().addOnSuccessListener(location -> {
            String message;
            if (location != null) {
                message = "SOS! I need help. My last known location is: " +
                        "https://www.google.com/maps/search/?api=1&query=" +
                        location.getLatitude() + "," + location.getLongitude();
            } else {
                message = "SOS! I need help. My location is currently unavailable.";
            }

            try {
                SmsManager smsManager = SmsManager.getDefault();
                smsManager.sendTextMessage(emergencyNumber, null, message, null, null);
                Toast.makeText(requireContext(), "SOS message sent to " + emergencyNumber, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(requireContext(), "Failed to send SOS: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }).addOnFailureListener(e -> Toast.makeText(requireContext(), "Could not get location for SOS.", Toast.LENGTH_SHORT).show());
    }

    // --- Dialogs for rationale and settings ---

    private void showRationaleDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Location permission needed")
                .setMessage("TrustTag needs location permission to show your location and send SOS. Please allow it.")
                .setPositiveButton("Grant", (dialog, which) -> {
                    locationPermissionLauncher.launch(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    });
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    dialog.dismiss();
                    tvStatus.setText("Location permission required for tracking.");
                })
                .show();
    }

    private void showPermissionSettingsDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Permission required")
                .setMessage("You have permanently denied location permission. Please open app settings and grant Location permission.")
                .setPositiveButton("Open Settings", (dialog, which) -> {
                    // Open app settings
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    Uri uri = Uri.fromParts("package", requireActivity().getPackageName(), null);
                    intent.setData(uri);
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    dialog.dismiss();
                    tvStatus.setText("Location functionality disabled.");
                })
                .show();
    }
}
