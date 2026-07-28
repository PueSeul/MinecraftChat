package com.dudal.minecraftchat.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.Map;
import java.util.List;

/** Composites vanilla special item layers that do not have a direct sprite. */
final class MinecraftSpecialItemIconRenderer {
    private MinecraftSpecialItemIconRenderer() {
    }

    static Bitmap filledMap(
            Bitmap base, Bitmap markings, int size) {
        if (base == null) return null;
        Bitmap output = Bitmap.createBitmap(
                Math.max(16, size), Math.max(16, size),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = pixelPaint();
        canvas.drawBitmap(base, null,
                new android.graphics.Rect(0, 0,
                        output.getWidth(), output.getHeight()), paint);
        if (markings != null) {
            canvas.drawBitmap(markings, null,
                    new android.graphics.Rect(0, 0,
                            output.getWidth(), output.getHeight()), paint);
        }
        output.setDensity(Bitmap.DENSITY_NONE);
        return output;
    }

    static Bitmap banner(Bitmap template, String identifier, int size) {
        return banner(template, identifier, List.of(), size);
    }

    static Bitmap banner(
            Bitmap template, String identifier,
            List<PatternLayer> patterns, int size) {
        if (template == null || template.getWidth() < 52
                || template.getHeight() < 46) return null;
        Bitmap cloth = tinted(template, bannerColor(identifier));
        if (patterns != null && !patterns.isEmpty()) {
            Canvas clothCanvas = new Canvas(cloth);
            Paint layerPaint = pixelPaint();
            for (PatternLayer layer : patterns) {
                if (layer == null || layer.texture() == null
                        || layer.texture().isRecycled()) {
                    continue;
                }
                Bitmap colored = tinted(
                        layer.texture(), bannerColor(layer.colorId()));
                clothCanvas.drawBitmap(colored, 0F, 0F, layerPaint);
                if (colored != layer.texture() && !colored.isRecycled()) {
                    colored.recycle();
                }
            }
        }

        // These are BannerModel.createBodyLayer(true) and
        // BannerFlagModel.createFlagLayer(true), transformed by the official
        // BannerRenderer item matrix: translate(.5, 0, .5), then scale
        // (2/3, -2/3, -2/3). The resulting coordinates are expressed in the
        // regular 0..16 baked-item coordinate space so the shared official
        // GUI projector can apply template_banner.json unchanged.
        JsonArray elements = new JsonArray();
        addBannerBox(elements, "#wood",
                -1F, -42F, -1F, 2F, 42F, 2F,
                44F, 0F, false);
        addBannerBox(elements, "#wood",
                -10F, -44F, -1F, 20F, 2F, 2F,
                0F, 42F, false);
        addBannerBox(elements, "#cloth",
                -10F, -44F, -2F, 20F, 40F, 1F,
                0F, 0F, true);

        JsonObject gui = new JsonObject();
        gui.add("rotation", vector(30F, 20F, 0F));
        gui.add("translation", vector(0F, -3.25F, 0F));
        gui.add("scale", vector(0.5325F, 0.5325F, 0.5325F));
        return MinecraftOfficialItemModelRenderer.render(
                elements,
                Map.of("wood", "minecraft:banner/wood",
                        "cloth", "minecraft:banner/cloth"),
                gui, "front",
                texture -> texture.endsWith("/cloth") ? cloth : template,
                size);
    }

    record PatternLayer(Bitmap texture, int colorId) {
    }

    static Bitmap shield(Bitmap texture, int size) {
        if (texture == null || texture.getWidth() < 64
                || texture.getHeight() < 64) return null;
        JsonArray elements = new JsonArray();
        // ShieldModel.createLayer(), followed by the official special-item
        // local scale (1, -1, -1).
        addShieldBox(elements, "#shield",
                -6F, -11F, -2F, 12F, 22F, 1F, 0F, 0F);
        addShieldBox(elements, "#shield",
                -1F, -3F, -1F, 2F, 6F, 6F, 26F, 0F);

        JsonObject gui = new JsonObject();
        gui.add("rotation", vector(15F, -25F, -5F));
        // ShieldModel is taller than the regular 0..16 baked-model space.
        // Its model-space origin has already been folded into addShieldBox,
        // so retaining the JSON Y offset would clip the upper rim.
        gui.add("translation", vector(2F, 0F, 0F));
        gui.add("scale", vector(0.65F, 0.65F, 0.65F));
        return MinecraftOfficialItemModelRenderer.render(
                elements, Map.of("shield", "minecraft:shield/base"),
                gui, "front", ignored -> texture, size);
    }

    static Bitmap decoratedPot(
            Bitmap baseTexture, Bitmap sideTexture, int size) {
        if (baseTexture == null || sideTexture == null) return null;
        JsonArray elements = new JsonArray();

        // DecoratedPotRenderer.createBaseLayer(). These include Mojang's
        // -0.1/+0.2 cube deformation and the baked PI X neck pose.
        addModelBox(elements, "#base",
                4.1F, 17.1F, 4.1F, 11.9F, 19.9F, 11.9F,
                8F, 3F, 8F, 0F, 0F, 32F);
        addModelBox(elements, "#base",
                4.8F, 15.8F, 4.8F, 11.2F, 17.2F, 11.2F,
                6F, 1F, 6F, 0F, 5F, 32F);

        // Official top/bottom are separate zero-height 14x14 planes.
        addFlatFace(elements, "up", "#base",
                1F, 16F, 1F, 15F, 16F, 15F,
                0F, 13F, 14F, 27F, 32F);
        addFlatFace(elements, "down", "#base",
                1F, 0F, 1F, 15F, 0F, 15F,
                14F, 13F, 28F, 27F, 32F);

        // DecoratedPotRenderer.createSidesLayer(): four one-sided 14x16
        // panels. An undecorated item uses decorated_pot_side on every side.
        addFlatFace(elements, "north", "#side",
                1F, 0F, 1F, 15F, 16F, 1F,
                1F, 0F, 15F, 16F, 16F);
        addFlatFace(elements, "south", "#side",
                1F, 0F, 15F, 15F, 16F, 15F,
                1F, 0F, 15F, 16F, 16F);
        addFlatFace(elements, "west", "#side",
                1F, 0F, 1F, 1F, 16F, 15F,
                1F, 0F, 15F, 16F, 16F);
        addFlatFace(elements, "east", "#side",
                15F, 0F, 1F, 15F, 16F, 15F,
                1F, 0F, 15F, 16F, 16F);

        JsonObject gui = new JsonObject();
        gui.add("rotation", vector(30F, 45F, 0F));
        gui.add("translation", vector(0F, 0F, 0F));
        gui.add("scale", vector(0.60F, 0.60F, 0.60F));
        return MinecraftOfficialItemModelRenderer.render(
                elements,
                Map.of("base", "minecraft:pot/base",
                        "side", "minecraft:pot/side"),
                gui, "front",
                texture -> texture.endsWith("/base")
                        ? baseTexture : sideTexture,
                size);
    }

    static Bitmap layeredTinted(
            Bitmap tintedLayer, Bitmap baseLayer, int color) {
        if (tintedLayer == null || baseLayer == null) return null;
        int width = Math.max(tintedLayer.getWidth(), baseLayer.getWidth());
        int height = Math.max(tintedLayer.getHeight(), baseLayer.getHeight());
        Bitmap output = Bitmap.createBitmap(
                width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = pixelPaint();
        Bitmap colored = tinted(tintedLayer, color);
        canvas.drawBitmap(colored, 0F, 0F, paint);
        canvas.drawBitmap(baseLayer, 0F, 0F, paint);
        if (colored != tintedLayer && !colored.isRecycled()) {
            colored.recycle();
        }
        output.setDensity(Bitmap.DENSITY_NONE);
        return output;
    }

    private static void addBannerBox(
            JsonArray elements, String texture,
            float x, float y, float z,
            float width, float height, float depth,
            float textureU, float textureV, boolean wavingFlag) {
        float x1 = bannerCoordinateX(x);
        float x2 = bannerCoordinateX(x + width);
        float y1 = bannerCoordinateY(y);
        float y2 = bannerCoordinateY(y + height);
        float z1 = bannerCoordinateZ(z);
        float z2 = bannerCoordinateZ(z + depth);

        JsonObject element = new JsonObject();
        element.add("from", vector(
                Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2)));
        element.add("to", vector(
                Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2)));
        if (wavingFlag) {
            JsonObject rotation = new JsonObject();
            rotation.add("origin", vector(
                    bannerCoordinateX(0F), bannerCoordinateY(-44F),
                    bannerCoordinateZ(0F)));
            rotation.addProperty("axis", "x");
            // BannerFlagModel.setupAnim(0): (-.0125 + .01) * PI.
            rotation.addProperty("angle", -0.45F);
            element.add("rotation", rotation);
        }

        float westU1 = textureU;
        float westU2 = westU1 + depth;
        float northU1 = westU2;
        float northU2 = northU1 + width;
        float eastU1 = northU2;
        float eastU2 = eastU1 + depth;
        float southU1 = eastU2;
        float southU2 = southU1 + width;
        float sideV1 = textureV + depth;
        float sideV2 = sideV1 + height;

        JsonObject faces = new JsonObject();
        // Z is negated by BannerRenderer.MODEL_SCALE, so the north/south
        // surfaces trade places after the official local transformation.
        faces.add("west", face(texture,
                westU1, sideV1, westU2, sideV2));
        faces.add("east", face(texture,
                eastU1, sideV1, eastU2, sideV2));
        faces.add("south", face(texture,
                northU1, sideV1, northU2, sideV2));
        faces.add("north", face(texture,
                southU1, sideV1, southU2, sideV2));
        faces.add("up", face(texture,
                northU1, textureV, northU2, textureV + depth));
        faces.add("down", face(texture,
                northU2, textureV,
                northU2 + width, textureV + depth));
        element.add("faces", faces);
        elements.add(element);
    }

    private static void addShieldBox(
            JsonArray elements, String texture,
            float x, float y, float z,
            float width, float height, float depth,
            float textureU, float textureV) {
        float x1 = 8F + x;
        float x2 = 8F + x + width;
        float y1 = 8F - y;
        float y2 = 8F - y - height;
        float z1 = 8F - z;
        float z2 = 8F - z - depth;
        JsonObject element = element(
                Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
                Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2));
        element.add("faces", entityBoxFaces(
                texture, textureU, textureV,
                width, height, depth, 64F, true));
        elements.add(element);
    }

    private static void addModelBox(
            JsonArray elements, String texture,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float uvWidth, float uvHeight, float uvDepth,
            float textureU, float textureV, float textureSize) {
        JsonObject element = element(x1, y1, z1, x2, y2, z2);
        element.add("faces", entityBoxFaces(
                texture, textureU, textureV,
                uvWidth, uvHeight, uvDepth, textureSize, false));
        elements.add(element);
    }

    private static JsonObject entityBoxFaces(
            String texture, float textureU, float textureV,
            float width, float height, float depth,
            float textureSize, boolean swapNorthSouth) {
        float westU1 = textureU;
        float westU2 = westU1 + depth;
        float northU1 = westU2;
        float northU2 = northU1 + width;
        float eastU1 = northU2;
        float eastU2 = eastU1 + depth;
        float southU1 = eastU2;
        float southU2 = southU1 + width;
        float sideV1 = textureV + depth;
        float sideV2 = sideV1 + height;
        JsonObject faces = new JsonObject();
        faces.add("west", face(texture, westU1, sideV1,
                westU2, sideV2, textureSize));
        faces.add("east", face(texture, eastU1, sideV1,
                eastU2, sideV2, textureSize));
        faces.add(swapNorthSouth ? "south" : "north", face(texture,
                northU1, sideV1, northU2, sideV2, textureSize));
        faces.add(swapNorthSouth ? "north" : "south", face(texture,
                southU1, sideV1, southU2, sideV2, textureSize));
        faces.add("up", face(texture, northU1, textureV,
                northU2, textureV + depth, textureSize));
        faces.add("down", face(texture, northU2, textureV,
                northU2 + width, textureV + depth, textureSize));
        return faces;
    }

    private static void addFlatFace(
            JsonArray elements, String direction, String texture,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float u1, float v1, float u2, float v2,
            float textureSize) {
        JsonObject element = element(x1, y1, z1, x2, y2, z2);
        JsonObject faces = new JsonObject();
        faces.add(direction, face(
                texture, u1, v1, u2, v2, textureSize));
        element.add("faces", faces);
        elements.add(element);
    }

    private static JsonObject element(
            float x1, float y1, float z1,
            float x2, float y2, float z2) {
        JsonObject element = new JsonObject();
        element.add("from", vector(x1, y1, z1));
        element.add("to", vector(x2, y2, z2));
        return element;
    }

    private static JsonObject face(
            String texture, float u1, float v1, float u2, float v2) {
        return face(texture, u1, v1, u2, v2, 64F);
    }

    private static JsonObject face(
            String texture, float u1, float v1, float u2, float v2,
            float textureSize) {
        JsonObject face = new JsonObject();
        face.addProperty("texture", texture);
        // MinecraftOfficialItemModelRenderer accepts 0..16 model UV units.
        float uvScale = 16F / textureSize;
        face.add("uv", vector4(
                u1 * uvScale, v1 * uvScale,
                u2 * uvScale, v2 * uvScale));
        return face;
    }

    private static float bannerCoordinateX(float model) {
        return 8F + model * (2F / 3F);
    }

    private static float bannerCoordinateY(float model) {
        return model * (-2F / 3F);
    }

    private static float bannerCoordinateZ(float model) {
        return 8F + model * (-2F / 3F);
    }

    private static JsonArray vector(float x, float y, float z) {
        JsonArray value = new JsonArray();
        value.add(x);
        value.add(y);
        value.add(z);
        return value;
    }

    private static JsonArray vector4(float x, float y, float z, float w) {
        JsonArray value = new JsonArray();
        value.add(x);
        value.add(y);
        value.add(z);
        value.add(w);
        return value;
    }

    private static Bitmap tinted(Bitmap source, int color) {
        Bitmap output = Bitmap.createBitmap(
                source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = pixelPaint();
        paint.setColorFilter(new PorterDuffColorFilter(
                color, PorterDuff.Mode.MULTIPLY));
        canvas.drawBitmap(source, 0F, 0F, paint);
        output.setDensity(Bitmap.DENSITY_NONE);
        return output;
    }

    private static Paint pixelPaint() {
        Paint paint = new Paint();
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        paint.setDither(false);
        return paint;
    }

    private static int bannerColor(String identifier) {
        String path = identifier.substring(identifier.indexOf(':') + 1);
        if (path.startsWith("light_blue_")) return 0xff3ab3da;
        if (path.startsWith("light_gray_")) return 0xff9d9d97;
        if (path.startsWith("white_")) return 0xfff9fffe;
        if (path.startsWith("orange_")) return 0xfff9801d;
        if (path.startsWith("magenta_")) return 0xffc74ebd;
        if (path.startsWith("yellow_")) return 0xfffed83d;
        if (path.startsWith("lime_")) return 0xff80c71f;
        if (path.startsWith("pink_")) return 0xfff38baa;
        if (path.startsWith("gray_")) return 0xff474f52;
        if (path.startsWith("cyan_")) return 0xff169c9c;
        if (path.startsWith("purple_")) return 0xff8932b8;
        if (path.startsWith("blue_")) return 0xff3c44aa;
        if (path.startsWith("brown_")) return 0xff835432;
        if (path.startsWith("green_")) return 0xff5e7c16;
        if (path.startsWith("red_")) return 0xffb02e26;
        if (path.startsWith("black_")) return 0xff1d1d21;
        return Color.WHITE;
    }

    private static int bannerColor(int colorId) {
        return switch (Math.max(0, Math.min(15, colorId))) {
            case 1 -> 0xfff9801d;
            case 2 -> 0xffc74ebd;
            case 3 -> 0xff3ab3da;
            case 4 -> 0xfffed83d;
            case 5 -> 0xff80c71f;
            case 6 -> 0xfff38baa;
            case 7 -> 0xff474f52;
            case 8 -> 0xff9d9d97;
            case 9 -> 0xff169c9c;
            case 10 -> 0xff8932b8;
            case 11 -> 0xff3c44aa;
            case 12 -> 0xff835432;
            case 13 -> 0xff5e7c16;
            case 14 -> 0xffb02e26;
            case 15 -> 0xff1d1d21;
            default -> 0xfff9fffe;
        };
    }
}
