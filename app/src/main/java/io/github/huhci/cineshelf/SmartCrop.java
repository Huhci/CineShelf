package io.github.huhci.cineshelf;

import android.graphics.Bitmap;
import android.graphics.PointF;
import android.media.FaceDetector;

/** Small, offline analysis for landscape poster crops. Runs on an image worker. */
final class SmartCrop {

    private SmartCrop() { }

    static float[] findFocus(Bitmap source, float targetAspect) {
        Bitmap sample = null;
        Bitmap facesBitmap = null;
        try {
            int width = 96;
            int height = Math.max(8, Math.min(256,
                    Math.round(width * source.getHeight() / (float) source.getWidth())));
            sample = Bitmap.createScaledBitmap(source, width, height, true);

            // Faces outrank texture and lettering. Enclose all detected faces when possible.
            facesBitmap = sample.copy(Bitmap.Config.RGB_565, false);
            FaceDetector.Face[] faces = new FaceDetector.Face[8];
            int count = new FaceDetector(width, height, faces.length).findFaces(facesBitmap, faces);
            float left = width, right = 0f, top = height, bottom = 0f;
            boolean found = false;
            for (int i = 0; i < count; i++) {
                FaceDetector.Face face = faces[i];
                if (face == null || face.confidence() < 0.4f) continue;
                PointF point = new PointF();
                face.getMidPoint(point);
                float radius = face.eyesDistance() * 1.8f;
                left = Math.min(left, point.x - radius);
                right = Math.max(right, point.x + radius);
                top = Math.min(top, point.y - radius);
                bottom = Math.max(bottom, point.y + radius);
                found = true;
            }
            if (found) {
                return new float[]{clamp((left + right) / (2f * width)),
                        clamp((top + bottom) / (2f * height))};
            }

            // Score candidate crops using local contrast and color. Reduce the influence of
            // title/credit bands and prefer the central upper artwork when scores are close.
            int[] pixels = new int[width * height];
            sample.getPixels(pixels, 0, width, 0, 0, width, height);
            if (Float.isNaN(targetAspect) || Float.isInfinite(targetAspect) || targetAspect <= 0f) {
                targetAspect = 1.75f;
            }
            int cropWidth;
            int cropHeight;
            if (width / (float) height > targetAspect) {
                cropWidth = Math.max(1, Math.min(width, Math.round(height * targetAspect)));
                cropHeight = height;
            } else {
                cropWidth = width;
                cropHeight = Math.max(1, Math.min(height, Math.round(width / targetAspect)));
            }
            float[] sums = new float[(width + 1) * (height + 1)];
            for (int y = 0; y < height; y++) {
                float rowSum = 0f;
                for (int x = 0; x < width; x++) {
                    int color = pixels[y * width + x];
                    float light = luma(color);
                    float edge = x + 1 < width
                            ? Math.abs(light - luma(pixels[y * width + x + 1])) : 0f;
                    if (y + 1 < height) {
                        edge += Math.abs(light - luma(pixels[(y + 1) * width + x]));
                    }
                    int red = (color >> 16) & 255, green = (color >> 8) & 255, blue = color & 255;
                    float saturation = (Math.max(red, Math.max(green, blue))
                            - Math.min(red, Math.min(green, blue))) / 255f;
                    rowSum += edge + saturation * 0.1f;
                    sums[(y + 1) * (width + 1) + x + 1] = rowSum + sums[y * (width + 1) + x + 1];
                }
            }
            float bestScore = -Float.MAX_VALUE;
            float bestX = 0.5f, bestY = 0.4f;
            for (int y = 0; y <= height - cropHeight; y++) {
                for (int x = 0; x <= width - cropWidth; x++) {
                    int x2 = x + cropWidth, y2 = y + cropHeight, stride = width + 1;
                    float score = sums[y2 * stride + x2] - sums[y * stride + x2]
                            - sums[y2 * stride + x] + sums[y * stride + x];
                    float centerX = (x + cropWidth / 2f) / width;
                    float centerY = (y + cropHeight / 2f) / height;
                    score /= cropWidth * cropHeight;
                    if (y < height * 0.12f || y + cropHeight > height * 0.82f) score *= 0.9f;
                    score -= Math.abs(centerX - 0.5f) * 0.08f + Math.abs(centerY - 0.4f) * 0.06f;
                    if (score > bestScore) {
                        bestScore = score;
                        bestX = centerX;
                        bestY = centerY;
                    }
                }
            }
            return new float[]{bestX, bestY};
        } catch (RuntimeException | OutOfMemoryError ignored) {
            return new float[]{0.5f, 0.4f};
        } finally {
            if (facesBitmap != null && facesBitmap != source && facesBitmap != sample) facesBitmap.recycle();
            if (sample != null && sample != source) sample.recycle();
        }
    }

    private static float luma(int color) {
        return (((color >> 16) & 255) * 0.299f + ((color >> 8) & 255) * 0.587f
                + (color & 255) * 0.114f) / 255f;
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
