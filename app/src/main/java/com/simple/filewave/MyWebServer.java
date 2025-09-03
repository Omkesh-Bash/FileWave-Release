package com.simple.filewave;

import android.content.Context;
import android.net.Uri;

import fi.iki.elonen.NanoHTTPD;

import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;

public class MyWebServer extends NanoHTTPD {

    private Context context;
    private Uri selectedFileUri;

    public MyWebServer(Context context) throws IOException {
        super(generateRandomPort());
        this.context = context;
    }

    private static int generateRandomPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    public void setSelectedFileUri(Uri uri) {
        this.selectedFileUri = uri;
    }

    private String getFileName(Uri uri) {
        String[] projection = {android.provider.OpenableColumns.DISPLAY_NAME};
        try (android.database.Cursor cursor = context.getContentResolver().query(uri, projection, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(cursor.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME));
            }
        }
        return "unknown_file";
    }

    private String getMimeType(Uri uri) {
        String extension = android.webkit.MimeTypeMap.getFileExtensionFromUrl(uri.toString());
        return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
    }

    @Override
    public Response serve(IHTTPSession session) {
        if (selectedFileUri == null) {
            return newFixedLengthResponse("<html><body><h1>No file selected!</h1></body></html>");
        }

        if ("/download".equals(session.getUri())) {
            try {
                String fileName = getFileName(selectedFileUri);
                String mimeType = getMimeType(selectedFileUri);
                InputStream inputStream = context.getContentResolver().openInputStream(selectedFileUri);

                if (inputStream == null) {
                    return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "Failed to open file.");
                }

                long fileLength = context.getContentResolver().openAssetFileDescriptor(selectedFileUri, "r").getLength();
                String rangeHeader = session.getHeaders().get("range");

                if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                    String rangeValue = rangeHeader.substring("bytes=".length()).trim();
                    long start, end;
                    String[] rangeParts = rangeValue.split("-");
                    start = Long.parseLong(rangeParts[0]);
                    end = rangeParts.length > 1 && !rangeParts[1].isEmpty() ? Long.parseLong(rangeParts[1]) : fileLength - 1;

                    if (end >= fileLength) end = fileLength - 1;
                    long contentLength = end - start + 1;

                    inputStream.skip(start);
                    Response response = newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, mimeType, inputStream, contentLength);
                    response.addHeader("Content-Length", String.valueOf(contentLength));
                    response.addHeader("Content-Range", "bytes " + start + "-" + end + "/" + fileLength);
                    response.addHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
                    return response;
                } else {
                    Response response = newFixedLengthResponse(Response.Status.OK, mimeType, inputStream, fileLength);
                    response.addHeader("Content-Length", String.valueOf(fileLength));
                    response.addHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
                    return response;
                }
            } catch (Exception e) {
                return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "Error: " + e.getMessage());
            }
        }

        // Serve the HTML UI
        String fileName = getFileName(selectedFileUri);
        return newFixedLengthResponse(
                "<html>" +
                        "<head>" +
                        "<style>" +
                        "body { font-family: Arial, sans-serif; background-color: #eaf3ff; color: #0a4275; text-align: center; padding: 50px; }" +
                        "h1 { color: #0056b3; font-size: 2.5em; }" +
                        ".app-name { font-weight: bold; color: #003366; font-size: 1.8em; }" +
                        "p { margin-bottom: 20px; font-size: 1.2em; }" +
                        ".button-container { margin-top: 20px; }" +
                        "a button { background-color: #1a73e8; border: none; color: white; padding: 12px 24px; font-size: 16px; cursor: pointer; border-radius: 8px; transition: background-color 0.3s, transform 0.2s; }" +
                        "a button:hover { background-color: #004bb5; transform: scale(1.05); }" +
                        "footer { margin-top: 30px; font-size: 0.9em; color: #666; }" +
                        "</style>" +
                        "</head>" +
                        "<body>" +
                        "<h1>Welcome to <span class=\"app-name\">FileWave</span></h1>" +
                        "<p>Share files effortlessly and securely.</p>" +
                        "<p>Click the button below to download your file:</p>" +
                        "<h2>" + fileName + "</h2>" +
                        "<div class=\"button-container\">" +
                        "<a href=\"/download\">" +
                        "<button>Download &#128190;</button>" +
                        "</a>" +
                        "</div>" +
                        "<footer>" +
                        "Powered by FileWave &bull; Secure and fast file sharing" +
                        "</footer>" +
                        "</body>" +
                        "</html>"
        );
    }
}