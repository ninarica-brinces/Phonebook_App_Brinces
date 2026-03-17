package com.example.phonebook_app_brinces;

import android.Manifest;
import android.content.ContentProviderOperation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private ImageView profileIcon;
    private EditText firstName, lastName, phoneNumber, email, address;
    private Button saveBtn;
    private FloatingActionButton fabSave;

    private byte[] photoBytes;
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();

    // 1. Modern Permission Launcher
    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean allGranted = true;
                for (boolean isGranted : result.values()) {
                    if (!isGranted) allGranted = false;
                }
                if (!allGranted) {
                    Toast.makeText(this, "Permissions required to save contacts", Toast.LENGTH_LONG).show();
                }
            });

    // 2. Optimized Image Picker
    private final ActivityResultLauncher<Intent> imagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    if (uri != null) {
                        processImage(uri);
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Link Views
        profileIcon = findViewById(R.id.profileIcon);
        firstName = findViewById(R.id.firstName);
        lastName = findViewById(R.id.lastName);
        phoneNumber = findViewById(R.id.phoneNumber);
        email = findViewById(R.id.email);
        address = findViewById(R.id.address);
        saveBtn = findViewById(R.id.saveBtn);
        fabSave = findViewById(R.id.fabSave);

        // Check Permissions
        checkAndRequestPermissions();

        // Listeners - Now calling validateAndSave()
        fabSave.setOnClickListener(v -> {
            validateAndSave();
            Toast.makeText(MainActivity.this, "Saved...", Toast.LENGTH_SHORT).show();
        });

        saveBtn.setOnClickListener(v -> validateAndSave());
        profileIcon.setOnClickListener(v -> openGallery());
    }

    private void checkAndRequestPermissions() {
        String[] permissions;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions = new String[]{
                    Manifest.permission.WRITE_CONTACTS,
                    Manifest.permission.READ_CONTACTS,
                    Manifest.permission.READ_MEDIA_IMAGES
            };
        } else {
            permissions = new String[]{
                    Manifest.permission.WRITE_CONTACTS,
                    Manifest.permission.READ_CONTACTS,
                    Manifest.permission.READ_EXTERNAL_STORAGE
            };
        }
        permissionLauncher.launch(permissions);
    }

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        imagePickerLauncher.launch(intent);
    }

    private void processImage(Uri uri) {
        profileIcon.setImageURI(uri);
        executorService.execute(() -> {
            try {
                Bitmap bitmap;
                if (Build.VERSION.SDK_INT >= 28) {
                    ImageDecoder.Source source = ImageDecoder.createSource(getContentResolver(), uri);
                    bitmap = ImageDecoder.decodeBitmap(source);
                } else {
                    bitmap = MediaStore.Images.Media.getBitmap(getContentResolver(), uri);
                }

                Bitmap scaledBitmap = Bitmap.createScaledBitmap(bitmap, 400, 400, true);
                ByteArrayOutputStream stream = new ByteArrayOutputStream();
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 80, stream);
                photoBytes = stream.toByteArray();
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Image processing failed", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void validateAndSave() {
        String first = firstName.getText().toString().trim();
        String phone = phoneNumber.getText().toString().trim();
        String mail = email.getText().toString().trim();

        if (first.isEmpty() || phone.isEmpty()) {
            Toast.makeText(this, "First Name and Phone Number are required", Toast.LENGTH_SHORT).show();
            return;
        }

        saveContactTask(first, lastName.getText().toString().trim(), phone, mail, address.getText().toString().trim());
    }

    private void saveContactTask(String first, String last, String phone, String mail, String addr) {
        executorService.execute(() -> {
            ArrayList<ContentProviderOperation> ops = new ArrayList<>();

            ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build());

            ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, first)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, last)
                    .build());

            ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                    .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                    .build());

            if (!mail.isEmpty()) {
                ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, mail)
                        .build());
            }

            if (photoBytes != null) {
                ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                        .build());
            }

            try {
                getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
                runOnUiThread(() -> {
                    Toast.makeText(this, "Saved...", Toast.LENGTH_SHORT).show();
                    clearFields();
                    hideKeyboard();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Failed to save contact", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void hideKeyboard() {
        android.view.View view = this.getCurrentFocus();
        if (view != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    private void clearFields() {
        firstName.setText("");
        lastName.setText("");
        phoneNumber.setText("");
        email.setText("");
        address.setText("");
        profileIcon.setImageResource(R.drawable.baseline_person_24);
        photoBytes = null;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executorService.shutdown();
    }
}