package com.trusttag.app;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.EditText;
import android.content.Intent;
import android.net.Uri;

import androidx.activity.result.ActivityResultLauncher;
import androidx.fragment.app.Fragment;

import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.BarcodeEncoder;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

// Firebase
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

public class HomeFragment extends Fragment {

    Button btnGenerateQR, btnScanQR, btnCall;
    EditText etItemName, etOwnerName, etContact;
    TextView tvResult;
    ImageView ivQR;

    String currentPhone = "";

    // 🔥 SCANNER
    private final ActivityResultLauncher<ScanOptions> barcodeLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null) {

                    String scannedText = result.getContents();

                    // 🔍 Show raw QR first (debug)
                    tvResult.setText("Scanned: " + scannedText);

                    // Extract ID
                    String scannedId = scannedText.replace("ID:", "").trim();

                    DatabaseReference database = FirebaseDatabase.getInstance().getReference("items");

                    database.child(scannedId).addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(DataSnapshot snapshot) {
                            if (snapshot.exists()) {

                                String item = snapshot.child("item").getValue(String.class);
                                String owner = snapshot.child("owner").getValue(String.class);
                                String contact = snapshot.child("contact").getValue(String.class);

                                tvResult.setText(
                                        "Item: " + item +
                                                "\nOwner: " + owner +
                                                "\nContact: " + contact
                                );

                                currentPhone = contact;
                                btnCall.setVisibility(View.VISIBLE);

                            } else {
                                tvResult.setText("❌ Item not found in Firebase");
                            }
                        }

                        @Override
                        public void onCancelled(DatabaseError error) {
                            tvResult.setText("Error: " + error.getMessage());
                        }
                    });
                }
            });

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {

        View view = inflater.inflate(R.layout.fragment_home, container, false);

        btnGenerateQR = view.findViewById(R.id.btn_generate_qr);
        btnScanQR = view.findViewById(R.id.btn_scan_qr);
        btnCall = view.findViewById(R.id.btn_call);

        tvResult = view.findViewById(R.id.tv_result);
        ivQR = view.findViewById(R.id.iv_qr);

        etItemName = view.findViewById(R.id.et_item_name);
        etOwnerName = view.findViewById(R.id.et_owner_name);
        etContact = view.findViewById(R.id.et_contact);

        // 🔥 GENERATE QR + SAVE TO FIREBASE
        btnGenerateQR.setOnClickListener(v -> {
            try {
                String item = etItemName.getText().toString();
                String owner = etOwnerName.getText().toString();
                String contact = etContact.getText().toString();

                if (item.isEmpty() || owner.isEmpty() || contact.isEmpty()) {
                    tvResult.setText("Fill all fields!");
                    return;
                }

                String uniqueId = "TT" + System.currentTimeMillis();

                DatabaseReference database = FirebaseDatabase.getInstance().getReference("items");

                // 🔥 Correct saving (MAP)
                Map<String, String> itemData = new HashMap<>();
                itemData.put("item", item);
                itemData.put("owner", owner);
                itemData.put("contact", contact);

                database.child(uniqueId).setValue(itemData);

                // QR contains only ID
                String data = "https://trusttag.app/item?id=" + uniqueId;

                BarcodeEncoder barcodeEncoder = new BarcodeEncoder();
                Bitmap bitmap = barcodeEncoder.encodeBitmap(data, BarcodeFormat.QR_CODE, 400, 400);
                ivQR.setImageBitmap(bitmap);

                tvResult.setText("✅ QR Saved in Firebase!\nID: " + uniqueId);

            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        // 🔍 SCAN BUTTON
        btnScanQR.setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setPrompt("Scan QR Code");
            options.setBeepEnabled(true);
            options.setOrientationLocked(true);
            barcodeLauncher.launch(options);
        });

        // 📞 CALL BUTTON
        btnCall.setOnClickListener(v -> {
            if (!currentPhone.isEmpty()) {
                Intent intent = new Intent(Intent.ACTION_DIAL);
                intent.setData(Uri.parse("tel:" + currentPhone));
                startActivity(intent);
            }
        });

        return view;
    }
}