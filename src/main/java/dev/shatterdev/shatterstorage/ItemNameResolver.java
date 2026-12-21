package dev.shatterdev.shatterstorage;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.modules.i18n.I18nModule;

import java.util.Locale;

public final class ItemNameResolver {

    public record ResolvedName(String text, Message message) {
    }

    private ItemNameResolver() {
    }

    public static ResolvedName resolveItemName(String itemId, String language) {
        if (itemId == null || itemId.isBlank()) {
            return new ResolvedName("Unknown Item", Message.raw("Unknown Item"));
        }

        Item item = Item.getAssetMap().getAsset(itemId);
        I18nModule i18n = I18nModule.get();
        String lang = (language != null && !language.isEmpty()) ? language : I18nModule.DEFAULT_LANGUAGE;

        if (item != null) {
            String key = item.getTranslationKey();
            if (key != null && !key.isEmpty()) {
                if (i18n != null) {
                    String translated = i18n.getMessage(lang, key);
                    if (translated != null && !translated.isBlank()) {
                        return new ResolvedName(translated, item.getTranslationMessage());
                    }
                } else {
                    return new ResolvedName(humanizeId(itemId), item.getTranslationMessage());
                }
            }
        }

        if (i18n != null) {
            String clean = sanitizeId(itemId);
            String itemKey = "server.items." + clean + ".name";
            String translatedItem = i18n.getMessage(lang, itemKey);
            if (translatedItem != null && !translatedItem.isBlank()) {
                return new ResolvedName(translatedItem, Message.translation(itemKey));
            }
            String blockKey = "server.blocks." + clean + ".name";
            String translatedBlock = i18n.getMessage(lang, blockKey);
            if (translatedBlock != null && !translatedBlock.isBlank()) {
                return new ResolvedName(translatedBlock, Message.translation(blockKey));
            }
        }

        String human = humanizeId(itemId);
        return new ResolvedName(human, Message.raw(human));
    }

    public static String sanitizeBlockId(BlockType blockType) {
        if (blockType == null) {
            return null;
        }
        String rawId = blockType.getId();
        String baseKey = blockType.getDefaultStateKey();
        if (rawId != null && !rawId.isEmpty()) {
            return sanitizeId(rawId);
        }
        if (baseKey != null && !baseKey.isEmpty()) {
            return sanitizeId(baseKey);
        }
        return null;
    }

    public static String sanitizeId(String id) {
        if (id == null) {
            return null;
        }
        String result = id;
        while (result.startsWith("*")) {
            result = result.substring(1);
        }
        int stateIdx = result.indexOf("_State_Definitions");
        if (stateIdx > 0) {
            result = result.substring(0, stateIdx);
        }
        return result;
    }

    public static String humanizeId(String id) {
        if (id == null || id.isBlank()) {
            return "Unknown Item";
        }
        String s = sanitizeId(id);
        int colonIdx = s.indexOf(':');
        if (colonIdx >= 0 && colonIdx + 1 < s.length()) {
            s = s.substring(colonIdx + 1);
        }
        String[] parts;
        if (s.contains("_")) {
            parts = s.split("_+");
        } else {
            parts = s.replaceAll("([a-z0-9])([A-Z])", "$1 $2").split("\\s+");
        }
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.isEmpty() ? "Unknown Item" : sb.toString();
    }
}
