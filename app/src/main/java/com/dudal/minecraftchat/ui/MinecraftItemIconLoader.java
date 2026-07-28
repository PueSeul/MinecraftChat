package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;

import com.dudal.minecraftchat.BuildConfig;
import com.dudal.minecraftchat.protocol.BannerPatternView;
import com.dudal.minecraftchat.protocol.InventorySlotView;
import com.dudal.minecraftchat.util.BackgroundExecutors;
import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/**
 * Loads vanilla 26.2 item sprites on demand and keeps a small disk/memory cache.
 * A block texture is used when the item has no dedicated two-dimensional sprite.
 */
final class MinecraftItemIconLoader {
    private static final String LOG_TAG = "MinecraftItemIcon";
    private static final String ASSET_ROOT =
            "https://assets.mcasset.cloud/26.2/assets/";
    private static final int MAX_DOWNLOAD_BYTES = 512 * 1024;
    private static final int MAX_MODEL_BYTES = 256 * 1024;
    private static final int MAX_TEXTURE_DIMENSION = 2048;
    private static final long FAILURE_RETRY_MILLIS = 5 * 60 * 1000L;
    private static volatile MinecraftItemIconLoader instance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor =
            BackgroundExecutors.latestFirst("item-icons", 4);
    private final ExecutorService diskCacheExecutor =
            BackgroundExecutors.fixed("item-icon-cache", 1);
    private final LruCache<String, Bitmap> memoryCache;
    private final LruCache<String, Bitmap> textureCache =
            new LruCache<>(2 * 1024) {
                @Override
                protected int sizeOf(String key, Bitmap bitmap) {
                    return Math.max(1, bitmap.getByteCount() / 1024);
                }
            };
    private final LruCache<String, JsonObject> jsonCache =
            new LruCache<>(128);
    private final Map<String, List<WeakReference<Target>>> waiting = new HashMap<>();
    private final Map<String, Long> failedAt = new HashMap<>();
    private final File diskCacheDirectory;
    private final int targetPixels;
    private final MinecraftAssetPack26_2 assetPack;

    static MinecraftItemIconLoader get(Context context) {
        MinecraftItemIconLoader current = instance;
        if (current != null) return current;
        synchronized (MinecraftItemIconLoader.class) {
            if (instance == null) {
                instance = new MinecraftItemIconLoader(
                        context.getApplicationContext());
            }
            return instance;
        }
    }

    private MinecraftItemIconLoader(Context context) {
        int cacheKb = Math.max(512,
                Math.min(4 * 1024,
                        (int) (Runtime.getRuntime().maxMemory() / 1024 / 32)));
        memoryCache = new LruCache<>(cacheKb) {
            @Override
            protected int sizeOf(String key, Bitmap bitmap) {
                return Math.max(1, bitmap.getByteCount() / 1024);
            }
        };
        diskCacheDirectory = new File(context.getCacheDir(),
                "minecraft-item-icons-26_2");
        targetPixels = UiKit.dp(context, 32);
        assetPack = MinecraftAssetPack26_2.get(context);
    }

    void load(String rawIdentifier, Target target) {
        load(rawIdentifier, -1, target);
    }

    void load(InventorySlotView item, Target target) {
        if (item == null || item.isEmpty()) {
            target.onItemIconLoaded("", null);
            return;
        }
        load(item.getIdentifier(), item.getPotionColor(),
                item.getBlockState(), item.getBannerPatterns(), target);
    }

    void load(String rawIdentifier, int tintColor, Target target) {
        load(rawIdentifier, tintColor, Map.of(), target);
    }

    void load(String rawIdentifier, int tintColor,
              Map<String, String> blockState, Target target) {
        load(rawIdentifier, tintColor, blockState, List.of(), target);
    }

    private void load(String rawIdentifier, int tintColor,
              Map<String, String> blockState,
              List<BannerPatternView> bannerPatterns, Target target) {
        String identifier = normalizeIdentifier(rawIdentifier);
        if (identifier == null) {
            target.onItemIconLoaded(rawIdentifier, null);
            return;
        }
        Map<String, String> state = blockState == null
                ? Map.of() : Map.copyOf(blockState);
        List<BannerPatternView> patterns = bannerPatterns == null
                ? List.of() : List.copyOf(bannerPatterns);
        String requestKey = iconKey(
                identifier, tintColor, state, patterns);
        Bitmap cached = memoryCache.get(requestKey);
        if (cached != null) {
            target.onItemIconLoaded(requestKey, cached);
            return;
        }

        synchronized (this) {
            Long failure = failedAt.get(requestKey);
            long now = System.currentTimeMillis();
            if (failure != null && now - failure < FAILURE_RETRY_MILLIS) {
                target.onItemIconLoaded(requestKey, null);
                return;
            }
            List<WeakReference<Target>> targets = waiting.get(requestKey);
            if (targets != null) {
                targets.add(new WeakReference<>(target));
                return;
            }
            targets = new ArrayList<>();
            targets.add(new WeakReference<>(target));
            waiting.put(requestKey, targets);
        }

        executor.execute(() -> {
            Bitmap bitmap = loadFromDisk(requestKey);
            boolean shouldSave = false;
            if (bitmap == null) {
                bitmap = download(identifier, tintColor, state, patterns);
                shouldSave = bitmap != null;
            }
            Bitmap result = bitmap;
            // Make the icon visible immediately. PNG compression belongs on
            // the separate cache worker and must never delay a creative tab.
            mainHandler.post(() -> finish(requestKey, result));
            if (shouldSave) {
                diskCacheExecutor.execute(
                        () -> saveToDisk(requestKey, result));
            }
        });
    }

    private void finish(String identifier, Bitmap bitmap) {
        List<WeakReference<Target>> targets;
        synchronized (this) {
            targets = waiting.remove(identifier);
            if (bitmap == null) {
                failedAt.put(identifier, System.currentTimeMillis());
            } else {
                failedAt.remove(identifier);
            }
        }
        if (bitmap != null) memoryCache.put(identifier, bitmap);
        if (bitmap == null) {
            Log.w(LOG_TAG, "Unable to resolve icon for " + identifier);
        }
        if (targets == null) return;
        for (WeakReference<Target> reference : targets) {
            Target target = reference.get();
            if (target != null) {
                target.onItemIconLoaded(identifier, bitmap);
            }
        }
    }

    private Bitmap download(String identifier, int tintColor,
                            Map<String, String> blockState,
                            List<BannerPatternView> bannerPatterns) {
        String path = identifier.substring(identifier.indexOf(':') + 1);
        String namespace = identifier.substring(0, identifier.indexOf(':'));
        String base = ASSET_ROOT + namespace + "/textures/";
        if ("minecraft:filled_map".equals(identifier)) {
            Bitmap map = downloadTexture(base + "item/filled_map.png");
            Bitmap markings = downloadTexture(
                    base + "item/filled_map_markings.png");
            Bitmap rendered = MinecraftSpecialItemIconRenderer.filledMap(
                    map, markings, targetPixels);
            if (rendered != null) return rendered;
        }
        if ("minecraft:shield".equals(identifier)) {
            Bitmap texture = downloadTexture(
                    base + "entity/shield/shield_base_nopattern.png");
            Bitmap rendered = MinecraftSpecialItemIconRenderer.shield(
                    texture, targetPixels);
            if (rendered != null) return rendered;
        }
        if ("minecraft:decorated_pot".equals(identifier)) {
            Bitmap potBase = downloadTexture(
                    base + "entity/decorated_pot/decorated_pot_base.png");
            Bitmap potSide = downloadTexture(
                    base + "entity/decorated_pot/decorated_pot_side.png");
            Bitmap rendered = MinecraftSpecialItemIconRenderer.decoratedPot(
                    potBase, potSide, targetPixels);
            if (rendered != null) return rendered;
        }
        if (isPotionLayered(identifier)) {
            String overlayPath = "minecraft:tipped_arrow".equals(identifier)
                    ? "tipped_arrow_head" : "potion_overlay";
            String basePath = "minecraft:tipped_arrow".equals(identifier)
                    ? "tipped_arrow_base" : path;
            Bitmap overlay = downloadTexture(
                    base + "item/" + overlayPath + ".png");
            Bitmap container = downloadTexture(
                    base + "item/" + basePath + ".png");
            Bitmap rendered = MinecraftSpecialItemIconRenderer.layeredTinted(
                    overlay, container, 0xff000000
                            | (tintColor >= 0 ? tintColor : 0x385dc6));
            if (rendered != null) return rendered;
        }
        if (path.endsWith("_banner")
                && !path.endsWith("_banner_pattern")) {
            Bitmap template = downloadTexture(
                    base + "entity/banner/banner_base.png");
            ArrayList<MinecraftSpecialItemIconRenderer.PatternLayer>
                    renderedPatterns = new ArrayList<>();
            for (BannerPatternView pattern : bannerPatterns) {
                String normalized = normalizeIdentifier(
                        pattern.assetIdentifier());
                if (normalized == null) continue;
                int separator = normalized.indexOf(':');
                String patternNamespace = normalized.substring(0, separator);
                String patternPath = normalized.substring(separator + 1);
                Bitmap texture = downloadTexture(
                        ASSET_ROOT + patternNamespace
                                + "/textures/entity/banner/"
                                + patternPath + ".png");
                if (texture != null) {
                    renderedPatterns.add(
                            new MinecraftSpecialItemIconRenderer.PatternLayer(
                                    texture, pattern.colorId()));
                }
            }
            Bitmap rendered = MinecraftSpecialItemIconRenderer.banner(
                    template, identifier, renderedPatterns, targetPixels);
            if (rendered != null) return rendered;
        }
        if (path.endsWith("_bed")) {
            Bitmap rendered = renderBedItem(identifier);
            if (rendered != null) return rendered;
        }
        if (isChest(identifier)) {
            boolean ender = "minecraft:ender_chest".equals(identifier);
            boolean trapped = "minecraft:trapped_chest".equals(identifier);
            String chestTexture = chestTexture(path, ender, trapped);
            Bitmap entityTexture = downloadTexture(base + "entity/chest/"
                    + chestTexture + ".png");
            Bitmap official = MinecraftChestItemIconRenderer.render(
                    entityTexture, targetPixels);
            if (official != null) return official;
            Bitmap texture = downloadTexture(base + "block/"
                    + (ender ? "obsidian" : "oak_planks") + ".png");
            if (texture != null) {
                return MinecraftBlockItemIconRenderer.renderChest(
                        texture, targetPixels, ender,
                        trapped);
            }
        }
        if (isShulkerBox(identifier)) {
            Bitmap texture = downloadTexture(
                    base + "block/" + path + ".png");
            if (texture != null) {
                return MinecraftBlockItemIconRenderer.render(
                        texture, texture, texture, targetPixels);
            }
        }
        // Component-backed creative variants such as the 26.2 light item
        // select a different official model for every block state. Loading
        // item/light.png first would incorrectly force the old sparkle icon.
        if (blockState.isEmpty()) {
            Bitmap itemSprite = downloadTexture(
                    base + "item/" + path + ".png");
            if (itemSprite != null) return itemSprite;
        }

        ResolvedModel model = resolveModel(identifier, blockState);
        if (model != null && model.elements() != null) {
            Bitmap rendered = MinecraftOfficialItemModelRenderer.render(
                    model.elements(), model.textures(), model.guiDisplay(),
                    model.guiLight(), texture -> {
                        String normalized = normalizeIdentifier(texture);
                        return normalized == null ? null
                                : downloadTexture(textureUrl(normalized));
                    }, targetPixels);
            if (rendered != null) return rendered;
        }
        if (model != null && isButton(identifier)) {
            Bitmap rendered = downloadButtonModel(model.textures());
            if (rendered != null) return rendered;
        }
        if (model != null && model.modelIdentifier().contains(":block/")) {
            Bitmap rendered = downloadBlockModel(model.textures());
            if (rendered != null) return rendered;
        }
        Bitmap directBlock = downloadTexture(
                base + "block/" + path + ".png");
        if (directBlock != null) return directBlock;
        String modelTexture = preferredModelTexture(
                model == null ? Map.of() : model.textures());
        if (modelTexture != null) {
            return downloadTexture(textureUrl(modelTexture));
        }
        return null;
    }

    /**
     * Bed items are an official composite of the head model and a foot model
     * translated one block along Z. Resolving only the first nested model
     * produces the half-bed icon that older builds displayed.
     */
    private Bitmap renderBedItem(String identifier) {
        int separator = identifier.indexOf(':');
        if (separator < 0) return null;
        String namespace = identifier.substring(0, separator);
        String path = identifier.substring(separator + 1);
        ResolvedModel head = loadResolvedModel(
                namespace + ":block/" + path + "_head", 0);
        ResolvedModel foot = loadResolvedModel(
                namespace + ":block/" + path + "_foot", 0);
        if (head == null || foot == null
                || head.elements() == null || foot.elements() == null) {
            return null;
        }

        JsonArray elements = new JsonArray();
        appendResolvedElements(elements, head, 0F, 0F, 0F);
        // Item model transformation.translation is expressed in blocks.
        appendResolvedElements(elements, foot, 0F, 0F, 16F);
        return MinecraftOfficialItemModelRenderer.render(
                elements, Map.of(), head.guiDisplay(), head.guiLight(),
                texture -> {
                    String normalized = normalizeIdentifier(texture);
                    return normalized == null ? null
                            : downloadTexture(textureUrl(normalized));
                }, targetPixels);
    }

    private static void appendResolvedElements(
            JsonArray target, ResolvedModel model,
            float translateX, float translateY, float translateZ) {
        for (JsonElement raw : model.elements()) {
            if (!raw.isJsonObject()) continue;
            JsonObject element = raw.getAsJsonObject().deepCopy();
            translateVector(element.getAsJsonArray("from"),
                    translateX, translateY, translateZ);
            translateVector(element.getAsJsonArray("to"),
                    translateX, translateY, translateZ);
            if (element.has("rotation")
                    && element.get("rotation").isJsonObject()) {
                translateVector(element.getAsJsonObject("rotation")
                                .getAsJsonArray("origin"),
                        translateX, translateY, translateZ);
            }
            if (element.has("faces")
                    && element.get("faces").isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry
                        : element.getAsJsonObject("faces").entrySet()) {
                    if (!entry.getValue().isJsonObject()) continue;
                    JsonObject face = entry.getValue().getAsJsonObject();
                    if (!face.has("texture")
                            || !face.get("texture").isJsonPrimitive()) {
                        continue;
                    }
                    String resolved = resolveTextureValue(
                            model.textures(),
                            face.get("texture").getAsString());
                    if (resolved != null) {
                        face.addProperty("texture", resolved);
                    }
                }
            }
            target.add(element);
        }
    }

    private static void translateVector(
            JsonArray vector, float x, float y, float z) {
        if (vector == null || vector.size() < 3) return;
        vector.set(0, new com.google.gson.JsonPrimitive(
                vector.get(0).getAsFloat() + x));
        vector.set(1, new com.google.gson.JsonPrimitive(
                vector.get(1).getAsFloat() + y));
        vector.set(2, new com.google.gson.JsonPrimitive(
                vector.get(2).getAsFloat() + z));
    }

    private static String resolveTextureValue(
            Map<String, String> textures, String value) {
        String resolved = value;
        for (int depth = 0; resolved != null && resolved.startsWith("#")
                && depth < 8; depth++) {
            resolved = textures.get(resolved.substring(1));
        }
        return resolved == null || resolved.startsWith("#")
                ? null : normalizeIdentifier(resolved);
    }

    private Bitmap downloadBlockModel(Map<String, String> textures) {
        String topIdentifier = firstTexture(textures,
                "top", "up", "end", "all", "particle", "side");
        String sideIdentifier = firstTexture(textures,
                "side", "north", "front", "all", "particle", "top");
        String rightIdentifier = firstTexture(textures,
                "side", "east", "front", "all", "particle", "top");
        Bitmap top = topIdentifier == null
                ? null : downloadTexture(textureUrl(topIdentifier));
        Bitmap left = sideIdentifier == null
                ? null : downloadTexture(textureUrl(sideIdentifier));
        Bitmap right = rightIdentifier == null
                ? null : downloadTexture(textureUrl(rightIdentifier));
        Bitmap rendered = MinecraftBlockItemIconRenderer.render(
                top, left, right, targetPixels);
        return rendered;
    }

    private Bitmap downloadButtonModel(Map<String, String> textures) {
        String textureIdentifier = firstTexture(textures,
                "texture", "particle", "all", "top", "side");
        if (textureIdentifier == null) return null;
        Bitmap texture = downloadTexture(textureUrl(textureIdentifier));
        return MinecraftBlockItemIconRenderer.renderButton(
                texture, targetPixels);
    }

    private Bitmap downloadAnvil(String path, String textureBase) {
        Bitmap side = downloadTexture(
                textureBase + "block/anvil.png");
        if (side == null) return null;
        Bitmap top = downloadTexture(
                textureBase + "block/" + path + "_top.png");
        Bitmap rendered = MinecraftAnvilIconRenderer.render(
                side, top, targetPixels);
        return rendered;
    }

    private ResolvedModel resolveModel(
            String identifier, Map<String, String> blockState) {
        try {
            JsonObject itemDefinition = requestJson(
                    assetUrl(identifier, "items/", ".json"));
            String modelIdentifier = itemDefinition == null
                    ? null : findModelIdentifier(
                            itemDefinition.get("model"), blockState);
            if (modelIdentifier == null) return null;
            String normalizedModel = normalizeIdentifier(modelIdentifier);
            return loadResolvedModel(normalizedModel, 0);
        } catch (Exception ignored) {
            // The quiet placeholder remains available for unusual custom models.
        }
        return null;
    }

    /** Resolves the same parent inheritance used by the vanilla model baker. */
    private ResolvedModel loadResolvedModel(
            String modelIdentifier, int depth) {
        if (modelIdentifier == null || depth > 16) return null;
        // These are vanilla's built-in model markers, not JSON assets.
        // Treating them as remote files causes one guaranteed 404 for every
        // generated item icon (including all light-level variants).
        if ("minecraft:builtin/generated".equals(modelIdentifier)
                || "minecraft:builtin/entity".equals(modelIdentifier)) {
            return new ResolvedModel(modelIdentifier, Map.of(), null,
                    new JsonObject(), new JsonObject(), "side");
        }
        JsonObject model = requestJson(
                assetUrl(modelIdentifier, "models/", ".json"));
        if (model == null) return null;

        ResolvedModel parent = null;
        if (model.has("parent") && model.get("parent").isJsonPrimitive()) {
            parent = loadResolvedModel(normalizeIdentifier(
                    model.get("parent").getAsString()), depth + 1);
        }

        Map<String, String> textures = new LinkedHashMap<>();
        JsonArray elements = null;
        JsonObject display = new JsonObject();
        String guiLight = "side";
        if (parent != null) {
            textures.putAll(parent.textures());
            elements = parent.elements() == null
                    ? null : parent.elements().deepCopy();
            display = parent.display().deepCopy();
            guiLight = parent.guiLight();
        }

        JsonObject ownTextures = model.has("textures")
                && model.get("textures").isJsonObject()
                ? model.getAsJsonObject("textures") : null;
        if (ownTextures != null) {
            for (Map.Entry<String, JsonElement> entry
                    : ownTextures.entrySet()) {
                if (entry.getValue().isJsonPrimitive()) {
                    textures.put(entry.getKey(),
                            entry.getValue().getAsString());
                }
            }
        }
        if (model.has("elements") && model.get("elements").isJsonArray()) {
            elements = model.getAsJsonArray("elements").deepCopy();
        }
        if (model.has("display") && model.get("display").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry
                    : model.getAsJsonObject("display").entrySet()) {
                display.add(entry.getKey(), entry.getValue().deepCopy());
            }
        }
        if (model.has("gui_light")
                && model.get("gui_light").isJsonPrimitive()) {
            guiLight = model.get("gui_light").getAsString();
        }
        JsonObject gui = display.has("gui")
                && display.get("gui").isJsonObject()
                ? display.getAsJsonObject("gui").deepCopy()
                : new JsonObject();
        return new ResolvedModel(
                modelIdentifier, textures, elements, display, gui, guiLight);
    }

    private static String preferredModelTexture(
            Map<String, String> textures) {
        String preferred = firstTexture(textures,
                "layer0", "all", "top", "side", "end",
                "bottom", "particle");
        if (preferred != null) return preferred;
        for (String key : textures.keySet()) {
            String texture = resolveTextureReference(textures, key);
            if (texture != null) return texture;
        }
        return null;
    }

    private static String firstTexture(
            Map<String, String> textures, String... keys) {
        for (String key : keys) {
            String texture = resolveTextureReference(textures, key);
            if (texture != null) return texture;
        }
        return null;
    }

    private static String resolveTextureReference(
            Map<String, String> textures, String key) {
        String value = textures.get(key);
        for (int depth = 0; value != null && value.startsWith("#")
                && depth < 8; depth++) {
            value = textures.get(value.substring(1));
        }
        return value == null || value.startsWith("#")
                ? null : normalizeIdentifier(value);
    }

    static String findModelIdentifier(JsonElement element) {
        return findModelIdentifier(element, Map.of());
    }

    static String findModelIdentifier(
            JsonElement element, Map<String, String> blockState) {
        if (element == null || element.isJsonNull()) return null;
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            JsonElement type = object.get("type");
            if (type != null && type.isJsonPrimitive()
                    && "minecraft:select".equals(type.getAsString())
                    && object.has("block_state_property")) {
                String property = object.get("block_state_property")
                        .getAsString();
                String selected = blockState.get(property);
                JsonElement cases = object.get("cases");
                if (selected != null && cases != null
                        && cases.isJsonArray()) {
                    for (JsonElement candidate : cases.getAsJsonArray()) {
                        if (!candidate.isJsonObject()) continue;
                        JsonObject item = candidate.getAsJsonObject();
                        if (matchesSelectValue(item.get("when"), selected)) {
                            String found = findModelIdentifier(
                                    item.get("model"), blockState);
                            if (found != null) return found;
                        }
                    }
                }
                return findModelIdentifier(object.get("fallback"), blockState);
            }
            JsonElement base = object.get("base");
            if (type != null && type.isJsonPrimitive()
                    && "minecraft:special".equals(type.getAsString())
                    && base != null && base.isJsonPrimitive()) {
                return base.getAsString();
            }
            JsonElement direct = object.get("model");
            if (direct != null && direct.isJsonPrimitive()) {
                return direct.getAsString();
            }
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                String found = findModelIdentifier(
                        entry.getValue(), blockState);
                if (found != null) return found;
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                String found = findModelIdentifier(child, blockState);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean matchesSelectValue(
            JsonElement when, String selected) {
        if (when == null || when.isJsonNull()) return false;
        if (when.isJsonPrimitive()) {
            return selected.equals(when.getAsString());
        }
        if (when.isJsonArray()) {
            for (JsonElement value : when.getAsJsonArray()) {
                if (value.isJsonPrimitive()
                        && selected.equals(value.getAsString())) return true;
            }
        }
        return false;
    }

    private JsonObject requestJson(String url) {
        JsonObject cached = jsonCache.get(url);
        if (cached != null) return cached;
        byte[] local = assetPack.read(localAssetPath(url), MAX_MODEL_BYTES);
        if (local != null) {
            try {
                JsonElement root = JsonParser.parseString(
                        new String(local, StandardCharsets.UTF_8));
                if (root.isJsonObject()) {
                    JsonObject result = root.getAsJsonObject();
                    jsonCache.put(url, result);
                    return result;
                }
            } catch (Exception error) {
                Log.w(LOG_TAG, "Bundled model is invalid: " + url, error);
            }
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(5_000);
            connection.setReadTimeout(7_000);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(true);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent",
                    "MinecraftChat/" + BuildConfig.VERSION_NAME + " Android");
            int responseCode = connection.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                Log.d(LOG_TAG, "Texture HTTP " + responseCode + " " + url);
                return null;
            }
            byte[] encoded = readLimited(connection, MAX_MODEL_BYTES);
            if (encoded == null) return null;
            JsonElement root = JsonParser.parseString(
                    new String(encoded, StandardCharsets.UTF_8));
            if (!root.isJsonObject()) return null;
            JsonObject result = root.getAsJsonObject();
            jsonCache.put(url, result);
            return result;
        } catch (Exception ignored) {
            Log.w(LOG_TAG, "Texture request failed for " + url,
                    ignored);
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String assetUrl(
            String identifier, String directory, String extension) {
        int separator = identifier.indexOf(':');
        String namespace = identifier.substring(0, separator);
        String path = identifier.substring(separator + 1);
        return ASSET_ROOT + namespace + "/" + directory + path + extension;
    }

    private static String textureUrl(String textureIdentifier) {
        return assetUrl(textureIdentifier, "textures/", ".png");
    }

    private Bitmap downloadTexture(String url) {
        Bitmap cached = textureCache.get(url);
        if (cached != null && !cached.isRecycled()) return cached;
        byte[] local = assetPack.read(localAssetPath(url),
                MAX_DOWNLOAD_BYTES);
        if (local != null) {
            Bitmap decoded = decodeTexture(local);
            if (decoded != null) {
                textureCache.put(url, decoded);
                return decoded;
            }
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(5_000);
            connection.setReadTimeout(7_000);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(true);
            connection.setRequestProperty("Accept", "image/png");
            connection.setRequestProperty("User-Agent",
                    "MinecraftChat/" + BuildConfig.VERSION_NAME + " Android");
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }
            String contentType = connection.getContentType();
            if (contentType == null || !contentType.startsWith("image/png")) {
                return null;
            }
            byte[] encoded = readLimited(connection, MAX_DOWNLOAD_BYTES);
            Bitmap decoded = encoded == null
                    ? null : decodeTexture(encoded);
            if (decoded != null) textureCache.put(url, decoded);
            return decoded;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private Bitmap loadFromDisk(String identifier) {
        File file = cacheFile(identifier);
        if (!file.isFile() || file.length() <= 0
                || file.length() > MAX_DOWNLOAD_BYTES) {
            return null;
        }
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] encoded = readLimited(input, MAX_DOWNLOAD_BYTES,
                    (int) file.length());
            return encoded == null ? null : decodeTexture(encoded);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void saveToDisk(String identifier, Bitmap bitmap) {
        try {
            if (!diskCacheDirectory.isDirectory()
                    && !diskCacheDirectory.mkdirs()) {
                return;
            }
            File target = cacheFile(identifier);
            File temporary = new File(target.getPath() + ".tmp");
            try (FileOutputStream output = new FileOutputStream(temporary)) {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    return;
                }
            }
            if (!temporary.renameTo(target)) {
                // The memory cache still serves this session.
                temporary.delete();
            }
        } catch (Exception ignored) {
            // Disk caching is an optimization; never block the hotbar.
        }
    }

    private File cacheFile(String identifier) {
        String cacheIdentifier = identifier
                + "#inventory-icon-v17-composite-beds";
        return new File(diskCacheDirectory,
                sha256(cacheIdentifier) + ".png");
    }

    private static String localAssetPath(String url) {
        String prefix = "https://assets.mcasset.cloud/26.2/";
        return url != null && url.startsWith(prefix)
                ? url.substring(prefix.length()) : null;
    }

    static boolean isVanillaAnvil(String identifier) {
        return "minecraft:anvil".equals(identifier)
                || "minecraft:chipped_anvil".equals(identifier)
                || "minecraft:damaged_anvil".equals(identifier);
    }

    static boolean isShulkerBox(String identifier) {
        if (identifier == null) return false;
        int separator = identifier.indexOf(':');
        String path = separator >= 0
                ? identifier.substring(separator + 1) : identifier;
        return "shulker_box".equals(path)
                || path.endsWith("_shulker_box");
    }

    static boolean isChest(String identifier) {
        if ("minecraft:chest".equals(identifier)
                || "minecraft:trapped_chest".equals(identifier)
                || "minecraft:ender_chest".equals(identifier)) return true;
        if (identifier == null) return false;
        int separator = identifier.indexOf(':');
        String path = separator >= 0
                ? identifier.substring(separator + 1) : identifier;
        return path.equals("copper_chest")
                || path.endsWith("_copper_chest");
    }

    private static String chestTexture(
            String path, boolean ender, boolean trapped) {
        if (ender) return "ender";
        if (trapped) return "trapped";
        String value = path.startsWith("waxed_")
                ? path.substring("waxed_".length()) : path;
        if (value.equals("copper_chest")) return "copper";
        if (value.equals("exposed_copper_chest")) return "copper_exposed";
        if (value.equals("weathered_copper_chest")) return "copper_weathered";
        if (value.equals("oxidized_copper_chest")) return "copper_oxidized";
        return "normal";
    }

    static boolean isButton(String identifier) {
        if (identifier == null) return false;
        int separator = identifier.indexOf(':');
        String path = separator >= 0
                ? identifier.substring(separator + 1) : identifier;
        return path.endsWith("_button");
    }

    static boolean isPotionLayered(String identifier) {
        return "minecraft:potion".equals(identifier)
                || "minecraft:splash_potion".equals(identifier)
                || "minecraft:lingering_potion".equals(identifier)
                || "minecraft:tipped_arrow".equals(identifier);
    }

    private Bitmap decodeTexture(byte[] encoded) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(encoded, 0, encoded.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0
                || bounds.outWidth > MAX_TEXTURE_DIMENSION
                || bounds.outHeight > MAX_TEXTURE_DIMENSION) {
            return null;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        Bitmap decoded = BitmapFactory.decodeByteArray(
                encoded, 0, encoded.length, options);
        if (decoded == null) return null;
        int side = Math.min(decoded.getWidth(), decoded.getHeight());
        Bitmap firstFrame = decoded;
        if (decoded.getWidth() != side || decoded.getHeight() != side) {
            firstFrame = Bitmap.createBitmap(decoded, 0, 0, side, side);
        }
        firstFrame.setDensity(Bitmap.DENSITY_NONE);
        if (firstFrame != decoded) decoded.recycle();
        return firstFrame;
    }

    private static byte[] readLimited(HttpURLConnection connection, int maxBytes)
            throws Exception {
        int length = connection.getContentLength();
        if (length > maxBytes) return null;
        try (InputStream input = connection.getInputStream()) {
            return readLimited(input, maxBytes, length);
        }
    }

    private static byte[] readLimited(InputStream input, int maxBytes,
                                      int expectedLength) throws Exception {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream(
                expectedLength > 0 ? expectedLength : 16 * 1024)) {
            byte[] buffer = new byte[8 * 1024];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) return null;
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    static String normalizeIdentifier(String rawIdentifier) {
        if (rawIdentifier == null || rawIdentifier.isBlank()) return null;
        String identifier = rawIdentifier.toLowerCase(Locale.ROOT);
        if (!identifier.contains(":")) identifier = "minecraft:" + identifier;
        return identifier.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                ? identifier : null;
    }

    static String iconKey(String identifier, int tintColor) {
        return iconKey(identifier, tintColor, Map.of());
    }

    static String iconKey(String identifier, int tintColor,
                          Map<String, String> blockState) {
        return iconKey(identifier, tintColor, blockState, List.of());
    }

    static String iconKey(InventorySlotView item) {
        if (item == null || item.isEmpty()) return "";
        String identifier = normalizeIdentifier(item.getIdentifier());
        return identifier == null ? "" : iconKey(
                identifier, item.getPotionColor(), item.getBlockState(),
                item.getBannerPatterns());
    }

    static String iconKey(String identifier, int tintColor,
                          Map<String, String> blockState,
                          List<BannerPatternView> bannerPatterns) {
        StringBuilder key = new StringBuilder(identifier);
        if (tintColor >= 0) {
            key.append('@').append(Integer.toHexString(tintColor));
        }
        if (blockState != null && !blockState.isEmpty()) {
            blockState.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> key.append(';')
                            .append(entry.getKey()).append('=')
                            .append(entry.getValue()));
        }
        if (bannerPatterns != null) {
            for (BannerPatternView pattern : bannerPatterns) {
                key.append("|banner=")
                        .append(pattern.assetIdentifier()).append('@')
                        .append(pattern.colorId());
            }
        }
        return key.toString();
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                result.append(String.format(Locale.ROOT, "%02x", item & 0xff));
            }
            return result.toString();
        } catch (Exception ignored) {
            return Integer.toHexString(value.hashCode());
        }
    }

    interface Target {
        void onItemIconLoaded(String identifier, Bitmap bitmap);
    }

    private record ResolvedModel(
            String modelIdentifier, Map<String, String> textures,
            JsonArray elements, JsonObject display,
            JsonObject guiDisplay, String guiLight) {}
}
