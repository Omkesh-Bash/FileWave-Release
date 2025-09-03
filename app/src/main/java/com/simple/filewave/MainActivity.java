package com.simple.filewave;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.text.format.Formatter;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import java.io.IOException;

public class MainActivity extends AppCompatActivity {
    private Button selectFileButton;
    private Button startStopServerButton;
    private TextView fileNameTextView;
    private MyWebServer webServer;
    private Uri selectedFileUri;
    private ImageView qrCodeImageView;
    private TextView statusTextView;
    private TextView ipTextView;
    private FrameLayout qrContainer;

    @SuppressLint("MissingInflatedId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);


//            getSupportActionBar().hide();


        setContentView(R.layout.activity_main);

        setLogoBasedOnTheme(); // ← Update logo on start


        // Initialize the UI elements
        selectFileButton = findViewById(R.id.selectID);
        startStopServerButton = findViewById(R.id.button);
        statusTextView = findViewById(R.id.networkStatus);
        ipTextView = findViewById(R.id.ip);
        fileNameTextView = findViewById(R.id.textView);
        qrCodeImageView = findViewById(R.id.qrCodeImageView);
        qrContainer = findViewById(R.id.qrContainer);

        // File picker
        ActivityResultLauncher<Intent> filePickerLauncher =
                registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        selectedFileUri = result.getData().getData();
                        if (selectedFileUri != null) {
                            String fileName = getFileName(selectedFileUri);
                            fileNameTextView.setText(fileName != null ? fileName : "Unknown File Name");
                            if (webServer != null) {
                                webServer.setSelectedFileUri(selectedFileUri);
                            }
                        }
                    }
                });

        selectFileButton.setOnClickListener(buttonView -> openFileSelector(filePickerLauncher));

        startStopServerButton.setOnClickListener(v -> {
            if (webServer == null) {
                startServer(v);
            } else {
                stopServer(v);
            }
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.menu_exit) {
            finish(); // Close the app
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void openFileSelector(ActivityResultLauncher<Intent> filePickerLauncher) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        filePickerLauncher.launch(intent);
    }

    private String getFileName(Uri uri) {
        String[] projection = {android.provider.OpenableColumns.DISPLAY_NAME};
        try (Cursor cursor = getContentResolver().query(uri, projection, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(cursor.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME));
            }
        }
        return null;
    }

    private boolean isWifiConnected() {
        ConnectivityManager connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager != null) {
            Network activeNetwork = connectivityManager.getActiveNetwork();
            if (activeNetwork != null) {
                NetworkCapabilities networkCapabilities = connectivityManager.getNetworkCapabilities(activeNetwork);
                return networkCapabilities != null && networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            }
        }
        return false;
    }

    private String getDeviceIpAddress() {
        WifiManager wifiManager = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifiManager != null && wifiManager.getConnectionInfo() != null) {
            int ip = wifiManager.getConnectionInfo().getIpAddress();
            return Formatter.formatIpAddress(ip);
        }
        return null;
    }

    private void generateAndDisplayQRCode(String data) {
        QRCodeGenerator qrCodeGenerator = new QRCodeGenerator();
        Bitmap qrCodeBitmap = qrCodeGenerator.generateQRCode(data);
        if (qrCodeBitmap != null) {
            qrCodeImageView.setImageBitmap(qrCodeBitmap);
        } else {
            Toast.makeText(this, "Failed to generate QR code.", Toast.LENGTH_SHORT).show();
        }
    }

    private void startServer(View view) {
        if (isWifiConnected()) {
            String ipAddress = getDeviceIpAddress();
            if (ipAddress != null) {
                try {
                    webServer = new MyWebServer(this);
                    webServer.start();
                    if (selectedFileUri != null) {
                        webServer.setSelectedFileUri(selectedFileUri);
                    }
                    statusTextView.setText("Server is running!");
                    int port = webServer.getListeningPort(); // Get the random port
                    String url = "http://" + ipAddress + ":" + port;
                    ipTextView.setText("Access at: " + url);
                    Toast.makeText(this, "Server started at " + url, Toast.LENGTH_SHORT).show();
                    generateAndDisplayQRCode(url);
                    startStopServerButton.setText("Stop");
                    qrContainer.setVisibility(view.VISIBLE);
                } catch (IOException e) {
                    statusTextView.setText("Failed to start server.");
                    Toast.makeText(this, "Error: Unable to start server.", Toast.LENGTH_SHORT).show();
                }
            } else {
                statusTextView.setText("Wi-Fi connected, but IP not available.");
                ipTextView.setText("IP Address: Not available");
                Toast.makeText(this, "Wi-Fi connected but no IP address found.", Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(this, "Please connect to Wi-Fi and try again.", Toast.LENGTH_SHORT).show();
        }
    }

    private void stopServer(View view) {
        if (webServer != null) {
            webServer.stop();
            webServer = null;
            statusTextView.setText("Server stopped.");
            ipTextView.setText("");
            Toast.makeText(this, "Server stopped.", Toast.LENGTH_SHORT).show();
            startStopServerButton.setText("Start");
            qrContainer.setVisibility(ipTextView.INVISIBLE);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (webServer != null) {
            webServer.stop();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        setLogoBasedOnTheme(); // ← Update logo on theme change
    }


    private void setLogoBasedOnTheme() {
        ImageView imageView = findViewById(R.id.imageView);

        int currentNightMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;

        if (currentNightMode == Configuration.UI_MODE_NIGHT_YES) {
            // Dark theme active → Use dark logo
            imageView.setImageResource(R.drawable.filewavelogod);
        } else {
            // Light theme active → Use light logo
            imageView.setImageResource(R.drawable.filewavelogol);
        }
    }

}