package com.dudal.minecraftchat.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Software implementation of the vanilla baked-model inventory projection.
 *
 * <p>The renderer consumes the official model elements without replacing
 * stairs, fences, buttons, rails, slabs, doors, or other non-cube models with
 * guessed geometry.  Parent-resolved GUI transforms, element rotations, face
 * UVs, UV rotations, and vanilla side lighting are all retained.</p>
 */
final class MinecraftOfficialItemModelRenderer {
    private static final float MODEL_SIZE = 16F;

    private MinecraftOfficialItemModelRenderer() {
    }

    static Bitmap render(JsonArray elements, Map<String, String> textures,
                         JsonObject guiDisplay, String guiLight,
                         TextureResolver resolver, int size) {
        if (elements == null || elements.isEmpty()) return null;
        int outputSize = Math.max(16, size);
        Transform display = Transform.from(guiDisplay);
        ArrayList<RenderedFace> renderedFaces = new ArrayList<>();
        for (JsonElement rawElement : elements) {
            if (!rawElement.isJsonObject()) continue;
            appendElement(renderedFaces, rawElement.getAsJsonObject(),
                    textures, resolver, display, outputSize,
                    "front".equalsIgnoreCase(guiLight));
        }
        if (renderedFaces.isEmpty()) return null;

        // Minecraft submits the baked quads with depth testing.  A far-to-near
        // painter pass is the equivalent for this tiny transparent bitmap.
        renderedFaces.sort(Comparator.comparingDouble(RenderedFace::depth));
        Bitmap output = Bitmap.createBitmap(outputSize, outputSize,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint texturePaint = new Paint();
        texturePaint.setAntiAlias(false);
        texturePaint.setFilterBitmap(false);
        texturePaint.setDither(false);
        for (RenderedFace face : renderedFaces) {
            drawFace(canvas, texturePaint, face);
        }
        output.setDensity(Bitmap.DENSITY_NONE);
        return output;
    }

    private static void appendElement(
            List<RenderedFace> output, JsonObject element,
            Map<String, String> textures, TextureResolver resolver,
            Transform display, int outputSize, boolean frontLight) {
        Vec3 from = vector(element.getAsJsonArray("from"));
        Vec3 to = vector(element.getAsJsonArray("to"));
        JsonObject faces = object(element, "faces");
        if (from == null || to == null || faces == null) return;
        ElementRotation elementRotation = ElementRotation.from(
                object(element, "rotation"));

        for (Direction direction : Direction.values()) {
            JsonObject face = object(faces, direction.jsonName);
            if (face == null || !face.has("texture")) continue;
            Bitmap texture = resolveTexture(
                    face.get("texture").getAsString(), textures, resolver);
            if (texture == null || texture.isRecycled()) continue;

            Vec3[] modelVertices = direction.vertices(from, to);
            Vec3[] transformed = new Vec3[4];
            for (int index = 0; index < 4; index++) {
                Vec3 rotated = elementRotation.apply(modelVertices[index]);
                transformed[index] = display.apply(rotated);
            }
            float[] destination = new float[8];
            float depth = 0F;
            for (int index = 0; index < 4; index++) {
                destination[index * 2] = outputSize
                        * (0.5F + transformed[index].x);
                destination[index * 2 + 1] = outputSize
                        * (0.5F - transformed[index].y);
                depth += transformed[index].z;
            }
            if (Math.abs(signedArea(destination)) < 0.01F) continue;

            Vec3 normal = display.rotateNormal(
                    elementRotation.rotateNormal(direction.normal));
            float shade = frontLight ? 1F : vanillaShade(normal);
            float[] uv = faceUv(face, direction, from, to,
                    texture.getWidth(), texture.getHeight());
            output.add(new RenderedFace(texture, uv, destination,
                    depth / 4F, shade));
        }
    }

    private static Bitmap resolveTexture(
            String reference, Map<String, String> textures,
            TextureResolver resolver) {
        String value = reference;
        for (int depth = 0; value != null && value.startsWith("#")
                && depth < 16; depth++) {
            value = textures.get(value.substring(1));
        }
        return value == null || value.startsWith("#")
                ? null : resolver.resolve(value);
    }

    private static float[] faceUv(
            JsonObject face, Direction direction, Vec3 from, Vec3 to,
            int textureWidth, int textureHeight) {
        float[] rectangle = explicitUv(face.getAsJsonArray("uv"));
        if (rectangle == null) rectangle = direction.defaultUv(from, to);
        float u1 = rectangle[0] * textureWidth / MODEL_SIZE;
        float v1 = rectangle[1] * textureHeight / MODEL_SIZE;
        float u2 = rectangle[2] * textureWidth / MODEL_SIZE;
        float v2 = rectangle[3] * textureHeight / MODEL_SIZE;
        float[] result = direction.uvCorners(u1, v1, u2, v2);
        int rotation = face.has("rotation")
                ? Math.floorMod(face.get("rotation").getAsInt(), 360) : 0;
        int turns = rotation / 90;
        if (turns != 0) {
            float[] rotated = new float[8];
            for (int corner = 0; corner < 4; corner++) {
                int source = Math.floorMod(corner - turns, 4);
                rotated[corner * 2] = result[source * 2];
                rotated[corner * 2 + 1] = result[source * 2 + 1];
            }
            return rotated;
        }
        return result;
    }

    private static float[] explicitUv(JsonArray uv) {
        return uv == null || uv.size() < 4 ? null : new float[]{
                uv.get(0).getAsFloat(), uv.get(1).getAsFloat(),
                uv.get(2).getAsFloat(), uv.get(3).getAsFloat()};
    }

    private static void drawFace(
            Canvas canvas, Paint paint, RenderedFace face) {
        Matrix matrix = new Matrix();
        if (!matrix.setPolyToPoly(face.uv, 0, face.destination, 0, 4)) {
            return;
        }
        Path clip = new Path();
        clip.moveTo(face.destination[0], face.destination[1]);
        for (int index = 1; index < 4; index++) {
            clip.lineTo(face.destination[index * 2],
                    face.destination[index * 2 + 1]);
        }
        clip.close();
        int save = canvas.save();
        canvas.clipPath(clip);
        canvas.drawBitmap(face.texture, matrix, paint);
        if (face.shade < 0.999F) {
            Paint shadePaint = new Paint();
            shadePaint.setColor(Color.argb(
                    Math.round((1F - face.shade) * 255F), 0, 0, 0));
            canvas.drawPath(clip, shadePaint);
        }
        canvas.restoreToCount(save);
    }

    /** Matches the directional side light used for GUI block models. */
    private static float vanillaShade(Vec3 normal) {
        Vec3 light = new Vec3(-0.35F, 0.8F, 0.48F).normalized();
        float diffuse = Math.max(0F, normal.normalized().dot(light));
        return Math.min(1F, 0.58F + diffuse * 0.42F);
    }

    private static float signedArea(float[] points) {
        float area = 0F;
        for (int index = 0; index < 4; index++) {
            int next = (index + 1) % 4;
            area += points[index * 2] * points[next * 2 + 1]
                    - points[next * 2] * points[index * 2 + 1];
        }
        return area * 0.5F;
    }

    private static JsonObject object(JsonObject parent, String key) {
        return parent != null && parent.has(key)
                && parent.get(key).isJsonObject()
                ? parent.getAsJsonObject(key) : null;
    }

    private static Vec3 vector(JsonArray value) {
        return value == null || value.size() < 3 ? null : new Vec3(
                value.get(0).getAsFloat(), value.get(1).getAsFloat(),
                value.get(2).getAsFloat());
    }

    private enum Direction {
        DOWN("down", new Vec3(0, -1, 0)),
        UP("up", new Vec3(0, 1, 0)),
        NORTH("north", new Vec3(0, 0, -1)),
        SOUTH("south", new Vec3(0, 0, 1)),
        WEST("west", new Vec3(-1, 0, 0)),
        EAST("east", new Vec3(1, 0, 0));

        final String jsonName;
        final Vec3 normal;

        Direction(String jsonName, Vec3 normal) {
            this.jsonName = jsonName;
            this.normal = normal;
        }

        Vec3[] vertices(Vec3 from, Vec3 to) {
            return switch (this) {
                case DOWN -> new Vec3[]{
                        new Vec3(from.x, from.y, from.z),
                        new Vec3(to.x, from.y, from.z),
                        new Vec3(to.x, from.y, to.z),
                        new Vec3(from.x, from.y, to.z)};
                case UP -> new Vec3[]{
                        new Vec3(from.x, to.y, from.z),
                        new Vec3(from.x, to.y, to.z),
                        new Vec3(to.x, to.y, to.z),
                        new Vec3(to.x, to.y, from.z)};
                case NORTH -> new Vec3[]{
                        new Vec3(from.x, from.y, from.z),
                        new Vec3(from.x, to.y, from.z),
                        new Vec3(to.x, to.y, from.z),
                        new Vec3(to.x, from.y, from.z)};
                case SOUTH -> new Vec3[]{
                        new Vec3(from.x, from.y, to.z),
                        new Vec3(to.x, from.y, to.z),
                        new Vec3(to.x, to.y, to.z),
                        new Vec3(from.x, to.y, to.z)};
                case WEST -> new Vec3[]{
                        new Vec3(from.x, from.y, from.z),
                        new Vec3(from.x, from.y, to.z),
                        new Vec3(from.x, to.y, to.z),
                        new Vec3(from.x, to.y, from.z)};
                case EAST -> new Vec3[]{
                        new Vec3(to.x, from.y, from.z),
                        new Vec3(to.x, to.y, from.z),
                        new Vec3(to.x, to.y, to.z),
                        new Vec3(to.x, from.y, to.z)};
            };
        }

        float[] defaultUv(Vec3 from, Vec3 to) {
            return switch (this) {
                case DOWN -> new float[]{
                        from.x, MODEL_SIZE - to.z,
                        to.x, MODEL_SIZE - from.z};
                case UP -> new float[]{from.x, from.z, to.x, to.z};
                case NORTH -> new float[]{
                        MODEL_SIZE - to.x, MODEL_SIZE - to.y,
                        MODEL_SIZE - from.x, MODEL_SIZE - from.y};
                case SOUTH -> new float[]{
                        from.x, MODEL_SIZE - to.y,
                        to.x, MODEL_SIZE - from.y};
                case WEST -> new float[]{
                        from.z, MODEL_SIZE - to.y,
                        to.z, MODEL_SIZE - from.y};
                case EAST -> new float[]{
                        MODEL_SIZE - to.z, MODEL_SIZE - to.y,
                        MODEL_SIZE - from.z, MODEL_SIZE - from.y};
            };
        }

        float[] uvCorners(float u1, float v1, float u2, float v2) {
            return switch (this) {
                case UP -> new float[]{
                        u1, v1, u1, v2, u2, v2, u2, v1};
                case DOWN -> new float[]{
                        u1, v2, u2, v2, u2, v1, u1, v1};
                case NORTH, EAST -> new float[]{
                        u1, v2, u1, v1, u2, v1, u2, v2};
                case SOUTH, WEST -> new float[]{
                        u1, v2, u2, v2, u2, v1, u1, v1};
            };
        }
    }

    private record ElementRotation(
            Vec3 origin, char axis, float radians, boolean rescale) {
        static ElementRotation from(JsonObject value) {
            if (value == null) {
                return new ElementRotation(new Vec3(0, 0, 0),
                        'x', 0F, false);
            }
            Vec3 origin = vector(value.getAsJsonArray("origin"));
            String axisValue = value.has("axis")
                    ? value.get("axis").getAsString() : "x";
            float angle = value.has("angle")
                    ? value.get("angle").getAsFloat() : 0F;
            return new ElementRotation(
                    origin == null ? new Vec3(8, 8, 8) : origin,
                    axisValue.isEmpty() ? 'x' : axisValue.charAt(0),
                    (float) Math.toRadians(angle),
                    value.has("rescale")
                            && value.get("rescale").getAsBoolean());
        }

        Vec3 apply(Vec3 value) {
            if (radians == 0F) return value;
            Vec3 local = value.minus(origin);
            Vec3 rotated = rotate(local, axis, radians);
            if (rescale) {
                float scale = 1F / Math.max(0.001F,
                        Math.abs((float) Math.cos(radians)));
                rotated = switch (axis) {
                    case 'x' -> new Vec3(
                            rotated.x, rotated.y * scale,
                            rotated.z * scale);
                    case 'y' -> new Vec3(
                            rotated.x * scale, rotated.y,
                            rotated.z * scale);
                    default -> new Vec3(
                            rotated.x * scale, rotated.y * scale,
                            rotated.z);
                };
            }
            return rotated.plus(origin);
        }

        Vec3 rotateNormal(Vec3 value) {
            return radians == 0F ? value : rotate(value, axis, radians);
        }
    }

    private record Transform(
            Vec3 rotation, Vec3 translation, Vec3 scale) {
        static Transform from(JsonObject value) {
            Vec3 rotation = value == null
                    ? null : vector(value.getAsJsonArray("rotation"));
            Vec3 translation = value == null
                    ? null : vector(value.getAsJsonArray("translation"));
            Vec3 scale = value == null
                    ? null : vector(value.getAsJsonArray("scale"));
            return new Transform(
                    rotation == null ? new Vec3(0, 0, 0) : rotation,
                    translation == null ? new Vec3(0, 0, 0) : translation,
                    scale == null ? new Vec3(1, 1, 1) : scale);
        }

        Vec3 apply(Vec3 model) {
            Vec3 value = model.minus(new Vec3(8, 8, 8))
                    .times(1F / MODEL_SIZE)
                    .multiply(scale);
            value = rotateEuler(value, rotation);
            return value.plus(translation.times(1F / MODEL_SIZE));
        }

        Vec3 rotateNormal(Vec3 normal) {
            return rotateEuler(normal.multiply(scale), rotation).normalized();
        }
    }

    private static Vec3 rotateEuler(Vec3 value, Vec3 degrees) {
        // ItemTransform stores an XYZ quaternion.  When applied to a model
        // vertex its effective order is Z, then Y, then X.  Applying X first
        // makes vertical block edges lean sideways in the GUI.
        Vec3 result = rotate(value, 'z',
                (float) Math.toRadians(degrees.z));
        result = rotate(result, 'y',
                (float) Math.toRadians(degrees.y));
        return rotate(result, 'x',
                (float) Math.toRadians(degrees.x));
    }

    private static Vec3 rotate(Vec3 value, char axis, float radians) {
        float sin = (float) Math.sin(radians);
        float cos = (float) Math.cos(radians);
        return switch (axis) {
            case 'x' -> new Vec3(
                    value.x,
                    value.y * cos - value.z * sin,
                    value.y * sin + value.z * cos);
            case 'y' -> new Vec3(
                    value.x * cos + value.z * sin,
                    value.y,
                    -value.x * sin + value.z * cos);
            default -> new Vec3(
                    value.x * cos - value.y * sin,
                    value.x * sin + value.y * cos,
                    value.z);
        };
    }

    private record Vec3(float x, float y, float z) {
        Vec3 plus(Vec3 other) {
            return new Vec3(x + other.x, y + other.y, z + other.z);
        }

        Vec3 minus(Vec3 other) {
            return new Vec3(x - other.x, y - other.y, z - other.z);
        }

        Vec3 times(float value) {
            return new Vec3(x * value, y * value, z * value);
        }

        Vec3 multiply(Vec3 other) {
            return new Vec3(x * other.x, y * other.y, z * other.z);
        }

        float dot(Vec3 other) {
            return x * other.x + y * other.y + z * other.z;
        }

        Vec3 normalized() {
            float length = (float) Math.sqrt(dot(this));
            return length <= 0.00001F
                    ? this : times(1F / length);
        }
    }

    private record RenderedFace(
            Bitmap texture, float[] uv, float[] destination,
            float depth, float shade) {
    }

    interface TextureResolver {
        Bitmap resolve(String identifier);
    }
}
