package com.simple.filewave;

import android.content.Context;
import android.net.Uri;

import fi.iki.elonen.NanoHTTPD;

import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class MyWebServer extends NanoHTTPD {

    private Context context;
    private List<Uri> selectedFileUris = new ArrayList<>();

    public MyWebServer(Context context) throws IOException {
        super(generateRandomPort());
        this.context = context;
    }

    private static int generateRandomPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    public void setSelectedFileUris(List<Uri> uris) {
        this.selectedFileUris = uris != null ? uris : new ArrayList<>();
    }

    public void setSelectedFileUri(Uri uri) {
        this.selectedFileUris = new ArrayList<>();
        if (uri != null) this.selectedFileUris.add(uri);
    }

    private String getFileName(Uri uri) {
        String[] projection = {android.provider.OpenableColumns.DISPLAY_NAME};
        try (android.database.Cursor cursor = context.getContentResolver().query(uri, projection, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(cursor.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME));
            }
        } catch (Exception ignored) {}
        return "unknown_file";
    }

    private String getMimeType(Uri uri) {
        String extension = android.webkit.MimeTypeMap.getFileExtensionFromUrl(uri.toString());
        return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
    }

    @Override
    public Response serve(IHTTPSession session) {
        // If no files, show message
        if (selectedFileUris == null || selectedFileUris.isEmpty()) {
            return newFixedLengthResponse("<html><body><h1>No file selected!</h1></body></html>");
        }

        String uri = session.getUri();
        Map<String, List<String>> params = decodeParameters(session.getQueryParameterString());

        if (uri.equals("/download")) {
            int index = 0; // default to first file
            if (params.containsKey("file")) {
                try {
                    index = Integer.parseInt(params.get("file").get(0));
                } catch (Exception ignored) {}
            }
            if (index < 0 || index >= selectedFileUris.size()) {
                return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/html", "<html><body><h2>File not found.</h2></body></html>");
            }
            Uri fileUri = selectedFileUris.get(index);
            try {
                String fileName = getFileName(fileUri);
                String mimeType = getMimeType(fileUri);
                InputStream inputStream = context.getContentResolver().openInputStream(fileUri);

                if (inputStream == null) {
                    return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "Failed to open file.");
                }

                long fileLength = context.getContentResolver().openAssetFileDescriptor(fileUri, "r").getLength();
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

        // Serve the improved HTML UI: n big buttons, one per file, with file size and icon
        StringBuilder html = new StringBuilder();
        html.append("<html>")
                .append("<head>")
                .append("<meta name='viewport' content='width=device-width, initial-scale=1'>")
                .append("<style>")
                .append("body { font-family: Arial, sans-serif; background: linear-gradient(135deg, #eaf3ff 0%, #f7fcff 100%); color: #123; text-align: center; margin:0; padding:0; min-height:100vh; }")
                .append(".container { max-width: 700px; margin: 0 auto; padding: 40px 16px 20px 16px; }")
                .append("h1 { color: #0056b3; font-size: 2.5em; margin-top: 0.5em; margin-bottom: 0.2em; }")
                .append(".app-name { font-weight: bold; color: #003366; font-size: 1.6em; letter-spacing:1px; }")
                .append("p { margin-bottom: 26px; font-size: 1.18em; color: #225; }")
                .append(".file-list { margin: 0 auto; margin-top: 30px; display:flex; flex-direction:column; gap:22px; max-width: 480px; }")
                .append(".file-btn { background: linear-gradient(90deg,#3388ff 70%, #2266cc 100%); border: none; color: white; padding: 22px 18px; font-size: 1.13em; font-weight: 500; border-radius: 13px; cursor: pointer; box-shadow:0 2px 8px #0002; margin-bottom:2px; transition: background 0.2s, box-shadow 0.2s, transform 0.12s; width:100%; display:flex; align-items:center; justify-content:left; gap:15px; }")
                .append(".file-btn:hover { background: linear-gradient(90deg,#2266cc 60%, #3388ff 100%); transform:translateY(-2px) scale(1.025); box-shadow:0 4px 16px #0002; }")
                .append(".file-icon { font-size: 1.5em; margin-right: 8px; }")
                .append(".filename { flex: 1; text-align:left; font-weight:600; }")
                .append(".filesize { font-size:.92em; color:#eef; text-shadow:0 1px 3px #0002; margin-left:8px; }")
                .append("footer { margin-top: 40px; font-size: 0.98em; color: #678; letter-spacing:0.5px; }")
                .append("</style>")
                .append("</head>")
                .append("<body>")
                .append("<div class='container'>")
                .append("<h1>Welcome to <span class=\"app-name\">FileWave</span></h1>")
                .append("<p>Share files effortlessly and securely.<br><small>(Tap a button to download)</small></p>")
                .append("<div class='file-list'>");

        // List all files as large buttons with icon and size
        for (int i = 0; i < selectedFileUris.size(); i++) {
            Uri fileUri = selectedFileUris.get(i);
            String name = getFileName(fileUri);
            if (name == null) name = "Unknown";
            String fileSizeStr = "";
            try {
                long fileLength = context.getContentResolver().openAssetFileDescriptor(fileUri, "r").getLength();
                if (fileLength > 0) {
                    if (fileLength < 1024) fileSizeStr = fileLength + " B";
                    else if (fileLength < 1024 * 1024) fileSizeStr = (fileLength / 1024) + " KB";
                    else fileSizeStr = String.format("%.2f MB", fileLength / (1024.0 * 1024.0));
                }
            } catch (Exception ignored) {}

            // Simple icon for file type (could be improved)
            String icon = "&#128196;"; // 📄 generic doc icon
            String ext = "";
            if (name.contains(".")) {
                ext = name.substring(name.lastIndexOf('.')+1).toLowerCase();
                if ("jpg jpeg png gif bmp webp".contains(ext)) icon = "&#128247;"; // camera for image
                else if ("mp4 avi mkv mov webm".contains(ext)) icon = "&#127909;"; // 🎥
                else if ("mp3 wav flac m4a ogg".contains(ext)) icon = "&#127925;"; // 🎵
                else if ("pdf".equals(ext)) icon = "&#128209;"; // 📑
                else if ("zip rar 7z tar gz".contains(ext)) icon = "&#128230;"; // 🗂️
                else if ("apk exe sh bat".contains(ext)) icon = "&#128187;"; // 💻
            }

            html.append("<form method='get' action='/download'>")
                    .append("<input type='hidden' name='file' value='").append(i).append("'>")
                    .append("<button class='file-btn' type='submit'>")
                    .append("<span class='file-icon'>").append(icon).append("</span>")
                    .append("<span class='filename'>").append(escapeHtml(name)).append("</span>");
            if (!fileSizeStr.isEmpty()) html.append("<span class='filesize'>(").append(fileSizeStr).append(")</span>");
            html.append("</button></form>");
        }
        html.append("</div>"); // .file-list

        html.append("<footer>")
                .append("Powered by <b>FileWave</b> &mdash; Secure and fast file sharing")
                .append("</footer>")
                .append("</div></body></html>");

        return newFixedLengthResponse(html.toString());
    }

    // HTML-escape helper
    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}