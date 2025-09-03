package com.simple.filewave;

import android.graphics.Bitmap;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.journeyapps.barcodescanner.BarcodeEncoder;

public class QRCodeGenerator {

    // Default dimensions for the QR code
    private static final int DEFAULT_WIDTH = 400;
    private static final int DEFAULT_HEIGHT = 400;

    /**
     * Generates a QR code as a Bitmap from the given text with default dimensions.
     *
     * @param text The text to encode in the QR code (e.g., http://192.168.X.X:8081).
     * @return A Bitmap of the generated QR code, or null if generation fails.
     */
    public static Bitmap generateQRCode(String text) {
        return generateQRCode(text, DEFAULT_WIDTH, DEFAULT_HEIGHT);
    }

    /**
     * Generates a QR code as a Bitmap from the given text with specified dimensions.
     *
     * @param text   The text to encode in the QR code (e.g., http://192.168.X.X:8081).
     * @param width  The desired width of the QR code image.
     * @param height The desired height of the QR code image.
     * @return A Bitmap of the generated QR code, or null if generation fails.
     */
    public static Bitmap generateQRCode(String text, int width, int height) {
        try {
            // Create a BitMatrix representing the QR code
            BitMatrix bitMatrix = new com.google.zxing.qrcode.QRCodeWriter().encode(
                    text, BarcodeFormat.QR_CODE, width, height);

            // Convert the BitMatrix to a Bitmap
            BarcodeEncoder barcodeEncoder = new BarcodeEncoder();
            return barcodeEncoder.createBitmap(bitMatrix);
        } catch (WriterException e) {
            e.printStackTrace();
            return null; // Return null if QR code generation fails
        }
    }
}