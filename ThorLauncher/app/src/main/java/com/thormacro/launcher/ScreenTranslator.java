package com.thormacro.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tradutor de tela em tempo real 100% offline usando Google ML Kit:
 * 1) Captura o display de baixo via Shizuku (screencap)
 * 2) Reconhece blocos de texto e suas coordenadas (OCR Latim / Japones)
 * 3) Identifica idioma (ou usa o escolhido) e traduz offline para Portugues
 */
final class ScreenTranslator {
    static final int MODE_AUTO = 0;
    static final int MODE_EN = 1;
    static final int MODE_JA = 2;

    static final class Block {
        final Rect box;
        final String original;
        final String translated;

        Block(Rect box, String original, String translated) {
            this.box = box;
            this.original = original;
            this.translated = translated;
        }
    }

    static final class Result {
        final List<Block> blocks;
        final int imgW, imgH;
        final String srcLang;
        final String error;
        final boolean unchanged;
        final String textSig;
        final int[] frameSample;

        Result(List<Block> blocks, int imgW, int imgH, String srcLang, String error) {
            this(blocks, imgW, imgH, srcLang, error, false, "", null);
        }

        Result(List<Block> blocks, int imgW, int imgH, String srcLang, String error,
               boolean unchanged, String textSig, int[] frameSample) {
            this.blocks = blocks;
            this.imgW = imgW;
            this.imgH = imgH;
            this.srcLang = srcLang;
            this.error = error;
            this.unchanged = unchanged;
            this.textSig = textSig;
            this.frameSample = frameSample;
        }
    }

    interface Callback {
        void onCaptured();

        void onStatus(String msg);

        void onDone(Result res);
    }

    private static TextRecognizer latinOcr;
    private static TextRecognizer jpOcr;
    private static LanguageIdentifier langId;
    private static final Map<String, Translator> translators = new HashMap<>();

    private ScreenTranslator() {}

    private static synchronized TextRecognizer getLatinOcr() {
        if (latinOcr == null) latinOcr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        return latinOcr;
    }

    private static synchronized TextRecognizer getJpOcr() {
        if (jpOcr == null) jpOcr = TextRecognition.getClient(new JapaneseTextRecognizerOptions.Builder().build());
        return jpOcr;
    }

    private static synchronized LanguageIdentifier getLangId() {
        if (langId == null) langId = LanguageIdentification.getClient();
        return langId;
    }

    private static synchronized Translator getTranslator(String srcLang) {
        Translator t = translators.get(srcLang);
        if (t == null) {
            TranslatorOptions opts = new TranslatorOptions.Builder()
                    .setSourceLanguage(srcLang)
                    .setTargetLanguage(TranslateLanguage.PORTUGUESE)
                    .build();
            t = Translation.getClient(opts);
            translators.put(srcLang, t);
        }
        return t;
    }

    interface SampleCallback {
        void onSample(int[] sample);
    }

    /** Captura rapida SEM esconder nenhum overlay apenas para detectar se a tela mudou (zero piscada!). */
    static void captureWatchSample(Context c, int displayId, SampleCallback cb) {
        final Context app = c.getApplicationContext();
        if (!Sh.ready()) {
            Sh.main(() -> cb.onSample(null));
            return;
        }
        Sh.bg(() -> {
            File cacheDir = app.getExternalCacheDir();
            if (cacheDir == null) cacheDir = app.getCacheDir();
            File tmp = new File(cacheDir, "thor_watch.png");
            String path = tmp.getAbsolutePath();
            String phys = Screenshot.physicalId(displayId);
            String cmd = "screencap " + (phys != null ? "-d " + phys + " " : "") + "-p " + Sh.q(path);
            Sh.Result r = Sh.execSync(cmd);
            int[] sample = null;
            if (r.ok() && tmp.isFile()) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = 4; // decodificacao ultra-rapida (~15ms)
                Bitmap bmp = BitmapFactory.decodeFile(path, opts);
                if (bmp != null) {
                    sample = sampleFrame(bmp);
                    bmp.recycle();
                }
            }
            try {
                tmp.delete();
            } catch (Throwable ignored) {
            }
            final int[] finalSample = sample;
            Sh.main(() -> cb.onSample(finalSample));
        });
    }

    static boolean isFrameSimilar(int[] a, int[] b) {
        return frameSimilar(a, b);
    }

    /** Amostra rapida 16x12 de luminancia para detectar se a tela mudou antes mesmo do OCR. */
    private static int[] sampleFrame(Bitmap bmp) {
        int cols = 16, rows = 12;
        int[] out = new int[cols * rows];
        int w = bmp.getWidth(), h = bmp.getHeight();
        int idx = 0;
        for (int r = 0; r < rows; r++) {
            // Ignora a faixa superior (barra de controle do tradutor)
            int y = Math.min(h - 1, Math.round(h * 0.12f) + (r * Math.round(h * 0.86f)) / rows);
            for (int c = 0; c < cols; c++) {
                int x = Math.min(w - 1, (c * w) / cols + w / (cols * 2));
                int px = bmp.getPixel(x, y);
                int lum = (((px >> 16) & 0xFF) * 3 + ((px >> 8) & 0xFF) * 6 + (px & 0xFF)) / 10;
                out[idx++] = lum;
            }
        }
        return out;
    }

    private static boolean frameSimilar(int[] a, int[] b) {
        if (a == null || b == null || a.length != b.length) return false;
        int diffPixels = 0;
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i] - b[i]) > 14) diffPixels++;
        }
        // Menos de 3% dos pontos mudaram -> tela praticamente identica
        return diffPixels <= 4;
    }

    private static String buildTextSig(List<Text.TextBlock> blocks) {
        StringBuilder sb = new StringBuilder();
        for (Text.TextBlock b : blocks) {
            if (b != null && b.getText() != null) {
                sb.append(b.getText().replaceAll("\\s+", " ").trim()).append('|');
            }
        }
        return sb.toString();
    }

    /** Captura o display informado e traduz todos os blocos de texto encontrados para Portugues. */
    static void captureAndTranslate(Context c, int displayId, int mode,
                                    int[] prevSample, String prevTextSig, Callback cb) {
        final Context app = c.getApplicationContext();
        if (!Sh.ready()) {
            Sh.main(() -> {
                cb.onCaptured();
                cb.onDone(new Result(new ArrayList<>(), 0, 0, "",
                        "Ative o Shizuku em Configs para capturar e traduzir a tela."));
            });
            return;
        }
        Sh.bg(() -> {
            File cacheDir = app.getExternalCacheDir();
            if (cacheDir == null) cacheDir = app.getCacheDir();
            File tmp = new File(cacheDir, "thor_tr.png");
            String path = tmp.getAbsolutePath();
            String phys = Screenshot.physicalId(displayId);
            String cmd = "screencap " + (phys != null ? "-d " + phys + " " : "") + "-p " + Sh.q(path);
            Sh.Result r = Sh.execSync(cmd);
            // Avisa imediatamente apos o screencap para reexibir o overlay sem piscar durante OCR/traducao
            Sh.main(cb::onCaptured);
            if (!r.ok() || !tmp.isFile()) {
                Sh.main(() -> cb.onDone(new Result(new ArrayList<>(), 0, 0, "", "Falha ao capturar tela")));
                return;
            }
            Bitmap bmp = BitmapFactory.decodeFile(path);
            try {
                tmp.delete();
            } catch (Throwable ignored) {
            }
            if (bmp == null) {
                Sh.main(() -> cb.onDone(new Result(new ArrayList<>(), 0, 0, "", "Falha ao ler imagem")));
                return;
            }
            final int imgW = bmp.getWidth();
            final int imgH = bmp.getHeight();
            final int[] sample = sampleFrame(bmp);
            if (prevSample != null && frameSimilar(prevSample, sample)) {
                bmp.recycle();
                Sh.main(() -> cb.onDone(new Result(new ArrayList<>(), imgW, imgH, "", "", true, prevTextSig, prevSample)));
                return;
            }
            Sh.main(() -> {
                cb.onStatus("Lendo texto (OCR)...");
                runOcr(bmp, imgW, imgH, mode, sample, prevTextSig, cb);
            });
        });
    }

    private static void runOcr(Bitmap bmp, int imgW, int imgH, int mode,
                               int[] sample, String prevTextSig, Callback cb) {
        InputImage img = InputImage.fromBitmap(bmp, 0);
        TextRecognizer rec = (mode == MODE_JA) ? getJpOcr() : getLatinOcr();
        rec.process(img)
                .addOnSuccessListener(visionText -> {
                    List<Text.TextBlock> blocks = filterBlocks(visionText.getTextBlocks(), imgH);
                    // No modo AUTO, se o OCR Latim nao achou texto util, tenta tambem o OCR Japones
                    if (mode == MODE_AUTO && blocks.isEmpty()) {
                        getJpOcr().process(img)
                                .addOnSuccessListener(jpText -> {
                                    bmp.recycle();
                                    List<Text.TextBlock> jpBlocks = filterBlocks(jpText.getTextBlocks(), imgH);
                                    if (jpBlocks.isEmpty()) {
                                        if (prevTextSig != null && prevTextSig.isEmpty()) {
                                            cb.onDone(new Result(new ArrayList<>(), imgW, imgH, "", "", true, "", sample));
                                        } else {
                                            cb.onDone(new Result(new ArrayList<>(), imgW, imgH, "",
                                                    "Nenhum texto encontrado na tela.", false, "", sample));
                                        }
                                    } else {
                                        String sig = buildTextSig(jpBlocks);
                                        if (prevTextSig != null && sig.equals(prevTextSig)) {
                                            cb.onDone(new Result(new ArrayList<>(), imgW, imgH, "", "", true, sig, sample));
                                        } else {
                                            translateBlocks(jpBlocks, imgW, imgH, TranslateLanguage.JAPANESE, sig, sample, cb);
                                        }
                                    }
                                })
                                .addOnFailureListener(e -> {
                                    bmp.recycle();
                                    cb.onDone(new Result(new ArrayList<>(), imgW, imgH, "",
                                            "Erro no OCR: " + e.getMessage()));
                                });
                        return;
                    }
                    bmp.recycle();
                    if (blocks.isEmpty()) {
                        if (prevTextSig != null && prevTextSig.isEmpty()) {
                            cb.onDone(new Result(new ArrayList<>(), imgW, imgH, "", "", true, "", sample));
                        } else {
                            cb.onDone(new Result(new ArrayList<>(), imgW, imgH, "",
                                    "Nenhum texto encontrado na tela.", false, "", sample));
                        }
                        return;
                    }
                    String sig = buildTextSig(blocks);
                    if (prevTextSig != null && sig.equals(prevTextSig)) {
                        cb.onDone(new Result(new ArrayList<>(), imgW, imgH, "", "", true, sig, sample));
                        return;
                    }
                    if (mode == MODE_EN) {
                        translateBlocks(blocks, imgW, imgH, TranslateLanguage.ENGLISH, sig, sample, cb);
                    } else if (mode == MODE_JA) {
                        translateBlocks(blocks, imgW, imgH, TranslateLanguage.JAPANESE, sig, sample, cb);
                    } else {
                        detectAndTranslate(blocks, imgW, imgH, sig, sample, cb);
                    }
                })
                .addOnFailureListener(e -> {
                    bmp.recycle();
                    cb.onDone(new Result(new ArrayList<>(), imgW, imgH, "",
                            "Erro no OCR: " + e.getMessage()));
                });
    }

    private static List<Text.TextBlock> filterBlocks(List<Text.TextBlock> raw, int imgH) {
        List<Text.TextBlock> out = new ArrayList<>();
        if (raw == null) return out;
        int topCut = Math.round(imgH * 0.085f); // ignora nossa barra compacta no topo (sem precisar esconde-la)
        for (Text.TextBlock b : raw) {
            if (b == null || b.getBoundingBox() == null) continue;
            if (b.getBoundingBox().bottom <= topCut) continue;
            String t = b.getText() != null ? b.getText().trim() : "";
            // Ignora ruido de 1 caractere ou so numeros/simbolos soltos (ex: placar, FPS)
            if (t.length() < 2) continue;
            if (t.matches("^[0-9\\s:./%+-]+$")) continue;
            out.add(b);
        }
        return out;
    }

    private static void detectAndTranslate(List<Text.TextBlock> blocks, int imgW, int imgH,
                                           String sig, int[] sample, Callback cb) {
        StringBuilder sampleTxt = new StringBuilder();
        for (Text.TextBlock b : blocks) {
            if (sampleTxt.length() > 0) sampleTxt.append(' ');
            sampleTxt.append(b.getText());
            if (sampleTxt.length() >= 220) break;
        }
        String sampleStr = sampleTxt.toString();
        if (containsJapanese(sampleStr)) {
            translateBlocks(blocks, imgW, imgH, TranslateLanguage.JAPANESE, sig, sample, cb);
            return;
        }
        getLangId().identifyLanguage(sampleStr)
                .addOnSuccessListener(code -> {
                    String lang = TranslateLanguage.fromLanguageTag(code);
                    if (lang == null || TranslateLanguage.PORTUGUESE.equals(lang)) {
                        lang = TranslateLanguage.ENGLISH;
                    }
                    translateBlocks(blocks, imgW, imgH, lang, sig, sample, cb);
                })
                .addOnFailureListener(e -> translateBlocks(blocks, imgW, imgH, TranslateLanguage.ENGLISH, sig, sample, cb));
    }

    private static boolean containsJapanese(String s) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if ((ch >= 0x3040 && ch <= 0x30FF) || (ch >= 0x4E00 && ch <= 0x9FAF)) return true;
        }
        return false;
    }

    private static void translateBlocks(List<Text.TextBlock> blocks, int imgW, int imgH, String srcLang,
                                        String sig, int[] sample, Callback cb) {
        String label = srcLang.toUpperCase(Locale.ROOT);
        cb.onStatus("Preparando tradutor offline (" + label + " -> PT)...");
        Translator tr = getTranslator(srcLang);
        DownloadConditions cond = new DownloadConditions.Builder().build();
        tr.downloadModelIfNeeded(cond)
                .addOnSuccessListener(unused -> {
                    cb.onStatus("Traduzindo (" + label + " -> PT)...");
                    int total = blocks.size();
                    Block[] results = new Block[total];
                    AtomicInteger remaining = new AtomicInteger(total);
                    for (int i = 0; i < total; i++) {
                        final int idx = i;
                        Text.TextBlock b = blocks.get(i);
                        final Rect box = new Rect(b.getBoundingBox());
                        final String orig = b.getText().replace('\n', ' ').replaceAll("\\s+", " ").trim();
                        tr.translate(orig)
                                .addOnSuccessListener(out -> {
                                    results[idx] = new Block(box, orig, out != null ? out.trim() : orig);
                                    if (remaining.decrementAndGet() == 0) {
                                        finishBlocks(results, imgW, imgH, label, sig, sample, cb);
                                    }
                                })
                                .addOnFailureListener(e -> {
                                    results[idx] = new Block(box, orig, orig);
                                    if (remaining.decrementAndGet() == 0) {
                                        finishBlocks(results, imgW, imgH, label, sig, sample, cb);
                                    }
                                });
                    }
                })
                .addOnFailureListener(e -> cb.onDone(new Result(new ArrayList<>(), imgW, imgH, label,
                        "Precisa de internet na 1a vez para baixar o pacote " + label + "->PT.")));
    }

    private static void finishBlocks(Block[] arr, int imgW, int imgH, String srcLang,
                                     String sig, int[] sample, Callback cb) {
        List<Block> list = new ArrayList<>();
        for (Block b : arr) {
            if (b != null) list.add(b);
        }
        cb.onDone(new Result(list, imgW, imgH, srcLang, "", false, sig, sample));
    }
}
