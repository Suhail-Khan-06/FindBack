package com.findback.matching;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Deterministic text pipeline used by the matching engine:
 * <ol>
 *   <li>Unicode NFKD normalisation and accent removal, lower-casing.</li>
 *   <li>Tokenisation on any non-alphanumeric character.</li>
 *   <li>Removal of English stop words and lost-and-found boilerplate ("lost", "found", "near", ...).</li>
 *   <li>Light plural stemming ("keys" → "key", "batteries" → "battery").</li>
 *   <li>Synonym canonicalisation for common item vocabulary ("earbuds"/"airpods" → "earphone").</li>
 * </ol>
 */
public final class TextAnalyzer {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "and", "or", "but", "of", "in", "on", "at", "to", "for", "with", "without", "from",
            "by", "as", "into", "onto", "near", "nearby", "beside", "inside", "outside", "under", "over", "it", "its",
            "is", "was", "were", "be", "been", "being", "are", "has", "have", "had", "do", "did", "my", "mine",
            "our", "i", "me", "we", "you", "your", "he", "she", "his", "her", "they", "them", "their", "someone",
            "some", "any", "anyone", "this", "that", "these", "those", "there", "here", "very", "bit", "just",
            "also", "maybe", "probably", "around", "about", "approx", "approximately", "lost", "found", "missing",
            "left", "dropped", "forgot", "forgotten", "item", "items", "please", "contact", "if", "one", "thing",
            "colour", "color", "coloured", "colored", "kept", "keep", "picked", "pick", "up", "got", "get", "seen",
            "while", "when", "after", "before", "today", "yesterday", "morning", "evening", "afternoon", "night",
            "so", "not", "no", "can", "could", "will", "would", "should", "what", "which", "who", "all", "small",
            "big", "large", "little", "like", "looks", "look", "type", "kind", "s");

    /** Canonical forms for words people use interchangeably when describing the same object. */
    private static final Map<String, String> SYNONYMS = Map.ofEntries(
            Map.entry("earbud", "earphone"), Map.entry("earbuds", "earphone"), Map.entry("earphones", "earphone"),
            Map.entry("headphone", "earphone"), Map.entry("headphones", "earphone"), Map.entry("headset", "earphone"),
            Map.entry("airpod", "earphone"), Map.entry("airpods", "earphone"), Map.entry("earpods", "earphone"),
            Map.entry("buds", "earphone"), Map.entry("tws", "earphone"), Map.entry("neckband", "earphone"),
            Map.entry("mobile", "phone"), Map.entry("smartphone", "phone"), Map.entry("cellphone", "phone"),
            Map.entry("iphone", "phone"), Map.entry("handset", "phone"),
            Map.entry("macbook", "laptop"), Map.entry("chromebook", "laptop"), Map.entry("notebookpc", "laptop"),
            Map.entry("purse", "wallet"), Map.entry("billfold", "wallet"), Map.entry("cardholder", "wallet"),
            Map.entry("backpack", "bag"), Map.entry("rucksack", "bag"), Map.entry("satchel", "bag"),
            Map.entry("handbag", "bag"), Map.entry("tote", "bag"), Map.entry("sling", "bag"), Map.entry("pouch", "bag"),
            Map.entry("flask", "bottle"), Map.entry("tumbler", "bottle"), Map.entry("sipper", "bottle"),
            Map.entry("identity", "id"), Map.entry("identification", "id"), Map.entry("idcard", "id"),
            Map.entry("keyring", "keychain"), Map.entry("keychains", "keychain"), Map.entry("fob", "keychain"),
            Map.entry("spectacles", "glasses"), Map.entry("specs", "glasses"), Map.entry("eyeglasses", "glasses"),
            Map.entry("sunglasses", "glasses"), Map.entry("shades", "glasses"),
            Map.entry("hoodie", "jacket"), Map.entry("sweatshirt", "jacket"), Map.entry("coat", "jacket"),
            Map.entry("windcheater", "jacket"), Map.entry("blazer", "jacket"),
            Map.entry("adapter", "charger"), Map.entry("adaptor", "charger"),
            Map.entry("smartwatch", "watch"), Map.entry("wristwatch", "watch"),
            Map.entry("pendrive", "usb"), Map.entry("thumbdrive", "usb"), Map.entry("flashdrive", "usb"),
            Map.entry("hat", "cap"), Map.entry("gray", "grey"), Map.entry("lanyard", "strap"),
            Map.entry("textbook", "book"), Map.entry("novel", "book"),
            Map.entry("diary", "notebook"), Map.entry("brolly", "umbrella"));

    private TextAnalyzer() {}

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFKD);
        return DIACRITICS.matcher(decomposed).replaceAll("").toLowerCase(Locale.ROOT);
    }

    /** Canonical tokens in first-occurrence order (order only matters for readable explanations). */
    public static Set<String> tokens(String text) {
        Set<String> result = new LinkedHashSet<>();
        for (String raw : NON_ALNUM.split(normalize(text))) {
            if (raw.isEmpty() || STOP_WORDS.contains(raw)) {
                continue;
            }
            String token = canonical(raw);
            if (!token.isEmpty() && !STOP_WORDS.contains(token)) {
                result.add(token);
            }
        }
        return result;
    }

    static String canonical(String token) {
        String synonym = SYNONYMS.get(token);
        if (synonym != null) {
            return synonym;
        }
        String stemmed = stem(token);
        return SYNONYMS.getOrDefault(stemmed, stemmed);
    }

    /** Plural-only stemming: conservative so words like "glass" or "red" are never mangled. */
    static String stem(String token) {
        if (token.length() > 4 && token.endsWith("ies")) {
            return token.substring(0, token.length() - 3) + "y";
        }
        if (token.length() > 4 && (token.endsWith("ches") || token.endsWith("shes") || token.endsWith("xes")
                || token.endsWith("sses"))) {
            return token.substring(0, token.length() - 2);
        }
        if (token.length() > 3 && token.endsWith("s") && !token.endsWith("ss") && !token.endsWith("us")
                && !token.endsWith("is") && Character.isLetter(token.charAt(token.length() - 2))) {
            return token.substring(0, token.length() - 1);
        }
        return token;
    }
}
