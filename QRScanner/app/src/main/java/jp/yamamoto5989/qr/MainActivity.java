package jp.yamamoto5989.qr;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * 起動直後にQRコードスキャン画面を開き、
 * 読み取った内容をシンプルに表示するだけのアプリ。
 */
public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_CAMERA_PERMISSION = 1001;

    private TextView resultTextView;
    private String lastScannedText = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        resultTextView = findViewById(R.id.resultTextView);
        // URLが読み取られた際にタップでアクセスできるようにする
        resultTextView.setMovementMethod(LinkMovementMethod.getInstance());

        Button rescanButton = findViewById(R.id.rescanButton);
        rescanButton.setOnClickListener(v -> checkCameraPermissionAndScan());

        Button copyButton = findViewById(R.id.copyButton);
        copyButton.setOnClickListener(v -> copyResultToClipboard());

        Button shareButton = findViewById(R.id.shareButton);
        shareButton.setOnClickListener(v -> showShareDialog());

        // 起動時に自動でスキャンを開始する
        checkCameraPermissionAndScan();
    }

    /** カメラ権限を確認し、なければリクエスト、あればスキャン開始 */
    private void checkCameraPermissionAndScan() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startScan();
        } else {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.CAMERA},
                    REQUEST_CAMERA_PERMISSION
            );
        }
    }

    /** ZXingのスキャン画面を起動する */
    private void startScan() {
        IntentIntegrator integrator = new IntentIntegrator(this);
        integrator.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);
        integrator.setPrompt("QRコードを枠内に合わせてください");
        integrator.setBeepEnabled(false);
        integrator.setBarcodeImageEnabled(false);
        integrator.setOrientationLocked(false);
        integrator.setCaptureActivity(FullSensorCaptureActivity.class);
        integrator.initiateScan();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                            @NonNull String[] permissions,
                                            @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CAMERA_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startScan();
            } else {
                Toast.makeText(this, "カメラの使用を許可してください", Toast.LENGTH_LONG).show();
                resultTextView.setText("カメラ権限が許可されていないため、スキャンできません。\n"
                        + "「再スキャン」ボタンからもう一度お試しください。");
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        IntentResult result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data);
        if (result != null) {
            if (result.getContents() == null) {
                // スキャンがキャンセルされた場合
                resultTextView.setText("スキャンがキャンセルされました。\n「再スキャン」を押してください。");
            } else {
                showResult(result.getContents());
            }
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }

    /** スキャン結果を表示する。URLが含まれる場合はタップして開けるリンクにする */
    private void showResult(String content) {
        lastScannedText = content;
        resultTextView.setText(content);
        Linkify.addLinks(resultTextView, Linkify.WEB_URLS);
    }

    /** 読み取った文字列をクリップボードにコピーする */
    private void copyResultToClipboard() {
        if (lastScannedText.isEmpty()) {
            Toast.makeText(this, "コピーできる読み取り結果がありません", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText("QRスキャン結果", lastScannedText);
        if (clipboard != null) {
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, R.string.copied_toast, Toast.LENGTH_SHORT).show();
        }
    }

    /** 共有する内容(テキスト or QRコード画像)を選ぶダイアログを表示する */
    private void showShareDialog() {
        if (lastScannedText.isEmpty()) {
            Toast.makeText(this, R.string.share_no_result, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] items = {
                getString(R.string.share_as_text),
                getString(R.string.share_as_image)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.share_dialog_title)
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        shareText();
                    } else {
                        shareQrImage();
                    }
                })
                .show();
    }

    /** 読み取った文字列をテキストとして、システムの共有UIで共有する */
    private void shareText() {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, lastScannedText);
        startActivity(Intent.createChooser(intent, getString(R.string.share_chooser_title)));
    }

    /** 読み取った内容のQRコード画像を作成し、システムの共有UIで共有する */
    private void shareQrImage() {
        try {
            Bitmap bitmap = createQrBitmap(lastScannedText, 800);
            Uri uri = saveBitmapForSharing(bitmap);

            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("image/png");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            // Android 5.0でも共有先アプリが画像を読めるよう、ClipDataと読み取り権限を付与する
            intent.setClipData(ClipData.newRawUri("QRコード", uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, getString(R.string.share_chooser_title)));
        } catch (WriterException | IOException | IllegalArgumentException e) {
            Toast.makeText(this, R.string.share_image_error, Toast.LENGTH_LONG).show();
        }
    }

    /** 文字列からQRコードのBitmap(白背景・黒モジュール)を生成する */
    private Bitmap createQrBitmap(String content, int size) throws WriterException {
        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 4);

        BitMatrix matrix = new QRCodeWriter()
                .encode(content, BarcodeFormat.QR_CODE, size, size, hints);

        int width = matrix.getWidth();
        int height = matrix.getHeight();
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                pixels[y * width + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
        return bitmap;
    }

    /** BitmapをキャッシュにPNG保存し、FileProvider経由の共有用Uriを返す */
    private Uri saveBitmapForSharing(Bitmap bitmap) throws IOException {
        File dir = new File(getCacheDir(), "shared_qr");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Failed to create directory");
        }
        File file = new File(dir, "qrcode.png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        return FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
    }
}
