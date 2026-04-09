package com.trusttag.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

public class ProfileFragment extends Fragment {

    private static final String PREFS_NAME = "trusttag_prefs";
    private static final String KEY_EMERGENCY = "emergency_number";

    private EditText etEmergency;
    private Button btnSave;
    private TextView tvStatus;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState){
        View view = inflater.inflate(R.layout.fragment_profile, container, false);

        etEmergency = view.findViewById(R.id.et_emergency_number);
        btnSave = view.findViewById(R.id.btn_save_number);
        tvStatus = view.findViewById(R.id.tv_save_status);

        // Load saved number if exists
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_EMERGENCY, "");
        if (!TextUtils.isEmpty(saved)) {
            etEmergency.setText(saved);
            tvStatus.setText("Saved emergency contact: " + saved);
        }

        btnSave.setOnClickListener(v -> {
            String number = etEmergency.getText().toString().trim();
            if (TextUtils.isEmpty(number)) {
                Toast.makeText(getActivity(), "Enter a phone number", Toast.LENGTH_SHORT).show();
                return;
            }
            // Basic validation (you can improve)
            if (number.length() < 7) {
                Toast.makeText(getActivity(), "Enter a valid phone number", Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().putString(KEY_EMERGENCY, number).apply();
            tvStatus.setText("Saved emergency contact: " + number);
            Toast.makeText(getActivity(), "Emergency contact saved", Toast.LENGTH_SHORT).show();
        });

        return view;
    }
}
