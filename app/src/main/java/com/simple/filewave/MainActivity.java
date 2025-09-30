package com.simple.filewave;

import android.annotation.SuppressLint;
import android.content.ClipData;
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
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private Button selectFileButton;
    private Button startStopServerButton;
    private TextView fileNameTextView;
    private MyWebServer webServer;
    // changed: support multiple files
    private List<Uri> selectedFileUris = new ArrayList<>();
    private ImageView qrCodeImageView;
    private TextView statusTextView;
    private TextView ipTextView;
    private FrameLayout qrContainer;

    @SuppressLint("MissingInflatedId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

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

        // File picker (multiple)
        ActivityResultLauncher<Intent> filePickerLauncher =
                registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Intent data = result.getData();

                        // clear previous selection
                        selectedFileUris.clear();

                        // multiple selected?
                        ClipData clipData = data.getClipData();
                        if (clipData != null) {
                            for (int i = 0; i < clipData.getItemCount(); i++) {
                                Uri uri = clipData.getItemAt(i).getUri();
                                if (uri != null) {
                                    selectedFileUris.add(uri);
                                    // persist permission so you can use the URI later
                                    takePersistablePermissionIfPossible(data, uri);
                                }
                            }
                        } else {
                            // single file selected
                            Uri uri = data.getData();
                            if (uri != null) {
                                selectedFileUris.add(uri);
                                takePersistablePermissionIfPossible(data, uri);
                            }
                        }

                        // update UI: show filenames (or count)
                        if (!selectedFileUris.isEmpty()) {
                            fileNameTextView.setText(formatFileNames(selectedFileUris));
                            // Update the server file list if running
                            if (webServer != null) {
                                webServer.setSelectedFileUris(new ArrayList<>(selectedFileUris));
                            }
                        } else {
                            fileNameTextView.setText("No file selected");
                            if (webServer != null) {
                                webServer.setSelectedFileUris(new ArrayList<>(selectedFileUris));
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
        // Use ACTION_OPEN_DOCUMENT so we can take persistable permissions
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        filePickerLauncher.launch(intent);
    }

    private void takePersistablePermissionIfPossible(Intent data, Uri uri) {
        try {
            final int takeFlags = data.getFlags()
                    & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            getContentResolver().takePersistableUriPermission(uri, takeFlags);
        } catch (SecurityException ignored) {
            // If the provider doesn't allow persistable permission, ignore.
        } catch (Exception ignored) {
        }
    }

    private String formatFileNames(List<Uri> uris) {
        // show up to 3 names, then "and N more"
        int showLimit = 3;
        StringBuilder sb = new StringBuilder();
        int count = uris.size();
        for (int i = 0; i < Math.min(count, showLimit); i++) {
            String name = getFileName(uris.get(i));
            if (name == null) name = "Unknown";
            sb.append(name);
            if (i < Math.min(count, showLimit) - 1) sb.append(", ");
        }
        if (count > showLimit) {
            sb.append(" and ").append(count - showLimit).append(" more");
        } else if (count == 0) {
            sb.append("No file selected");
        }
        return sb.toString();
    }

    private String getFileName(Uri uri) {
        String[] projection = {android.provider.OpenableColumns.DISPLAY_NAME};
        try (Cursor cursor = getContentResolver().query(uri, projection, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(cursor.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME));
            }
        } catch (Exception ignored) {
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
                    // Pass the full file list to the server
                    webServer.setSelectedFileUris(new ArrayList<>(selectedFileUris));
                    webServer.start();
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

    // If you want the list of selected URIs elsewhere, expose a getter
    public List<Uri> getSelectedFileUris() {
        return selectedFileUris;
    }
}