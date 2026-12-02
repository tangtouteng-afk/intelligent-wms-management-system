package com.wms.face;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import lombok.extern.log4j.Log4j2;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.FloatBuffer;
import java.nio.file.Path;
import java.util.Collections;

/** MiniFASNetV2 export: 2.7× crop, 80×80 BGR in [0, 255], three logits. */
@Log4j2
final class PassiveLivenessModel {
    private static final int SIZE = 80;
    private final OrtEnvironment environment = OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final String inputName;

    private PassiveLivenessModel(Path path) throws OrtException {
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(1);
            session = environment.createSession(path.toString(), options);
        }
        inputName = session.getInputNames().iterator().next();
    }

    static PassiveLivenessModel load(Path path) {
        if (path == null) {
            log.warn("被动活体模型文件缺失");
            return null;
        }
        try {
            return new PassiveLivenessModel(path);
        } catch (OrtException e) {
            log.warn("被动活体模型加载失败", e);
            return null;
        }
    }

    double score(BufferedImage image, YuNetFaceDetector.Detection face) throws OrtException {
        BufferedImage patch = crop(image, face);
        int plane = SIZE * SIZE;
        float[] input = new float[3 * plane];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int pixel = patch.getRGB(x, y);
                int index = y * SIZE + x;
                input[index] = pixel & 255;
                input[index + plane] = (pixel >>> 8) & 255;
                input[index + plane * 2] = (pixel >>> 16) & 255;
            }
        }
        try (OnnxTensor tensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(input),
                new long[]{1, 3, SIZE, SIZE});
             OrtSession.Result result = session.run(Collections.singletonMap(inputName, tensor))) {
            FloatBuffer logits = ((OnnxTensor) result.get(0)).getFloatBuffer();
            if (logits.remaining() != 3) throw new IllegalArgumentException("活体模型输出格式错误");
            double first = logits.get(), live = logits.get(), last = logits.get();
            double max = Math.max(live, Math.max(first, last));
            return Math.exp(live - max) / (Math.exp(first - max) + Math.exp(live - max) + Math.exp(last - max));
        }
    }

    private static BufferedImage crop(BufferedImage image, YuNetFaceDetector.Detection face) {
        double scale = Math.min(2.7, Math.min(image.getWidth() / face.getWidth(), image.getHeight() / face.getHeight()));
        int width = Math.max(1, (int) (face.getWidth() * scale));
        int height = Math.max(1, (int) (face.getHeight() * scale));
        int x = Math.max(0, Math.min(image.getWidth() - width, (int) (face.getCx() - width / 2.0)));
        int y = Math.max(0, Math.min(image.getHeight() - height, (int) (face.getCy() - height / 2.0)));
        BufferedImage resized = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = resized.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(image, 0, 0, SIZE, SIZE, x, y, x + width, y + height, null);
        } finally {
            graphics.dispose();
        }
        return resized;
    }
}
