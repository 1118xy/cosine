package top.cosine.editor;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;

import java.io.File;

/** 图片文字识别。模型随包内置，断网也能用。 */
public final class OcrCore {

    public interface Cb {
        void onResult(boolean ok, String text, String msg);
    }

    private static TextRecognizer recognizer;

    private static TextRecognizer get() {
        if (recognizer == null) {
            recognizer = TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
        }
        return recognizer;
    }

    /**
     * 识别一张图里的文字。为控制内存，先按长边 2000 采样。
     */
    public static void recognize(File file, final Cb cb) {
        try {
            BitmapFactory.Options probe = new BitmapFactory.Options();
            probe.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), probe);
            int sample = 1;
            int longSide = Math.max(probe.outWidth, probe.outHeight);
            while (longSide / sample > 2000) sample *= 2;
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath(), opt);
            if (bmp == null) {
                cb.onResult(false, "", "这张图读不出来");
                return;
            }
            InputImage image = InputImage.fromBitmap(bmp, 0);
            get().process(image)
                    .addOnSuccessListener(new com.google.android.gms.tasks.OnSuccessListener<Text>() {
                        @Override public void onSuccess(Text result) {
                            StringBuilder sb = new StringBuilder();
                            for (Text.TextBlock block : result.getTextBlocks()) {
                                for (Text.Line line : block.getLines()) {
                                    if (sb.length() > 0) sb.append('\n');
                                    sb.append(line.getText());
                                }
                                sb.append('\n');
                            }
                            String out = sb.toString().trim();
                            if (out.isEmpty()) {
                                cb.onResult(true, "", "没有识别到文字，换一张更清楚的试试");
                            } else {
                                cb.onResult(true, out, "识别完成");
                            }
                        }
                    })
                    .addOnFailureListener(new com.google.android.gms.tasks.OnFailureListener() {
                        @Override public void onFailure(Exception e) {
                            cb.onResult(false, "", "识别失败：" + e.getMessage());
                        }
                    });
        } catch (Throwable t) {
            cb.onResult(false, "", "识别出错：" + t.getMessage());
        }
    }

    public static void close() {
        if (recognizer != null) {
            try { recognizer.close(); } catch (Throwable ignored) { }
            recognizer = null;
        }
    }
}
