package co.linolife.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.util.Base64;
import androidx.activity.result.ActivityResult;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.UUID;

@CapacitorPlugin(name = "LinoLifeTeammateQr")
public class LinoLifeTeammateQrPlugin extends Plugin {
    private static final int MAX_PNG = 512 * 1024;
    private static final byte[] PNG_MAGIC = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};
    private static final String PNG = "image/png";
    private boolean saving;

    @PluginMethod
    public void present(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!(getActivity() instanceof MainActivity) || !((MainActivity) getActivity()).isAppPage()) {
                call.reject("Untrusted QR document");
                return;
            }
            try {
                byte[] png = readPng(call);
                String name = "LinoLife-Teammate-QR-" + UUID.randomUUID().toString().substring(0, 8) + ".png";
                String action = call.getString("action");
                if ("share".equals(action)) {
                    sharePng(png, name);
                    resolve(call, "opened");
                } else if ("save".equals(action) && !saving) {
                    Intent picker = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(PNG).putExtra(Intent.EXTRA_TITLE, name);
                    saving = true;
                    try {
                        startActivityForResult(call, picker, "savedQr");
                    } catch (RuntimeException error) {
                        saving = false;
                        throw error;
                    }
                } else {
                    call.reject("QR action unavailable");
                }
            } catch (IOException | RuntimeException error) {
                call.reject("Unable to open the QR image");
            }
        });
    }

    private static byte[] readPng(PluginCall call) throws IOException {
        String encoded = call.getString("png");
        if (encoded == null || encoded.length() > 4 * ((MAX_PNG + 2) / 3)) throw new IOException("QR size");
        byte[] bytes = Base64.decode(encoded, Base64.NO_WRAP);
        if (bytes.length < 24 || bytes.length > MAX_PNG) throw new IOException("QR size");
        for (int i = 0; i < PNG_MAGIC.length; i++) if (bytes[i] != PNG_MAGIC[i]) throw new IOException("QR type");
        return bytes;
    }

    private void sharePng(byte[] png, String name) throws IOException {
        File directory = new File(getContext().getCacheDir(), "teammate-qr");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("QR cache unavailable");
        File[] old = directory.listFiles(file -> file.getName().startsWith("LinoLife-Teammate-QR-")
            && file.lastModified() < System.currentTimeMillis() - 86_400_000L);
        if (old != null) for (File file : old) file.delete();
        File image = new File(directory, name);
        Files.write(image.toPath(), png);
        try {
            Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", image);
            Intent source = new Intent(Intent.ACTION_SEND).setType(PNG).putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            source.setClipData(ClipData.newUri(getContext().getContentResolver(), "LinoLife teammate QR", uri));
            getActivity().startActivity(Intent.createChooser(source, "Share teammate QR"));
        } catch (RuntimeException error) {
            image.delete();
            throw error;
        }
    }

    @ActivityCallback
    private void savedQr(PluginCall call, ActivityResult result) {
        saving = false;
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            resolve(call, "cancelled");
            return;
        }
        Uri target = result.getData().getData();
        bridge.execute(() -> {
            try (OutputStream stream = getContext().getContentResolver().openOutputStream(target, "w")) {
                if (stream == null) throw new IOException("QR destination unavailable");
                stream.write(readPng(call));
            } catch (IOException | RuntimeException error) {
                call.reject("Could not save the QR image");
                return;
            }
            resolve(call, "saved");
        });
    }

    private static void resolve(PluginCall call, String status) {
        JSObject result = new JSObject();
        result.put("status", status);
        call.resolve(result);
    }
}
