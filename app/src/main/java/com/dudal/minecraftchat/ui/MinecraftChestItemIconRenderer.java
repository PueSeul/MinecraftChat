package com.dudal.minecraftchat.ui;

import android.graphics.Bitmap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Renders the vanilla chest entity model with its original entity atlas. */
final class MinecraftChestItemIconRenderer {
    private MinecraftChestItemIconRenderer() {
    }

    static Bitmap render(Bitmap atlas, int size) {
        if (atlas == null || atlas.getWidth() < 64
                || atlas.getHeight() < 64) {
            return null;
        }
        JsonArray elements = new JsonArray();
        Map<String, Bitmap> faces = new HashMap<>();
        addCuboid(elements, faces, atlas, "bottom",
                1F, 0F, 1F, 15F, 10F, 15F,
                0, 19, 14, 10, 14);
        addCuboid(elements, faces, atlas, "lid",
                1F, 9F, 1F, 15F, 14F, 15F,
                0, 0, 14, 5, 14);
        addCuboid(elements, faces, atlas, "lock",
                7F, 7F, 15F, 9F, 11F, 16F,
                0, 0, 2, 4, 1);

        JsonObject gui = new JsonObject();
        gui.add("rotation", array(30F, 45F, 0F));
        gui.add("translation", array(0F, 0F, 0F));
        gui.add("scale", array(0.625F, 0.625F, 0.625F));
        Map<String, String> textureReferences = new LinkedHashMap<>();
        for (String key : faces.keySet()) {
            textureReferences.put(key, "local:" + key);
        }
        return MinecraftOfficialItemModelRenderer.render(
                elements, textureReferences, gui, "side",
                reference -> faces.get(reference.substring(
                        reference.indexOf(':') + 1)), size);
    }

    private static void addCuboid(
            JsonArray elements, Map<String, Bitmap> output,
            Bitmap atlas, String name,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            int textureX, int textureY,
            int width, int height, int depth) {
        JsonObject element = new JsonObject();
        element.add("from", array(x1, y1, z1));
        element.add("to", array(x2, y2, z2));
        JsonObject modelFaces = new JsonObject();
        addFace(modelFaces, output, atlas, name, "down",
                textureX + depth, textureY, width, depth);
        addFace(modelFaces, output, atlas, name, "up",
                textureX + depth + width, textureY, width, depth);
        int sideY = textureY + depth;
        addFace(modelFaces, output, atlas, name, "west",
                textureX, sideY, depth, height);
        addFace(modelFaces, output, atlas, name, "north",
                textureX + depth, sideY, width, height);
        addFace(modelFaces, output, atlas, name, "east",
                textureX + depth + width, sideY, depth, height);
        addFace(modelFaces, output, atlas, name, "south",
                textureX + depth + width + depth,
                sideY, width, height);
        element.add("faces", modelFaces);
        elements.add(element);
    }

    private static void addFace(
            JsonObject modelFaces, Map<String, Bitmap> output,
            Bitmap atlas, String cuboid, String direction,
            int x, int y, int width, int height) {
        if (x < 0 || y < 0 || width <= 0 || height <= 0
                || x + width > atlas.getWidth()
                || y + height > atlas.getHeight()) {
            return;
        }
        String key = cuboid + '_' + direction;
        output.put(key, Bitmap.createBitmap(
                atlas, x, y, width, height));
        JsonObject face = new JsonObject();
        face.addProperty("texture", '#' + key);
        face.add("uv", array(0F, 0F, 16F, 16F));
        modelFaces.add(direction, face);
    }

    private static JsonArray array(float... values) {
        JsonArray result = new JsonArray();
        for (float value : values) result.add(value);
        return result;
    }
}
